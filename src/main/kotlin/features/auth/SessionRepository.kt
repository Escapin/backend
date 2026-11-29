package features.auth

import database.tables.RefreshTokens
import database.tables.Sessions
import kotlinx.coroutines.flow.singleOrNull
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.r2dbc.R2dbcDatabase
import org.jetbrains.exposed.v1.r2dbc.R2dbcTransaction
import org.jetbrains.exposed.v1.r2dbc.insert
import org.jetbrains.exposed.v1.r2dbc.selectAll
import org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import org.jetbrains.exposed.v1.r2dbc.update
import java.time.OffsetDateTime

sealed interface Rotation {
    data class Rotated(val userId: Long, val sessionId: Long) : Rotation

    /** Jeton inconnu, expiré ou session déjà révoquée. */
    data object Invalid : Rotation

    /** Jeton déjà consommé présenté à nouveau : la session vient d'être révoquée. */
    data class Reused(val userId: Long, val sessionId: Long) : Rotation
}

class SessionRepository(private val database: R2dbcDatabase) {

    /** Crée la session et son premier refresh token, retourne l'id de session. */
    suspend fun create(
        userId: Long,
        deviceName: String?,
        tokenHash: String,
        expiresAt: OffsetDateTime,
    ): Long = suspendTransaction(database) {
        val sessionId = Sessions.insert {
            it[Sessions.userId] = userId
            it[Sessions.deviceName] = deviceName
        }[Sessions.id].value

        insertToken(sessionId, tokenHash, expiresAt)
        sessionId
    }

    /**
     * Consomme [oldHash] et le remplace par [newHash] dans la même session, en une transaction.
     * Pas d'exception ici : elle annulerait aussi la révocation en cas de réutilisation.
     */
    suspend fun rotate(
        oldHash: String,
        newHash: String,
        newExpiresAt: OffsetDateTime,
        now: OffsetDateTime,
    ): Rotation = suspendTransaction(database) {
        val row = (RefreshTokens innerJoin Sessions)
            .selectAll()
            .where { RefreshTokens.tokenHash eq oldHash }
            .singleOrNull()
            ?: return@suspendTransaction Rotation.Invalid

        val tokenId = row[RefreshTokens.id].value
        val sessionId = row[Sessions.id].value
        val userId = row[Sessions.userId].value

        if (row[Sessions.revokedAt] != null) return@suspendTransaction Rotation.Invalid
        if (row[RefreshTokens.usedAt] != null) {
            revokeSession(sessionId, now)
            return@suspendTransaction Rotation.Reused(userId, sessionId)
        }
        if (!row[RefreshTokens.expiresAt].isAfter(now)) return@suspendTransaction Rotation.Invalid

        // Conditionnel : si une autre requête a consommé ce jeton entre-temps, 0 ligne → réutilisation.
        val consumed = RefreshTokens.update({ (RefreshTokens.id eq tokenId) and RefreshTokens.usedAt.isNull() }) {
            it[RefreshTokens.usedAt] = now
        }
        if (consumed == 0) {
            revokeSession(sessionId, now)
            return@suspendTransaction Rotation.Reused(userId, sessionId)
        }

        insertToken(sessionId, newHash, newExpiresAt)
        Rotation.Rotated(userId, sessionId)
    }

    suspend fun isActive(sessionId: Long, userId: Long): Boolean = suspendTransaction(database) {
        Sessions.selectAll()
            .where { (Sessions.id eq sessionId) and (Sessions.userId eq userId) and Sessions.revokedAt.isNull() }
            .count() > 0
    }

    suspend fun revoke(sessionId: Long, userId: Long, now: OffsetDateTime) {
        suspendTransaction(database) {
            Sessions.update({
                (Sessions.id eq sessionId) and (Sessions.userId eq userId) and Sessions.revokedAt.isNull()
            }) {
                it[Sessions.revokedAt] = now
            }
        }
    }

    suspend fun revokeAll(userId: Long, now: OffsetDateTime) {
        suspendTransaction(database) {
            Sessions.update({ (Sessions.userId eq userId) and Sessions.revokedAt.isNull() }) {
                it[Sessions.revokedAt] = now
            }
        }
    }

    private suspend fun R2dbcTransaction.revokeSession(sessionId: Long, now: OffsetDateTime) {
        Sessions.update({ (Sessions.id eq sessionId) and Sessions.revokedAt.isNull() }) {
            it[Sessions.revokedAt] = now
        }
    }

    private suspend fun R2dbcTransaction.insertToken(sessionId: Long, tokenHash: String, expiresAt: OffsetDateTime) {
        RefreshTokens.insert {
            it[RefreshTokens.sessionId] = sessionId
            it[RefreshTokens.tokenHash] = tokenHash
            it[RefreshTokens.expiresAt] = expiresAt
        }
    }
}
