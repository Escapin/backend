package features.media

import common.ApiException
import io.ktor.http.*

class MediaTooLargeException(maxBytes: Int) : ApiException(
    HttpStatusCode.PayloadTooLarge,
    "file_too_large",
    "The file exceeds the maximum size of ${maxBytes / (1024 * 1024)} MB.",
)

class UnsupportedImageException(
    message: String = "Only valid JPEG and PNG images are supported.",
) : ApiException(HttpStatusCode.UnsupportedMediaType, "unsupported_image_type", message)

class ImageTooLargeException : ApiException(
    HttpStatusCode.UnprocessableEntity,
    "image_dimensions_too_large",
    "The image dimensions are too large. Please resize it before uploading.",
)

/** Aussi utilisée quand l'utilisateur n'a pas le droit de voir le média : on évite de révéler qu'il existe. */
class MediaNotFoundException : ApiException(HttpStatusCode.NotFound, "media_not_found", "Media not found.")

class PinNotFoundException : ApiException(HttpStatusCode.NotFound, "pin_not_found", "Pin not found.")

class TooManyPinPhotosException(max: Int) : ApiException(
    HttpStatusCode.UnprocessableEntity,
    "too_many_pin_photos",
    "A pin can have at most $max photos.",
)

class MediaUnauthorizedException : ApiException(
    HttpStatusCode.Unauthorized,
    "unauthorized",
    "Authentication required.",
)
