package com.example.weather

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.example.model.LanguageMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Live Weather Repository powered by Open-Meteo real HTTPS Geocoding & Forecast APIs.
 * Zero mock data or fabricated weather values; transparent error propagation when offline/unreachable.
 */
class KhizrWeatherRepository {

    suspend fun fetchWeatherForCity(cityQuery: String): Result<WeatherReport> = withContext(Dispatchers.IO) {
        val clean = cityQuery.trim()
        if (clean.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Please specify a city name."))
        }
        runCatching {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=5&language=en&format=json"
            val geoJson = httpGet(geoUrl)
            val locations = parseGeocodingJson(geoJson)
            val chosen = locations.firstOrNull()
                ?: throw IllegalStateException("Could not find a city matching \"$clean\".")
            val forecastJson = httpGet(buildForecastUrl(chosen.latitude, chosen.longitude))
            parseForecastJson(chosen, forecastJson, System.currentTimeMillis())
        }
    }

    suspend fun searchCities(cityQuery: String): Result<List<WeatherLocationOption>> = withContext(Dispatchers.IO) {
        val clean = cityQuery.trim()
        if (clean.isEmpty()) return@withContext Result.success(emptyList())
        runCatching {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val geoJson = httpGet("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=6&language=en&format=json")
            parseGeocodingJson(geoJson)
        }
    }

    suspend fun fetchWeatherForCoordinates(
        latitude: Double,
        longitude: Double,
        locationName: String = "Current Area"
    ): Result<WeatherReport> = withContext(Dispatchers.IO) {
        runCatching {
            val forecastJson = httpGet(buildForecastUrl(latitude, longitude))
            val loc = WeatherLocationOption(
                name = locationName,
                country = "GPS Area",
                latitude = latitude,
                longitude = longitude
            )
            parseForecastJson(loc, forecastJson, System.currentTimeMillis())
        }
    }

    suspend fun fetchWeatherForCurrentArea(context: Context): Result<WeatherReport> {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            return Result.failure(SecurityException("Coarse location permission is needed for 'My Area' weather."))
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return Result.failure(IllegalStateException("Android Location service is unavailable."))

        @Suppress("MissingPermission")
        val loc = runCatching {
            lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
        }.getOrNull() ?: return Result.failure(
            IllegalStateException("No cached area coordinates found yet. Please select or search your city manually.")
        )
        return fetchWeatherForCoordinates(loc.latitude, loc.longitude, "My Area")
    }

    private fun buildForecastUrl(lat: Double, lon: Double): String {
        return "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,weather_code,wind_speed_10m,wind_direction_10m" +
            "&hourly=temperature_2m,precipitation_probability,weather_code" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,precipitation_probability_max,wind_speed_10m_max" +
            "&timezone=auto&forecast_days=7"
    }

