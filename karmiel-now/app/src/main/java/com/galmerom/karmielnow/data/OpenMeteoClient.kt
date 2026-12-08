package com.galmerom.karmielnow.data

import com.galmerom.karmielnow.domain.WeatherCard
import com.galmerom.karmielnow.domain.openMeteoUrl
import com.galmerom.karmielnow.domain.weatherCardFromOpenMeteo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

class OpenMeteoClient {
    suspend fun fetchKarmiel(): WeatherCard? = withContext(Dispatchers.IO) {
        val connection = (URL(openMeteoUrl()).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "karmiel-now/1.0")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) return@withContext null
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            weatherCardFromOpenMeteo(body)
        } finally {
            connection.disconnect()
        }
    }
}
