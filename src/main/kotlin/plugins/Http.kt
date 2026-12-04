package plugins

import io.ktor.server.application.*
import io.ktor.server.plugins.swagger.*
import io.ktor.server.routing.*

fun Application.configureHttp() {
    if (environment.config.property("app.swagger-enabled").getString().toBoolean()) {
        routing {
            swaggerUI(path = "openapi", swaggerFile = "documentation.yaml")
        }
    }
}