    private fun httpGet(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "KHIZR-Assistant-Android/1.0")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("Weather service HTTP $code error.")
            }
            return body
        } finally {
            conn.disconnect()
        }
    }

    companion object {

        fun parseGeocodingJson(rawJson: String): List<WeatherLocationOption> {
            val root = JSONObject(rawJson)
            val arr = root.optJSONArray("results") ?: return emptyList()
            val out = mutableListOf<WeatherLocationOption>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                if (name.isEmpty()) continue
                out.add(
                    WeatherLocationOption(
                        name = name,
                        adminRegion = obj.optString("admin1").trim(),
                        country = obj.optString("country").trim(),
                        latitude = obj.optDouble("latitude"),
                        longitude = obj.optDouble("longitude"),
                        timezone = obj.optString("timezone", "auto")
                    )
                )
            }
            return out
        }

        fun parseForecastJson(
            location: WeatherLocationOption,
            rawJson: String,
            fetchedAtMillis: Long
        ): WeatherReport {
            val root = JSONObject(rawJson)
            val current = root.getJSONObject("current")
            val currentTimeStr = current.optString("time", "")
            val currentTemp = current.optDouble("temperature_2m", 0.0)
            val feelsLike = current.optDouble("apparent_temperature", currentTemp)
            val humidity = current.optInt("relative_humidity_2m", 0)
            val windSpeed = current.optDouble("wind_speed_10m", 0.0)
            val windDir = current.optInt("wind_direction_10m", 0)
            val currentCode = current.optInt("weather_code", 0)
            val isDay = current.optInt("is_day", 1) == 1

            val hourlyObj = root.optJSONObject("hourly")
            val hourlyList = mutableListOf<HourlyForecastItem>()
            if (hourlyObj != null) {
                val times = hourlyObj.optJSONArray("time")
                val temps = hourlyObj.optJSONArray("temperature_2m")
                val probs = hourlyObj.optJSONArray("precipitation_probability")
                val codes = hourlyObj.optJSONArray("weather_code")
                if (times != null && temps != null) {
                    var startIndex = 0
                    if (currentTimeStr.length >= 13) {
                        val hourPrefix = currentTimeStr.substring(0, 13)
                        for (i in 0 until times.length()) {
                            if (times.optString(i).startsWith(hourPrefix)) {
                                startIndex = i
                                break
                            }
                        }
                    }
                    val endIdx = minOf(times.length(), startIndex + 24)
                    for (i in startIndex until endIdx) {
                        val tIso = times.optString(i)
                        hourlyList.add(
                            HourlyForecastItem(
                                isoTime = tIso,
                                hourLabel = tIso.substringAfter("T", tIso).take(5),
                                temperatureC = temps.optDouble(i, currentTemp),
                                precipitationProbability = probs?.optInt(i, 0) ?: 0,
                                weatherCode = codes?.optInt(i, currentCode) ?: currentCode
                            )
                        )
                    }
                }
            }

            val dailyObj = root.optJSONObject("daily")
            val dailyList = mutableListOf<DailyForecastItem>()
            if (dailyObj != null) {
                val dates = dailyObj.optJSONArray("time")
                val maxTemps = dailyObj.optJSONArray("temperature_2m_max")
                val minTemps = dailyObj.optJSONArray("temperature_2m_min")
                val codes = dailyObj.optJSONArray("weather_code")
                val rainProbs = dailyObj.optJSONArray("precipitation_probability_max")
                val winds = dailyObj.optJSONArray("wind_speed_10m_max")
                val sunrises = dailyObj.optJSONArray("sunrise")
                val sunsets = dailyObj.optJSONArray("sunset")
                if (dates != null) {
                    for (i in 0 until dates.length()) {
                        val dIso = dates.optString(i)
                        dailyList.add(
                            DailyForecastItem(
                                dateIso = dIso,
                                dayLabel = formatDayLabel(dIso, i),
                                tempMaxC = maxTemps?.optDouble(i, currentTemp) ?: currentTemp,
                                tempMinC = minTemps?.optDouble(i, currentTemp) ?: currentTemp,
                                weatherCode = codes?.optInt(i, currentCode) ?: currentCode,
                                precipitationProbabilityMax = rainProbs?.optInt(i, 0) ?: 0,
                                windSpeedMaxKmh = winds?.optDouble(i, windSpeed) ?: windSpeed,
                                sunriseIso = sunrises?.optString(i).orEmpty(),
                                sunsetIso = sunsets?.optString(i).orEmpty()
                            )
                        )
                    }
                }
            }

            val rainNow = hourlyList.firstOrNull()?.precipitationProbability
                ?: dailyList.firstOrNull()?.precipitationProbabilityMax
                ?: 0
            val maxRain24h = hourlyList.maxOfOrNull { it.precipitationProbability } ?: rainNow
            val sunriseToday = dailyList.firstOrNull()?.sunriseIso?.substringAfter("T", "")?.take(5).orEmpty().ifBlank { "—" }
            val sunsetToday = dailyList.firstOrNull()?.sunsetIso?.substringAfter("T", "")?.take(5).orEmpty().ifBlank { "—" }

            val alerts = KhizrWmoWeatherMapper.evaluateAlerts(
                currentCode = currentCode,
                tempC = currentTemp,
                windKmh = windSpeed,
                maxRainProbNext24h = maxRain24h
            )

            return WeatherReport(
                location = location,
                currentTempC = currentTemp,
                feelsLikeC = feelsLike,
                humidityPercent = humidity,
                windSpeedKmh = windSpeed,
                windDirectionDegrees = windDir,
                currentWeatherCode = currentCode,
                isDay = isDay,
                rainProbabilityNow = rainNow,
                sunriseTimeLabel = sunriseToday,
                sunsetTimeLabel = sunsetToday,
                hourlyForecast = hourlyList,
                dailyForecast = dailyList,
                alerts = alerts,
                fetchedAtMillis = fetchedAtMillis
            )
        }

        private fun formatDayLabel(dateIso: String, index: Int): String {
            if (index == 0) return "Today"
            if (index == 1) return "Tomorrow"
            return runCatching {
                val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                val formatter = SimpleDateFormat("EEE, MMM d", Locale.US)
                val parsed = parser.parse(dateIso)
                if (parsed != null) formatter.format(parsed) else dateIso
            }.getOrDefault(dateIso)
        }

        fun formatSpokenWeatherBrief(
            report: WeatherReport,
            languageMode: LanguageMode,
            askTomorrow: Boolean = false,
            askWeekly: Boolean = false,
            askRain: Boolean = false
        ): String {
            val city = report.location.name
            val temp = report.currentTempC.roundToInt()
            val feels = report.feelsLikeC.roundToInt()
            val cond = KhizrWmoWeatherMapper.labelForCode(report.currentWeatherCode)
            val wind = report.windSpeedKmh.roundToInt()
            val tomorrow = report.dailyForecast.getOrNull(1)

            if (askTomorrow && tomorrow != null) {
                val tCond = KhizrWmoWeatherMapper.labelForCode(tomorrow.weatherCode)
                return when (languageMode) {
                    LanguageMode.URDU ->
                        "کل $city میں موسم $tCond رہے گا، درجہ حرارت ${tomorrow.tempMinC.roundToInt()}°C سے ${tomorrow.tempMaxC.roundToInt()}°C اور بارش کا امکان ${tomorrow.precipitationProbabilityMax}% ہے۔"
                    LanguageMode.ROMAN_URDU ->
                        "Kal $city mein weather $tCond rahega: high ${tomorrow.tempMaxC.roundToInt()}°C, low ${tomorrow.tempMinC.roundToInt()}°C, aur barish ka chance ${tomorrow.precipitationProbabilityMax}% hai."
                    else ->
                        "Tomorrow in $city: $tCond, high ${tomorrow.tempMaxC.roundToInt()}°C, low ${tomorrow.tempMinC.roundToInt()}°C, with ${tomorrow.precipitationProbabilityMax}% chance of rain."
                }
            }

            if (askRain) {
                val maxNext24 = report.hourlyForecast.maxOfOrNull { it.precipitationProbability } ?: report.rainProbabilityNow
                val tomProb = tomorrow?.precipitationProbabilityMax ?: maxNext24
                return when (languageMode) {
                    LanguageMode.URDU ->
                        "$city میں اگلے 24 گھنٹوں میں بارش کا امکان $maxNext24% اور کل $tomProb% ہے۔ اس وقت موسم $cond ہے۔"
                    LanguageMode.ROMAN_URDU ->
                        "$city mein agle 24 ghanton mein barish ka chance $maxNext24% aur kal $tomProb% hai. Abhi weather $cond ($temp°C) hai."
                    else ->
                        "Rain chance in $city is ${report.rainProbabilityNow}% right now (up to $maxNext24% in the next 24 hours, and $tomProb% tomorrow). Current conditions: $cond at $temp°C."
                }
            }

            if (askWeekly && report.dailyForecast.isNotEmpty()) {
                val daysSummary = report.dailyForecast.take(7).joinToString(" | ") { d ->
                    "${d.dayLabel}: ${d.tempMinC.roundToInt()}–${d.tempMaxC.roundToInt()}°C (${KhizrWmoWeatherMapper.labelForCode(d.weatherCode)})"
                }
                return when (languageMode) {
                    LanguageMode.URDU -> "$city کا 7 دن کا موسم:\n$daysSummary"
                    LanguageMode.ROMAN_URDU -> "$city ka 7-day forecast:\n$daysSummary"
                    else -> "7-day forecast for $city:\n$daysSummary"
                }
            }

            val alertLine = if (report.alerts.isNotEmpty()) "\n${report.alerts.first()}" else ""
            return when (languageMode) {
                LanguageMode.URDU ->
                    "$city میں اس وقت درجہ حرارت $temp°C (محسوس $feels°C) ہے، موسم $cond، نمی ${report.humidityPercent}%، اور ہوا $wind km/h ہے۔$alertLine"
                LanguageMode.ROMAN_URDU ->
                    "$city mein abhi weather $cond hai, temperature $temp°C (feels like $feels°C), humidity ${report.humidityPercent}%, wind $wind km/h, aur barish ka chance ${report.rainProbabilityNow}% hai.$alertLine"
                else ->
                    "In $city right now it's $temp°C (feels like $feels°C) and $cond. Humidity ${report.humidityPercent}%, wind $wind km/h ${report.windDirectionCompass}, rain probability ${report.rainProbabilityNow}%.$alertLine"
            }
        }

        fun formatComparisonBrief(
            first: WeatherReport,
            second: WeatherReport,
            languageMode: LanguageMode
        ): String {
            val t1 = first.currentTempC.roundToInt()
            val t2 = second.currentTempC.roundToInt()
            val c1 = KhizrWmoWeatherMapper.labelForCode(first.currentWeatherCode)
            val c2 = KhizrWmoWeatherMapper.labelForCode(second.currentWeatherCode)
            val warmer = if (t1 > t2) first.location.name else if (t2 > t1) second.location.name else null
            return when (languageMode) {
                LanguageMode.ROMAN_URDU -> buildString {
                    append("${first.location.name}: $t1°C ($c1, barish ${first.rainProbabilityNow}%) vs ")
                    append("${second.location.name}: $t2°C ($c2, barish ${second.rainProbabilityNow}%).")
                    if (warmer != null) append(" $warmer zyada garam hai (${kotlin.math.abs(t1 - t2)}°C farq).")
                }
                else -> buildString {
                    append("${first.location.name}: $t1°C ($c1, rain ${first.rainProbabilityNow}%) vs ")
                    append("${second.location.name}: $t2°C ($c2, rain ${second.rainProbabilityNow}%).")
                    if (warmer != null) append(" $warmer is warmer by ${kotlin.math.abs(t1 - t2)}°C.")
                }
            }
        }

        fun parseWeatherCommand(rawInput: String): WeatherIntentQuery? {
            val clean = rawInput.trim().trimEnd('.', '?', '!', '۔')
            if (clean.isEmpty()) return null
            val lower = clean.lowercase(Locale.ROOT)
            // Never hijack explicit scoped web/app search commands (e.g. "Google par Lahore weather search karo")
            val isScopedSearch = Regex("(?iu)\\b(?:google|chrome|youtube|yt|maps|play\\s+store)\\s+(?:par|pe|mein|me|on|in)\\b").containsMatchIn(lower) ||
                Regex("(?iu)\\bsearch\\s+(?:for|karo|karen|karein)\\b").containsMatchIn(lower)
            if (isScopedSearch) return null

            val hasWeatherCue = Regex(
                "(?iu)(?:\\b(?:weather|mausam|mosam|barish|rain|forecast|temperature)\\b|موسم|بارش)"
            ).containsMatchIn(clean)
            if (!hasWeatherCue) return null

            val askTomorrow = Regex("(?iu)(?:\\b(?:tomorrow|kal)\\b|کل)").containsMatchIn(clean)
            val askWeekly = Regex("(?iu)\\b(?:7\\s*-?\\s*day|7\\s+din|week|weekly|agle|haft)\\b").containsMatchIn(lower)
            val askRain = Regex("(?iu)(?:\\b(?:rain|barish)\\b|بارش)").containsMatchIn(clean)

            // Comparison: "<city1> aur <city2> compare karo" / "compare <city1> and <city2> weather"
            Regex("(?iu)(?:compare\\s+)?([A-Za-z][A-Za-z\\s]{1,28}?)\\s+(?:and|aur|vs|versus)\\s+([A-Za-z][A-Za-z\\s]{1,28}?)(?:\\s+(?:weather|mausam|mosam|compare|karo|ka|ki|ke))+$")
                .find(clean)?.let { m ->
                    val c1 = stripWeatherNoiseWords(m.groupValues[1])
                    val c2 = stripWeatherNoiseWords(m.groupValues[2])
                    if (c1.isNotBlank() && c2.isNotBlank() &&
                        !c1.equals("aaj", true) && !c1.equals("today", true)
                    ) {
                        return WeatherIntentQuery.CompareCities(c1, c2)
                    }
                }

            // "mere area ka weather" / "current location weather"
            if (lower.contains("mere area") || lower.contains("my area") ||
                lower.contains("mere ilaqe") || lower.contains("current location") ||
                lower.contains("mere shehar") || lower.contains("near me")
            ) {
                return WeatherIntentQuery.UseCurrentArea(askRain = askRain, askWeekly = askWeekly)
            }

            // City extraction patterns: "Lahore ka weather", "weather in Islamabad", "Karachi weather"
            val cityCandidate = listOf(
                Regex("(?iu)^(?:aaj\\s+)?([A-Za-z][A-Za-z\\s]{1,32}?)\\s+(?:ka|ki|ke|mein|me)\\s+(?:weather|mausam|mosam|forecast|temperature)"),
                Regex("(?iu)(?:weather|mausam|mosam|forecast|rain|barish)\\s+(?:in|for|of|at)\\s+([A-Za-z][A-Za-z\\s]{1,32})$"),
                Regex("(?iu)^([A-Za-z][A-Za-z\\s]{1,32}?)\\s+(?:weather|forecast|mausam|mosam)$")
            ).firstNotNullOfOrNull { regex ->
                regex.find(clean)?.groupValues?.getOrNull(1)?.let(::stripWeatherNoiseWords)
                    ?.takeIf { it.isNotBlank() }
            }

            return WeatherIntentQuery.SingleCity(
                cityQuery = cityCandidate,
                askTomorrow = askTomorrow,
                askWeekly = askWeekly,
                askRain = askRain
            )
        }

        private fun stripWeatherNoiseWords(raw: String): String {
            val noise = setOf(
                "ka", "ki", "ke", "mein", "me", "weather", "mausam", "mosam", "forecast",
                "kaisa", "hai", "batao", "check", "karo", "kal", "aaj", "today", "tomorrow",
                "barish", "rain", "temperature", "compare", "agle", "din", "7", "hogi", "ya", "aur",
                "khizr", "hey", "ok", "please"
            )
            return raw.trim()
                .split(Regex("\\s+"))
                .filter { tok -> tok.isNotBlank() && tok.lowercase(Locale.ROOT) !in noise }
                .joinToString(" ")
                .trim()
        }
    }
}
