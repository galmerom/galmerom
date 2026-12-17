package com.galmerom.karmielnow.domain

const val YNET_TOPIC = "ynet_karmiel"

data class YnetNotice(
    val count: Int,
    val ids: List<String>,
    val url: String,
    val title: String,
    val text: String,
)

data class YnetArticle(
    val id: String,
    val title: String,
    val text: String,
    val url: String,
)

fun ynetNotice(data: Map<String, String>): YnetNotice? {
    if (data["type"] != "ynet") return null
    val ids = data["ids"].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
    val count = data["count"]?.toIntOrNull() ?: ids.size
    return YnetNotice(
        count = count.coerceAtLeast(if (ids.isEmpty()) 1 else ids.size),
        ids = ids,
        url = data["url"].orEmpty(),
        title = data["title"].orEmpty(),
        text = data["text"].orEmpty(),
    )
}

fun parseYnetArticle(id: String, raw: Map<String, Any?>): YnetArticle = YnetArticle(
    id = id,
    title = asString(raw["title"]).orEmpty(),
    text = asString(raw["text"]) ?: asString(raw["summary"]).orEmpty(),
    url = asString(raw["url"]).orEmpty(),
)
