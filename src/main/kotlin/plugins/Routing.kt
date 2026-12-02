package plugins

import features.auth.AuthService
import features.auth.RefreshTokenRepository
import features.auth.RefreshTokenService
import features.auth.authRoutes
import features.auth.sessionRoutes
import features.media.ImageProcessor
import features.media.MediaRepository
import features.media.MediaService
import features.media.mediaRoutes
import features.media.startMediaCleanup
import features.friendList.FriendListRepository
import features.friendList.FriendListRoutes
import features.friendList.FriendListService
import features.users.UserRepository
import features.users.UserService
import features.users.userRoutes
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.v1.r2dbc.R2dbcDatabase
import security.CompromisedPasswordChecker
import security.JwtService
import security.PasswordHasher
import security.TokenHasher

fun Application.configureRouting(database: R2dbcDatabase) {
    val config = environment.config
    val userRepository = UserRepository(database)
    val repository = RefreshTokenRepository(database)
    val passwordHasher = PasswordHasher()
    val friendListRepository = FriendListRepository(database)

    val jwtService = JwtService(
        secret = config.property("jwt.secret").getString(),
        issuer = config.property("jwt.issuer").getString(),
        audience = config.property("jwt.audience").getString(),
    )
    val refreshTokenService = RefreshTokenService(
        repository = RefreshTokenRepository(database),  // ← adaptez aux vrais noms
        tokenHasher = TokenHasher(),
    )

    val authService = AuthService(
        userRepository = userRepository,
        passwordHasher = passwordHasher,
        refreshTokenService = refreshTokenService,
        jwtService = jwtService,
        repository = repository,
    )
    val userService = UserService(
        userRepository = userRepository,
        passwordHasher = passwordHasher,
        compromisedPasswordChecker = CompromisedPasswordChecker()
    )
    val friendListService = FriendListService(
        friendListRepository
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
            sessionRoutes(authService)   //route vers SessionRoutes
            userRoutes(userService)      // route vers UserRoute
            FriendListRoutes(friendListService)     // route vers FriendlistRoute
            mediaRoutes(mediaService)
        }
    }
}

