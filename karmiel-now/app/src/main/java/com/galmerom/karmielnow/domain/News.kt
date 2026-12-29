package com.galmerom.karmielnow.domain

import kotlinx.serialization.Serializable

const val NEWS_TTL_MS = 14L * 24 * 60 * 60 * 1000

@Serializable
data class SourceRef(
    val name: String = "",
    val url: String = "",
)

@Serializable
data class NewsItem(
    val id: String = "",
    val title: String = "",
    val url: String = "",
    val source: String = "",
    val sourceKind: String = "",
    val publishedAt: Long = 0L,
    val summary: String? = null,
    val summaryLine: String? = null,
    val category: String = "",
    val sources: List<SourceRef> = emptyList(),
    val expireAt: Long? = null,
    val fetchedAt: Long? = null,
    val firstSeenAt: Long? = null,
    val imageUrl: String? = null,
    val videoUrl: String? = null,
    val videoThumbUrl: String? = null,
    val embedUrl: String? = null,
    val mediaKind: String = "none",
    val imageOnly: Boolean = false,
    val alertKindHe: String? = null,
    val area: String? = null,
    val until: Long? = null,
    val showFrom: Long? = null,
    val kind: String = "",
)

fun parseNews(id: String, raw: Map<String, Any?>): NewsItem? {
    val title = asString(raw["title"]) ?: return null
    return NewsItem(
        id = id,
        title = title,
        url = asString(raw["url"]).orEmpty(),
        source = asString(raw["source"]).orEmpty(),
        sourceKind = asString(raw["source_kind"]).orEmpty(),
        publishedAt = epochMillis(raw["published_at"]) ?: 0L,
        summary = asString(raw["summary"])?.take(1500),
        summaryLine = asString(raw["summary_line"]),
        category = asString(raw["category"]).orEmpty(),
        sources = asMapList(raw["sources"]).map { source ->
            SourceRef(name = asString(source["name"]).orEmpty(), url = asString(source["url"]).orEmpty())
        },
        expireAt = epochMillis(raw["expire_at"]),
        fetchedAt = epochMillis(raw["fetched_at"]),
        firstSeenAt = epochMillis(raw["first_seen_at"]),
        imageUrl = asString(raw["image_url"]),
        videoUrl = asString(raw["video_url"]),
        videoThumbUrl = asString(raw["video_thumb_url"]),
        embedUrl = asString(raw["embed_url"]),
        mediaKind = asString(raw["media_kind"]) ?: "none",
        imageOnly = asBool(raw["image_only"]) == true,
        alertKindHe = asString(raw["alert_kind_he"]),
        area = asString(raw["area"]),
        until = epochMillis(raw["until"]),
        showFrom = epochMillis(raw["show_from"]),
        kind = asString(raw["kind"]).orEmpty(),
    )
}

fun parseAstronomy(id: String, raw: Map<String, Any?>): NewsItem? {
    val title = asString(raw["title_he"]) ?: return null
    return NewsItem(
        id = id,
        title = title,
        url = asString(raw["source_url"]).orEmpty(),
        source = "שמיים",
        publishedAt = epochMillis(raw["event_at"]) ?: 0L,
        summary = asString(raw["text_he"]),
        category = "general",
        expireAt = epochMillis(raw["expire_at"]),
        firstSeenAt = epochMillis(raw["first_seen_at"]),
        showFrom = epochMillis(raw["show_from"]),
        kind = "astro",
    )
}

fun mergeAstronomy(news: List<NewsItem>, astro: List<NewsItem>): List<NewsItem> {
    val seen = news.map { it.id }.toMutableSet()
    return news + astro.filter { seen.add(it.id) }
}

fun newsDisplayTitle(item: NewsItem): String = when {
    item.imageOnly && item.mediaKind == "video" -> "עדכון מטלגרם העירייה (סרטון)"
    item.imageOnly -> "עדכון מטלגרם העירייה (תמונה)"
    else -> item.title
}

fun isRailNews(item: NewsItem): Boolean = item.sourceKind == "rail" || item.category == "rail"

fun newsVisible(item: NewsItem, now: Long): Boolean {
    val showFrom = item.showFrom
    if (showFrom != null && now < showFrom) return false
    val expire = item.expireAt ?: (item.publishedAt + NEWS_TTL_MS)
    return expire >= now && item.title.isNotBlank()
}

fun newsForFeed(items: List<NewsItem>, now: Long): List<NewsItem> =
    items.filter { newsVisible(it, now) && !isRailNews(it) }.sortedByDescending { it.publishedAt }

fun railForFeed(items: List<NewsItem>, now: Long): List<NewsItem> =
    items.filter { newsVisible(it, now) && isRailNews(it) }.sortedByDescending { it.publishedAt }

