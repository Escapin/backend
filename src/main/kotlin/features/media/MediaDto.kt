package features.media

import kotlinx.serialization.Serializable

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
