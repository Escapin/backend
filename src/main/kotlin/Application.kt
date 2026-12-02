import database.configureDatabase
import io.ktor.server.application.*
import io.ktor.server.netty.EngineMain
import plugins.*

fun main(args: Array<String>) {
    EngineMain.main(args)
}

fun Application.module() {
    configureMonitoring()
    val database = configureDatabase()

    configureSerialization()
    configureStatusPages()
    configureSecurity()
    configureRateLimiting()
    configureHttp()
    configureRouting(database)
}
/*
SI LA FONCTION fun Application.configureSecurity() DU FICHIER SECURITY.KT CHANGEAIT DE SIGNATURE
fun Application.module() {
    val config = environment.config
    val jwtService = JwtService(
        secret = config.property("jwt.secret").getString(),
        issuer = config.property("jwt.issuer").getString(),
        audience = config.property("jwt.audience").getString(),
    )
    configureSecurity(jwtService)
}

 */