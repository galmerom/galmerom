package com.galmerom.meetupspeakers

import android.content.Context

/**
 * Local-only stores (1.1.0): custom categories chosen in quick add for a
 * speaker who does not exist yet, and the link from a speaker to a phone
 * contact. Neither is a Firestore field, so both live in SharedPreferences
 * on this phone only.
 */

// ------------------------------------------------------------ pure logic

/** Union of category ids: existing order first, then new ids, no duplicates. */
fun pendingCategoriesUnion(
    existingIds: List<String>,
    pendingIds: List<String>,
): List<String> = (existingIds + pendingIds).filter { it.isNotBlank() }.distinct()

/** One pending entry matched to the speaker who has now appeared. */
data class PendingCategoryApplication(
    val normalizedUrl: String,
    val speakerId: String,
    /** The speaker's full category list after the union (never overwrites). */
    val categoryIds: List<String>,
)

/**
 * Matches pending entries (keyed by normalized LinkedIn URL) to speakers.
 * Deleted speakers do not consume an entry; each entry matches at most one
 * speaker (the first with that URL), so it is applied at most once.
 */
fun pendingCategoryApplications(
    pendingByUrl: Map<String, List<String>>,
    speakers: List<Speaker>,
): List<PendingCategoryApplication> {
    val applications = mutableListOf<PendingCategoryApplication>()
    for ((rawKey, pendingIds) in pendingByUrl) {
        val key = normalizeLinkedinUrl(rawKey) ?: rawKey
        val ids = pendingIds.filter { it.isNotBlank() }.distinct()
        if (ids.isEmpty()) continue
        val speaker = speakers.firstOrNull {
            !it.deleted && normalizeLinkedinUrl(it.linkedinUrl) == key
        } ?: continue
        applications += PendingCategoryApplication(
            normalizedUrl = key,
            speakerId = speaker.id,
            categoryIds = pendingCategoriesUnion(speaker.customCategoryIds, ids),
        )
    }
    return applications
}

/**
 * The pending entries that remain after applying everything that can be
 * applied to [speakers]: matched and empty entries are dropped, the rest
 * stay stored (keys normalized) until their speaker appears.
 */
fun remainingPendingCategories(
    pendingByUrl: Map<String, List<String>>,
    speakers: List<Speaker>,
): Map<String, List<String>> {
    val appliedUrls = pendingCategoryApplications(pendingByUrl, speakers)
        .map { it.normalizedUrl }
        .toSet()
    val remaining = linkedMapOf<String, List<String>>()
    for ((rawKey, pendingIds) in pendingByUrl) {
        val key = normalizeLinkedinUrl(rawKey) ?: rawKey
        val ids = pendingIds.filter { it.isNotBlank() }.distinct()
        if (ids.isEmpty() || key in appliedUrls) continue
        remaining[key] = pendingCategoriesUnion(remaining[key].orEmpty(), ids)
    }
    return remaining
}

/** Adds [categoryIds] to the pending entry for [normalizedUrl] (union). */
fun mergePendingCategories(
    pendingByUrl: Map<String, List<String>>,
    normalizedUrl: String,
    categoryIds: List<String>,
): Map<String, List<String>> {
    val key = normalizeLinkedinUrl(normalizedUrl) ?: normalizedUrl
    val merged = pendingCategoriesUnion(pendingByUrl[key].orEmpty(), categoryIds)
    if (merged.isEmpty()) return pendingByUrl - key
    return pendingByUrl + (key to merged)
}

/** Category ids are stored one per line; ids never contain a newline. */
fun encodePendingCategoryIds(categoryIds: List<String>): String =
    categoryIds.filter { it.isNotBlank() }.distinct().joinToString("\n")

fun decodePendingCategoryIds(stored: String?): List<String> =
    stored.orEmpty().split("\n").map { it.trim() }.filter { it.isNotEmpty() }.distinct()

/** Count badge in management dialogs: «N מרצים», or «אין מרצים» for zero. */
fun speakerCountBadgeText(count: Int): String =
    if (count <= 0) "אין מרצים" else count.toString() + " מרצים"

// ------------------------------------------------- pending categories store

private const val PENDING_CATEGORIES_PREFS = "meetup_speakers_pending_categories"

/** All locally stored pending entries, keyed by normalized LinkedIn URL. */
fun readPendingCustomCategories(context: Context): Map<String, List<String>> {
    val prefs = context.applicationContext
        .getSharedPreferences(PENDING_CATEGORIES_PREFS, Context.MODE_PRIVATE)
    val entries = linkedMapOf<String, List<String>>()
    for ((key, value) in prefs.all) {
        val ids = decodePendingCategoryIds(value as? String)
        if (ids.isNotEmpty()) entries[key] = ids
    }
    return entries
}

private fun writePendingCustomCategories(
    context: Context,
    entries: Map<String, List<String>>,
) {
    val editor = context.applicationContext
        .getSharedPreferences(PENDING_CATEGORIES_PREFS, Context.MODE_PRIVATE)
        .edit()
        .clear()
    for ((key, ids) in entries) {
        if (ids.isNotEmpty()) editor.putString(key, encodePendingCategoryIds(ids))
    }
    editor.apply()
}

/**
 * Stores the categories chosen in quick add for a new pending speaker,
 * keyed by the normalized LinkedIn URL. Choosing again for the same link
 * unions with what is already stored instead of overwriting it.
 */
fun storePendingCustomCategories(
    context: Context,
    normalizedUrl: String,
    categoryIds: List<String>,
) {
    if (categoryIds.isEmpty()) return
    writePendingCustomCategories(
        context,
        mergePendingCategories(
            readPendingCustomCategories(context),
            normalizedUrl,
            categoryIds,
        ),
    )
}

/**
 * Applies every pending entry whose speaker is now in [speakers] (pass the
 * visible speakers): the entry is removed from local storage first, so it
 * is applied at most once, and [onApply] receives the speaker id with the
 * union of existing and pending category ids. Returns how many entries
 * were applied.
 */
fun applyPendingCategories(
    context: Context,
    speakers: List<Speaker>,
    onApply: (speakerId: String, categoryIds: List<String>) -> Unit,
): Int {
    val pending = readPendingCustomCategories(context)
    if (pending.isEmpty()) return 0
    val applications = pendingCategoryApplications(pending, speakers)
    if (applications.isEmpty()) return 0
    writePendingCustomCategories(
        context,
        remainingPendingCategories(pending, speakers),
    )
    applications.forEach { application ->
        onApply(application.speakerId, application.categoryIds)
    }
    return applications.size
}

// ------------------------------------------------------ contact link store

private const val CONTACT_LINKS_PREFS = "meetup_speakers_contact_links"

/** The stored contact lookup URI for [speakerId], or null when not linked. */
fun contactLinkUri(context: Context, speakerId: String): String? =
    context.applicationContext
        .getSharedPreferences(CONTACT_LINKS_PREFS, Context.MODE_PRIVATE)
        .getString(speakerId, null)
        ?.takeIf { it.isNotBlank() }

/** Saves the contact link for [speakerId]; a null/blank URI removes it. */
fun setContactLinkUri(context: Context, speakerId: String, uri: String?) {
    val editor = context.applicationContext
        .getSharedPreferences(CONTACT_LINKS_PREFS, Context.MODE_PRIVATE)
        .edit()
    if (uri.isNullOrBlank()) editor.remove(speakerId) else editor.putString(speakerId, uri)
    editor.apply()
}
