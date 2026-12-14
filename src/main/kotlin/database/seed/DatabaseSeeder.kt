package com.example.database.seed

import com.example.auth.PasswordHasher
import com.example.database.table.Locations
import com.example.database.table.Venues
import com.example.venue.Venue
import com.example.venue.VenuesRepository
import database.table.UserPreferences
import database.table.Users
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.upsert
import user.UpdateUserPreferencesRequest
import java.time.Instant
import java.time.LocalDateTime

object DatabaseSeeder {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun seedVenuesIfEmpty() {
        val existing = transaction { Venues.selectAll().count() }
        if (existing > 0L) {
            println("[Seeder] Venues already present: $existing rows — skipping")
            return
        }

        val validLocationIds = transaction {
            Locations.selectAll().map { it[Locations.id] }.toSet()
        }
        println("[Seeder] Found ${validLocationIds.size} valid locations in DB")

        val locStream = javaClass.classLoader.getResourceAsStream("sarajevo_neighborhoods.geojson")
        if (locStream == null) {
            println("[Seeder] sarajevo_neighborhoods.geojson not found! Cannot assign locationIds.")
            return
        }
        val locRoot = locStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val locParsed = json.parseToJsonElement(locRoot).jsonObject
        val locFeatures = locParsed["features"]?.jsonArray ?: JsonArray(emptyList())

        val neighborhoods = locFeatures.mapNotNull { f ->
            val obj = f.jsonObject
            val props = obj["properties"]?.jsonObject ?: return@mapNotNull null
            val id = (obj["id"]?.jsonPrimitive?.contentOrNull ?: props["@id"]?.jsonPrimitive?.contentOrNull)
                ?.replace("/", "-")
                ?: return@mapNotNull null
            if (id !in validLocationIds) return@mapNotNull null
            val coords = extractCoordinates(obj) ?: return@mapNotNull null
            NeighborhoodPoint(id, coords.first, coords.second)
        }
        println("[Seeder] Loaded ${neighborhoods.size} neighborhoods for center-point mapping")

        val stream = javaClass.classLoader.getResourceAsStream("sarajevo_places.geojson")
            ?: run {
                println("[Seeder] sarajevo_places.geojson not found in resources")
                return
            }

        val root = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val parsed = json.parseToJsonElement(root).jsonObject
        val features = parsed["features"]?.let { it as? JsonArray } ?: JsonArray(emptyList())

        val venues = mutableListOf<Venue>()
        val seenIds = mutableSetOf<String>()
        var filteredShortName = 0
        var filteredNoCoord = 0
        var filteredNoCategory = 0

        for (feature in features) {
            val f = feature.jsonObject
            val props = f["properties"]?.jsonObject ?: continue
            val name = props["name"]?.jsonPrimitive?.contentOrNull ?: continue

            val trimmed = name.trim()
            if (trimmed.length < 3 || trimmed.all { it.isDigit() }) {
                filteredShortName++
                continue
            }

            val category = props["amenity"]?.jsonPrimitive?.contentOrNull
                ?: props["tourism"]?.jsonPrimitive?.contentOrNull
                ?: props["highway"]?.jsonPrimitive?.contentOrNull
                ?: run { filteredNoCategory++; continue }

            val rawId = f["id"]?.jsonPrimitive?.contentOrNull
                ?: props["@id"]?.jsonPrimitive?.contentOrNull
                ?: continue

            val id = rawId.replace("/", "-")
            if (!seenIds.add(id)) continue

            val coords = extractCoordinates(f) ?: run { filteredNoCoord++; continue }

            val street = props["addr:street"]?.jsonPrimitive?.contentOrNull
            val housenumber = props["addr:housenumber"]?.jsonPrimitive?.contentOrNull
            val address = if (street != null) {
                if (housenumber != null) "$street $housenumber" else street
            } else null
            val openingHours = props["opening_hours"]?.jsonPrimitive?.contentOrNull

            var closestLocId: String? = null
            var minDistance = Double.MAX_VALUE

            for (n in neighborhoods) {
                val latDiff = coords.first - n.lat
                val lonDiff = coords.second - n.lon
                val dist = (latDiff * latDiff) + (lonDiff * lonDiff)
                if (dist < minDistance) {
                    minDistance = dist
                    closestLocId = n.id
                }
            }

            venues += Venue(
                id = id,
                name = trimmed,
                category = category,
                locationId = closestLocId,
                address = address,
                openingHours = openingHours,
                latitude = coords.first,
                longitude = coords.second,
                description = null,
                imageUrl = null,
                createdAt = Instant.now().toString()
            )
        }

        println(
            "[Seeder] Parsed ${features.size} features → ${venues.size} unique venues " +
                    "(dropped: shortName=$filteredShortName noCoord=$filteredNoCoord noCategory=$filteredNoCategory)"
        )

        if (venues.isNotEmpty()) {
            VenuesRepository().bulkInsert(venues)
            println("[Seeder] Inserted ${venues.size} venues with assigned neighborhoods")
        }
    }

