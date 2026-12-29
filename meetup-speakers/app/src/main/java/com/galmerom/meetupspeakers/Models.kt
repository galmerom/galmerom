package com.galmerom.meetupspeakers

/** Data model for «מרצים למיטאפים» v1.0.0. Field names follow FIRESTORE_SCHEMA.md exactly. */

object Domains {
    val ALL: List<String> = listOf("הייטק", "AI", "מוצר", "יזמות", "סייבר")
}

enum class Relevance(val stored: String, val hebrew: String) {
    INTERESTING("interesting", "מעניין"),
    IRRELEVANT("irrelevant", "לא רלוונטי"),
    NONE("none", "לא סומן");

    companion object {
        fun fromStored(value: String?): Relevance =
            entries.firstOrNull { it.stored == value } ?: NONE
    }
}

enum class OutreachStatus(val stored: String, val hebrew: String) {
    NOT_CONTACTED("not_contacted", "טרם פניתי"),
    CONTACTED("contacted", "פניתי"),
    AGREED("agreed", "הסכים"),
    DECLINED("declined", "סירב"),
    SPOKE_HERE("spoke_here", "הרצה אצלנו");

    companion object {
        fun fromStored(value: String?): OutreachStatus =
            entries.firstOrNull { it.stored == value } ?: NOT_CONTACTED
    }
}

data class Talk(
    val eventId: String = "",
    val communityId: String = "",
    val source: String = "",
    val date: String = "", // YYYY-MM-DD
    val eventTitle: String = "",
    val talkTitle: String = "",
    val summary: String = "",
    val group: String = "",
    val url: String = "",
    val locationBucket: String = "", // north / haifa / rest / abroad / online_or_unspecified
    val city: String = "",
    val eventKind: String = "",
    val company: String = "",
    val role: String = "",
    val domains: List<String> = emptyList(),
) {
    val displayTitle: String get() = talkTitle.ifBlank { eventTitle }
}

data class Speaker(
    val id: String,
    val name: String = "",
    val nameHe: String = "",
    val aliases: List<String> = emptyList(),
    val headline: String = "",
    val title: String = "",
    val company: String = "",
    val shortBio: String = "",
    val domains: List<String> = emptyList(),
    val subcategories: List<String> = emptyList(),
    val isCyber: Boolean = false,
    val linkedinUrl: String = "",
    val photoUrl: String = "",
    val photoStoragePath: String = "",
    val city: String = "",
    val residenceLocationText: String = "",
    val residenceRegion: String = "unknown", // north / rest / abroad / unknown
    val livesInNorth: Boolean = false, // Afula-Haifa line and north, including Yokneam
    val spokeInNorth: Boolean = false, // Krayot line and north only, not Haifa
    val spokeInHaifa: Boolean = false,
    val talks: List<Talk> = emptyList(),
    val talkCount: Int = 0, // meetups in the last two years (green circle)
    val physicalTalksInIsrael: Int = 0,
    val lastTalkDate: String = "",
    val recentlyActive: Boolean = false,
    val sources: List<String> = emptyList(),
    val linkedinEnriched: Boolean = false,
    val enrichmentStatus: String = "",
    val addedAtMillis: Long? = null,
    val updatedAtMillis: Long? = null,
    // User fields (the only fields the app writes):
    val sharonRating: Int? = null, // 1..5 or null
    val relevance: Relevance = Relevance.NONE,
    val outreachStatus: OutreachStatus = OutreachStatus.NOT_CONTACTED,
    val contactNotes: String = "",
    val notes: String = "",
    val cityManual: String? = null,
    val deleted: Boolean = false,
    val deletedAtMillis: Long? = null,
    val userUpdatedAtMillis: Long? = null,
    val customCategoryIds: List<String> = emptyList(),
) {
    /** Residence city to show, or null when unknown (then nothing is shown). */
    val displayCity: String?
        get() = cityManual?.trim()?.takeIf { it.isNotEmpty() }
            ?: city.trim().takeIf { it.isNotEmpty() }

    val companyTitle: String
        get() = listOf(company.trim(), title.trim()).filter { it.isNotEmpty() }.joinToString(" · ")

    val recentTalk: Talk?
        get() = talks.filter { it.displayTitle.isNotBlank() }.maxByOrNull { it.date }
}

data class Community(
    val id: String,
    val name: String = "",
    val url: String = "",
    val source: String = "", // Meetup / Luma
    val slug: String = "",
    val region: String = "", // צפון / חיפה / מרכז ותל אביב / ירושלים / דרום / אונליין
    val city: String = "",
    val cities: List<String> = emptyList(),
    val topics: List<String> = emptyList(),
    val eventsCount: Int = 0,
    val speakersCount: Int? = null,
    val members: Int? = null,
    val updatedAtMillis: Long? = null,
) {
    val locationText: String
        get() = cities.filter { it.isNotBlank() }.joinToString(", ")
            .ifBlank { city }
            .ifBlank { region }
}

