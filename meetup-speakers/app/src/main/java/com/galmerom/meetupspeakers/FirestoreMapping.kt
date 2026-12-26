package com.galmerom.meetupspeakers

/**
 * Firestore document <-> model mapping (FIRESTORE_SCHEMA.md).
 *
 * Pure Map<String, Any?> conversions with no Firebase types: the repository
 * converts Timestamp values to epoch millis before calling these functions,
 * so the mapping is unit-testable on the JVM. A missing field reads as its
 * default. The app writes only the user fields (see [userFieldsMap]).
 */

private fun Map<String, Any?>.str(key: String): String = (this[key] as? String)?.trim().orEmpty()

private fun Map<String, Any?>.strOrNull(key: String): String? =
    (this[key] as? String)?.trim()?.takeIf { it.isNotEmpty() }

private fun Map<String, Any?>.bool(key: String): Boolean = this[key] as? Boolean ?: false

private fun Map<String, Any?>.int(key: String): Int = (this[key] as? Number)?.toInt() ?: 0

private fun Map<String, Any?>.intOrNull(key: String): Int? = (this[key] as? Number)?.toInt()

private fun Map<String, Any?>.millis(key: String): Long? = when (val value = this[key]) {
    is Number -> value.toLong()
    is String -> value.toLongOrNull()
    else -> null
}

private fun Map<String, Any?>.strList(key: String): List<String> =
    (this[key] as? List<*>)?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
        .orEmpty()

@Suppress("UNCHECKED_CAST")
private fun Map<String, Any?>.mapList(key: String): List<Map<String, Any?>> =
    (this[key] as? List<*>)?.mapNotNull { it as? Map<String, Any?> }.orEmpty()

/** sharonRating is valid only as a whole 1..5; anything else reads as null. */
fun validRating(raw: Int?): Int? = raw?.takeIf { it in 1..5 }

fun talkFromMap(map: Map<String, Any?>): Talk = Talk(
    eventId = map.str("eventId"),
    communityId = map.str("communityId"),
    source = map.str("source"),
    date = map.str("date"),
    eventTitle = map.str("eventTitle"),
    talkTitle = map.str("talkTitle"),
    summary = map.str("summary"),
    group = map.str("group"),
    url = map.str("url"),
    locationBucket = map.str("locationBucket"),
    city = map.str("city"),
    eventKind = map.str("eventKind"),
    company = map.str("company"),
    role = map.str("role"),
    domains = map.strList("domains"),
)

fun talkToMap(talk: Talk): Map<String, Any?> = linkedMapOf(
    "eventId" to talk.eventId,
    "communityId" to talk.communityId,
    "source" to talk.source,
    "date" to talk.date,
    "eventTitle" to talk.eventTitle,
    "talkTitle" to talk.talkTitle,
    "summary" to talk.summary,
    "group" to talk.group,
    "url" to talk.url,
    "locationBucket" to talk.locationBucket,
    "city" to talk.city,
    "eventKind" to talk.eventKind,
    "company" to talk.company,
    "role" to talk.role,
    "domains" to talk.domains,
)

fun speakerFromMap(id: String, map: Map<String, Any?>): Speaker = Speaker(
    id = id,
    name = map.str("name"),
    nameHe = map.str("nameHe"),
    aliases = map.strList("aliases"),
    headline = map.str("headline"),
    title = map.str("title"),
    company = map.str("company"),
    shortBio = map.str("shortBio"),
    domains = map.strList("domains"),
    subcategories = map.strList("subcategories"),
    isCyber = map.bool("isCyber"),
    linkedinUrl = map.str("linkedinUrl"),
    photoUrl = map.str("photoUrl"),
    photoStoragePath = map.str("photoStoragePath"),
    city = map.str("city"),
    residenceLocationText = map.str("residenceLocationText"),
    residenceRegion = map.str("residenceRegion").ifBlank { "unknown" },
    livesInNorth = map.bool("livesInNorth"),
    spokeInNorth = map.bool("spokeInNorth"),
    spokeInHaifa = map.bool("spokeInHaifa"),
    talks = map.mapList("talks").map { talkFromMap(it) },
    talkCount = map.int("talkCount"),
    physicalTalksInIsrael = map.int("physicalTalksInIsrael"),
    lastTalkDate = map.str("lastTalkDate"),
    recentlyActive = map.bool("recentlyActive"),
    sources = map.strList("sources"),
    linkedinEnriched = map.bool("linkedinEnriched"),
    enrichmentStatus = map.str("enrichmentStatus"),
    addedAtMillis = map.millis("addedAt"),
    updatedAtMillis = map.millis("updatedAt"),
    sharonRating = validRating(map.intOrNull("sharonRating")),
    relevance = Relevance.fromStored(map.strOrNull("relevance")),
    outreachStatus = OutreachStatus.fromStored(map.strOrNull("outreachStatus")),
    contactNotes = map.str("contactNotes"),
    notes = map.str("notes"),
    cityManual = map.strOrNull("cityManual"),
    deleted = map.bool("deleted"),
    deletedAtMillis = map.millis("deletedAt"),
    userUpdatedAtMillis = map.millis("userUpdatedAt"),
    customCategoryIds = map.strList("customCategoryIds"),
)

