package com.galmerom.karmielnow.data

import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.parsePlace
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await

class PlacesRepository {
    private val db by lazy { FirebaseFirestore.getInstance() }

    suspend fun load(): List<Place>? = try {
        val snap = db.collection("kn_places").get().await()
        snap.documents.mapNotNull { doc -> doc.data?.let { parsePlace(doc.id, it) } }
    } catch (error: FirebaseFirestoreException) {
        if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) emptyList() else null
    } catch (_: Exception) {
        null
    }
}