    fun seedUsersAndPreferencesIfEmpty(
        passwordHasher: PasswordHasher = PasswordHasher()
    ) {
        val seedAccounts = listOf(
            SeedAccount(
                id = "11111111-1111-4111-8111-111111111101",
                email = "amina.sarajevo@forecastfm.local",
                username = "amina_bascarsija",
                plainPassword = "ForecastFM2026!",
                bio = "Coffee walks around Baščaršija, sevdah & rainy afternoon reading spots.",
                favoriteLocation = "Baščaršija",
                preferences = UpdateUserPreferencesRequest(
                    ageGroup = "18–24",
                    companions = listOf("Alone", "With friends"),
                    weatherPrefs = listOf("Rainy", "Cool & crisp", "Partly cloudy"),
                    musicGenres = listOf("Sevdah / Traditional", "Indie / Alternative", "Jazz / Blues"),
                    placeCategories = listOf("Cafes", "Historic & culture", "Viewpoints"),
                    moods = listOf("Chill & cozy", "Focused & productive"),
                    onboardingCompleted = true
                )
            ),
            SeedAccount(
                id = "11111111-1111-4111-8111-111111111102",
                email = "tarik.ilidza@forecastfm.local",
                username = "tarik_trebevic",
                plainPassword = "ForecastFM2026!",
                bio = "Weekend trails on Trebević, Vrelo Bosne, and rock/electronic playlists.",
                favoriteLocation = "Trebević",
                preferences = UpdateUserPreferencesRequest(
                    ageGroup = "25–34",
                    companions = listOf("With a partner", "With friends"),
                    weatherPrefs = listOf("Sunny & clear", "Mild weather", "Snowy"),
                    musicGenres = listOf("Rock", "Electronic", "Indie / Alternative"),
                    placeCategories = listOf("Parks & nature", "Viewpoints", "Restaurants"),
                    moods = listOf("Adventurous", "Energetic & social", "Feels good / sunny"),
                    onboardingCompleted = true
                )
            ),
            SeedAccount(
                id = "11111111-1111-4111-8111-111111111103",
                email = "leila.marijindvor@forecastfm.local",
                username = "leila_mjdvor",
                plainPassword = "ForecastFM2026!",
                bio = "Evening city strolls, live music, and dinner spots around Marijin Dvor.",
                favoriteLocation = "Marijin Dvor",
                preferences = UpdateUserPreferencesRequest(
                    ageGroup = "25–34",
                    companions = listOf("With a partner", "With family"),
                    weatherPrefs = listOf("Mild weather", "Partly cloudy", "Hot days"),
                    musicGenres = listOf("Pop", "R&B / Soul", "Jazz / Blues"),
                    placeCategories = listOf("Restaurants", "Nightlife", "Shopping"),
                    moods = listOf("Romantic", "Energetic & social"),
                    onboardingCompleted = true
                )
            )
        )

        var insertedCount = 0
        val now = LocalDateTime.now()

        transaction {
            for (account in seedAccounts) {
                val emailExists = Users.selectAll().where { Users.email eq account.email }.any()
                val usernameExists = Users.selectAll().where { Users.username eq account.username }.any()
                if (emailExists || usernameExists) continue

                Users.insert {
                    it[Users.id] = account.id
                    it[Users.email] = account.email
                    it[Users.username] = account.username
                    it[Users.passwordHash] = passwordHasher.hash(account.plainPassword)
                    it[Users.bio] = account.bio
                    it[Users.profileImageUrl] = null
                    it[Users.favoriteLocation] = account.favoriteLocation
                    it[Users.isVerified] = true
                    it[Users.createdAt] = now
                    it[Users.status] = "ACTIVE"
                }

                UserPreferences.upsert(UserPreferences.userId) {
                    it[UserPreferences.userId] = account.id
                    it[UserPreferences.ageGroup] = account.preferences.ageGroup
                    it[UserPreferences.companionsJson] = json.encodeToString(account.preferences.companions)
                    it[UserPreferences.weatherPrefsJson] = json.encodeToString(account.preferences.weatherPrefs)
                    it[UserPreferences.musicGenresJson] = json.encodeToString(account.preferences.musicGenres)
                    it[UserPreferences.placeCategoriesJson] = json.encodeToString(account.preferences.placeCategories)
                    it[UserPreferences.moodsJson] = json.encodeToString(account.preferences.moods)
                    it[UserPreferences.onboardingCompleted] = account.preferences.onboardingCompleted
                    it[UserPreferences.updatedAt] = now
                }

                insertedCount++
            }
        }

        println("[Seeder] Seeded $insertedCount new users with preferences")
    }

    private data class SeedAccount(
        val id: String,
        val email: String,
        val username: String,
        val plainPassword: String,
        val bio: String,
        val favoriteLocation: String,
        val preferences: UpdateUserPreferencesRequest
    )

    private data class NeighborhoodPoint(val id: String, val lat: Double, val lon: Double)

    private fun extractCoordinates(feature: JsonObject): Pair<Double, Double>? {
        val geometry = feature["geometry"]?.jsonObject ?: return null
        val center = geometry["center"]?.jsonObject
        if (center != null) {
            val lat = (center["lat"] as? JsonPrimitive)?.doubleOrNull
            val lon = (center["lon"] as? JsonPrimitive)?.doubleOrNull
            if (lat != null && lon != null) return lat to lon
        }
        val coords = geometry["coordinates"] as? JsonArray ?: return null
        if (coords.size >= 2) {
            val lon = (coords[0] as? JsonPrimitive)?.doubleOrNull
            val lat = (coords[1] as? JsonPrimitive)?.doubleOrNull
            if (lat != null && lon != null) return lat to lon
        }
        var current: JsonArray? = coords
        var depth = 0
        while (current != null && depth < 5) {
            val first = current.firstOrNull()
            when (first) {
                is JsonPrimitive -> {
                    val lon = first.doubleOrNull
                    val lat = (current.getOrNull(1) as? JsonPrimitive)?.doubleOrNull
                    if (lat != null && lon != null) return lat to lon
                    return null
                }
                is JsonArray -> {
                    current = first
                    depth++
                }
                else -> return null
            }
        }
        return null
    }
}