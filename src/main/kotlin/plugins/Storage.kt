package plugins

import features.media.MediaStorage
import features.media.StorageConfig
import features.media.TigrisMediaStorage
import io.ktor.server.application.*

fun Application.configureMediaStorage(): MediaStorage {
    val config = environment.config

    val storageConfig = StorageConfig(
        endpoint = config.propertyOrNull("ktor.storage.endpoint")?.getString() ?: "https://t3.storage.dev",
        region = config.propertyOrNull("ktor.storage.region")?.getString() ?: "auto",
        bucket = config.property("ktor.storage.bucket").getString(),
        accessKeyId = config.property("ktor.storage.accessKeyId").getString(),
        secretAccessKey = config.property("ktor.storage.secretAccessKey").getString(),
    )

    val storage = TigrisMediaStorage.create(storageConfig)
    monitor.subscribe(ApplicationStopped) {
        storage.close()
    }

    log.info("Media storage configured: bucket=${storageConfig.bucket}")
    return storage
}