/** Full document map. Used by tests and the in-memory fake; the app itself writes user fields only. */
fun speakerToMap(speaker: Speaker): Map<String, Any?> = linkedMapOf(
    "name" to speaker.name,
    "nameHe" to speaker.nameHe,
    "aliases" to speaker.aliases,
    "headline" to speaker.headline,
    "title" to speaker.title,
    "company" to speaker.company,
    "shortBio" to speaker.shortBio,
    "domains" to speaker.domains,
    "subcategories" to speaker.subcategories,
    "isCyber" to speaker.isCyber,
    "linkedinUrl" to speaker.linkedinUrl,
    "photoUrl" to speaker.photoUrl,
    "photoStoragePath" to speaker.photoStoragePath,
    "city" to speaker.city,
    "residenceLocationText" to speaker.residenceLocationText,
    "residenceRegion" to speaker.residenceRegion,
    "livesInNorth" to speaker.livesInNorth,
    "spokeInNorth" to speaker.spokeInNorth,
    "spokeInHaifa" to speaker.spokeInHaifa,
    "talks" to speaker.talks.map { talkToMap(it) },
    "talkCount" to speaker.talkCount,
    "physicalTalksInIsrael" to speaker.physicalTalksInIsrael,
    "lastTalkDate" to speaker.lastTalkDate,
    "recentlyActive" to speaker.recentlyActive,
    "sources" to speaker.sources,
    "linkedinEnriched" to speaker.linkedinEnriched,
    "enrichmentStatus" to speaker.enrichmentStatus,
    "addedAt" to speaker.addedAtMillis,
    "updatedAt" to speaker.updatedAtMillis,
    "sharonRating" to validRating(speaker.sharonRating),
    "relevance" to speaker.relevance.stored,
    "outreachStatus" to speaker.outreachStatus.stored,
    "contactNotes" to speaker.contactNotes,
    "notes" to speaker.notes,
    "cityManual" to speaker.cityManual,
    "deleted" to speaker.deleted,
    "deletedAt" to speaker.deletedAtMillis,
    "userUpdatedAt" to speaker.userUpdatedAtMillis,
    "customCategoryIds" to speaker.customCategoryIds,
)

/** The only speaker fields the app may write (plus userUpdatedAt, added by the repository). */
val USER_FIELD_NAMES: Set<String> = setOf(
    "sharonRating", "relevance", "outreachStatus", "contactNotes", "notes",
    "cityManual", "deleted", "deletedAt", "userUpdatedAt", "customCategoryIds",
)

fun userFieldsMap(speaker: Speaker): Map<String, Any?> = linkedMapOf(
    "sharonRating" to validRating(speaker.sharonRating),
    "relevance" to speaker.relevance.stored,
    "outreachStatus" to speaker.outreachStatus.stored,
    "contactNotes" to speaker.contactNotes,
    "notes" to speaker.notes,
    "cityManual" to speaker.cityManual,
    "deleted" to speaker.deleted,
    "deletedAt" to speaker.deletedAtMillis,
    "customCategoryIds" to speaker.customCategoryIds,
)

/** Keeps only allowed user fields from an arbitrary update map. */
fun sanitizeUserFields(fields: Map<String, Any?>): Map<String, Any?> =
    fields.filterKeys { it in USER_FIELD_NAMES }

fun communityFromMap(id: String, map: Map<String, Any?>): Community = Community(
    id = id,
    name = map.str("name"),
    url = map.str("url"),
    source = map.str("source"),
    slug = map.str("slug"),
    region = map.str("region"),
    city = map.str("city"),
    cities = map.strList("cities"),
    topics = map.strList("topics"),
    eventsCount = map.int("eventsCount"),
    speakersCount = map.intOrNull("speakersCount"),
    members = map.intOrNull("members"),
    updatedAtMillis = map.millis("updatedAt"),
)