/** Home news list, newest first, including the rail category. */
fun newsForHome(items: List<NewsItem>, now: Long): List<NewsItem> =
    items.filter { newsVisible(it, now) && publishedWithin(it.publishedAt, now) }.sortedByDescending { it.publishedAt }

private fun publishedWithin(at: Long, now: Long): Boolean = at <= 0L || now - at <= NEWS_TTL_MS

val NEWS_CATEGORIES = listOf(
    "all" to "הכל",
    "alerts" to "התרעות",
    "muni" to "עירייה",
    "projects" to "פרויקטים",
    "culture" to "תרבות",
    "crime" to "פלילים",
    "business" to "עסקים",
    "rail" to "רכבת",
    "general" to "כללי",
)

/** Chips shown on the news screen (not every backend category). */
val NEWS_CHIP_CATEGORIES = listOf(
    "all" to "הכל",
    "projects" to "פרויקטים",
)

const val NEWS_SUMMARY_COLLAPSE_LINES = 5

/**
 * Rendered-line limit for a news summary in the feed (item 3).
 *
 * Collapsing is decided by Compose layout (`hasVisualOverflow` at this many
 * rendered lines), never by counting `\n` characters: one long paragraph with
 * no line breaks still collapses to [NEWS_SUMMARY_COLLAPSE_LINES] visual lines.
 */
fun newsSummaryMaxLines(expanded: Boolean): Int =
    if (expanded) Int.MAX_VALUE else NEWS_SUMMARY_COLLAPSE_LINES

/**
 * Whether the «קרא עוד» / «הסתר טקסט» control is shown for [summary].
 *
 * [layoutOverflows] is the `hasVisualOverflow` reported by the collapsed text
 * layout. Once expanded the control must stay visible (as «הסתר טקסט») even
 * though the expanded layout no longer overflows. A missing or blank summary
 * never gets a control.
 */
fun newsSummaryHasControl(summary: String?, layoutOverflows: Boolean, expanded: Boolean): Boolean =
    !summary.isNullOrBlank() && (layoutOverflows || expanded)

/**
 * Legacy `\n`-counting helpers, still used by the watch answer UI
 * (`CollapsibleAnswer`). The news feed must not use them; see
 * [newsSummaryMaxLines] / [newsSummaryHasControl].
 */
fun newsSummaryLineCount(text: String): Int = text.lines().size

fun newsSummaryCollapsible(text: String, maxLines: Int = NEWS_SUMMARY_COLLAPSE_LINES): Boolean =
    newsSummaryLineCount(text) > maxLines

fun newsSummaryVisible(text: String, expanded: Boolean, maxLines: Int = NEWS_SUMMARY_COLLAPSE_LINES): String =
    if (expanded || !newsSummaryCollapsible(text, maxLines)) text else text.lines().take(maxLines).joinToString("\n")

fun filterNewsCategory(items: List<NewsItem>, category: String): List<NewsItem> = when (category) {
    "all" -> items
    "rail" -> items.filter { isRailNews(it) }
    else -> items.filter { it.category == category }
}

fun newsCategoryLabel(category: String): String =
    NEWS_CATEGORIES.firstOrNull { it.first == category }?.second ?: category

/** Every source on a merged story. Falls back to the single legacy source when `sources` is empty. */
fun newsLinks(item: NewsItem): List<SourceRef> {
    val listed = item.sources.filter { it.name.isNotBlank() || it.url.isNotBlank() }
    if (listed.isNotEmpty()) return listed
    if (item.source.isBlank() && item.url.isBlank()) return emptyList()
    return listOf(SourceRef(name = item.source, url = item.url))
}

/**
 * Fast news search (R3-5, APP_RULES 23), mirroring the events search: one
 * normalized lowercase string per item over title, summaries and source
 * names, indexed once when the news data changes. Queries never rebuild it.
 */
fun newsSearchText(item: NewsItem): String = normalizeEventSearchText(
    (listOf(item.title, item.summaryLine.orEmpty(), item.summary.orEmpty(), item.source) +
        item.sources.map { it.name }).joinToString(" "),
)

fun buildNewsSearchIndex(items: List<NewsItem>): Map<String, String> =
    items.associate { it.id to newsSearchText(it) }

/** News matching [query] against a prebuilt [index]; every word must appear. */
fun filterNewsBySearch(items: List<NewsItem>, index: Map<String, String>, query: String): List<NewsItem> {
    val words = normalizeEventSearchText(query).split(' ').filter { it.isNotEmpty() }
    if (words.isEmpty()) return items
    return items.filter { item ->
        val haystack = index[item.id] ?: newsSearchText(item)
        words.all { word -> haystack.contains(word) }
    }
}
