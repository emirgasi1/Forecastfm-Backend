package com.example.routes


import com.example.user.UserRepository
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import user.UpdateUserPreferencesRequest
import user.UserPreferencesRepository

fun Route.userPreferencesRoutes(
    preferencesRepository: UserPreferencesRepository = UserPreferencesRepository(),
    userRepository: UserRepository = UserRepository()
) {
    route("/users/{userId}/preferences") {
        get {
            val userId = call.parameters["userId"]?.trim().orEmpty()
            if (userId.isEmpty()) {
                return@get call.respond(
                    HttpStatusCode.BadRequest,
                    mapOf("error" to "Missing userId")
                )
            }

            if (userRepository.getUserById(userId) == null) {
                return@get call.respond(
                    HttpStatusCode.NotFound,
                    mapOf("error" to "User not found")
                )
            }

            val preferences = preferencesRepository.getByUserId(userId)
                ?: return@get call.respond(
                    HttpStatusCode.NotFound,
                    mapOf("error" to "Preferences not found for user")
                )

            call.respond(HttpStatusCode.OK, preferences)
        }

        put {
            val userId = call.parameters["userId"]?.trim().orEmpty()
            if (userId.isEmpty()) {
                return@put call.respond(
                    HttpStatusCode.BadRequest,
                    mapOf("error" to "Missing userId")
                )
            }

            if (userRepository.getUserById(userId) == null) {
                return@put call.respond(
                    HttpStatusCode.NotFound,
                    mapOf("error" to "User not found")
                )
            }

            val request = call.receive<UpdateUserPreferencesRequest>()
            val updated = preferencesRepository.upsertPreferences(userId, request)
            call.respond(HttpStatusCode.OK, updated)
        }
    }
}