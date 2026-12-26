package com.galmerom.meetupspeakers

/**
 * Pure domain logic: filtering, keyword search, sorting, hidden-speaker rules,
 * quick-add URL handling and community filtering. No Android or Firebase types,
 * so every rule here is unit-testable on the JVM.
 *
 * No Regex is used in this file on purpose: URL extraction and name
 * normalization are plain string work, which cannot trip Android's ICU regex
 * engine (see AndroidIcuRegexSafetyTest).
 */

// ---------------------------------------------------------------- names / URLs

/** Lowercase, letters/digits/spaces only, single spaces. Used for blocklist matching. */
fun normalizeName(raw: String): String {
    val sb = StringBuilder()
    var lastWasSpace = true
    for (ch in raw.trim().lowercase()) {
        when {
            ch.isLetterOrDigit() -> {
                sb.append(ch)
                lastWasSpace = false
            }
            ch.isWhitespace() || ch == '-' || ch == '_' -> {
                if (!lastWasSpace) {
                    sb.append(' ')
                    lastWasSpace = true
                }
            }
            else -> Unit // punctuation dropped
        }
    }
    return sb.toString().trim()
}

/**
 * Normalizes a LinkedIn profile URL to https://www.linkedin.com/in/<slug>,
 * or returns null when it is not a LinkedIn profile URL.
 */
fun normalizeLinkedinUrl(raw: String): String? {
    var text = raw.trim().trim('<', '>', '"', '\'', '(', ')', '[', ']')
    if (text.isEmpty()) return null
    // Drop trailing sentence punctuation that often sticks to a pasted link.
    while (text.isNotEmpty() && text.last() in ".,;:!?") text = text.dropLast(1)
    val schemeEnd = text.indexOf("://")
    if (schemeEnd >= 0) text = text.substring(schemeEnd + 3)
    val slash = text.indexOf('/')
    if (slash < 0) return null
    val host = text.substring(0, slash).lowercase().substringBefore(':')
    if (host != "linkedin.com" && !host.endsWith(".linkedin.com")) return null
    var path = text.substring(slash + 1)
    path = path.substringBefore('?').substringBefore('#')
    val parts = path.split('/').filter { it.isNotEmpty() }
    if (parts.size < 2 || parts[0].lowercase() != "in") return null
    val slug = parts[1].trim().lowercase()
    if (slug.isEmpty() || slug.any { it.isWhitespace() }) return null
    return "https://www.linkedin.com/in/" + slug
}

fun isLinkedinProfileUrl(raw: String): Boolean = normalizeLinkedinUrl(raw) != null

/** Extracts the first LinkedIn profile URL from shared/pasted text, normalized. */
fun extractLinkedinUrl(text: String?): String? {
    if (text.isNullOrBlank()) return null
    val lower = text.lowercase()
    var from = 0
    while (true) {
        val idx = lower.indexOf("linkedin.com", from)
        if (idx < 0) return null
        var start = idx
        while (start > 0 && !text[start - 1].isWhitespace() && text[start - 1] !in "<>\"'(") start--
        var end = idx
        while (end < text.length && !text[end].isWhitespace() && text[end] !in "<>\"')") end++
        val candidate = text.substring(start, end)
        normalizeLinkedinUrl(candidate)?.let { return it }
        from = idx + "linkedin.com".length
    }
}

// ---------------------------------------------------------------- hidden speakers

fun isBlocked(speaker: Speaker, blocklist: Blocklist): Boolean {
    if (blocklist.isEmpty) return false
    val url = normalizeLinkedinUrl(speaker.linkedinUrl)
    if (url != null && url in blocklist.linkedinUrls) return true
    val names = listOf(speaker.name, speaker.nameHe) + speaker.aliases
    return names.any { it.isNotBlank() && normalizeName(it) in blocklist.normalizedNames }
}

/** Deleted or blocklisted speakers are hidden everywhere, including search and chips. */
fun isVisible(speaker: Speaker, blocklist: Blocklist): Boolean =
    !speaker.deleted && !isBlocked(speaker, blocklist)

fun visibleSpeakers(speakers: List<Speaker>, blocklist: Blocklist): List<Speaker> =
    speakers.filter { isVisible(it, blocklist) }

// ---------------------------------------------------------------- filters

