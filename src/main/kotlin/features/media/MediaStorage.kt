package features.media

import aws.sdk.kotlin.runtime.auth.credentials.StaticCredentialsProvider
import aws.sdk.kotlin.services.s3.S3Client
import aws.sdk.kotlin.services.s3.model.DeleteObjectRequest
import aws.sdk.kotlin.services.s3.model.GetObjectRequest
import aws.sdk.kotlin.services.s3.model.PutObjectRequest
import aws.sdk.kotlin.services.s3.presigners.presignGetObject
import aws.smithy.kotlin.runtime.content.ByteStream
import aws.smithy.kotlin.runtime.net.url.Url
import kotlin.time.Duration

/** Abstraction du stockage objet : permet de tester sans réseau (voir [InMemoryMediaStorage]). */
interface MediaStorage {
    suspend fun put(key: String, bytes: ByteArray, contentType: String)
    suspend fun delete(key: String)

    /** URL de lecture temporaire. Calcul local (signature), aucun appel réseau. */
    suspend fun presignGet(key: String, ttl: Duration): String
}

data class StorageConfig(
    val endpoint: String,
    val region: String,
    val bucket: String,
    val accessKeyId: String,
    val secretAccessKey: String,
)

/** Tigris (compatible S3) : endpoint https://t3.storage.dev, région "auto". Le bucket reste privé. */
class TigrisMediaStorage private constructor(
    private val client: S3Client,
    private val bucketName: String,
) : MediaStorage, AutoCloseable {

    override suspend fun put(key: String, bytes: ByteArray, contentType: String) {
        client.putObject(PutObjectRequest {
            bucket = bucketName
            this.key = key
            body = ByteStream.fromBytes(bytes)
            this.contentType = contentType
            contentLength = bytes.size.toLong()
            // Les objets sont immuables (nouvel UUID à chaque upload) : cache agressif côté client.
            cacheControl = "private, max-age=31536000, immutable"
        })
    }

    override suspend fun delete(key: String) {
        client.deleteObject(DeleteObjectRequest {
            bucket = bucketName
            this.key = key
        })
    }

    override suspend fun presignGet(key: String, ttl: Duration): String {
        val request = GetObjectRequest {
            bucket = bucketName
            this.key = key
        }
        return client.presignGetObject(request, ttl).url.toString()
    }

    override fun close() = client.close()

    companion object {
        fun create(config: StorageConfig): TigrisMediaStorage {
            val client = S3Client {
                region = config.region
                endpointUrl = Url.parse(config.endpoint)
                credentialsProvider = StaticCredentialsProvider {
                    accessKeyId = config.accessKeyId
                    secretAccessKey = config.secretAccessKey
                }
                // Si PutObject échoue avec une erreur de checksum chez Tigris, voir les options
                // requestChecksumCalculation / responseChecksumValidation (WHEN_REQUIRED) du client S3.
            }
            return TigrisMediaStorage(client, config.bucket)
        }
    }
}

/** Implémentation mémoire pour les tests unitaires. */
class InMemoryMediaStorage : MediaStorage {
    val objects = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()

    override suspend fun put(key: String, bytes: ByteArray, contentType: String) {
        objects[key] = bytes
    }

    override suspend fun delete(key: String) {
        objects.remove(key)
    }

    override suspend fun presignGet(key: String, ttl: Duration) = "https://test.invalid/$key?ttl=${ttl.inWholeSeconds}"
}
