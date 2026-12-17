package com.galmerom.karmielnow.data

import com.galmerom.karmielnow.domain.DealsCatalog
import com.galmerom.karmielnow.domain.parseDealsChunk
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await

class DealsRepository {
    private val db by lazy { FirebaseFirestore.getInstance() }

    suspend fun load(): DealsCatalog? = try {
        val meta = db.collection("kn_deals").document("meta").get().await()
        val ids = (meta.get("chunk_ids") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
        val chains = ids.flatMap { id ->
            val doc = db.collection("kn_deals").document(id).get().await()
            parseDealsChunk(doc.data ?: emptyMap())
        }
        DealsCatalog(
            chains = chains,
            notesHe = meta.getString("notes_he"),
            clubsMissing = (meta.get("clubs_missing") as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
        )
    } catch (error: FirebaseFirestoreException) {
        if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) DealsCatalog() else null
    } catch (_: Exception) {
        null
    }
}
