package com.galmerom.karmielnow.domain

import kotlinx.serialization.Serializable

@Serializable
data class MetaRow(
    val source: String = "",
    val lastOkAt: Long? = null,
    val lastError: String? = null,
    val items: Int? = null,
    val ms: Int? = null,
    val fails: Int? = null,
)

fun parseMeta(id: String, raw: Map<String, Any?>): MetaRow = MetaRow(
    source = id,
    lastOkAt = epochMillis(raw["last_ok_at"]),
    lastError = asString(raw["last_error"]),
    items = asInt(raw["items"]),
    ms = asInt(raw["ms"]),
    fails = asInt(raw["fails"]),
)

/**
 * Prefers `kn_meta/{feed}`. Otherwise the newest `last_ok_at` whose id contains [feed].
 * Falls back to the newest item time the screen already has.
 */
fun freshnessMillis(meta: Map<String, MetaRow>, feed: String, itemTimes: List<Long> = emptyList()): Long? {
    meta[feed]?.lastOkAt?.let { return it }
    val fuzzy = meta.filterKeys { feed in it }.mapNotNull { it.value.lastOkAt }.maxOrNull()
    return fuzzy ?: itemTimes.maxOrNull()
}

fun metaError(meta: Map<String, MetaRow>, feed: String): String? {
    meta[feed]?.lastError?.let { return it }
    return meta.entries.firstOrNull { feed in it.key && !it.value.lastError.isNullOrBlank() }?.value?.lastError
}

fun metaFails(meta: Map<String, MetaRow>, feed: String): Int {
    meta[feed]?.fails?.let { return it }
    return meta.entries.firstOrNull { feed in it.key && it.value.fails != null }?.value?.fails ?: 0
}

/** Never expose raw `last_error` text (URLError / SSL). */
fun feedStaleBanner(meta: Map<String, MetaRow>, feed: String, messageHe: String): String? =
    if (metaFails(meta, feed) >= 2) messageHe else null
