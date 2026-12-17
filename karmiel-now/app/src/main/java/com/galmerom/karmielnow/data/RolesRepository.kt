package com.galmerom.karmielnow.data

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

class RolesRepository {
    private val db by lazy { FirebaseFirestore.getInstance() }

    suspend fun loadRole(email: String): String? {
        val key = email.trim().lowercase()
        if (key.isEmpty()) return null
        val snap = db.collection("kn_roles").document(key).get().await()
        if (!snap.exists()) return null
        return snap.getString("role")
    }
}