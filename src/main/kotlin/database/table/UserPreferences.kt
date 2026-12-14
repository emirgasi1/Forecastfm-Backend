package database.table

import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.javatime.datetime
import java.time.LocalDateTime

object UserPreferences : Table("user_preferences") {
    val userId = text("user_id").references(Users.id, onDelete = ReferenceOption.CASCADE)
    val ageGroup = varchar("age_group", 32).nullable()
    val companionsJson = text("companions_json").default("[]")
    val weatherPrefsJson = text("weather_prefs_json").default("[]")
    val musicGenresJson = text("music_genres_json").default("[]")
    val placeCategoriesJson = text("place_categories_json").default("[]")
    val moodsJson = text("moods_json").default("[]")
    val onboardingCompleted = bool("onboarding_completed").default(false)
    val updatedAt = datetime("updated_at").default(LocalDateTime.now())

    override val primaryKey = PrimaryKey(userId, name = "PK_user_preferences")
}