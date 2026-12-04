package plugins

import io.ktor.server.application.*
import security.RedisSessionRevocationStore
import security.SessionRevocationStore

fun Application.configureSessionRevocation(): SessionRevocationStore {
    val store = RedisSessionRevocationStore(environment.config.property("ktor.redis.url").getString())
    monitor.subscribe(ApplicationStopped) { store.close() }
    return store
}