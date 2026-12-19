package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrTopBar
import com.example.ui.theme.LocalKhizrTheme
import com.example.weather.KhizrWmoWeatherMapper
import com.example.weather.WeatherReport
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun WeatherDashboardScreen(
    uiState: KhizrUiState,
    onSearchCity: (String) -> Unit,
    onLoadMyArea: () -> Unit,
    onCompareCities: (String, String) -> Unit,
    onSpeakBrief: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val theme = LocalKhizrTheme.current
    val weather = uiState.weatherState
    var cityInput by rememberSaveable { mutableStateOf(weather.searchQuery) }
    var compareFirst by rememberSaveable { mutableStateOf("Lahore") }
    var compareSecond by rememberSaveable { mutableStateOf("Karachi") }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            KhizrTopBar(
                title = "Weather Intelligence",
                subtitle = "Live Open-Meteo Forecast • Alerts • City Compare",
                onBack = onBack,
                trailingContent = {
                    if (!weather.spokenSummary.isNullOrBlank()) {
                        IconButton(
                            onClick = onSpeakBrief,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(theme.tileShape)
                                .background(theme.surfaceElevated.copy(alpha = 0.85f))
                                .border(1.dp, theme.borderSubtle, theme.tileShape)
                                .testTag("weather_speak_brief_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "Read weather brief aloud",
                                tint = theme.primaryAccent
                            )
                        }
                    }
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Search & Quick City Selector
                KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = cityInput,
                                onValueChange = { cityInput = it },
                                singleLine = true,
                                label = { Text("City name (e.g. Lahore, Dubai, London)") },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = theme.primaryAccent,
                                    unfocusedBorderColor = theme.borderSubtle,
                                    focusedTextColor = theme.textPrimary,
                                    unfocusedTextColor = theme.textPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("weather_city_input")
                            )
                            Button(
                                onClick = { if (cityInput.isNotBlank()) onSearchCity(cityInput) },
                                enabled = !weather.isLoading && cityInput.isNotBlank(),
                                shape = theme.buttonShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = theme.primaryAccent,
                                    contentColor = theme.onPrimaryAccent
                                ),
                                modifier = Modifier
                                    .heightIn(min = 52.dp)
                                    .testTag("weather_search_button")
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = "Search city weather")
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onLoadMyArea,
                                enabled = !weather.isLoading,
                                shape = theme.buttonShape,
                                border = BorderStroke(1.dp, theme.secondaryAccent.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("weather_my_area_button")
                            ) {
                                Icon(Icons.Rounded.MyLocation, contentDescription = null, tint = theme.secondaryAccent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("My Area", color = theme.secondaryAccent)
                            }
                            weather.recentCities.take(8).forEach { city ->
                                val selected = weather.report?.location?.name.equals(city, ignoreCase = true)
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        cityInput = city
                                        onSearchCity(city)
                                    },
                                    label = { Text(city) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = theme.primaryAccent,
                                        selectedLabelColor = theme.onPrimaryAccent,
                                        containerColor = theme.surfaceContainer,
                                        labelColor = theme.textPrimary
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }

                if (weather.isLoading) {
                    KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(color = theme.primaryAccent, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(12.dp))
                            Text("Fetching live Open-Meteo telemetry…", color = theme.textPrimary)
                        }
                    }
                }

                if (!weather.errorMessage.isNullOrBlank()) {
                    KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = weather.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = theme.errorColor,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                val activeReport = weather.report
                if (activeReport != null) {
                    ActiveWeatherReportCards(
                        report = activeReport,
                        spokenSummary = weather.spokenSummary,
                        onSpeakBrief = onSpeakBrief
                    )
                } else if (!weather.isLoading) {
                    KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = theme.secondaryAccent)
                                Text(
                                    text = "Real-Time Forecast Ready",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = theme.textPrimary
                                )
                            }
                            Text(
                                text = "Select a city chip above, enter any global city, or tap 'My Area' for live Open-Meteo conditions, 24h rain forecast, and 7-day outlooks.",
                                style = MaterialTheme.typography.bodySmall,
                                color = theme.textSecondary
                            )
                        }
                    }
                }

                // 2-City Weather Comparison
                KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CompareArrows, contentDescription = null, tint = theme.primaryAccent)
                            Text(
                                text = "Compare Two Cities",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = theme.textPrimary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = compareFirst,
                                onValueChange = { compareFirst = it },
                                singleLine = true,
                                label = { Text("City 1") },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = theme.primaryAccent,
                                    unfocusedBorderColor = theme.borderSubtle,
                                    focusedTextColor = theme.textPrimary,
                                    unfocusedTextColor = theme.textPrimary
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = compareSecond,
                                onValueChange = { compareSecond = it },
                                singleLine = true,
                                label = { Text("City 2") },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = theme.secondaryAccent,
                                    unfocusedBorderColor = theme.borderSubtle,
                                    focusedTextColor = theme.textPrimary,
                                    unfocusedTextColor = theme.textPrimary
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Button(
                            onClick = { onCompareCities(compareFirst, compareSecond) },
                            enabled = !weather.isLoading && compareFirst.isNotBlank() && compareSecond.isNotBlank(),
                            shape = theme.buttonShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = theme.secondaryAccent,
                                contentColor = theme.onSecondaryAccent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("weather_compare_button")
                        ) {
                            Text("Compare Forecast")
                        }

                        weather.comparisonReport?.let { second ->
                            if (activeReport != null) {
                                HorizontalDivider(color = theme.borderSubtle)
                                val delta = (activeReport.currentTempC - second.currentTempC).roundToInt()
                                Text(
                                    text = "${activeReport.location.name}: ${activeReport.currentTempC.roundToInt()}°C (${KhizrWmoWeatherMapper.labelForCode(activeReport.currentWeatherCode)}) vs ${second.location.name}: ${second.currentTempC.roundToInt()}°C (${KhizrWmoWeatherMapper.labelForCode(second.currentWeatherCode)}) • Diff: ${if (delta >= 0) "+$delta" else delta}°C",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = theme.primaryAccent
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveWeatherReportCards(
    report: WeatherReport,
    spokenSummary: String?,
    onSpeakBrief: () -> Unit
) {
    val theme = LocalKhizrTheme.current
    val conditionLabel = KhizrWmoWeatherMapper.labelForCode(report.currentWeatherCode)
    val updatedStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(report.fetchedAtMillis))

    if (report.alerts.isNotEmpty()) {
        KhizrGlassCard(accentGold = true, highlighted = true, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = theme.warningColor)
                    Text(
                        text = "Weather Advisories",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = theme.warningColor
                    )
                }
                report.alerts.forEach { alert ->
                    Text(
                        text = "• $alert",
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.textPrimary
                    )
                }
            }
        }
    }

    KhizrGlassCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = report.location.displayTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = theme.textPrimary
                    )
                    Text(
                        text = "$conditionLabel • Updated $updatedStr",
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.secondaryAccent
                    )
                }
                Text(
                    text = "${report.currentTempC.roundToInt()}°C",
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = theme.primaryAccent
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WeatherStatPill(
                    icon = Icons.Rounded.Thermostat,
                    label = "Feels",
                    value = "${report.feelsLikeC.roundToInt()}°C",
                    modifier = Modifier.weight(1f)
                )
                WeatherStatPill(
                    icon = Icons.Rounded.WaterDrop,
                    label = "Humidity",
                    value = "${report.humidityPercent}%",
                    modifier = Modifier.weight(1f)
                )
                WeatherStatPill(
                    icon = Icons.Rounded.Air,
                    label = "Wind",
                    value = "${report.windSpeedKmh.roundToInt()} km/h ${report.windDirectionCompass}",
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Rain Chance: ${report.rainProbabilityNow}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = theme.primaryAccent
                )
                if (report.sunriseTimeLabel.isNotBlank() && report.sunsetTimeLabel.isNotBlank()) {
                    Text(
                        text = "Sunrise ${report.sunriseTimeLabel} • Sunset ${report.sunsetTimeLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.textMuted
                    )
                }
            }

            if (!spokenSummary.isNullOrBlank()) {
                HorizontalDivider(color = theme.borderSubtle)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UrduAwareText(
                        text = spokenSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onSpeakBrief, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Speak brief", tint = theme.secondaryAccent)
                    }
                }
            }
        }
    }

    if (report.hourlyForecast.isNotEmpty()) {
        KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Next 24 Hours",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = theme.textPrimary
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(report.hourlyForecast.take(24)) { hour ->
                        Surface(
                            shape = theme.tileShape,
                            color = theme.surfaceContainer.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, theme.borderSubtle)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(hour.hourLabel, style = MaterialTheme.typography.labelSmall, color = theme.textMuted)
                                Text(
                                    "${hour.temperatureC.roundToInt()}°",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = theme.primaryAccent
                                )
                                Text(
                                    "${hour.precipitationProbability}% rain",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = theme.secondaryAccent
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (report.dailyForecast.isNotEmpty()) {
        KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "7-Day Outlook",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = theme.textPrimary
                )
                report.dailyForecast.forEach { day ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = day.dayLabel,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = theme.textPrimary,
                            modifier = Modifier.width(88.dp)
                        )
                        Text(
                            text = "${KhizrWmoWeatherMapper.labelForCode(day.weatherCode)} (${day.precipitationProbabilityMax}%)",
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${day.tempMinC.roundToInt()}° / ${day.tempMaxC.roundToInt()}°C",
                            style = MaterialTheme.typography.labelLarge,
                            color = theme.primaryAccent
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherStatPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val theme = LocalKhizrTheme.current
    Surface(
        shape = theme.tileShape,
        color = theme.surfaceContainer.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, theme.borderSubtle),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(icon, contentDescription = null, tint = theme.secondaryAccent, modifier = Modifier.size(14.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = theme.textMuted)
            }
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
