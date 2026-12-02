package features.media

import common.ApiException
import common.FieldError
import common.ValidationException
import database.tables.MediaKind
import io.ktor.http.*
import io.ktor.http.content.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.plugins.ratelimit.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.utils.io.*
import plugins.RateLimits
import java.io.ByteArrayOutputStream
import java.util.UUID

private const val MULTIPART_OVERHEAD_BYTES = 64 * 1024

/**
 * POST   /media        multipart/form-data : champs `kind` (avatar|banner|pin_photo|voyage_cover) et `file`
 * GET    /media/{id}   métadonnées + URLs présignées fraîches (avec contrôle d'accès)
 * DELETE /media/{id}   suppression (propriétaire uniquement)
 */
fun Route.mediaRoutes(mediaService: MediaService) {
    authenticate("auth-jwt") {
        route("/media") {
            rateLimit(RateLimits.MEDIA_UPLOAD) {
                post {
                    val userId = call.currentUserId()
                    val upload = call.receiveUpload(mediaService.maxUploadBytes)
                    val media = mediaService.upload(userId, upload.kind, upload.bytes)

                    call.response.header(HttpHeaders.CacheControl, "no-store")
                    call.response.header(HttpHeaders.Location, "/api/v1/media/${media.id}")
                    call.respond(HttpStatusCode.Created, media)
                }
            }

            get("/{id}") {
                val userId = call.currentUserId()
                val id = call.parameters["id"].toUuidOrNull() ?: throw MediaNotFoundException()
                val media = mediaService.get(userId, id)

                call.response.header(HttpHeaders.CacheControl, "no-store")
                call.respond(media)
            }

            delete("/{id}") {
                val userId = call.currentUserId()
                val id = call.parameters["id"].toUuidOrNull() ?: throw MediaNotFoundException()
                mediaService.delete(userId, id)
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}

internal fun String?.toUuidOrNull(): UUID? = this?.let { runCatching { UUID.fromString(it) }.getOrNull() }

private class UploadPayload(val kind: MediaKind, val bytes: ByteArray)

private suspend fun ApplicationCall.receiveUpload(maxBytes: Int): UploadPayload {
    if (!request.contentType().match(ContentType.MultiPart.FormData)) {
        throw ApiException(
            HttpStatusCode.UnsupportedMediaType,
            "unsupported_media_type",
            "Send multipart/form-data with the fields 'kind' and 'file'.",
        )
    }
    // Refus rapide quand le client annonce déjà un corps trop gros.
    val declared = request.contentLength()
    if (declared != null && declared > maxBytes + MULTIPART_OVERHEAD_BYTES) throw MediaTooLargeException(maxBytes)

    var kindRaw: String? = null
    var fileBytes: ByteArray? = null

    receiveMultipart().forEachPart { part ->
        try {
            when (part) {
                is PartData.FormItem -> if (part.name == "kind") kindRaw = part.value
                is PartData.FileItem -> if (part.name == "file" && fileBytes == null) {
                    fileBytes = part.provider().readLimited(maxBytes)
                }
                else -> Unit
            }
        } finally {
            part.dispose()
        }
    }

    val kind = MediaKind.entries.firstOrNull { it.db == kindRaw }
    val bytes = fileBytes
    val errors = buildList {
        if (kind == null) {
            add(FieldError("kind", "invalid", "Must be one of: ${MediaKind.entries.joinToString { it.db }}."))
        }
        if (bytes == null || bytes.isEmpty()) add(FieldError("file", "required", "A non-empty 'file' part is required."))
    }
    if (errors.isNotEmpty()) throw ValidationException(errors)

    return UploadPayload(kind!!, bytes!!)
}

/** Lit au plus [maxBytes] octets : on s'arrête dès le dépassement, sans charger tout le corps en mémoire. */
private suspend fun ByteReadChannel.readLimited(maxBytes: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (true) {
        val read = readAvailable(buffer, 0, buffer.size)
        if (read == -1) break
        if (read > 0) {
            out.write(buffer, 0, read)
            if (out.size() > maxBytes) throw MediaTooLargeException(maxBytes)
        }
    }
    return out.toByteArray()
}