data class CommunityEvent(
    val id: String,
    val title: String = "",
    val date: String = "", // YYYY-MM-DD
    val city: String = "",
    val locationBucket: String = "",
    val url: String = "",
    val speakerIds: List<String> = emptyList(),
    val speakerNames: List<String> = emptyList(),
)

data class MetaState(
    val lastWeeklyUpdateAtMillis: Long? = null,
    val lastWeeklyUpdateStatus: String = "",
    val speakerCount: Int? = null,
    val communityCount: Int? = null,
    val newThisWeekCount: Int? = null,
)

data class Taxonomy(
    val domains: List<String> = Domains.ALL,
    val subcategoriesByDomain: Map<String, List<String>> = emptyMap(),
) {
    val isEmpty: Boolean get() = subcategoriesByDomain.values.all { it.isEmpty() }
}

/** Dynamic blocklist, stored only in Firestore. Never hard-code names here. */
data class Blocklist(
    val linkedinUrls: Set<String> = emptySet(), // normalized
    val normalizedNames: Set<String> = emptySet(),
) {
    val isEmpty: Boolean get() = linkedinUrls.isEmpty() && normalizedNames.isEmpty()
}

data class PendingSpeaker(
    val linkedinUrl: String,
    val domains: List<String> = emptyList(),
    val subcategories: List<String> = emptyList(),
    val note: String = "",
    val status: String = "pending",
)

/** מגורים filter. ALL_COUNTRY is the default: Israel + unknown. */
/** מגורים filter (1.1.2): only «הכל» (Israel + unknown, abroad hidden) and «צפון הארץ». */
enum class ResidenceFilter(val hebrew: String) {
    ALL_COUNTRY("הכל"),
    NORTH("צפון הארץ"),
}

/** הרצה filter (where the speaker gave talks). NORTH = Krayot line and north, not Haifa. */
/** הרצה filter (where the speaker gave talks). NORTH = Krayot line and north, not Haifa.
 *  1.1.2: only «הכל» and «צפון הארץ». */
enum class TalkLocationFilter(val hebrew: String) {
    ALL_COUNTRY("הכל"),
    NORTH("צפון הארץ"),
}

enum class SpeakerSort(val hebrew: String) {
    SHARON_RATING("ציון שרון"),
    TALK_COUNT("מספר מיטאפים"),
    RECENT_TALK("הרצאה אחרונה"),
    NAME("שם"),
}

data class SpeakerFilters(
    val domain: String? = null, // null = הכל
    val subcategory: String? = null, // null = הכל
    val customCategoryId: String? = null, // null = no custom-category filter
    val residence: ResidenceFilter = ResidenceFilter.ALL_COUNTRY,
    val talkLocation: TalkLocationFilter = TalkLocationFilter.ALL_COUNTRY,
    val outreach: OutreachStatus? = null, // null = הכל
)

enum class KeywordMode(val hebrew: String) {
    ANY("לפחות אחת"),
    ALL("כל המילים"),
}

data class KeywordState(
    val text: String = "",
    val mode: KeywordMode = KeywordMode.ANY,
) {
    val keywords: List<String> get() = parseKeywords(text)

    /** Removing one chip keeps the other keywords and the mode. */
    fun remove(keyword: String): KeywordState =
        copy(text = keywords.filterNot { it.equals(keyword, ignoreCase = true) }.joinToString(", "))

    /** «נקה» clears all keywords; the other filters live outside this state and stay. */
    fun clear(): KeywordState = copy(text = "")
}

data class KeywordMatch(
    val keyword: String,
    val matchedTerm: String,
) {
    /** e.g. "ענן (Cloud)" when the match came through the equivalent term. */
    val label: String
        get() = if (matchedTerm.equals(keyword, ignoreCase = true)) keyword
        else keyword + " (" + matchedTerm + ")"
}

data class SpeakerSearchResult(
    val speaker: Speaker,
    val matches: List<KeywordMatch> = emptyList(),
)

enum class CommunitySort(val hebrew: String) {
    EVENTS("מספר אירועים"),
    NAME("שם"),
}

data class CommunityFilters(
    val search: String = "",
    val region: String? = null, // null = הכל
    val topic: String? = null, // null = הכל
    val source: String? = null, // null = הכל
    val sort: CommunitySort = CommunitySort.EVENTS,
) {
    companion object {
        val REGIONS: List<String> = listOf("צפון", "חיפה", "מרכז ותל אביב", "ירושלים", "דרום", "אונליין")
        val SOURCES: List<String> = listOf("Meetup", "Luma")
    }
}


/** User-added category, stored in meetup_speakers_meta/custom_categories. */
data class CustomCategory(
    val id: String,
    val name: String = "",
    val createdAtMillis: Long? = null,
)

/** Named speaker list, stored in meetup_speaker_lists/{listId}. */
data class NamedSpeakerList(
    val id: String,
    val name: String = "",
    val speakerIds: List<String> = emptyList(),
    val createdAtMillis: Long? = null,
    val updatedAtMillis: Long? = null,
)
