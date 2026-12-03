package com.galmerom.karmielnow.data

import com.galmerom.karmielnow.domain.Truck
import com.galmerom.karmielnow.domain.parseTruck
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await

class TrucksRepository {
    private val db by lazy { FirebaseFirestore.getInstance() }

    suspend fun load(): List<Truck>? = try {
        val snap = db.collection("kn_trucks").get().await()
        snap.documents.mapNotNull { doc -> doc.data?.let { parseTruck(doc.id, it) } }
    } catch (error: FirebaseFirestoreException) {
        if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) emptyList() else null
    } catch (_: Exception) {
        null
    }
}
