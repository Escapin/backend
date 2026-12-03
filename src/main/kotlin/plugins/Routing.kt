package plugins

import features.auth.AuthService
import features.auth.github.GithubClient
import features.auth.google.GoogleAuthService
import features.auth.google.JwksGoogleTokenVerifier
import features.auth.session.LoginCodeStore
import features.auth.token.RefreshTokenRepository
import features.auth.token.RefreshTokenService
import features.auth.token.TokenIssuer
import features.auth.authRoutes
import features.auth.session.sessionRoutes
import features.friendList.FriendListRepository
import features.friendList.FriendListRoutes
import features.friendList.FriendListService
import features.media.ImageProcessor
import features.media.MediaRepository
import features.media.MediaService
import features.media.mediaRoutes
import features.media.startMediaCleanup
import features.users.UserRepository
import features.users.UserService
import features.users.userRoutes
import io.ktor.client.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.v1.r2dbc.R2dbcDatabase
import security.CompromisedPasswordChecker
import security.JwtService
import security.PasswordHasher
import security.TokenHasher

fun Application.configureRouting(database: R2dbcDatabase, httpClient: HttpClient, jwtService: JwtService) {
    val userRepository = UserRepository(database)
    val passwordHasher = PasswordHasher()

    val refreshTokenService = RefreshTokenService(
        tokenHasher = TokenHasher(),
        repository = RefreshTokenRepository(database),
    )
    val tokenIssuer = TokenIssuer(refreshTokenService, jwtService)

    val authService = AuthService(
        userRepository = userRepository,
        passwordHasher = passwordHasher,
        githubClient = GithubClient(httpClient),
        tokenIssuer = tokenIssuer,
        refreshTokenService = refreshTokenService,
    )
    val googleAuthService = GoogleAuthService(
        userRepository = userRepository,
        tokenVerifier = JwksGoogleTokenVerifier(environment.config.property("OAuth2.google.web-client-id").getString()),
        tokenIssuer = tokenIssuer,
    )
    val userService = UserService(
        userRepository = userRepository,
        passwordHasher = passwordHasher,
        compromisedPasswordChecker = CompromisedPasswordChecker(),
    )
    val friendListService = FriendListService(FriendListRepository(database))

    val mediaService = MediaService(
        repository = MediaRepository(database),
        storage = configureMediaStorage(),
        processor = ImageProcessor(),
    )
    startMediaCleanup(mediaService)

    val appRedirectUri = environment.config.property("OAuth2.github.app-redirect").getString()

    routing {
        get("/") {
            call.respondText("Escapin API")
        }
        route("/api/v1") {
            authRoutes(authService, googleAuthService, tokenIssuer, LoginCodeStore(), appRedirectUri)
            sessionRoutes(authService)
            userRoutes(userService)
            FriendListRoutes(friendListService)
            mediaRoutes(mediaService)
        }
    }
}
