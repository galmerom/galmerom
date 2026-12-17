package com.galmerom.karmielnow.data

import com.galmerom.karmielnow.domain.asInt
import com.galmerom.karmielnow.domain.asString
import com.galmerom.karmielnow.domain.epochMillis
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await

data class AirReading(
    val aqi: Int? = null,
    val category: String = "",
    val dominant: String = "",
    val colorLevel: String = "",
    val healthRec: String = "",
    val updatedAt: Long? = null,
)

fun parseAir(raw: Map<String, Any?>?): AirReading? {
    if (raw.isNullOrEmpty()) return null
    return AirReading(
        aqi = asInt(raw["aqi"]),
        category = asString(raw["category"]).orEmpty(),
        dominant = asString(raw["dominant"]).orEmpty(),
        colorLevel = asString(raw["color_level"]).orEmpty(),
        healthRec = asString(raw["health_rec"]).orEmpty(),
        updatedAt = epochMillis(raw["updated_at"]),
    )
}

class AirRepository {
    private val db by lazy { FirebaseFirestore.getInstance() }

    /** Null means the read failed. A missing document is an empty success. */
    suspend fun load(): AirReading? = try {
        val snap = db.collection("kn_air").document("current").get().await()
        if (!snap.exists()) AirReading() else parseAir(snap.data) ?: AirReading()
    } catch (error: FirebaseFirestoreException) {
        if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) AirReading() else null
    } catch (_: Exception) {
        null
    }
}
