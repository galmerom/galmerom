package com.galmerom.karmielnow.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class MedSnapshot(
    val status: String = "pending",
    val answer: String? = null,
    val error: String? = null,
    val answeredAt: Long? = null,
    val createdAt: Long? = null,
    val identifiedName: String? = null,
)

class MedRequestRepository {
    private val db by lazy { FirebaseFirestore.getInstance() }

    suspend fun create(
        query: String,
        email: String,
        uid: String,
        images: List<ByteArray>,
        area: String,
        roleWire: String? = null,
    ): String {
        val id = db.collection("kn_med_requests").document().id
        images.forEachIndexed { index, bytes ->
            db.collection("kn_med_request_images").document("${id}_$index").set(
                mapOf(
                    "req_id" to id,
                    "idx" to index,
                    "mime" to "image/jpeg",
                    "data_b64" to jpegBase64ForUpload(bytes),
                ),
            ).await()
        }
        val body = mutableMapOf<String, Any>(
            "query" to query.take(300),
            "image_count" to images.size,
            "area" to area,
            "requester_email" to email,
            "requester_uid" to uid,
            "created_at" to FieldValue.serverTimestamp(),
            "status" to "pending",
        )
        if (!roleWire.isNullOrBlank()) body["role"] = roleWire
        db.collection("kn_med_requests").document(id).set(body).await()
        return id
    }

    fun listen(id: String): Flow<MedSnapshot> = callbackFlow {
        var registration: ListenerRegistration? = null
        registration = db.collection("kn_med_requests").document(id).addSnapshotListener { snap, _ ->
            if (snap == null || !snap.exists()) return@addSnapshotListener
            val answer = snap.getString("answer")?.takeIf { it.isNotBlank() }
                ?: snap.getString("answer_he")?.takeIf { it.isNotBlank() }
            trySend(
                MedSnapshot(
                    status = snap.getString("status") ?: "pending",
                    answer = answer,
                    error = snap.getString("error_he"),
                    answeredAt = snap.getTimestamp("answered_at")?.toDate()?.time,
                    createdAt = snap.getTimestamp("created_at")?.toDate()?.time,
                    identifiedName = snap.getString("identified_name")?.takeIf { it.isNotBlank() },
                ),
            )
        }
        awaitClose { registration?.remove() }
    }
}
