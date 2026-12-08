package com.example.weather

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.serialization.Serializable

@Serializable
data class VisualCrossingResponse(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val timezone: String = "UTC",
    val currentConditions: VisualCrossingCurrent? = null,
    val days: List<VisualCrossingDay> = emptyList()
)

@Serializable
data class VisualCrossingCurrent(
    val temp: Double? = null,
    val feelslike: Double? = null,
    val humidity: Double? = null,
    val precip: Double? = null,
    val windspeed: Double? = null,
    val icon: String? = null,
    val conditions: String? = null
)

@Serializable
data class VisualCrossingDay(
    val datetime: String = "",
    val tempmax: Double? = null,
    val tempmin: Double? = null,
    val uvindex: Double? = null,
    val icon: String? = null,
    val conditions: String? = null,
    val hours: List<VisualCrossingHour> = emptyList()
)

@Serializable
data class VisualCrossingHour(
    val datetime: String = "",
    val temp: Double? = null,
    val icon: String? = null,
    val conditions: String? = null
)

class VisualCrossingApi(
    private val client: HttpClient,
    private val apiKey: String
) {

    suspend fun getWeather(
        latitude: Double,
        longitude: Double
    ): OpenMeteoResponse {
        val raw: VisualCrossingResponse = client.get(
            "https://weather.visualcrossing.com/VisualCrossingWebServices/rest/services/timeline/$latitude,$longitude"
        ) {
            parameter("key", apiKey)
            parameter("unitGroup", "metric")
            parameter("include", "current,days,hours")
            parameter("contentType", "json")
        }.body()

        return convert(raw)
    }

    private fun convert(raw: VisualCrossingResponse): OpenMeteoResponse {
        val currentSrc = raw.currentConditions
        val firstDay = raw.days.firstOrNull()

        val temp = currentSrc?.temp ?: firstDay?.tempmax ?: Double.NaN
        val feelsLike = currentSrc?.feelslike ?: temp
        val windSpeed = currentSrc?.windspeed ?: 0.0

        val current = OpenMeteoCurrent(
            temperature_2m = temp,
            relative_humidity_2m = currentSrc?.humidity?.toInt() ?: 0,
            apparent_temperature = feelsLike,
            is_day = if (currentSrc?.icon?.contains("night") == true) 0 else 1,
            precipitation = currentSrc?.precip ?: 0.0,
            weather_code = mapIconOrConditionToWmo(currentSrc?.icon, currentSrc?.conditions),
            wind_speed_10m = windSpeed
        )

        val hourlyItems = raw.days.take(3).flatMap { day ->
            day.hours.map { hour ->
                val isoTime = "${day.datetime}T${hour.datetime.take(5)}"
                Triple(isoTime, hour.temp ?: Double.NaN, mapIconOrConditionToWmo(hour.icon, hour.conditions))
            }
        }

        val hourly = OpenMeteoHourly(
            time = hourlyItems.map { it.first },
            temperature_2m = hourlyItems.map { it.second },
            weather_code = hourlyItems.map { it.third }
        )

        val fiveDays = raw.days.take(5)
        val daily = OpenMeteoDaily(
            time = fiveDays.map { it.datetime },
            weather_code = fiveDays.map { mapIconOrConditionToWmo(it.icon, it.conditions) },
            temperature_2m_max = fiveDays.map { it.tempmax ?: Double.NaN },
            temperature_2m_min = fiveDays.map { it.tempmin ?: Double.NaN },
            uv_index_max = fiveDays.map { it.uvindex ?: 0.0 }
        )

        return OpenMeteoResponse(
            latitude = raw.latitude,
            longitude = raw.longitude,
            timezone = raw.timezone,
            current = current,
            hourly = hourly,
            daily = daily
        )
    }

    private fun mapIconOrConditionToWmo(icon: String?, conditions: String?): Int {
        val i = icon.orEmpty().lowercase()
        val c = conditions.orEmpty().lowercase()
        return when {
            i.contains("snow") || c.contains("snow") -> 71
            i.contains("thunder") || c.contains("thunder") -> 95
            i.contains("showers") || c.contains("shower") -> 80
            i.contains("rain") || c.contains("rain") -> 61
            i.contains("fog") || c.contains("fog") || c.contains("mist") -> 45
            i.contains("partly-cloudy") || c.contains("partially cloudy") -> 2
            i.contains("cloudy") || c.contains("overcast") || c.contains("cloudy") -> 3
            i.contains("clear") || c.contains("clear") -> 0
            else -> 0
        }
    }
}