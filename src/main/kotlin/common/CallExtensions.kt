package common

import io.ktor.server.application.ApplicationCall
import security.currentUser

// Renvoie l'id de l'utilisateur connecté, lu dans son access token
fun ApplicationCall.userId(): Long = currentUser().userId
