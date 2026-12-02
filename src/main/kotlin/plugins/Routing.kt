package plugins

import features.auth.AuthService
import features.auth.authRoutes
import features.media.ImageProcessor
import features.media.MediaRepository
import features.media.MediaService
import features.media.mediaRoutes
import features.media.startMediaCleanup
import features.users.UserRepository
import features.users.UserService
import features.users.userRoutes
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.v1.r2dbc.R2dbcDatabase
import security.CompromisedPasswordChecker
import security.PasswordHasher

fun Application.configureRouting(database: R2dbcDatabase) {
    val userRepository = UserRepository(database)

    val authService = AuthService(userRepository)
    val userService = UserService(
        userRepository = userRepository,
        passwordHasher = PasswordHasher(),
        compromisedPasswordChecker = CompromisedPasswordChecker()
    )

    val mediaService = MediaService(
        repository = MediaRepository(database),
        storage = configureMediaStorage(),
        processor = ImageProcessor(),
    )
    startMediaCleanup(mediaService)

    routing {
        get("/") {
            call.respondText("Escapin API")
        }

        route("/api/v1") {
            authRoutes(authService)
            userRoutes(userService)
            mediaRoutes(mediaService)
        }
    }
}
