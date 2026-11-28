package features.auth

import common.UnauthorizedException
import features.users.UserRepository
import security.JwtService
import security.PasswordHasher

class AuthService(private val userRepository: UserRepository,
                  private val passwordHasher: PasswordHasher ,   // ce que vous trouvez
                  private val refreshTokenService: RefreshTokenService,
                  private val jwtService: JwtService) {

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
            expiresIn = 900, // 15 min
        )
    }
}