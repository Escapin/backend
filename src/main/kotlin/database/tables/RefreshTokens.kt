package database.tables


import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.dao.id.LongIdTable
import org.jetbrains.exposed.v1.javatime.CurrentTimestampWithTimeZone
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

object RefreshTokens : LongIdTable("refreshtokens"){
    // si l'utilisateur est supp alors le jeton aussi
    val idUser = reference("id_user", Users,onDelete= ReferenceOption.CASCADE)
    val tokenHash = text("token_hash").uniqueIndex()
    val deviceName = text("device_name").nullable()
    val expiresAt = timestampWithTimeZone("expires_at")
    val createdAt = timestampWithTimeZone("created_at").defaultExpression(CurrentTimestampWithTimeZone)
    val revokedAt = timestampWithTimeZone("revoked_at").nullable()
}