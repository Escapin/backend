package features.media

import common.FieldError
import common.ValidationException
import database.tables.MediaKind
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/**
 * Point d'entrée du module média.
 *
 * Les autres features (users, pins, voyages) l'utilisent ainsi:
 *  - réponse avec un avatar/une bannière : [resolve] / [resolveAll]
 *  - photos d'un pin : [pinPhotos]
 *  - suppression d'un pin : appeler [deletePinPhotos] AVANT de supprimer le pin
 *
 * Les méthodes [resolve], [resolveAll] et [pinPhotos] ne vérifient PAS les droits d'accès :
 * l'appelant doit avoir déjà contrôlé que l'utilisateur peut voir la ressource (ex. visibilité du pin).
 */
class MediaService(
    private val repository: MediaRepository,
    private val storage: MediaStorage,
    private val processor: ImageProcessor,
    val maxUploadBytes: Int = 10 * 1024 * 1024,
    private val maxPhotosPerPin: Int = 10,
    private val presignTtl: Duration = 1.hours,
) {
    private val log = LoggerFactory.getLogger(MediaService::class.java)

    // ---------- upload / lecture / suppression ----------

    suspend fun upload(userId: Long, kind: MediaKind, raw: ByteArray): MediaDto {
        if (raw.size > maxUploadBytes) throw MediaTooLargeException(maxUploadBytes)

        val image = processor.process(raw)

        val id = UUID.randomUUID()
        val record = MediaRecord(
            id = id,
            ownerUserId = userId,
            kind = kind,
            storageKey = "media/$id/full.jpg",
            thumbnailKey = "media/$id/thumb.jpg",
            width = image.width,
            height = image.height,
            sizeBytes = image.sizeBytes,
            mimeType = image.mimeType,
        )

        try {
            storage.put(record.storageKey, image.fullBytes, image.mimeType)
            storage.put(record.thumbnailKey!!, image.thumbBytes, image.mimeType)
            repository.insert(record)
        } catch (e: Throwable) {
            // On ne laisse pas d'objets orphelins dans le bucket si l'upload ou l'insert a échoué.
            withContext(NonCancellable) { deleteObjects(record.storageKey, record.thumbnailKey) }
            throw e
        }

        return toDto(record)
    }

    /** Lecture avec contrôle d'accès. Les droits non satisfaits renvoient 404 (on ne révèle pas l'existence). */
    suspend fun get(viewerId: Long, mediaId: UUID): MediaDto {
        val record = repository.find(mediaId) ?: throw MediaNotFoundException()
        if (!canViewMedia(viewerId, record)) throw MediaNotFoundException()
        return toDto(record)
    }

    suspend fun delete(userId: Long, mediaId: UUID) {
        val record = repository.find(mediaId) ?: throw MediaNotFoundException()
        if (record.ownerUserId != userId) throw MediaNotFoundException()
        deleteMedia(record)
    }

    // ---------- API pour les autres features (sans contrôle d'accès) ----------

    suspend fun resolve(mediaId: UUID): MediaDto? = repository.find(mediaId)?.let { toDto(it) }

    suspend fun resolveAll(mediaIds: Collection<UUID>): Map<UUID, MediaDto> =
        repository.findAll(mediaIds.toSet()).associate { it.id to toDto(it) }

    suspend fun pinPhotos(pinId: Long): List<MediaDto> = repository.pinMedias(pinId).map { toDto(it) }

    /** À appeler avant de supprimer un pin : supprime les photos (lignes + fichiers). */
    suspend fun deletePinPhotos(pinId: Long) {
        repository.pinMedias(pinId).forEach { deleteMedia(it) }
    }

    // ---------- avatar / bannière ----------

    suspend fun setAvatar(userId: Long, mediaId: UUID?): MediaDto? =
        setUserSlot(userId, mediaId, MediaKind.AVATAR) { uid, id -> repository.setUserAvatar(uid, id) }

    suspend fun setBanner(userId: Long, mediaId: UUID?): MediaDto? =
        setUserSlot(userId, mediaId, MediaKind.BANNER) { uid, id -> repository.setUserBanner(uid, id) }

    private suspend fun setUserSlot(
        userId: Long,
        mediaId: UUID?,
        expectedKind: MediaKind,
        update: suspend (Long, UUID?) -> UUID?,
    ): MediaDto? {
        val record = mediaId?.let { repository.find(it) ?: throw MediaNotFoundException() }
        if (record != null) {
            if (record.ownerUserId != userId) throw MediaNotFoundException()
            if (record.kind != expectedKind) {
                throw ValidationException(
                    listOf(FieldError("mediaId", "wrong_kind", "This media must be of kind '${expectedKind.db}'."))
                )
            }
        }

        val previousId = update(userId, mediaId)
        if (previousId != null && previousId != mediaId) {
            repository.find(previousId)?.let { deleteMedia(it) } // l'ancienne image n'a plus d'utilité
        }
        return record?.let { toDto(it) }
    }

    // ---------- nettoyage ----------

    /** Supprime les médias jamais rattachés (upload abandonné, pin supprimé...). Retourne le nombre supprimé. */
    suspend fun deleteOrphans(minAge: Duration, batchSize: Int = 100): Int {
        val cutoff = OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(minAge.inWholeSeconds)
        var total = 0
        for (i in 1..50) { // borne de sécurité
            val batch = repository.findOrphans(cutoff, batchSize)
            if (batch.isEmpty()) break
            batch.forEach { deleteMedia(it) }
            total += batch.size
        }
        return total
    }

    // ---------- interne ----------

    private suspend fun canViewMedia(viewerId: Long, record: MediaRecord): Boolean {
        if (record.ownerUserId == viewerId) return true
        return when (record.kind) {
            // Un profil est visible par tout utilisateur connecté. À revoir si les profils deviennent privés.
            MediaKind.AVATAR, MediaKind.BANNER, MediaKind.VOYAGE_COVER -> true
            MediaKind.PIN_PHOTO -> true
        }
    }

    private suspend fun deleteMedia(record: MediaRecord) {
        repository.delete(record.id)
        deleteObjects(record.storageKey, record.thumbnailKey)
    }

    /** Best effort : un échec ici laisse un fichier orphelin dans le bucket, mais ne doit pas casser la requête. */
    private suspend fun deleteObjects(vararg keys: String?) {
        for (key in keys) {
            if (key == null) continue
            try {
                storage.delete(key)
            } catch (e: Exception) {
                log.warn("Could not delete object '{}' from storage", key, e)
            }
        }
    }

    private suspend fun toDto(record: MediaRecord): MediaDto {
        val expiresAt = Instant.now().plusSeconds(presignTtl.inWholeSeconds)
        return MediaDto(
            id = record.id.toString(),
            kind = record.kind.db,
            url = storage.presignGet(record.storageKey, presignTtl),
            thumbnailUrl = record.thumbnailKey?.let { storage.presignGet(it, presignTtl) },
            width = record.width,
            height = record.height,
            expiresAt = expiresAt.toString(),
        )
    }
}
