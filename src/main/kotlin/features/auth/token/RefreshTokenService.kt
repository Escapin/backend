package features.auth.token


import common.UnauthorizedException
import features.IssuedRefreshToken
import security.TokenHasher
import java.time.Duration
import java.time.OffsetDateTime
import java.time.ZoneOffset

class RefreshTokenService(
    private val tokenHasher: TokenHasher,
    private val repository: RefreshTokenRepository,
    private val tokenLifetime: Duration = Duration.ofDays(15),
) {

    suspend fun create(userId: Long, deviceName: String?): IssuedRefreshToken {
        val now = OffsetDateTime.now(ZoneOffset.UTC)
        val rawToken = tokenHasher.generate()
        val tokenHash = tokenHasher.hash(rawToken)
        val expiresAt = now.plus(tokenLifetime)

        val sessionId = repository.insert(userId, tokenHash, deviceName, expiresAt)  // ← on garde l'id

        return IssuedRefreshToken(sessionId, rawToken,userId)
    }

    suspend fun rotate(rawToken: String): IssuedRefreshToken  {
        val now = OffsetDateTime.now(ZoneOffset.UTC)
        val hashToken = tokenHasher.hash(rawToken)
        val record = repository.findByHash(hashToken)
        if(record == null ){
            throw UnauthorizedException("INVALID_REFRESH_TOKEN" , "Session invalide")
        }else if(record.revokedAt!= null ){
            throw UnauthorizedException("INVALID_REFRESH_TOKEN" , "Session invalide" )
        }else if(record.expiresAt.isBefore(now)){
            throw UnauthorizedException("INVALID_REFRESH_TOKEN" , "Session invalide" )
        }
        if(!repository.revoke(record.id)){
            throw UnauthorizedException("INVALID_REFRESH_TOKEN" , "Session invalide" )
        }


        return create(record.userId, record.deviceName)
    }

    suspend fun revoke(rawToken: String){
        val tokenHash = tokenHasher.hash(rawToken)

        val record = repository.findByHash(tokenHash)

        if(record != null){
            repository.revoke(record.id)
        }
    }

    suspend fun revokeSession(sessionId: Long) {
        repository.revoke(sessionId)
    }

}



