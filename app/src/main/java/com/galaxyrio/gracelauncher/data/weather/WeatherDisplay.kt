package com.galaxyrio.gracelauncher.data.weather

import java.time.Duration
import java.time.Instant

private val CurrentWeatherLifetime = Duration.ofHours(1)

/** Resolves the displayed conditions without changing the cached data or its source timestamp. */
internal fun WeatherSnapshot.currentWeatherAt(now: Instant): WeatherCurrent? =
    currentWeatherHourAt(now)?.let { hour ->
        WeatherCurrent(
            temperature = hour.temperature,
            condition = hour.condition,
            isDaylight = hour.isDaylight,
            description = hour.description,
            feelsLike = hour.feelsLike,
            humidity = hour.humidity,
            wind = hour.wind,
            airQuality = hour.airQuality,
            uv = hour.uv,
            precipitationProbability = hour.precipitationProbability,
            dewPoint = hour.dewPoint,
            pressure = hour.pressure,
            cloudCover = hour.cloudCover,
            visibility = hour.visibility,
        )
    }

/** The hourly view retains forecast-only fields, including precipitation amounts. */
internal fun WeatherSnapshot.currentWeatherHourAt(now: Instant): WeatherHour? {
    val currentIsOld = updatedAt?.let { Duration.between(it, now) >= CurrentWeatherLifetime } == true
    if (current == null || currentIsOld) {
        val forecast = hourly.asSequence()
            // A missing hour must not select a future forecast or keep an old hour indefinitely.
            .filter { !it.at.isAfter(now) && Duration.between(it.at, now) < CurrentWeatherLifetime }
            .maxByOrNull(WeatherHour::at)
        if (forecast != null) {
            // Missing fields stay missing; never fill them with the old current conditions.
            // Only the display sample moves to "now". The original forecast remains untouched.
            return forecast.copy(at = now)
        }
    }
    // An unknown source time or missing forecast leaves the last current conditions available.
    return current?.let {
        WeatherHour(
            at = now,
            temperature = it.temperature,
            condition = it.condition,
            isDaylight = it.isDaylight,
            description = it.description,
            feelsLike = it.feelsLike,
            humidity = it.humidity,
            wind = it.wind,
            airQuality = it.airQuality,
            uv = it.uv,
            precipitationProbability = it.precipitationProbability,
            dewPoint = it.dewPoint,
            pressure = it.pressure,
            cloudCover = it.cloudCover,
            visibility = it.visibility,
        )
    }
}
