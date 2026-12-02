package features.media

import io.ktor.server.application.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/**
 * Tâche de fond : supprime régulièrement les médias jamais rattachés
 * (uploads abandonnés, photos d'un pin supprimé, anciens avatars...).
 * [minAge] laisse le temps au client d'enchaîner `POST /media` puis le rattachement.
 */
fun Application.startMediaCleanup(
    mediaService: MediaService,
    interval: Duration = 1.hours,
    minAge: Duration = 24.hours,
) {
    val logger = log
    launch {
        while (isActive) {
            try {
                val deleted = mediaService.deleteOrphans(minAge)
                if (deleted > 0) logger.info("Media cleanup: removed $deleted orphan media")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error("Media cleanup failed", e)
            }
            delay(interval)
        }
    }
}
