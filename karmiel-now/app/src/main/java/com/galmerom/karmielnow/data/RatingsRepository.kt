package com.galmerom.karmielnow.data

import com.galmerom.karmielnow.domain.FamilyRating
import com.galmerom.karmielnow.domain.parseRating
import com.galmerom.karmielnow.domain.ratingDocId
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await
import java.util.Date

class RatingsRepository {
    private val db by lazy { FirebaseFirestore.getInstance() }

    suspend fun load(): List<FamilyRating>? = try {
        val snap = db.collection("kn_ratings").get().await()
        snap.documents.mapNotNull { doc -> doc.data?.let { parseRating(doc.id, it) } }
    } catch (error: FirebaseFirestoreException) {
        if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) emptyList() else null
    } catch (_: Exception) {
        null
    }

    suspend fun save(rating: FamilyRating) {
        val now = System.currentTimeMillis()
        val fields = linkedMapOf<String, Any>(
            "place_id" to rating.placeId,
            "uid" to rating.uid,
            "email" to rating.email,
            "display_name" to rating.displayName,
            "stars" to rating.stars.coerceIn(1, 5),
            "date" to Timestamp(Date(rating.date ?: now)),
            "updated_at" to Timestamp(Date(now)),
        )
        rating.text?.let { fields["text"] = it }
        rating.price?.let { fields["price"] = it }
        rating.withWhom?.let { fields["with_whom"] = it }
        rating.reorder?.let { fields["reorder"] = it }
        db.collection("kn_ratings").document(ratingDocId(rating.placeId, rating.uid)).set(fields).await()
    }

    suspend fun delete(placeId: String, uid: String) {
        db.collection("kn_ratings").document(ratingDocId(placeId, uid)).delete().await()
    }
}