fun communityEventFromMap(id: String, map: Map<String, Any?>): CommunityEvent = CommunityEvent(
    id = id,
    title = map.str("title"),
    date = map.str("date"),
    city = map.str("city"),
    locationBucket = map.str("locationBucket"),
    url = map.str("url"),
    speakerIds = map.strList("speakerIds"),
    speakerNames = map.strList("speakerNames"),
)

fun metaStateFromMap(map: Map<String, Any?>?): MetaState {
    if (map == null) return MetaState()
    return MetaState(
        lastWeeklyUpdateAtMillis = map.millis("lastWeeklyUpdateAt"),
        lastWeeklyUpdateStatus = map.str("lastWeeklyUpdateStatus"),
        speakerCount = map.intOrNull("speakerCount"),
        communityCount = map.intOrNull("communityCount"),
        newThisWeekCount = map.intOrNull("newThisWeekCount"),
    )
}

@Suppress("UNCHECKED_CAST")
fun taxonomyFromMap(map: Map<String, Any?>?): Taxonomy {
    if (map == null) return Taxonomy()
    val domains = map.strList("domains").ifEmpty { Domains.ALL }
    val rawByDomain = map["subcategoriesByDomain"] as? Map<String, Any?> ?: emptyMap()
    val byDomain = rawByDomain.mapValues { (_, value) ->
        (value as? List<*>)?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .orEmpty()
    }
    return Taxonomy(domains = domains, subcategoriesByDomain = byDomain)
}

/** meetup_speakers_meta/keyword_synonyms: { groups: [[term, term, ...], ...] } */
fun synonymGroupsFromMap(map: Map<String, Any?>?): List<List<String>> {
    if (map == null) return emptyList()
    val groups = map["groups"] as? List<*> ?: return emptyList()
    return groups.mapNotNull { group ->
        (group as? List<*>)?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
            ?.takeIf { it.isNotEmpty() }
    }
}

/** Blocklist values are normalized on read, so matching is exact afterwards. */
fun blocklistFromMap(map: Map<String, Any?>?): Blocklist {
    if (map == null) return Blocklist()
    return Blocklist(
        linkedinUrls = map.strList("linkedinUrls")
            .mapNotNull { normalizeLinkedinUrl(it) }
            .toSet(),
        normalizedNames = map.strList("normalizedNames")
            .map { normalizeName(it) }
            .filter { it.isNotEmpty() }
            .toSet(),
    )
}

fun pendingToMap(pending: PendingSpeaker): Map<String, Any?> = linkedMapOf(
    "linkedinUrl" to (normalizeLinkedinUrl(pending.linkedinUrl) ?: pending.linkedinUrl),
    "domains" to pending.domains,
    "subcategories" to pending.subcategories,
    "note" to pending.note,
    "status" to "pending",
    "speakerId" to null,
)


/** meetup_speakers_meta/custom_categories: { categories: [{id, name, createdAt}], updatedAt } */
fun customCategoriesFromMap(map: Map<String, Any?>?): List<CustomCategory> {
    if (map == null) return emptyList()
    return map.mapList("categories").mapNotNull { entry ->
        val id = entry.str("id")
        val name = entry.str("name")
        if (id.isEmpty() || name.isEmpty()) {
            null
        } else {
            CustomCategory(id = id, name = name, createdAtMillis = entry.millis("createdAt"))
        }
    }
}

fun customCategoryToMap(category: CustomCategory): Map<String, Any?> = linkedMapOf(
    "id" to category.id,
    "name" to category.name,
    "createdAt" to category.createdAtMillis,
)

fun customCategoriesToMap(categories: List<CustomCategory>): Map<String, Any?> =
    linkedMapOf("categories" to categories.map { customCategoryToMap(it) })

/** meetup_speaker_lists/{listId}: { name, speakerIds, createdAt, updatedAt } */
fun namedSpeakerListFromMap(id: String, map: Map<String, Any?>?): NamedSpeakerList =
    NamedSpeakerList(
        id = id,
        name = map?.str("name").orEmpty(),
        speakerIds = map?.strList("speakerIds").orEmpty(),
        createdAtMillis = map?.millis("createdAt"),
        updatedAtMillis = map?.millis("updatedAt"),
    )

fun namedSpeakerListToMap(list: NamedSpeakerList): Map<String, Any?> = linkedMapOf(
    "name" to list.name,
    "speakerIds" to list.speakerIds,
    "createdAt" to list.createdAtMillis,
    "updatedAt" to list.updatedAtMillis,
)
