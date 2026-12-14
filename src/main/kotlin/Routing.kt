package com.example

import com.example.routes.authRoutes
import com.example.routes.busStationRoutes
import com.example.routes.commentRoutes
import com.example.routes.locationRoutes
import com.example.routes.musicHistoryRoutes
import com.example.routes.musicRoutes
import com.example.routes.outfitRoutes
import com.example.routes.placeRecommendationRoutes
import com.example.routes.placesRoutes
import com.example.routes.playlistRoutes
import com.example.routes.postRoutes
import com.example.routes.routeRoutes
import com.example.routes.userPreferencesRoutes
import com.example.routes.userRoutes
import com.example.routes.venuesRoutes
import io.ktor.client.HttpClient
import io.ktor.server.application.*
import io.ktor.server.http.content.static
import io.ktor.server.http.content.staticFiles
import io.ktor.server.response.*
import io.ktor.server.routing.*
import java.io.File

fun Application.configureRouting(
    httpClient: HttpClient
) {

    routing {
        static("/uploads") {
            staticFiles("/", File("uploads"))
        }
        get("/api/health") {
            call.respond(
                mapOf("status" to "ok")
            )
        }
        userRoutes()
        userPreferencesRoutes()
        venuesRoutes()
        postRoutes()
        commentRoutes()
        playlistRoutes()
        musicRoutes(httpClient)
        musicHistoryRoutes()
        locationRoutes()
        authRoutes()
        outfitRoutes()
        placeRecommendationRoutes()
        placesRoutes()
        busStationRoutes()
        routeRoutes(httpClient)
    }
}