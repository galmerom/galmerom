package com.galmerom.karmielnow.domain

data class YardNeighborhood(
    val name: String,
    val dayHe: String,
    val hours: String,
    val streets: List<String>,
)

data class YardSite(
    val name: String = "",
    val address: String = "",
    val hoursHe: String = "",
)

data class YardWaste(
    val neighborhoods: List<YardNeighborhood> = emptyList(),
    val rules: List<String> = emptyList(),
    val site: YardSite = YardSite(),
    val phone: String = "",
)

data class TeremPlace(
    val name: String = "",
    val subtitle: String = "",
    val address: String = "",
    val phone: String = "",
    val hours: Map<String, List<TimeRange>> = emptyMap(),
    val mapsUrl: String = "",
    val noteHe: String = "",
)

data class PharmacyInfo(
    val noteHe: String = "",
    val mohUrl: String = "",
)

fun parseYardWaste(raw: Map<String, Any?>?): YardWaste? {
    if (raw == null) return null
    val site = raw["site"] as? Map<*, *>
    return YardWaste(
        neighborhoods = asMapList(raw["neighborhoods"]).map { row ->
            YardNeighborhood(
                name = asString(row["name"]).orEmpty(),
                dayHe = asString(row["day_he"]).orEmpty(),
                hours = asString(row["hours"]).orEmpty(),
                streets = asStringList(row["streets"]),
            )
        },
        rules = asStringList(raw["rules_he"]),
        site = YardSite(
            name = asString(site?.get("name")).orEmpty(),
            address = asString(site?.get("address")).orEmpty(),
            hoursHe = asString(site?.get("hours_he")).orEmpty(),
        ),
        phone = asString(raw["phone"]).orEmpty(),
    )
}

fun parseTerem(raw: Map<String, Any?>?): TeremPlace? {
    if (raw == null) return null
    val name = asString(raw["name"]) ?: return null
    return TeremPlace(
        name = name,
        subtitle = asString(raw["subtitle"]).orEmpty(),
        address = asString(raw["address"]).orEmpty(),
        phone = asString(raw["phone"]).orEmpty(),
        hours = parseWeeklyHours(raw["hours"]),
        mapsUrl = asString(raw["maps_url"]).orEmpty(),
        noteHe = asString(raw["note_he"]).orEmpty(),
    )
}

fun findStreet(waste: YardWaste, query: String): YardNeighborhood? {
    val needle = query.trim()
    if (needle.isEmpty()) return null
    return waste.neighborhoods.firstOrNull { area -> area.streets.any { it.contains(needle) } }
}