fun matchesResidence(speaker: Speaker, filter: ResidenceFilter): Boolean = when (filter) {
    // Default «כל הארץ»: Israel + unknown (abroad excluded).
    ResidenceFilter.ALL_COUNTRY -> speaker.residenceRegion != "abroad"
    ResidenceFilter.NORTH -> speaker.livesInNorth
    ResidenceFilter.REST -> speaker.residenceRegion == "rest"
    ResidenceFilter.ABROAD -> speaker.residenceRegion == "abroad"
    ResidenceFilter.UNKNOWN -> speaker.residenceRegion.isBlank() || speaker.residenceRegion == "unknown"
}

fun matchesTalkLocation(speaker: Speaker, filter: TalkLocationFilter): Boolean = when (filter) {
    TalkLocationFilter.ALL_COUNTRY -> true
    // Krayot line and north only; Haifa itself does not count (stored boolean).
    TalkLocationFilter.NORTH -> speaker.spokeInNorth
    TalkLocationFilter.REST ->
        speaker.talks.any { it.locationBucket == "rest" || it.locationBucket == "haifa" } ||
            (speaker.talks.isEmpty() && speaker.physicalTalksInIsrael > 0 && !speaker.spokeInNorth)
}

fun matchesFilters(speaker: Speaker, filters: SpeakerFilters): Boolean {
    if (filters.domain != null && filters.domain !in speaker.domains) return false
    if (filters.subcategory != null && filters.subcategory !in speaker.subcategories) return false
    if (!matchesResidence(speaker, filters.residence)) return false
    if (!matchesTalkLocation(speaker, filters.talkLocation)) return false
    if (filters.outreach != null && speaker.outreachStatus != filters.outreach) return false
    return true
}

/**
 * Subcategory options for the selected domain. From the taxonomy document when
 * present; otherwise distinct subcategory values from the speakers.
 */
fun subcategoryOptions(
    taxonomy: Taxonomy,
    domain: String?,
    speakers: List<Speaker>,
): List<String> {
    if (!taxonomy.isEmpty) {
        return if (domain == null) {
            taxonomy.subcategoriesByDomain.values.flatten().distinct()
        } else {
            taxonomy.subcategoriesByDomain[domain].orEmpty()
        }
    }
    val pool = if (domain == null) speakers else speakers.filter { domain in it.domains }
    return pool.flatMap { it.subcategories }.distinct().sorted()
}

/** Changing the domain resets the subcategory when it does not belong to the new domain. */
fun SpeakerFilters.withDomain(
    newDomain: String?,
    taxonomy: Taxonomy,
    speakers: List<Speaker>,
): SpeakerFilters {
    val options = subcategoryOptions(taxonomy, newDomain, speakers)
    return copy(
        domain = newDomain,
        subcategory = subcategory?.takeIf { it in options },
    )
}

// ---------------------------------------------------------------- keyword search

/** Splits on a regular comma or an Arabic/Hebrew comma; trims; drops empty/duplicates. */
fun parseKeywords(input: String): List<String> {
    val seen = mutableSetOf<String>()
    val out = mutableListOf<String>()
    for (part in input.split(',', '،')) {
        val keyword = part.trim()
        if (keyword.isEmpty()) continue
        if (seen.add(keyword.lowercase())) out += keyword
    }
    return out
}

/** Built-in Hebrew <-> English equivalents; merged with the Firestore dictionary. */
val DEFAULT_SYNONYM_GROUPS: List<List<String>> = listOf(
    listOf("סייבר", "Cyber", "Cybersecurity", "אבטחת מידע"),
    listOf("ענן", "Cloud"),
    listOf("CISO", "Chief Information Security Officer"),
    listOf("בינה מלאכותית", "AI"),
    listOf("אבטחה", "Security"),
    listOf("מוצר", "Product"),
    listOf("יזמות", "Entrepreneurship", "Startup"),
    listOf("נתונים", "Data"),
    listOf("סוכנים", "Agents", "Agentic"),
)

/** Merges synonym groups that share a term (case-insensitive). */
fun mergeSynonymGroups(groups: List<List<String>>): List<List<String>> {
    val merged = mutableListOf<MutableList<String>>()
    for (group in groups) {
        val terms = group.map { it.trim() }.filter { it.isNotEmpty() }
        if (terms.isEmpty()) continue
        val existing = merged.firstOrNull { current ->
            current.any { a -> terms.any { b -> a.equals(b, ignoreCase = true) } }
        }
        if (existing == null) {
            merged += terms.distinctBy { it.lowercase() }.toMutableList()
        } else {
            for (term in terms) {
                if (existing.none { it.equals(term, ignoreCase = true) }) existing += term
            }
        }
    }
    return merged.map { it.toList() }
}

