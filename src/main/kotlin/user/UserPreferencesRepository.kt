package user

import database.table.UserPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.upsert
import java.time.LocalDateTime

@Serializable
data class UserPreferencesDto(
    val userId: String,
    val ageGroup: String? = null,
    val companions: List<String> = emptyList(),
    val weatherPrefs: List<String> = emptyList(),
    val musicGenres: List<String> = emptyList(),
    val placeCategories: List<String> = emptyList(),
    val moods: List<String> = emptyList(),
    val onboardingCompleted: Boolean = false,
    val updatedAt: String? = null
)

@Serializable
data class UpdateUserPreferencesRequest(
    val ageGroup: String? = null,
    val companions: List<String> = emptyList(),
    val weatherPrefs: List<String> = emptyList(),
    val musicGenres: List<String> = emptyList(),
    val placeCategories: List<String> = emptyList(),
    val moods: List<String> = emptyList(),
    val onboardingCompleted: Boolean = true
)

class UserPreferencesRepository(
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    fun getByUserId(userId: String): UserPreferencesDto? {
        return transaction {
            UserPreferences
                .selectAll()
                .where { UserPreferences.userId eq userId }
                .singleOrNull()
                ?.let { row ->
                    UserPreferencesDto(
                        userId = row[UserPreferences.userId],
                        ageGroup = row[UserPreferences.ageGroup],
                        companions = decodeList(row[UserPreferences.companionsJson]),
                        weatherPrefs = decodeList(row[UserPreferences.weatherPrefsJson]),
                        musicGenres = decodeList(row[UserPreferences.musicGenresJson]),
                        placeCategories = decodeList(row[UserPreferences.placeCategoriesJson]),
                        moods = decodeList(row[UserPreferences.moodsJson]),
                        onboardingCompleted = row[UserPreferences.onboardingCompleted],
                        updatedAt = row[UserPreferences.updatedAt].toString()
                    )
                }
        }
    }

    fun upsertPreferences(userId: String, request: UpdateUserPreferencesRequest): UserPreferencesDto {
        val now = LocalDateTime.now()
        return transaction {
            UserPreferences.upsert(UserPreferences.userId) {
                it[UserPreferences.userId] = userId
                it[UserPreferences.ageGroup] = request.ageGroup
                it[UserPreferences.companionsJson] = json.encodeToString(request.companions)
                it[UserPreferences.weatherPrefsJson] = json.encodeToString(request.weatherPrefs)
                it[UserPreferences.musicGenresJson] = json.encodeToString(request.musicGenres)
                it[UserPreferences.placeCategoriesJson] = json.encodeToString(request.placeCategories)
                it[UserPreferences.moodsJson] = json.encodeToString(request.moods)
                it[UserPreferences.onboardingCompleted] = request.onboardingCompleted
                it[UserPreferences.updatedAt] = now
            }
            UserPreferencesDto(
                userId = userId,
                ageGroup = request.ageGroup,
                companions = request.companions,
                weatherPrefs = request.weatherPrefs,
                musicGenres = request.musicGenres,
                placeCategories = request.placeCategories,
                moods = request.moods,
                onboardingCompleted = request.onboardingCompleted,
                updatedAt = now.toString()
            )
        }
    }

    private fun decodeList(rawJson: String): List<String> {
        return try {
            json.decodeFromString<List<String>>(rawJson)
        } catch (_: Exception) {
            emptyList()
        }
    }
}