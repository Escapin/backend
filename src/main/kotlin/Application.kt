import database.configureDatabase
import features.auth.SessionRepository
import features.auth.SessionService
import io.ktor.server.application.*
import io.ktor.server.netty.EngineMain
import plugins.*
import security.JwtService

fun main(args: Array<String>) {
    EngineMain.main(args)
}

fun Application.module() {
    configureMonitoring()
    val database = configureDatabase()
    val httpClient = configureHttpClient()
    val jwtService = JwtService.from(environment.config)
    val sessionService = SessionService(SessionRepository(database), jwtService)

    configureSerialization()
    configureStatusPages()
    configureSecurity(httpClient, jwtService, sessionService)
    configureRateLimiting()
    configureHttp()
    configureRouting(database, httpClient, sessionService)
}
