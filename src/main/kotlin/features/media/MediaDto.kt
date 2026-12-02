package features.media

import kotlinx.serialization.Serializable

/**
 * Représentation d'un média renvoyée au client.
 * Les URLs sont présignées : elles expirent à [expiresAt] (ISO-8601, UTC).
 * Côté Android : utiliser [id] comme clé de cache (les URLs changent à chaque réponse).
 */
@Serializable
data class MediaDto(
    val id: String,
    val kind: String,
    val url: String,
    val thumbnailUrl: String?,
    val width: Int,
    val height: Int,
    val expiresAt: String,
)

@Serializable
data class SetMediaRequest(val mediaId: String)

@Serializable
data class AttachPinMediaRequest(val mediaIds: List<String>)
