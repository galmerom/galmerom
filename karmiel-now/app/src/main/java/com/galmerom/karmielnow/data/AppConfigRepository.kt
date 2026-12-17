package com.galmerom.karmielnow.data

import com.galmerom.karmielnow.domain.DoctorField
import com.galmerom.karmielnow.domain.asString
import com.galmerom.karmielnow.domain.asStringList
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

data class Webhook(
    val url: String = "",
    val headerName: String = "",
    val headerValue: String = "",
)

data class DealCard(
    val key: String,
    val labelHe: String = "",
    val driveUrl: String = "",
    val passwordSha256: String = "",
    val passwordSha256s: List<String> = emptyList(),
    val messageHe: String = "",
)

data class AppConfig(
    val med: Webhook = Webhook(),
    val doc: Webhook = Webhook(),
    val cards: List<DealCard> = emptyList(),
    val fields: List<DoctorField> = emptyList(),
)

class AppConfigRepository {
    private val db by lazy { FirebaseFirestore.getInstance() }

    suspend fun load(): AppConfig = runCatching {
        val webhooks = read("webhooks")
        val cards = read("deal_cards")
        val fields = read("doctor_fields")
        AppConfig(
            med = parseWebhook(webhooks?.get("med")),
            doc = parseWebhook(webhooks?.get("doc")),
            cards = parseDealCards(cards),
            fields = parseDoctorFields(fields),
        )
    }.getOrDefault(AppConfig())

    private suspend fun read(id: String): Map<String, Any?>? =
        runCatching { db.collection("kn_config").document(id).get().await().data }.getOrNull()
}

internal fun parseWebhook(raw: Any?): Webhook {
    val map = raw as? Map<*, *> ?: return Webhook()
    return Webhook(
        url = asString(map["url"]).orEmpty(),
        headerName = asString(map["header_name"]).orEmpty(),
        headerValue = asString(map["header_value"]).orEmpty(),
    )
}

internal fun parseDealCards(raw: Map<String, Any?>?): List<DealCard> {
    val cards = raw?.get("cards") as? Map<*, *> ?: return emptyList()
    val keys = listOf("hot", "pais") + cards.keys.map { it.toString() }.filter { it != "hot" && it != "pais" }
    return keys.mapNotNull { key ->
        val row = cards[key] as? Map<*, *> ?: return@mapNotNull null
        DealCard(
            key = key,
            labelHe = asString(row["label_he"]).orEmpty(),
            driveUrl = asString(row["drive_url"]).orEmpty(),
            passwordSha256 = asString(row["password_sha256"]).orEmpty(),
            passwordSha256s = asStringList(row["password_sha256s"]),
            messageHe = asString(row["message_he"]).orEmpty(),
        )
    }
}

internal fun parseDoctorFields(raw: Map<String, Any?>?): List<DoctorField> {
    val rows = raw?.get("fields") as? List<*> ?: return emptyList()
    return rows.mapNotNull { item ->
        val row = item as? Map<*, *> ?: return@mapNotNull null
        val value = asString(row["v"]).orEmpty()
        if (value.isBlank()) null else DoctorField(asString(row["k"]).orEmpty(), value)
    }
}
