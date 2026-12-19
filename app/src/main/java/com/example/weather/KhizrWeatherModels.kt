package com.example.weather

import kotlin.math.roundToInt

data class WeatherLocationOption(
    val name: String,
    val adminRegion: String = "",
    val country: String = "",
    val latitude: Double,
    val longitude: Double,
    val timezone: String = "auto"
) {
    val displayTitle: String
        get() = listOf(name, adminRegion, country)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(", ")
}

data class HourlyForecastItem(
    val isoTime: String,
    val hourLabel: String,
    val temperatureC: Double,
    val precipitationProbability: Int,
    val weatherCode: Int
)

data class DailyForecastItem(
    val dateIso: String,
    val dayLabel: String,
    val tempMaxC: Double,
    val tempMinC: Double,
    val weatherCode: Int,
    val precipitationProbabilityMax: Int,
    val windSpeedMaxKmh: Double,
    val sunriseIso: String,
    val sunsetIso: String
)

data class WeatherReport(
    val location: WeatherLocationOption,
    val currentTempC: Double,
    val feelsLikeC: Double,
    val humidityPercent: Int,
    val windSpeedKmh: Double,
    val windDirectionDegrees: Int,
    val currentWeatherCode: Int,
    val isDay: Boolean,
    val rainProbabilityNow: Int,
    val sunriseTimeLabel: String,
    val sunsetTimeLabel: String,
    val hourlyForecast: List<HourlyForecastItem>,
    val dailyForecast: List<DailyForecastItem>,
    val alerts: List<String>,
    val fetchedAtMillis: Long
) {
    val windDirectionCompass: String
        get() {
            val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
            val idx = (((windDirectionDegrees % 360) + 360) % 360 / 45.0).roundToInt() % 8
            return dirs[idx]
        }
}

data class WeatherUiState(
    val isLoading: Boolean = false,
    val isUsingCurrentArea: Boolean = false,
    val searchQuery: String = "Lahore",
    val report: WeatherReport? = null,
    val comparisonReport: WeatherReport? = null,
    val spokenSummary: String? = null,
    val recentCities: List<String> = listOf(
        "Lahore", "Karachi", "Islamabad", "Rawalpindi",
        "Faisalabad", "Multan", "Peshawar", "Quetta", "London", "Dubai"
    ),
    val errorMessage: String? = null
) {
    val activeReport: WeatherReport? get() = report
}

sealed interface WeatherIntentQuery {
    data class SingleCity(val cityQuery: String?, val askTomorrow: Boolean = false, val askWeekly: Boolean = false, val askRain: Boolean = false) : WeatherIntentQuery
    data class CompareCities(val firstCity: String, val secondCity: String) : WeatherIntentQuery
    data class UseCurrentArea(val askRain: Boolean = false, val askWeekly: Boolean = false) : WeatherIntentQuery
}

object KhizrWmoWeatherMapper {

    fun labelForCode(code: Int): String = when (code) {
        0 -> "Clear Sky"
        1 -> "Mainly Clear"
        2 -> "Partly Cloudy"
        3 -> "Overcast"
        45, 48 -> "Fog / Mist"
        51, 53, 55 -> "Light Drizzle"
        56, 57 -> "Freezing Drizzle"
        61 -> "Light Rain"
        63 -> "Moderate Rain"
        65 -> "Heavy Rain"
        66, 67 -> "Freezing Rain"
        71, 73 -> "Snowfall"
        75, 77 -> "Heavy Snow"
        80, 81 -> "Rain Showers"
        82 -> "Violent Rain Showers"
        85, 86 -> "Snow Showers"
        95 -> "Thunderstorm"
        96, 99 -> "Severe Thunderstorm & Hail"
        else -> "Variable Conditions"
    }

    fun evaluateAlerts(
        currentCode: Int,
        tempC: Double,
        windKmh: Double,
        maxRainProbNext24h: Int
    ): List<String> = buildList {
        if (currentCode in setOf(95, 96, 99)) {
            add("Severe Alert: Thunderstorm activity detected in forecast.")
        }
        if (currentCode in setOf(65, 82)) {
            add("Heavy Rain Warning: Expect intense rainfall; allow extra travel time.")
        }
        if (windKmh >= 45.0) {
            add("High Wind Advisory: Gusts around ${windKmh.roundToInt()} km/h.")
        }
        if (tempC >= 42.0) {
            add("Extreme Heat Alert: ${tempC.roundToInt()}°C — stay hydrated and avoid peak afternoon sun.")
        } else if (tempC <= 1.0) {
            add("Cold / Frost Advisory: Temperatures near ${tempC.roundToInt()}°C.")
        }
        if (maxRainProbNext24h >= 75) {
            add("High Rain Chance ($maxRainProbNext24h%) expected within the next 24 hours.")
        }
    }
}