fun synonymGroupsWithRemote(remote: List<List<String>>): List<List<String>> =
    mergeSynonymGroups(DEFAULT_SYNONYM_GROUPS + remote)

/** The keyword itself plus every equivalent term from its group. */
fun equivalentsFor(keyword: String, groups: List<List<String>>): List<String> {
    val group = groups.firstOrNull { g -> g.any { it.equals(keyword, ignoreCase = true) } }
        ?: return listOf(keyword)
    // The typed keyword first, so an exact match is preferred in the label.
    return listOf(keyword) + group.filterNot { it.equals(keyword, ignoreCase = true) }
}

fun searchableFields(speaker: Speaker): List<String> {
    val fields = mutableListOf(
        speaker.name, speaker.nameHe, speaker.title, speaker.headline,
        speaker.company, speaker.shortBio,
    )
    fields += speaker.aliases
    fields += speaker.domains
    fields += speaker.subcategories
    for (talk in speaker.talks) {
        fields += talk.talkTitle
        fields += talk.eventTitle
        fields += talk.summary
    }
    return fields.filter { it.isNotBlank() }
}

/** Substring match, case-insensitive for English, through equivalents too. */
fun matchKeyword(speaker: Speaker, keyword: String, groups: List<List<String>>): KeywordMatch? {
    val fields = searchableFields(speaker)
    for (term in equivalentsFor(keyword, groups)) {
        if (fields.any { it.contains(term, ignoreCase = true) }) {
            return KeywordMatch(keyword = keyword, matchedTerm = term)
        }
    }
    return null
}

fun searchSpeakers(
    speakers: List<Speaker>,
    keywords: List<String>,
    mode: KeywordMode,
    groups: List<List<String>>,
): List<SpeakerSearchResult> {
    if (keywords.isEmpty()) return speakers.map { SpeakerSearchResult(it) }
    val out = mutableListOf<SpeakerSearchResult>()
    for (speaker in speakers) {
        val matches = keywords.mapNotNull { matchKeyword(speaker, it, groups) }
        val ok = when (mode) {
            KeywordMode.ANY -> matches.isNotEmpty()
            KeywordMode.ALL -> matches.size == keywords.size
        }
        if (ok) out += SpeakerSearchResult(speaker, matches)
    }
    return out
}

/** Simple substring search inside an already-filtered list («חיפוש ברשימה הזו»). */
fun searchInList(speakers: List<Speaker>, query: String): List<Speaker> {
    val q = query.trim()
    if (q.isEmpty()) return speakers
    return speakers.filter { speaker ->
        searchableFields(speaker).any { it.contains(q, ignoreCase = true) } ||
            (speaker.displayCity?.contains(q, ignoreCase = true) == true)
    }
}

/** Case-insensitive highlight ranges of [terms] inside [text], merged and sorted. */
fun highlightRanges(text: String, terms: List<String>): List<IntRange> {
    if (text.isEmpty()) return emptyList()
    val ranges = mutableListOf<IntRange>()
    for (term in terms.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }) {
        var from = 0
        while (from < text.length) {
            val idx = text.indexOf(term, from, ignoreCase = true)
            if (idx < 0) break
            ranges += idx until (idx + term.length)
            from = idx + term.length
        }
    }
    if (ranges.isEmpty()) return emptyList()
    val sorted = ranges.sortedBy { it.first }
    val merged = mutableListOf<IntRange>()
    for (range in sorted) {
        val last = merged.lastOrNull()
        if (last != null && range.first <= last.last + 1) {
            merged[merged.lastIndex] = last.first..maxOf(last.last, range.last)
        } else {
            merged += range
        }
    }
    return merged
}

// ---------------------------------------------------------------- sorting

/**
 * Default order: Sharon's rating first (high to low, unrated counts as 0 and
 * comes last), then talk count (meetups, high to low) as the secondary sort,
 * then the automatic tie-breakers — spoke-in-north bonus, recently-active
 * bonus, name. The automatic ordering is used only for sorting and is never
 * displayed.
 */
