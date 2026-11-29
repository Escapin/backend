package features.auth

import common.UnauthorizedException
import features.users.UserRepository
import security.JwtService
import security.PasswordHasher

class AuthService(private val userRepository: UserRepository,
                  private val passwordHasher: PasswordHasher ,   // ce que vous trouvez
                  private val refreshTokenService: RefreshTokenService,
                  private val jwtService: JwtService,
                  private val repository: RefreshTokenRepository) {

    suspend fun register(request: RegisterRequest): RegisterResponse {
        // TODO: valider les champs (pseudo, email, mot de passe, cguAccepted)
        // TODO: vérifier que le pseudo et l'email ne sont pas déjà pris
        // TODO: hasher le mot de passe
        // TODO: créer l'utilisateur via userRepository
        TODO("register not implemented")
    }

    suspend fun login(request : LoginRequest): TokenResponse {
       val userCred =  userRepository.findCredentialsByEmail(request.email)

        //test
        if(userCred == null || userCred.passwordHash == null  ){
            throw UnauthorizedException("INVALID_CREDENTIALS", "Email ou mot de passe incorrect")
        }
        if (!passwordHasher.verify(request.password, userCred.passwordHash)) {
            throw UnauthorizedException("INVALID_CREDENTIALS", "Email ou mot de passe incorrect")
        }

        //donne un IssuedRefreshToken
        val issued =  refreshTokenService.create(userCred.id , request.deviceName)

        val accessToken = jwtService.generateAccessToken(userCred.id, issued.sessionId)

        return TokenResponse(
            accessToken = accessToken,
            refreshToken = issued.rawToken,
            expiresIn = jwtService.accessTokenLifetime.seconds, // 15 min
        )
    }

    suspend fun refresh(request: RefreshRequest): TokenResponse {
        // de la requête on extrait le refresh token envoyé
        // il est analysé dans rotate pour vérifier s'il est encore valable

        val issuedRefreshToken =refreshTokenService.rotate(request.refreshToken)
        //si le refresh token est encore valable alors il est utilisé par le jwtService pour générer avec l'id user et l'id de la session µ
        // un nouvel accessToken de (15m)
        val accessToken = jwtService.generateAccessToken(issuedRefreshToken.userId, issuedRefreshToken.sessionId)
        return TokenResponse(
            accessToken = accessToken,
            refreshToken = issuedRefreshToken.rawToken,
            expiresIn = jwtService.accessTokenLifetime.seconds,
        )
    }

    suspend fun logout(sessionId: Long) {
        // si elle renvoie false ou true le résultat est bon
        // soit la session est déjà révoqué , soit elle vient de l'être
        refreshTokenService.revokeSession(sessionId)

    }
}