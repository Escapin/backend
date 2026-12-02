package features.media

import common.ConflictException
import common.FieldError
import common.ValidationException
import database.tables.MediaKind
import database.tables.Medias
import database.tables.PinMedias
import database.tables.Pins
import database.tables.Users
import database.tables.Voyages
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import org.jetbrains.exposed.v1.core.Column
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.dao.id.EntityID
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.notExists
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.r2dbc.R2dbcDatabase
import org.jetbrains.exposed.v1.r2dbc.deleteWhere
import org.jetbrains.exposed.v1.r2dbc.insert
import org.jetbrains.exposed.v1.r2dbc.selectAll
import org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import org.jetbrains.exposed.v1.r2dbc.update
import java.time.OffsetDateTime
import java.util.UUID

data class MediaRecord(
    val id: UUID,
    val ownerUserId: Long,
    val kind: MediaKind,
    val storageKey: String,
    val thumbnailKey: String?,
    val width: Int,
    val height: Int,
    val sizeBytes: Int,
    val mimeType: String,
)

private fun ResultRow.toMediaRecord() = MediaRecord(
    id = this[Medias.id].value,
    ownerUserId = this[Medias.ownerUserId].value,
    kind = this[Medias.kind],
    storageKey = this[Medias.storageKey],
    thumbnailKey = this[Medias.thumbnailKey],
    width = this[Medias.width],
    height = this[Medias.height],
    sizeBytes = this[Medias.sizeBytes],
    mimeType = this[Medias.mimeType],
)

private fun UUID.asMediaId() = EntityID(this, Medias)
private fun Long.asUserId() = EntityID(this, Users)
private fun Long.asPinId() = EntityID(this, Pins)

class MediaRepository(private val database: R2dbcDatabase) {

    suspend fun insert(media: MediaRecord): Unit = suspendTransaction(database) {
        Medias.insert {
            it[Medias.id] = media.id.asMediaId()
            it[Medias.ownerUserId] = media.ownerUserId.asUserId()
            it[Medias.kind] = media.kind
            it[Medias.storageKey] = media.storageKey
            it[Medias.thumbnailKey] = media.thumbnailKey
            it[Medias.width] = media.width
            it[Medias.height] = media.height
            it[Medias.sizeBytes] = media.sizeBytes
            it[Medias.mimeType] = media.mimeType
        }
        Unit
    }

    suspend fun find(id: UUID): MediaRecord? = suspendTransaction(database) {
        Medias.selectAll().where { Medias.id eq id.asMediaId() }.firstOrNull()?.toMediaRecord()
    }

    suspend fun findAll(ids: Collection<UUID>): List<MediaRecord> {
        if (ids.isEmpty()) return emptyList()
        return suspendTransaction(database) {
            Medias.selectAll().where { Medias.id inList ids.map { it.asMediaId() } }
                .map { it.toMediaRecord() }
                .toList()
        }
    }

    /** Supprime la ligne. La BD gère le reste : pin_media (CASCADE), users/voyage (SET NULL). */
    suspend fun delete(id: UUID): Unit = suspendTransaction(database) {
        Medias.deleteWhere { Medias.id eq id.asMediaId() }
        Unit
    }

    // ---------- avatar / bannière ----------

    /** Retourne l'ancien avatar (à supprimer par l'appelant). */
    suspend fun setUserAvatar(userId: Long, mediaId: UUID?): UUID? = setUserSlot(userId, Users.avatarMediaId, mediaId)

    /** Retourne l'ancienne bannière (à supprimer par l'appelant). */
    suspend fun setUserBanner(userId: Long, mediaId: UUID?): UUID? = setUserSlot(userId, Users.bannerMediaId, mediaId)

    private suspend fun setUserSlot(
        userId: Long,
        column: Column<EntityID<UUID>?>,
        mediaId: UUID?,
    ): UUID? = suspendTransaction(database) {
        val previous = Users.selectAll().where { Users.id eq userId.asUserId() }
            .firstOrNull()
            ?.get(column)
            ?.value
        Users.update({ Users.id eq userId.asUserId() }) {
            it[column] = mediaId?.asMediaId()
        }
        previous
    }

    // ---------- pins ----------

    suspend fun pinIdOfMedia(mediaId: UUID): Long? = suspendTransaction(database) {
        PinMedias.selectAll().where { PinMedias.idMedia eq mediaId.asMediaId() }
            .firstOrNull()
            ?.get(PinMedias.idPin)
            ?.value
    }

    /** Photos d'un pin, dans l'ordre d'affichage. */
    suspend fun pinMedias(pinId: Long): List<MediaRecord> = suspendTransaction(database) {
        (PinMedias innerJoin Medias).selectAll()
            .where { PinMedias.idPin eq pinId.asPinId() }
            .orderBy(PinMedias.position)
            .map { it.toMediaRecord() }
            .toList()
    }

    /**
     * Rattache des médias (déjà uploadés) à un pin, en une seule transaction.
     * Vérifie : médias existants, appartenant à [userId], de kind pin_photo, pas déjà rattachés, limite par pin.
     * La vérification que le pin appartient à [userId] est faite par le service (PinAccessChecker).
     */
    suspend fun attachToPin(pinId: Long, userId: Long, mediaIds: List<UUID>, maxPhotos: Int): Unit =
        suspendTransaction(database) {
            val ids = mediaIds.distinct()
            val entityIds = ids.map { it.asMediaId() }

            val records = Medias.selectAll().where { Medias.id inList entityIds }
                .map { it.toMediaRecord() }
                .toList()
            if (records.size != ids.size || records.any { it.ownerUserId != userId }) throw MediaNotFoundException()
            if (records.any { it.kind != MediaKind.PIN_PHOTO }) {
                throw ValidationException(
                    listOf(FieldError("mediaIds", "wrong_kind", "All media must be of kind 'pin_photo'."))
                )
            }

            val alreadyAttached = PinMedias.selectAll().where { PinMedias.idMedia inList entityIds }.count()
            if (alreadyAttached > 0) {
                throw ConflictException("media_already_attached", "One of these media is already attached to a pin.")
            }

            val positions = PinMedias.selectAll().where { PinMedias.idPin eq pinId.asPinId() }
                .map { it[PinMedias.position] }
                .toList()
            if (positions.size + ids.size > maxPhotos) throw TooManyPinPhotosException(maxPhotos)

            var next = (positions.maxOrNull()?.toInt() ?: -1) + 1
            for (id in ids) {
                PinMedias.insert {
                    it[PinMedias.idPin] = pinId.asPinId()
                    it[PinMedias.idMedia] = id.asMediaId()
                    it[PinMedias.position] = next.toShort()
                }
                next++
            }
        }

    // ---------- nettoyage ----------

    /** Médias plus vieux que [cutoff] qui ne sont utilisés nulle part (pin, avatar, bannière, cover de voyage). */
    suspend fun findOrphans(cutoff: OffsetDateTime, limit: Int): List<MediaRecord> = suspendTransaction(database) {
        Medias.selectAll().where {
            (Medias.createdAt less cutoff) and
                notExists(PinMedias.selectAll().where { PinMedias.idMedia eq Medias.id }) and
                notExists(
                    Users.selectAll().where {
                        (Medias.id eq Users.avatarMediaId) or (Medias.id eq Users.bannerMediaId)
                    }
                ) and
                notExists(Voyages.selectAll().where { Medias.id eq Voyages.idImageCover })
        }
            .limit(limit)
            .map { it.toMediaRecord() }
            .toList()
    }
}