val defaultSpeakerComparator: Comparator<Speaker> =
    compareByDescending<Speaker> { it.sharonRating ?: 0 }
        .thenByDescending { it.talkCount }
        .thenByDescending { it.spokeInNorth }
        .thenByDescending { it.recentlyActive }
        .thenBy { it.name.lowercase() }

fun sortSpeakers(speakers: List<Speaker>, sort: SpeakerSort): List<Speaker> = when (sort) {
    SpeakerSort.SHARON_RATING -> speakers.sortedWith(defaultSpeakerComparator)
    SpeakerSort.TALK_COUNT -> speakers.sortedWith(
        compareByDescending<Speaker> { it.talkCount }
            .thenByDescending { it.spokeInNorth }
            .thenByDescending { it.recentlyActive }
            .thenBy { it.name.lowercase() },
    )
    SpeakerSort.RECENT_TALK -> speakers.sortedWith(
        compareByDescending<Speaker> { it.lastTalkDate }
            .thenByDescending { it.talkCount }
            .thenBy { it.name.lowercase() },
    )
    SpeakerSort.NAME -> speakers.sortedBy { it.name.lowercase() }
}

/**
 * The full main-list query: hidden speakers out, «לא רלוונטי» out, filters AND
 * keyword search, then sorting. [includeIrrelevant] is only for tests/other lists.
 */
fun applySpeakerQuery(
    speakers: List<Speaker>,
    blocklist: Blocklist,
    filters: SpeakerFilters,
    keywordState: KeywordState,
    synonymGroups: List<List<String>>,
    sort: SpeakerSort = SpeakerSort.SHARON_RATING,
    includeIrrelevant: Boolean = false,
): List<SpeakerSearchResult> {
    val pool = visibleSpeakers(speakers, blocklist)
        .filter { includeIrrelevant || it.relevance != Relevance.IRRELEVANT }
        .filter { matchesFilters(it, filters) }
    val results = searchSpeakers(pool, keywordState.keywords, keywordState.mode, synonymGroups)
    val order = sortSpeakers(results.map { it.speaker }, sort).map { it.id }
    val rank = order.withIndex().associate { (index, id) -> id to index }
    return results.sortedBy { rank[it.speaker.id] ?: Int.MAX_VALUE }
}

// ---------------------------------------------------------------- display rules

const val NEW_THIS_WEEK_MILLIS: Long = 7L * 24 * 60 * 60 * 1000

fun isNewThisWeek(addedAtMillis: Long?, nowMillis: Long): Boolean {
    if (addedAtMillis == null) return false
    val age = nowMillis - addedAtMillis
    return age in 0..NEW_THIS_WEEK_MILLIS
}

/** North badges are shown only when true; the two definitions are independent. */
fun northBadges(speaker: Speaker): List<String> = buildList {
    if (speaker.livesInNorth) add("גר בצפון")
    if (speaker.spokeInNorth) add("הרצה בצפון")
}

/** The green circle always shows talkCount (meetups in the last two years). */
fun greenCircleCount(speaker: Speaker): Int = speaker.talkCount.coerceAtLeast(0)

const val MEETUP_COUNT_TOOLTIP = "מספר מיטאפים בשנתיים האחרונות"

fun initials(name: String): String {
    val words = name.trim().split(' ', '\t').filter { it.isNotBlank() }
    if (words.isEmpty()) return "?"
    return words.take(2).joinToString("") { it.first().uppercase() }
}

/** Tapping the current star clears the rating; otherwise sets 1..5. */
fun toggledRating(current: Int?, tapped: Int): Int? {
    val value = tapped.coerceIn(1, 5)
    return if (current == value) null else value
}

/** Compact rating dropdown on the speaker card: index 0 clears, 1..5 set that rating. */
val RATING_DROPDOWN_OPTIONS: List<String> =
    listOf("ללא ציון", "1★", "2★", "3★", "4★", "5★")

fun ratingForDropdownIndex(index: Int): Int? = if (index in 1..5) index else null

/** Short value shown on the closed rating dropdown, so the compact row fits one line. */
fun ratingDropdownValueText(rating: Int?): String =
    if (rating != null && rating in 1..5) rating.toString() + "★" else "ללא"

/**
 * The «תקציר» card is hidden when there is no summary, and also when the
 * summary repeats the headline (same text after trim, ignoring case), so the
 * same sentence never appears twice on the speaker card.
 */
