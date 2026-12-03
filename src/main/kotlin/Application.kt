import database.configureDatabase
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

    configureSerialization()
    configureStatusPages()
    configureSecurity(httpClient, jwtService)
    configureRateLimiting()
    configureHttp()
    configureRouting(database, httpClient, jwtService)
}
