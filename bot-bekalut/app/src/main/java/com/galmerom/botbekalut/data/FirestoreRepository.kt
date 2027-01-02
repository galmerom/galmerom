package com.galmerom.botbekalut.data

import com.galmerom.botbekalut.domain.AppSettings
import com.galmerom.botbekalut.domain.UiConfig
import com.galmerom.botbekalut.domain.parseUiConfig
import com.galmerom.botbekalut.domain.ChatImage
import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.FEEDBACK_COLLECTION
import com.galmerom.botbekalut.domain.FeedbackRating
import com.galmerom.botbekalut.domain.feedbackDocId
import com.galmerom.botbekalut.domain.feedbackMapKey
import com.galmerom.botbekalut.domain.feedbackWriteFields
import com.galmerom.botbekalut.domain.MOM_PICKS_COLLECTION
import com.galmerom.botbekalut.domain.MOM_PICK_STATUS_SENT
import com.galmerom.botbekalut.domain.MomArticle
import com.galmerom.botbekalut.domain.MomPickDoc
import com.galmerom.botbekalut.domain.momMediaForArticle
import com.galmerom.botbekalut.domain.momPickDocId
import com.galmerom.botbekalut.domain.momPickStatusesFromDocs
import com.galmerom.botbekalut.domain.momPickWriteFields
import com.galmerom.botbekalut.domain.DISPLAY_WINDOW_MS
import com.galmerom.botbekalut.domain.MESSAGE_RETENTION_MS
import com.galmerom.botbekalut.domain.PageEntry
import com.galmerom.botbekalut.domain.SavedSnippet
import com.galmerom.botbekalut.domain.SavedType
import com.galmerom.botbekalut.domain.defaultSnippetForType
import com.galmerom.botbekalut.domain.parseSavedType
import com.galmerom.botbekalut.domain.ChatVideo
import com.galmerom.botbekalut.domain.isDirectVideo
import com.galmerom.botbekalut.domain.parseWeather
import com.galmerom.botbekalut.domain.mergeFetchedMessages
import com.galmerom.botbekalut.domain.GAL_OWNER_KEY
import com.galmerom.botbekalut.domain.ownerKeyForEmail
import com.galmerom.botbekalut.domain.prepareMessages
import com.galmerom.botbekalut.domain.filterMessagesForOwner
import com.galmerom.botbekalut.domain.filterPagesForOwner
import com.galmerom.botbekalut.domain.filterSavedForOwner
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.Date

sealed interface RefreshOutcome {
    data class Success(
        val messages: List<ChatMessage>,
        val pages: List<PageEntry>,
        val hiddenPageIds: Set<String>,
    ) : RefreshOutcome

    data object Denied : RefreshOutcome
    data object Failed : RefreshOutcome
}

class FirestoreRepository {
    private val db by lazy { FirebaseFirestore.getInstance() }

