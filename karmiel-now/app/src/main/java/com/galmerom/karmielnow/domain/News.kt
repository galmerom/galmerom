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
    val category: String = "",
    val sources: List<SourceRef> = emptyList(),
    val expireAt: Long? = null,
    val fetchedAt: Long? = null,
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
        summary = asString(raw["summary"])?.take(200),
        category = asString(raw["category"]).orEmpty(),
        sources = asMapList(raw["sources"]).map { source ->
            SourceRef(name = asString(source["name"]).orEmpty(), url = asString(source["url"]).orEmpty())
        },
        expireAt = epochMillis(raw["expire_at"]),
        fetchedAt = epochMillis(raw["fetched_at"]),
    )
}

fun isRailNews(item: NewsItem): Boolean = item.sourceKind == "rail" || item.category == "rail"

fun newsVisible(item: NewsItem, now: Long): Boolean {
    val expire = item.expireAt ?: (item.publishedAt + NEWS_TTL_MS)
    return expire >= now && item.title.isNotBlank()
}

fun newsForFeed(items: List<NewsItem>, now: Long): List<NewsItem> =
    items.filter { newsVisible(it, now) && !isRailNews(it) }.sortedBy { it.publishedAt }

fun railForFeed(items: List<NewsItem>, now: Long): List<NewsItem> =
    items.filter { newsVisible(it, now) && isRailNews(it) }.sortedBy { it.publishedAt }

val NEWS_CATEGORIES = listOf(
    "all" to "הכל",
    "muni" to "עירייה",
    "projects" to "פרויקטים",
    "culture" to "תרבות",
    "crime" to "פלילים",
    "business" to "עסקים",
    "general" to "כללי",
)

fun filterNewsCategory(items: List<NewsItem>, category: String): List<NewsItem> =
    if (category == "all") items else items.filter { it.category == category }

fun newsCategoryLabel(category: String): String =
    NEWS_CATEGORIES.firstOrNull { it.first == category }?.second ?: category
