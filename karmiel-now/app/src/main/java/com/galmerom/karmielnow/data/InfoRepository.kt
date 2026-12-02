package com.galmerom.karmielnow.data

import com.galmerom.karmielnow.domain.CityService
import com.galmerom.karmielnow.domain.PharmacyInfo
import com.galmerom.karmielnow.domain.TeremPlace
import com.galmerom.karmielnow.domain.YardWaste
import com.galmerom.karmielnow.domain.parseService
import com.galmerom.karmielnow.domain.parseTerem
import com.galmerom.karmielnow.domain.parseYardWaste
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

class InfoRepository {
    private val db by lazy { FirebaseFirestore.getInstance() }

    suspend fun yard(): YardWaste? = runCatching {
        parseYardWaste(db.collection("kn_info").document("yard_waste").get().await().data)
    }.getOrNull()

    suspend fun terem(): TeremPlace? = runCatching {
        parseTerem(db.collection("kn_info").document("terem").get().await().data)
    }.getOrNull()

    suspend fun pharmacyNote(): PharmacyInfo = runCatching {
        val data = db.collection("kn_info").document("pharmacies").get().await().data
        PharmacyInfo(
            noteHe = data?.get("note_he") as? String ?: "",
            mohUrl = data?.get("moh_url") as? String ?: "",
        )
    }.getOrDefault(PharmacyInfo())

    suspend fun services(): List<CityService>? = runCatching {
        db.collection("kn_services").get().await().documents.mapNotNull { doc ->
            doc.data?.let { parseService(doc.id, it) }
        }
    }.getOrNull()
}
