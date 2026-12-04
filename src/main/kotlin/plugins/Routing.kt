package plugins

import features.auth.session.SessionService
import features.auth.github.GithubClient
import features.auth.google.GoogleService
import features.auth.google.JwksGoogleTokenVerifier
import features.auth.token.RefreshTokenRepository
import features.auth.token.RefreshTokenService
import features.auth.token.TokenIssuer
import features.auth.authRoutes
import features.auth.github.GithubService
import features.friendList.FriendListRepository
import features.friendList.FriendListRoutes
import features.friendList.FriendListService
import features.media.ImageProcessor
import features.media.MediaRepository
import features.media.MediaService
import features.media.mediaRoutes
import jobs.startMediaCleanup
import features.users.UserRepository
import features.users.UserService
import features.users.userRoutes
import io.ktor.client.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import jobs.startRefreshTokenCleanup
import org.jetbrains.exposed.v1.r2dbc.R2dbcDatabase
import security.CompromisedPasswordChecker
import security.JwtService
import security.PasswordHasher
import security.SessionRevocationStore
import security.TokenHasher

fun Application.configureRouting(database: R2dbcDatabase, httpClient: HttpClient, jwtService: JwtService, revocationStore: SessionRevocationStore) {
    val userRepository = UserRepository(database)
    val refreshTokenRepository = RefreshTokenRepository(database)
    val passwordHasher = PasswordHasher()

    val refreshTokenService = RefreshTokenService(
        tokenHasher = TokenHasher(),
        repository = refreshTokenRepository,
        revocationStore = revocationStore,
        accessTokenLifetime = jwtService.accessTokenLifetime,
    )
    val tokenIssuer = TokenIssuer(refreshTokenService, jwtService)

    val sessionService = SessionService(
        userRepository = userRepository,
        passwordHasher = passwordHasher,
        tokenIssuer = tokenIssuer,
        refreshTokenService = refreshTokenService,
    )
    val googleService = GoogleService(
        userRepository = userRepository,
        tokenVerifier = JwksGoogleTokenVerifier(environment.config.property("OAuth2.google.web-client-id").getString()),
        tokenIssuer = tokenIssuer,
    )
    val githubService = GithubService(
        githubClient = GithubClient(httpClient),
        userRepository = userRepository,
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

    // Start background jobs
    startMediaCleanup(mediaService)
    startRefreshTokenCleanup(refreshTokenRepository)

    val appRedirectUri = environment.config.property("OAuth2.github.app-redirect").getString()

    routing {
        get("/") {
            call.respondText("Escapin API")
        }
        route("/api/v1") {
            authRoutes(googleService, githubService, tokenIssuer, appRedirectUri, sessionService)
            userRoutes(userService)
            FriendListRoutes(friendListService)
            mediaRoutes(mediaService)
        }
    }
}
