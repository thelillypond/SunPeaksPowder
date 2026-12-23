package com.thelillypond.sunpeakspowder.data

import retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Query

@Serializable
data class ForecastResponse(
    val current: Current? = null,
    val hourly: Hourly? = null,
)

@Serializable
data class Current(
    val time: String,
    @SerialName("temperature_2m") val temperature: Double? = null,
    @SerialName("wind_speed_10m") val windSpeed: Double? = null,
    /** cm of snow in the preceding hour */
    val snowfall: Double? = null,
)

@Serializable
data class Hourly(
    val time: List<String> = emptyList(),
    /** cm per hour */
    val snowfall: List<Double?> = emptyList(),
    /** metres */
    @SerialName("snow_depth") val snowDepth: List<Double?> = emptyList(),
)

interface OpenMeteoApi {
    @GET("v1/forecast")
    suspend fun forecast(
        @Query("latitude") lat: Double = SunPeaks.LAT,
        @Query("longitude") lon: Double = SunPeaks.LON,
        @Query("elevation") elevation: Int = SunPeaks.ELEVATION_M,
        @Query("timezone") timezone: String = SunPeaks.TIMEZONE,
        @Query("current") current: String = "temperature_2m,wind_speed_10m,snowfall",
        @Query("hourly") hourly: String = "snowfall,snow_depth",
        @Query("past_days") pastDays: Int = 3,
        @Query("forecast_days") forecastDays: Int = 1,
        @Query("wind_speed_unit") windUnit: String = "kmh",
    ): ForecastResponse
}

object SunPeaks {
    const val LAT = 50.8842
    const val LON = -119.8856
    const val ELEVATION_M = 1250
    const val TIMEZONE = "America/Vancouver"

    /** Used when Open-Meteo has no snow_depth for the grid cell. */
    const val FALLBACK_BASE_CM = 150

    const val WEBCAMS_URL = "https://www.sunpeaksresort.com/ski-ride/weather-conditions-cams/webcams"
}

object Network {
    private val json = Json { ignoreUnknownKeys = true }

    val api: OpenMeteoApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.open-meteo.com/")
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(OpenMeteoApi::class.java)
    }
}