fun showSummaryCard(headline: String, shortBio: String): Boolean {
    val summary = shortBio.trim()
    if (summary.isEmpty()) return false
    return !summary.equals(headline.trim(), ignoreCase = true)
}

/**
 * «איפוס רלוונטיות»: clears both «מעניין» and «לא רלוונטי» for everyone.
 * Ratings, notes, contact notes, outreach status and deletions are untouched.
 */
fun resetRelevance(speakers: List<Speaker>): List<Speaker> =
    speakers.map { if (it.relevance == Relevance.NONE) it else it.copy(relevance = Relevance.NONE) }

fun talksNewestFirst(speaker: Speaker): List<Talk> =
    speaker.talks.sortedByDescending { it.date }

/** YYYY-MM-DD -> DD.MM.YYYY for display; anything else is returned as-is. */
fun formatDateDisplay(isoDate: String): String {
    val parts = isoDate.trim().split('-')
    if (parts.size != 3 || parts[0].length != 4) return isoDate
    return parts[2].padStart(2, '0') + "." + parts[1].padStart(2, '0') + "." + parts[0]
}

// ---------------------------------------------------------------- quick add

enum class QuickAddDecision {
    INVALID_URL,
    BLOCKED,
    OPEN_EXISTING,
    DELETED_BEFORE,
    CREATE_PENDING,
}

data class QuickAddOutcome(
    val decision: QuickAddDecision,
    val normalizedUrl: String? = null,
    val existing: Speaker? = null,
)

/**
 * Quick-add decision for a pasted/shared link. A blocklisted link is never
 * added; an existing speaker is opened; a deleted speaker is not restored.
 */
fun decideQuickAdd(
    rawText: String,
    speakers: List<Speaker>,
    blocklist: Blocklist,
): QuickAddOutcome {
    val url = extractLinkedinUrl(rawText) ?: normalizeLinkedinUrl(rawText)
        ?: return QuickAddOutcome(QuickAddDecision.INVALID_URL)
    if (url in blocklist.linkedinUrls) {
        return QuickAddOutcome(QuickAddDecision.BLOCKED, normalizedUrl = url)
    }
    val existing = speakers.firstOrNull { normalizeLinkedinUrl(it.linkedinUrl) == url }
    if (existing != null) {
        if (isBlocked(existing, blocklist)) {
            return QuickAddOutcome(QuickAddDecision.BLOCKED, normalizedUrl = url)
        }
        return if (existing.deleted) {
            QuickAddOutcome(QuickAddDecision.DELETED_BEFORE, normalizedUrl = url, existing = existing)
        } else {
            QuickAddOutcome(QuickAddDecision.OPEN_EXISTING, normalizedUrl = url, existing = existing)
        }
    }
    return QuickAddOutcome(QuickAddDecision.CREATE_PENDING, normalizedUrl = url)
}

// ---------------------------------------------------------------- communities

fun filterCommunities(communities: List<Community>, filters: CommunityFilters): List<Community> {
    val q = filters.search.trim()
    val pool = communities.filter { community ->
        if (filters.region != null && community.region != filters.region) return@filter false
        if (filters.topic != null && filters.topic !in community.topics) return@filter false
        if (filters.source != null && !community.source.equals(filters.source, ignoreCase = true)) {
            return@filter false
        }
        if (q.isNotEmpty()) {
            val haystacks = listOf(community.name, community.city, community.region) +
                community.cities + community.topics
            if (haystacks.none { it.contains(q, ignoreCase = true) }) return@filter false
        }
        true
    }
    return when (filters.sort) {
        CommunitySort.EVENTS -> pool.sortedWith(
            compareByDescending<Community> { it.eventsCount }.thenBy { it.name.lowercase() },
        )
        CommunitySort.NAME -> pool.sortedBy { it.name.lowercase() }
    }
}

fun eventsNewestFirst(events: List<CommunityEvent>): List<CommunityEvent> =
    events.sortedByDescending { it.date }

/**
 * Speaker chips for a community event: only known, visible speakers.
 * Deleted/blocklisted speakers never appear as chips.
 */
fun eventSpeakers(
    event: CommunityEvent,
    speakersById: Map<String, Speaker>,
    blocklist: Blocklist,
): List<Speaker> = event.speakerIds
    .mapNotNull { speakersById[it] }
    .filter { isVisible(it, blocklist) }
    .distinctBy { it.id }
