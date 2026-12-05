package features.profil

import common.userId
import io.ktor.server.auth.authenticate
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.route

fun Route.profileRoutes(profileService: ProfileService) {
    authenticate("auth-jwt") {
        route("/users") {
            // Get the connected user's profile
            get("/me") {
                call.respond(profileService.getProfile(call.userId()))
            }

            // Get another user's profile
            get("/{id}") {
                val id = call.parameters["id"]?.toLongOrNull()
                    ?: throw BadRequestException("Invalid user id")
                call.respond(profileService.getProfile(id))
            }

            // Update the connected user's profile
            patch("/me") {
                val req = call.receive<UpdateProfileRequest>()
                call.respond(
                    profileService.updateProfile(
                        userId = call.userId(),
                        name = req.name,
                        email = req.email,
                        surname = req.surname,
                        homeCity = req.homeCity,
                        pseudo = req.pseudo,
                        avatarMediaId = req.avatarMediaId,
                        bannerMediaId = req.bannerMediaId,
                    )
                )
            }
        }
    }
}