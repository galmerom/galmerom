package com.galmerom.karmielnow.data

import com.galmerom.karmielnow.domain.DocResult
import com.galmerom.karmielnow.domain.epochMillis
import com.galmerom.karmielnow.domain.parseDocResult
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class DocSnapshot(
    val status: String = "pending",
    val results: List<DocResult> = emptyList(),
    val exceptions: List<DocResult> = emptyList(),
    val resultCount: Int = 0,
    val specialtyUsed: String = "",
    val answer: String? = null,
    val errorHe: String? = null,
    val createdAt: Long? = null,
)

class DoctorRequestRepository {
    private val db by lazy { FirebaseFirestore.getInstance() }

    suspend fun create(
        specialtyName: String,
        specialtyCode: String,
        doctorName: String,
        maxDistance: String,
        pref: String,
        until: String,
        email: String,
        uid: String,
    ): String {
        val ref = db.collection("kn_doc_requests").document()
        ref.set(
            mapOf(
                "specialty_name" to specialtyName,
                "specialty_code" to specialtyCode,
                "doctor_name" to doctorName,
                "max_distance" to maxDistance,
                "pref" to pref,
                "until" to until,
                "requester_email" to email,
                "requester_uid" to uid,
                "created_at" to FieldValue.serverTimestamp(),
                "status" to "pending",
            ),
        ).await()
        return ref.id
    }

    fun listen(id: String): Flow<DocSnapshot> = callbackFlow {
        var registration: ListenerRegistration? = null
        registration = db.collection("kn_doc_requests").document(id).addSnapshotListener { snap, _ ->
            if (snap == null || !snap.exists()) return@addSnapshotListener
            val results = (snap.get("results") as? List<*>).orEmpty().mapNotNull { row ->
                (row as? Map<*, *>)?.let { parseDocResult(it) }
            }
            val exceptions = (snap.get("exceptions") as? List<*>).orEmpty().mapNotNull { row ->
                (row as? Map<*, *>)?.let { parseDocResult(it) }
            }
            trySend(
                DocSnapshot(
                    status = snap.getString("status") ?: "pending",
                    results = results,
                    exceptions = exceptions,
                    resultCount = snap.getLong("result_count")?.toInt() ?: results.size,
                    specialtyUsed = snap.getString("specialty_used").orEmpty(),
                    answer = snap.getString("answer")?.takeIf { it.isNotBlank() },
                    errorHe = snap.getString("error_he"),
                    createdAt = snap.getTimestamp("created_at")?.toDate()?.time ?: epochMillis(snap.get("created_at")),
                ),
            )
        }
        awaitClose { registration?.remove() }
    }
}
