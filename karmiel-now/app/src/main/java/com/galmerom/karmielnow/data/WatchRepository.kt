package com.galmerom.karmielnow.data

import com.galmerom.karmielnow.domain.KnWatch
import com.galmerom.karmielnow.domain.WatchKind
import com.galmerom.karmielnow.domain.epochMillis
import com.galmerom.karmielnow.domain.parseDocResult
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class WatchRepository {
    private val db by lazy { FirebaseFirestore.getInstance() }

    suspend fun create(fields: Map<String, Any>): String {
        val ref = db.collection("kn_watches").document()
        ref.set(fields + ("created_at" to FieldValue.serverTimestamp())).await()
        return ref.id
    }

    suspend fun stop(id: String) {
        db.collection("kn_watches").document(id).update(
            mapOf(
                "status" to "stopped",
                "stopped_at" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    fun listenActive(uid: String): Flow<List<KnWatch>> = listen(uid, activeOnly = true)

    fun listenEnded(uid: String, sinceMillis: Long): Flow<List<KnWatch>> = callbackFlow {
        var registration: ListenerRegistration? = null
        registration = db.collection("kn_watches")
            .whereEqualTo("owner_uid", uid)
            .orderBy("created_at", Query.Direction.DESCENDING)
            .limit(40)
            .addSnapshotListener { snaps, _ ->
                val ended = snaps?.documents.orEmpty().mapNotNull { parseWatch(it.id, it.data) }
                    .filter { it.status != "active" && (it.createdAt ?: 0L) >= sinceMillis }
                trySend(ended)
            }
        awaitClose { registration?.remove() }
    }

    private fun listen(uid: String, activeOnly: Boolean): Flow<List<KnWatch>> = callbackFlow {
        var registration: ListenerRegistration? = null
        registration = db.collection("kn_watches")
            .whereEqualTo("owner_uid", uid)
            .whereEqualTo("status", "active")
            .addSnapshotListener { snaps, _ ->
                if (!activeOnly) return@addSnapshotListener
                val list = snaps?.documents.orEmpty().mapNotNull { parseWatch(it.id, it.data) }
                trySend(list)
            }
        awaitClose { registration?.remove() }
    }

    private fun parseWatch(id: String, raw: Map<String, Any>?): KnWatch? {
        if (raw == null) return null
        val kind = WatchKind.fromWire(raw["kind"] as? String) ?: return null
        val results = (raw["last_results"] as? List<*>).orEmpty().mapNotNull { row ->
            (row as? Map<*, *>)?.let { parseDocResult(it) }
        }
        return KnWatch(
            id = id,
            kind = kind,
            status = raw["status"] as? String ?: "",
            ownerEmail = raw["owner_email"] as? String ?: "",
            ownerUid = raw["owner_uid"] as? String ?: "",
            role = raw["role"] as? String ?: "",
            notifyOnMiss = raw["notifyOnMiss"] as? Boolean ?: false,
            intervalHours = (raw["intervalHours"] as? Number)?.toInt(),
            specialtyName = raw["specialty_name"] as? String ?: "",
            specialtyCode = raw["specialty_code"] as? String ?: "",
            doctorName = raw["doctor_name"] as? String ?: "",
            instituteName = raw["institute_name"] as? String ?: "",
            maxDistance = raw["max_distance"] as? String ?: "",
            pref = raw["pref"] as? String ?: "",
            until = raw["until"] as? String ?: "",
            query = raw["query"] as? String ?: "",
            area = raw["area"] as? String ?: "",
            hours = (raw["hours"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }.orEmpty(),
            expiresAt = raw["expires_at"] as? String ?: "",
            lastCheckAt = epochMillis(raw["last_check_at"]),
            lastResult = raw["last_result"] as? String ?: "",
            lastAnswer = raw["last_answer"] as? String ?: "",
            lastResults = results,
            createdAt = epochMillis(raw["created_at"]),
            foundAt = epochMillis(raw["found_at"]),
            stoppedAt = epochMillis(raw["stopped_at"]),
        )
    }
}