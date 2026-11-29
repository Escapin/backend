package features

data class IssuedRefreshToken(val sessionId: Long, val rawToken: String , val userId : Long)