    /**
     * Remote UI config from `config/ui` (1.0.21). Returns null when the
     * document is missing or the read fails for any expected reason
     * (offline, permission denied, timeout): the caller then keeps the
     * cached config or the built-in defaults, silently.
     */
    suspend fun fetchUiConfig(): UiConfig? = try {
        val snapshot = db.collection("config").document("ui").get().await()
        if (snapshot.exists()) parseUiConfig(snapshot.data) else null
    } catch (_: Exception) {
        null
    }
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun refresh(uid: String, userEmail: String?, now: Long): RefreshOutcome {
        return try {
            val ownerKey = ownerKeyForEmail(userEmail)
            val cutoff = Timestamp(Date(now - DISPLAY_WINDOW_MS))
            val messageSnap = db.collection("messages")
                .whereGreaterThan("publishedAt", cutoff)
                .orderBy("publishedAt", Query.Direction.ASCENDING)
                .get()
                .await()
            val pageSnap = db.collection("pages").get().await()
            val hiddenSnap = db.collection("users").document(uid).collection("hiddenPages").get().await()
            RefreshOutcome.Success(
                messages = filterMessagesForOwner(
                    prepareMessages(messageSnap.documents.mapNotNull { it.toMessage() }, now),
                    ownerKey,
                ),
                pages = filterPagesForOwner(pageSnap.documents.mapNotNull { it.toPage() }, ownerKey),
                hiddenPageIds = hiddenSnap.documents.map { it.id }.toSet(),
            )
        } catch (error: FirebaseFirestoreException) {
            if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                RefreshOutcome.Denied
            } else {
                RefreshOutcome.Failed
            }
        } catch (_: Exception) {
            RefreshOutcome.Failed
        }
    }

    suspend fun loadSettings(uid: String): AppSettings? {
        return try {
            val snap = db.collection("users").document(uid).collection("settings").document("app").get().await()
            val raw = snap.getString("json") ?: return null
            json.decodeFromString<AppSettings>(raw).sanitized()
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveSettings(uid: String, settings: AppSettings) {
        db.collection("users").document(uid).collection("settings").document("app")
            .set(
                mapOf(
                    "json" to json.encodeToString(settings),
                    "updatedAt" to settings.updatedAt,
                ),
            )
            .await()
    }

    suspend fun saveToken(uid: String, token: String) {
        db.collection("users").document(uid).collection("fcmTokens").document(tokenDocId(token))
            .set(
                mapOf(
                    "token" to token,
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "platform" to "android",
                ),
            )
            .await()
    }

    suspend fun deleteToken(uid: String, token: String) {
        db.collection("users").document(uid).collection("fcmTokens").document(tokenDocId(token)).delete().await()
    }

    suspend fun hidePage(uid: String, canvasId: String) {
        db.collection("users").document(uid).collection("hiddenPages").document(canvasId)
            .set(
                mapOf(
                    "canvasId" to canvasId,
                    "hiddenAt" to FieldValue.serverTimestamp(),
                ),
            )
            .await()
    }

    suspend fun unhidePage(uid: String, canvasId: String) {
        db.collection("users").document(uid).collection("hiddenPages").document(canvasId).delete().await()
    }

    /** Every message still in Firestore for [botId], oldest first, with paging until the query is exhausted. */
    suspend fun fetchAllBotMessages(botId: String, userEmail: String?): List<ChatMessage> {
        if (botId.isBlank()) return emptyList()
        val ownerKey = ownerKeyForEmail(userEmail)
        val collected = mutableListOf<ChatMessage>()
        var cursor: DocumentSnapshot? = null
        while (true) {
            var query = db.collection("messages")
                .whereEqualTo("botId", botId)
                .orderBy("publishedAt", Query.Direction.ASCENDING)
                .limit(400)
            if (cursor != null) query = query.startAfter(cursor)
            val snap = query.get().await()
            if (snap.isEmpty) break
            collected.addAll(snap.documents.mapNotNull { it.toMessage() })
            cursor = snap.documents.last()
            if (snap.size() < 400) break
        }
        return filterMessagesForOwner(mergeFetchedMessages(collected), ownerKey)
    }

    /** One bot's messages back to [MESSAGE_RETENTION_MS]. Uses the existing botId + publishedAt index. */
    suspend fun fetchBotRetention(botId: String, userEmail: String?, now: Long): List<ChatMessage> {
        val ownerKey = ownerKeyForEmail(userEmail)
        val cutoff = Timestamp(Date(now - MESSAGE_RETENTION_MS))
        val snap = db.collection("messages")
            .whereEqualTo("botId", botId)
            .whereGreaterThan("publishedAt", cutoff)
            .orderBy("publishedAt", Query.Direction.DESCENDING)
            .get()
            .await()
        return filterMessagesForOwner(
            prepareMessages(snap.documents.mapNotNull { it.toMessage() }, now, MESSAGE_RETENTION_MS),
            ownerKey,
        )
    }

    suspend fun deleteSaved(id: String) {
        if (id.isBlank()) return
        db.collection("saved").document(id).delete().await()
    }

    suspend fun loadSaved(userEmail: String?): List<SavedSnippet> {
        val ownerKey = ownerKeyForEmail(userEmail)
        val snap = db.collection("saved").get().await()
        return filterSavedForOwner(
            snap.documents.mapNotNull { it.toSaved() },
            ownerKey,
        ).sortedByDescending { it.savedAt }
    }

    suspend fun saveSnippet(
        snippet: String,
        botId: String,
        botName: String,
        publishedAt: Long,
        messageId: String,
        savedAt: Long = System.currentTimeMillis(),
        type: SavedType = SavedType.TEXT,
        mediaUrl: String? = null,
        localFileName: String? = null,
        mime: String? = null,
        ownerKey: String = GAL_OWNER_KEY,
    ) {
        val ref = db.collection("saved").document()
        val fields = linkedMapOf<String, Any>(
            "snippet" to snippet,
            "botId" to botId,
            "botName" to botName,
            "savedAt" to Timestamp(Date(savedAt)),
            "publishedAt" to Timestamp(Date(publishedAt)),
            "messageId" to messageId,
        )
        if (ownerKey != GAL_OWNER_KEY) {
            fields["owner"] = ownerKey
        }
        if (type != SavedType.TEXT) {
            fields["type"] = type.wire
            mediaUrl?.takeIf { it.isNotBlank() }?.let { fields["mediaUrl"] = it }
            localFileName?.takeIf { it.isNotBlank() }?.let { fields["localFileName"] = it }
            mime?.takeIf { it.isNotBlank() }?.let { fields["mime"] = it }
        }
        ref.set(fields).await()
    }

    suspend fun loadFeedback(ownerKey: String): Map<String, String> {
        val snap = db.collection(FEEDBACK_COLLECTION)
            .whereEqualTo("owner", ownerKey)
            .get()
            .await()
        return snap.documents.mapNotNull { doc ->
            val messageId = doc.getString("message_id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val itemKey = doc.getString("item_key")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val rating = FeedbackRating.fromWire(doc.getString("rating")) ?: return@mapNotNull null
            feedbackMapKey(messageId, itemKey) to rating.wire
        }.toMap()
    }

    suspend fun saveFeedback(
        owner: String,
        email: String,
        botId: String,
        botName: String,
        messageId: String,
        itemKey: String,
        rating: FeedbackRating,
        text: String,
    ) {
        val ref = db.collection(FEEDBACK_COLLECTION).document(feedbackDocId(owner, messageId, itemKey))
        val existing = ref.get().await()
        val fields = linkedMapOf<String, Any>(
            *feedbackWriteFields(
                owner = owner,
                email = email,
                botId = botId,
                botName = botName,
                messageId = messageId,
                itemKey = itemKey,
                rating = rating,
                text = text,
            ).map { it.key to it.value }.toTypedArray(),
            "updated_at" to FieldValue.serverTimestamp(),
        )
        if (existing.exists()) {
            ref.update(fields).await()
        } else {
            fields["created_at"] = FieldValue.serverTimestamp()
            ref.set(fields).await()
        }
    }

    suspend fun deleteFeedback(owner: String, messageId: String, itemKey: String) {
        db.collection(FEEDBACK_COLLECTION)
            .document(feedbackDocId(owner, messageId, itemKey))
            .delete()
            .await()
    }

    /** All of Gal's «לאמא» picks as `messageId|itemKey` → `pending`/`sent`. */
    suspend fun loadMomPicks(): Map<String, String> {
        val snap = db.collection(MOM_PICKS_COLLECTION)
            .whereEqualTo("owner", GAL_OWNER_KEY)
            .get()
            .await()
        return momPickStatusesFromDocs(
            snap.documents.map { doc ->
                MomPickDoc(
                    messageId = doc.getString("message_id"),
                    itemKey = doc.getString("item_key"),
                    status = doc.getString("status"),
                    expanded = doc.getBoolean("expanded") == true,
                )
            },
        )
    }

    /**
     * Creates/overwrites a pending pick. A stored `sent` document is never
     * rewritten: the delivery CLI may have sent it after the UI state loaded.
     */
    suspend fun saveMomPick(
        email: String,
        message: ChatMessage,
        article: MomArticle,
        expanded: Boolean = false,
    ): MomPickWriteResult {
        val ref = db.collection(MOM_PICKS_COLLECTION)
            .document(momPickDocId(GAL_OWNER_KEY, message.id, article.itemKey))
        val existing = ref.get().await()
        if (existing.exists() && existing.getString("status") == MOM_PICK_STATUS_SENT) {
            return MomPickWriteResult.AlreadySent
        }
        val fields = momPickWriteFields(
            owner = GAL_OWNER_KEY,
            email = email,
            botId = message.botId,
            botName = message.botName,
            messageId = message.id,
            article = article,
            media = momMediaForArticle(message, article),
            publishedAtMillis = message.publishedAt,
            expanded = expanded,
        ).mapValues { (key, value) ->
            if (key == "published_at") Timestamp(Date(value as Long)) else value
        } + ("created_at" to FieldValue.serverTimestamp())
        ref.set(fields).await()
        return MomPickWriteResult.Done
    }

    /** Deletes a pending pick; a stored `sent` document is never deleted. */
    suspend fun deleteMomPick(messageId: String, itemKey: String): MomPickWriteResult {
        val ref = db.collection(MOM_PICKS_COLLECTION)
            .document(momPickDocId(GAL_OWNER_KEY, messageId, itemKey))
        val existing = ref.get().await()
        if (existing.exists() && existing.getString("status") == MOM_PICK_STATUS_SENT) {
            return MomPickWriteResult.AlreadySent
        }
        ref.delete().await()
        return MomPickWriteResult.Done
    }
}

enum class MomPickWriteResult {
    Done,
    AlreadySent,
}

internal fun tokenDocId(token: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray())
    return digest.joinToString("") { "%02x".format(it) }.take(40)
}

private fun DocumentSnapshot.toMessage(): ChatMessage? {
    val publishedAt = getTimestamp("publishedAt")?.toDate()?.time ?: return null
    val botId = getString("botId").orEmpty()
    if (botId.isBlank()) return null
    return ChatMessage(
        id = id,
        botId = botId,
        botName = getString("botName").orEmpty(),
        botColor = getString("botColor"),
        routineId = getString("routineId").orEmpty(),
        routineName = getString("routineName").orEmpty(),
        publishedAt = publishedAt,
        content = getString("content").orEmpty(),
        images = readImages(get("images")),
        videos = readVideos(get("videos"), getString("video_url")),
        sourceMessageId = getString("sourceMessageId"),
        videoUrl = getString("video_url")?.takeIf { it.isNotBlank() },
        publishAt = epochField("publish_at"),
        groupId = getString("group_id")?.takeIf { it.isNotBlank() },
        partIndex = intField("part_index"),
        partCount = intField("part_count"),
        weather = parseWeather(get("weather")),
        extendedBody = getString("extended_body")?.takeIf { it.isNotBlank() },
        owner = getString("owner"),
    )
}

private fun DocumentSnapshot.epochField(name: String): Long? {
    getTimestamp(name)?.toDate()?.time?.let { return it }
    return when (val value = get(name)) {
        is Number -> value.toLong()
        is String -> value.toLongOrNull()
        else -> null
    }
}

private fun DocumentSnapshot.intField(name: String): Int? {
    return when (val value = get(name)) {
        is Number -> value.toInt()
        is String -> value.toIntOrNull()
        else -> null
    }
}

private fun DocumentSnapshot.toSaved(): SavedSnippet? {
    val type = parseSavedType(getString("type"))
    val snippetRaw = getString("snippet").orEmpty()
    val snippet = snippetRaw.ifBlank { defaultSnippetForType(type) }
    if (type == SavedType.TEXT && snippetRaw.isBlank()) return null
    return SavedSnippet(
        id = id,
        snippet = snippet,
        botId = getString("botId").orEmpty(),
        botName = getString("botName").orEmpty(),
        savedAt = epochField("savedAt") ?: 0L,
        publishedAt = epochField("publishedAt") ?: 0L,
        messageId = getString("messageId").orEmpty(),
        type = type,
        mediaUrl = getString("mediaUrl")?.takeIf { it.isNotBlank() },
        localFileName = getString("localFileName")?.takeIf { it.isNotBlank() },
        mime = getString("mime")?.takeIf { it.isNotBlank() },
        owner = getString("owner"),
    )
}

private fun readVideos(raw: Any?, legacyUrl: String?): List<ChatVideo> {
    val parsed = (raw as? List<*>).orEmpty().mapNotNull { item ->
        val map = item as? Map<*, *> ?: return@mapNotNull null
        val video = ChatVideo(
            url = map.string("url"),
            driveId = map.string("drive_id"),
            pageUrl = map.string("page_url"),
            thumbUrl = map.string("thumb_url"),
            name = map.string("name"),
        )
        if (video.url.isBlank() && video.pageUrl.isBlank() && video.driveId.isBlank()) null else video
    }
    if (parsed.isNotEmpty()) return parsed
    val legacy = legacyUrl?.takeIf { it.isNotBlank() && isDirectVideo(it) } ?: return emptyList()
    return listOf(ChatVideo(url = legacy))
}

private fun Map<*, *>.string(key: String): String = firestoreString(key).orEmpty()

private fun Map<*, *>.firestoreString(key: String): String? = when (val value = this[key]) {
    is String -> value
    is Number -> value.toString()
    else -> null
}

private fun readImages(raw: Any?): List<ChatImage> {
    val list = raw as? List<*> ?: return emptyList()
    return list.mapNotNull { item ->
        val map = item as? Map<*, *> ?: return@mapNotNull null
        val url = map.firestoreString("url") ?: return@mapNotNull null
        if (url.isBlank()) return@mapNotNull null
        ChatImage(url = url, alt = map.firestoreString("alt").orEmpty())
    }
}

private fun DocumentSnapshot.toPage(): PageEntry? {
    val canvasId = getString("canvasId")?.takeIf { it.isNotBlank() } ?: id
    if (canvasId.isBlank()) return null
    return PageEntry(
        canvasId = canvasId,
        title = getString("title").orEmpty(),
        description = getString("description").orEmpty(),
        url = getString("url").orEmpty(),
        botId = getString("botId").orEmpty().ifBlank { "unknown" },
        botName = getString("botName").orEmpty(),
        createdAt = getTimestamp("createdAt")?.toDate()?.time ?: 0L,
        updatedAt = getTimestamp("updatedAt")?.toDate()?.time ?: 0L,
        owner = getString("owner"),
    )
}
