package com.galmerom.karmielnow.data

import com.galmerom.karmielnow.domain.CityService
import com.galmerom.karmielnow.domain.PharmacyInfo
import com.galmerom.karmielnow.domain.TeremPlace
import com.galmerom.karmielnow.domain.YardWaste
import com.galmerom.karmielnow.domain.parseService
import com.galmerom.karmielnow.domain.parseTerem
import com.galmerom.karmielnow.domain.VetInfo
import com.galmerom.karmielnow.domain.parsePharmacyInfo
import com.galmerom.karmielnow.domain.parseVet
import com.galmerom.karmielnow.domain.BloodDoc
import com.galmerom.karmielnow.domain.LibraryDoc
import com.galmerom.karmielnow.domain.ShabbatDoc
import com.galmerom.karmielnow.domain.parseBloodDoc
import com.galmerom.karmielnow.domain.parseLibraryDoc
import com.galmerom.karmielnow.domain.parseShabbatDoc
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
        parsePharmacyInfo(db.collection("kn_info").document("pharmacies").get().await().data)
    }.getOrDefault(PharmacyInfo())

    suspend fun vet(): VetInfo? = runCatching {
        parseVet(db.collection("kn_info").document("vet").get().await().data)
    }.getOrNull()

    suspend fun shabbat(): ShabbatDoc? = runCatching {
        parseShabbatDoc(db.collection("kn_info").document("shabbat").get().await().data)
    }.getOrNull()

    suspend fun library(): LibraryDoc? = runCatching {
        parseLibraryDoc(db.collection("kn_info").document("library").get().await().data)
    }.getOrNull()

    suspend fun blood(): BloodDoc? = runCatching {
        parseBloodDoc(db.collection("kn_info").document("blood").get().await().data)
    }.getOrNull()

    suspend fun services(): List<CityService>? = runCatching {
        db.collection("kn_services").get().await().documents.mapNotNull { doc ->
            doc.data?.let { parseService(doc.id, it) }
        }
    }.getOrNull()
}
