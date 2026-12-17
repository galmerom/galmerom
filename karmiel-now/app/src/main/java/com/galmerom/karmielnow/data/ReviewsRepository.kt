package com.galmerom.karmielnow.data

import com.galmerom.karmielnow.domain.Review
import com.galmerom.karmielnow.domain.parseReview
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

class ReviewsRepository {
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val cache = mutableMapOf<String, ByteArray>()

    suspend fun load(): List<Review>? = runCatching {
        db.collection("kn_reviews").get().await().documents.mapNotNull { doc ->
            doc.data?.let { parseReview(doc.id, it) }
        }
    }.getOrNull()

    suspend fun save(review: Review, newImages: List<ByteArray>, removeIdx: List<Int>, isNew: Boolean): String {
        val id = review.id.ifBlank { db.collection("kn_reviews").document().id }
        val kept = if (isNew) {
            emptyList()
        } else {
            (0 until review.photoCount).filter { it !in removeIdx }.mapNotNull { image(id, it) }
        }
        val encoded = (kept + newImages).map { jpegBase64ForUpload(it) }
        val fields = mutableMapOf<String, Any>(
            "target" to review.target,
            "place_id" to review.placeId,
            "stars" to review.stars.coerceIn(1, 5),
            "photo_count" to encoded.size,
            "author_uid" to review.authorUid,
            "author_name" to review.authorName.take(100),
            "updated_at" to FieldValue.serverTimestamp(),
        )
        if (review.placeName.isNotBlank()) fields["place_name"] = review.placeName
        if (review.dishName.isNotBlank()) fields["dish_name"] = review.dishName.take(200)
        if (review.dishSection.isNotBlank()) fields["dish_section"] = review.dishSection
        if (review.catStars.isNotEmpty()) fields["cat_stars"] = review.catStars
        review.text?.let { fields["text"] = it.take(5000) }
        val doc = db.collection("kn_reviews").document(id)
        if (isNew) {
            fields["created_at"] = FieldValue.serverTimestamp()
            doc.set(fields).await()
        } else {
            doc.set(fields, SetOptions.merge()).await()
            (0 until review.photoCount).forEach { index ->
                db.collection("kn_review_images").document("${id}_$index").delete().await()
            }
        }
        encoded.forEachIndexed { index, data ->
            db.collection("kn_review_images").document("${id}_$index").set(
                mapOf(
                    "review_id" to id,
                    "idx" to index,
                    "mime" to "image/jpeg",
                    "data_b64" to data,
                    "author_uid" to review.authorUid,
                    "created_at" to FieldValue.serverTimestamp(),
                ),
            ).await()
        }
        return id
    }

    suspend fun delete(review: Review) {
        (0 until review.photoCount).forEach { index ->
            db.collection("kn_review_images").document("${review.id}_$index").delete().await()
        }
        db.collection("kn_reviews").document(review.id).delete().await()
    }

    suspend fun image(reviewId: String, idx: Int): ByteArray? {
        val key = "${reviewId}_$idx"
        cache[key]?.let { return it }
        val snap = runCatching { db.collection("kn_review_images").document(key).get().await() }.getOrNull()
        val encoded = snap?.getString("data_b64") ?: return null
        val bytes = android.util.Base64.decode(encoded, android.util.Base64.DEFAULT)
        cache[key] = bytes
        return bytes
    }
}
