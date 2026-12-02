package com.galmerom.karmielnow.data

import com.galmerom.karmielnow.domain.CityService
import com.galmerom.karmielnow.domain.PharmacyInfo
import com.galmerom.karmielnow.domain.TeremPlace
import com.galmerom.karmielnow.domain.YardWaste
import com.galmerom.karmielnow.domain.parseService
import com.galmerom.karmielnow.domain.parseTerem
import com.galmerom.karmielnow.domain.VetInfo
import com.galmerom.karmielnow.domain.asString
import com.galmerom.karmielnow.domain.asStringList
import com.galmerom.karmielnow.domain.parseVet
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
        val home = data?.get("home") as? Map<*, *>
        PharmacyInfo(
            noteHe = data?.get("note_he") as? String ?: "",
            mohUrl = data?.get("moh_url") as? String ?: "",
            home = com.galmerom.karmielnow.domain.PharmacyHome(
                label = asString(home?.get("label")).orEmpty(),
                lat = (home?.get("lat") as? Number)?.toDouble(),
                lng = (home?.get("lng") as? Number)?.toDouble(),
            ),
            priorityChainKeys = asStringList(data?.get("priority_chain_keys")),
            onDutySource = asString(data?.get("on_duty_source")),
        )
    }.getOrDefault(PharmacyInfo())

    suspend fun vet(): VetInfo? = runCatching {
        parseVet(db.collection("kn_info").document("vet").get().await().data)
    }.getOrNull()

    suspend fun services(): List<CityService>? = runCatching {
        db.collection("kn_services").get().await().documents.mapNotNull { doc ->
            doc.data?.let { parseService(doc.id, it) }
        }
    }.getOrNull()
}
