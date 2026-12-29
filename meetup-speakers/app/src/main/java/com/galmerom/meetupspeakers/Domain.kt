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
    // Default «הכל»: Israel + unknown (abroad excluded).
    ResidenceFilter.ALL_COUNTRY -> speaker.residenceRegion != "abroad"
    ResidenceFilter.NORTH -> speaker.livesInNorth
}

fun matchesTalkLocation(speaker: Speaker, filter: TalkLocationFilter): Boolean = when (filter) {
    TalkLocationFilter.ALL_COUNTRY -> true
    // Krayot line and north only; Haifa itself does not count (stored boolean).
    TalkLocationFilter.NORTH -> speaker.spokeInNorth
}

fun matchesFilters(speaker: Speaker, filters: SpeakerFilters): Boolean {
    if (filters.customCategoryId != null &&
        filters.customCategoryId !in speaker.customCategoryIds
    ) return false
    if (filters.domain != null && filters.domain !in speaker.domains) return false
    // A custom category has no subcategories; a stale subcategory must not hide it.
    if (filters.customCategoryId == null && filters.subcategory != null &&
        filters.subcategory !in speaker.subcategories
    ) return false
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
        customCategoryId = null,
    )
}

/** Choosing a custom category clears the built-in domain and subcategory. */
fun SpeakerFilters.withCustomCategory(categoryId: String?): SpeakerFilters =
    copy(domain = null, subcategory = null, customCategoryId = categoryId)

/** True when «איפוס מסננים» should be shown. */
fun hasActiveFiltersOrSearch(filters: SpeakerFilters, keywordState: KeywordState): Boolean =
    filters != SpeakerFilters() || keywordState.text.isNotBlank()

/** Names of the speaker's custom categories that still exist. */
fun customCategoryNamesFor(
    speaker: Speaker,
    customCategories: List<CustomCategory>,
): List<String> {
    val byId = customCategories.associateBy { it.id }
    return speaker.customCategoryIds.mapNotNull { byId[it]?.name }
        .filter { it.isNotBlank() }
}

enum class CategoryNameCheck { VALID, BLANK, DUPLICATE, TOO_LONG }

enum class ListNameCheck { VALID, BLANK, DUPLICATE, TOO_LONG }

/** Trim, collapse repeated spaces and lowercase, for name/keyword comparison. */
fun normalizeForComparison(raw: String): String {
    val sb = StringBuilder()
    var lastWasSpace = true
    for (ch in raw.trim().lowercase()) {
        if (ch.isWhitespace()) {
            if (!lastWasSpace) {
                sb.append(' ')
                lastWasSpace = true
            }
        } else {
            sb.append(ch)
            lastWasSpace = false
        }
    }
    return sb.toString().trim()
}

fun validateNewCategoryName(
    raw: String,
    existingNames: List<String>,
): CategoryNameCheck {
    val name = raw.trim()
    if (name.isEmpty()) return CategoryNameCheck.BLANK
    if (name.length > 40) return CategoryNameCheck.TOO_LONG
    val normalized = normalizeForComparison(name)
    if (existingNames.any { normalizeForComparison(it) == normalized }) {
        return CategoryNameCheck.DUPLICATE
    }
    return CategoryNameCheck.VALID
}

/** Built-in domains still shown in the filter (hidden ones removed). */
fun visibleBuiltInDomains(
    builtInDomains: List<String>,
    hiddenBuiltInDomains: List<String>,
): List<String> = builtInDomains.filterNot { it in hiddenBuiltInDomains }

/**
 * Rename validation: same rules as adding, except keeping the current name
 * (ignoring case and repeated spaces) is always allowed and changes nothing.
 */
fun validateRenameCategoryName(
    raw: String,
    existingNames: List<String>,
    currentName: String,
): CategoryNameCheck {
    if (raw.trim().isNotEmpty() &&
        normalizeForComparison(raw) == normalizeForComparison(currentName)
    ) {
        return CategoryNameCheck.VALID
    }
    return validateNewCategoryName(raw, existingNames)
}

/**
 * Clears the active category filter when its category was hidden (built-in)
 * or deleted (custom), also when the change arrives from the other phone.
 * Other filters and the keyword search (outside [SpeakerFilters]) stay.
 * While the categories document has not loaded yet nothing is cleared: an
 * empty list then means "not delivered yet", not "all categories deleted".
 */
fun filtersAfterCategoryChange(
    filters: SpeakerFilters,
    visibleBuiltInDomains: List<String>,
    existingCustomCategoryIds: Set<String>,
    categoriesLoaded: Boolean = true,
): SpeakerFilters {
    if (!categoriesLoaded) return filters
    var result = filters
    if (result.domain != null && result.domain !in visibleBuiltInDomains) {
        result = result.copy(domain = null, subcategory = null)
    }
    if (result.customCategoryId != null &&
        result.customCategoryId !in existingCustomCategoryIds
    ) {
        result = result.copy(customCategoryId = null)
    }
    return result
}

fun validateListName(raw: String, existingNames: List<String>): ListNameCheck {
    val name = raw.trim()
    if (name.isEmpty()) return ListNameCheck.BLANK
    if (name.length > 60) return ListNameCheck.TOO_LONG
    val normalized = normalizeForComparison(name)
    if (existingNames.any { normalizeForComparison(it) == normalized }) {
        return ListNameCheck.DUPLICATE
    }
    return ListNameCheck.VALID
}

/** Visible speakers of a custom named list, in the default sort order. */
fun speakersInNamedList(
    list: NamedSpeakerList,
    speakers: List<Speaker>,
    blocklist: Blocklist,
): List<Speaker> {
    val ids = list.speakerIds.toSet()
    return sortSpeakers(
        visibleSpeakers(speakers, blocklist).filter { it.id in ids },
        SpeakerSort.SHARON_RATING,
    )
}

/** The default «מעניינים» list: relevance == INTERESTING, visible only. */
fun interestingSpeakers(speakers: List<Speaker>, blocklist: Blocklist): List<Speaker> =
    sortSpeakers(
        visibleSpeakers(speakers, blocklist)
            .filter { it.relevance == Relevance.INTERESTING },
        SpeakerSort.SHARON_RATING,
    )

/**
 * Numeric rating badge on the list card (1.0.4): the stored whole number
 * 1..5 as-is, or «—» when there is no rating. Never rescaled.
 */
fun sharonRatingBadgeText(rating: Int?): String =
    validRating(rating)?.toString() ?: "—"

/** Custom lists still shown (hidden ones removed); unknown hidden ids are ignored. */
/**
 * Initial list on the «רשימות» screen (1.1.2): when Sharon has other
 * (active, non-hidden) lists, open on the first of them instead of the
 * default «מעניינים» list, which she does not use. Returns null
 * («מעניינים») when there are no custom lists. Only the initial selection
 * changes; choosing «מעניינים» in the dropdown still shows it.
 */
fun initialListsScreenListId(activeLists: List<NamedSpeakerList>): String? =
    activeLists.firstOrNull()?.id

const val EMPTY_CUSTOM_CATEGORY_HINT =
    "עדיין לא שויכו מרצים לקטגוריה הזו — אפשר לשייך מרצים מתוך הכרטיס שלהם"

/**
 * Empty-state text on the speakers screen (1.1.2): an empty custom
 * category gets a short explanation of how to assign speakers to it.
 */
fun speakersEmptyMessage(
    hasKeywords: Boolean,
    customCategoryId: String?,
    customCategoryMemberCount: Int,
): String = when {
    customCategoryId != null && customCategoryMemberCount == 0 -> EMPTY_CUSTOM_CATEGORY_HINT
    hasKeywords -> "לא נמצאו מרצים שמתאימים למילות המפתח"
    else -> "אין מרצים שמתאימים לסינון"
}

fun visibleSpeakerLists(
    lists: List<NamedSpeakerList>,
    hiddenListIds: Set<String>,
): List<NamedSpeakerList> = lists.filterNot { it.id in hiddenListIds }

/**
 * Active state of «✓ מעניין» (1.0.4): filled when the speaker is in
 * «מעניינים» or in at least one active (non-hidden) custom list.
 * Membership only in hidden lists does not make it active.
 */
fun isInterestingActive(
    speaker: Speaker,
    lists: List<NamedSpeakerList>,
    hiddenListIds: Set<String>,
): Boolean =
    speaker.relevance == Relevance.INTERESTING ||
        lists.any { it.id !in hiddenListIds && speaker.id in it.speakerIds }

/**
 * Membership changes needed to apply a «שיוך לרשימות» selection, as
 * (listId, included) pairs. Hidden lists are never touched: they are not
 * shown in the dialog, so saving must leave their membership exactly as is.
 */
fun speakerListMembershipChanges(
    speakerId: String,
    lists: List<NamedSpeakerList>,
    selectedListIds: Set<String>,
    hiddenListIds: Set<String>,
): List<Pair<String, Boolean>> = lists
    .filter { it.id !in hiddenListIds }
    .mapNotNull { list ->
        val included = speakerId in list.speakerIds
        val wanted = list.id in selectedListIds
        if (included != wanted) list.id to wanted else null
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
    listOf(
        "industry 4.0", "industry 4", "industry4.0", "תעשייה 4.0", "תעשיה 4.0",
        "תעשייה חכמה", "iiot", "smart factory", "manufacturing", "industrial",
        "iot", "robotics", "hardware", "תעשייה", "תעשיה", "ייצור", "מפעל",
        "רובוטיקה", "חומרה",
    ),
    listOf(
        "בינה מלאכותית", "AI", "artificial intelligence", "llm", "genai",
        "generative ai", "machine learning", "למידת מכונה",
    ),
    listOf("סייבר", "cyber", "cybersecurity", "security", "אבטחת מידע", "אבטחה"),
    listOf("מוצר", "product", "ניהול מוצר", "product management"),
    listOf("סטארטאפ", "startup", "יזמות", "entrepreneurship", "יזם"),
    listOf(
        "אדריכלות", "בנייה", "בניה", "construction",
        "proptech", "נדל\"ן",
    ),
    listOf("ענן", "Cloud", "devops"),
    listOf("data", "דאטה", "נתונים", "data science"),
    listOf("CISO", "Chief Information Security Officer"),
    listOf("אבטחה", "Security"),
    listOf("סוכנים", "Agents", "Agentic"),
)

/** Merges synonym groups that share a term (case-insensitive). */
fun mergeSynonymGroups(groups: List<List<String>>): List<List<String>> {
    val merged = mutableListOf<MutableList<String>>()
    for (group in groups) {
        val terms = group.map { it.trim() }.filter { it.isNotEmpty() }
        if (terms.isEmpty()) continue
        val existing = merged.firstOrNull { current ->
            current.any { a ->
                terms.any { b ->
                    normalizeForComparison(a) == normalizeForComparison(b)
                }
            }
        }
        if (existing == null) {
            merged += terms.distinctBy { normalizeForComparison(it) }.toMutableList()
        } else {
            for (term in terms) {
                if (existing.none {
                        normalizeForComparison(it) == normalizeForComparison(term)
                    }
                ) existing += term
            }
        }
    }
    return merged.map { it.toList() }
}

fun synonymGroupsWithRemote(remote: List<List<String>>): List<List<String>> =
    mergeSynonymGroups(DEFAULT_SYNONYM_GROUPS + remote)

/** The keyword itself plus every equivalent term from its group. */
fun equivalentsFor(keyword: String, groups: List<List<String>>): List<String> {
    val normalized = normalizeForComparison(keyword)
    val group = groups.firstOrNull { g ->
        g.any { normalizeForComparison(it) == normalized }
    } ?: return listOf(keyword)
    // The typed keyword first, so an exact match is preferred in the label.
    return listOf(keyword) + group.filterNot {
        normalizeForComparison(it) == normalized
    }
}

fun searchableFields(
    speaker: Speaker,
    customCategoryNames: List<String> = emptyList(),
): List<String> {
    val fields = mutableListOf(
        speaker.name, speaker.nameHe, speaker.title, speaker.headline,
        speaker.company, speaker.shortBio,
    )
    fields += speaker.aliases
    fields += speaker.domains
    fields += speaker.subcategories
    fields += customCategoryNames
    for (talk in speaker.talks) {
        fields += talk.talkTitle
        fields += talk.eventTitle
        fields += talk.summary
    }
    return fields.filter { it.isNotBlank() }
}

/**
 * One speaker's pre-computed search data (1.0.6): a single lowercased text
 * joining every searchable field with "\n" (so a match cannot span two
 * fields), plus the lowercased display city and name. Built once per data
 * change, so a keystroke only runs plain [String.contains] checks.
 */
data class SpeakerSearchEntry(
    val speaker: Speaker,
    val searchableText: String,
    val displayCityLower: String,
    val nameLower: String,
)

/**
 * In-memory search index over the visible speakers (deleted and blocklisted
 * speakers are already filtered out). Rebuilt only when the speakers, the
 * blocklist or the custom categories change, never per keystroke.
 */
class SpeakerSearchIndex(val entries: List<SpeakerSearchEntry>) {
    val entriesById: Map<String, SpeakerSearchEntry> =
        entries.associateBy { it.speaker.id }
}

private fun searchEntryFor(
    speaker: Speaker,
    customCategoryNames: List<String>,
): SpeakerSearchEntry = SpeakerSearchEntry(
    speaker = speaker,
    searchableText = searchableFields(speaker, customCategoryNames)
        .joinToString("\n") { it.lowercase() },
    displayCityLower = (speaker.displayCity ?: "").lowercase(),
    nameLower = speaker.name.lowercase(),
)

private fun searchEntriesFor(
    speakers: List<Speaker>,
    customCategories: List<CustomCategory>,
): List<SpeakerSearchEntry> {
    // The id-to-name map is built once here, not once per speaker.
    val categoryNameById = customCategories.associateBy({ it.id }, { it.name })
    return speakers.map { speaker ->
        val names = speaker.customCategoryIds
            .mapNotNull { categoryNameById[it] }
            .filter { it.isNotBlank() }
        searchEntryFor(speaker, names)
    }
}

/** Builds the index over the visible speakers; see [SpeakerSearchIndex]. */
fun buildSpeakerSearchIndex(
    speakers: List<Speaker>,
    blocklist: Blocklist,
    customCategories: List<CustomCategory> = emptyList(),
): SpeakerSearchIndex = SpeakerSearchIndex(
    searchEntriesFor(visibleSpeakers(speakers, blocklist), customCategories),
)

/** Equivalents of one keyword, computed once, with lowercase forms ready. */
private class KeywordEquivalents(
    val keyword: String,
    val terms: List<Pair<String, String>>, // (original term, lowercase term)
)

private fun keywordEquivalents(
    keywords: List<String>,
    groups: List<List<String>>,
): List<KeywordEquivalents> = keywords.map { keyword ->
    KeywordEquivalents(
        keyword = keyword,
        terms = equivalentsFor(keyword, groups).map { it to it.lowercase() },
    )
}

private fun matchEntry(
    entry: SpeakerSearchEntry,
    equivalents: KeywordEquivalents,
): KeywordMatch? {
    // Equivalents in order, typed keyword first, exactly as before.
    for ((term, termLower) in equivalents.terms) {
        if (entry.searchableText.contains(termLower)) {
            return KeywordMatch(keyword = equivalents.keyword, matchedTerm = term)
        }
    }
    return null
}

/** Substring match, case-insensitive for English, through equivalents too. */
fun matchKeyword(
    speaker: Speaker,
    keyword: String,
    groups: List<List<String>>,
    customCategoryNames: List<String> = emptyList(),
): KeywordMatch? = matchEntry(
    searchEntryFor(speaker, customCategoryNames),
    keywordEquivalents(listOf(keyword), groups).first(),
)

private fun searchEntries(
    entries: List<SpeakerSearchEntry>,
    keywords: List<String>,
    mode: KeywordMode,
    groups: List<List<String>>,
): List<SpeakerSearchResult> {
    if (keywords.isEmpty()) return entries.map { SpeakerSearchResult(it.speaker) }
    val equivalents = keywordEquivalents(keywords, groups)
    val out = mutableListOf<SpeakerSearchResult>()
    for (entry in entries) {
        val matches = equivalents.mapNotNull { matchEntry(entry, it) }
        val ok = when (mode) {
            KeywordMode.ANY -> matches.isNotEmpty()
            KeywordMode.ALL -> matches.size == keywords.size
        }
        if (ok) out += SpeakerSearchResult(entry.speaker, matches)
    }
    return out
}

fun searchSpeakers(
    speakers: List<Speaker>,
    keywords: List<String>,
    mode: KeywordMode,
    groups: List<List<String>>,
    customCategories: List<CustomCategory> = emptyList(),
): List<SpeakerSearchResult> = searchEntries(
    searchEntriesFor(speakers, customCategories),
    keywords,
    mode,
    groups,
)

/** Indexed [searchSpeakers]: same speakers, order and matched terms. */
fun searchSpeakers(
    index: SpeakerSearchIndex,
    keywords: List<String>,
    mode: KeywordMode,
    groups: List<List<String>>,
): List<SpeakerSearchResult> = searchEntries(index.entries, keywords, mode, groups)

/** Simple substring search inside an already-filtered list («חיפוש ברשימה הזו»). */
fun searchInList(
    speakers: List<Speaker>,
    query: String,
    groups: List<List<String>> = DEFAULT_SYNONYM_GROUPS,
    customCategories: List<CustomCategory> = emptyList(),
): List<Speaker> {
    val q = query.trim()
    if (q.isEmpty()) return speakers
    val termsLower = equivalentsFor(q, groups).map { it.lowercase() }
    val entries = searchEntriesFor(speakers, customCategories)
    return speakers.filterIndexed { position, _ ->
        val entry = entries[position]
        termsLower.any { term ->
            entry.searchableText.contains(term) ||
                entry.displayCityLower.contains(term)
        }
    }
}

/**
 * Indexed [searchInList]: looks each speaker up in the index (keeping the
 * given list order, including the display-city match). A speaker missing
 * from the index (for example deleted) gets an entry built on the spot, so
 * the result is identical to the non-indexed path.
 */
fun searchInList(
    index: SpeakerSearchIndex,
    speakers: List<Speaker>,
    query: String,
    groups: List<List<String>> = DEFAULT_SYNONYM_GROUPS,
    customCategories: List<CustomCategory> = emptyList(),
): List<Speaker> {
    val q = query.trim()
    if (q.isEmpty()) return speakers
    val termsLower = equivalentsFor(q, groups).map { it.lowercase() }
    return speakers.filter { speaker ->
        val entry = index.entriesById[speaker.id]
            ?: searchEntriesFor(listOf(speaker), customCategories).first()
        termsLower.any { term ->
            entry.searchableText.contains(term) ||
                entry.displayCityLower.contains(term)
        }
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

/** Same order as [sortSpeakers], using the pre-computed lowercase name. */
private fun sortSearchEntries(
    entries: List<SpeakerSearchEntry>,
    sort: SpeakerSort,
): List<SpeakerSearchEntry> = when (sort) {
    SpeakerSort.SHARON_RATING -> entries.sortedWith(
        compareByDescending<SpeakerSearchEntry> { it.speaker.sharonRating ?: 0 }
            .thenByDescending { it.speaker.talkCount }
            .thenByDescending { it.speaker.spokeInNorth }
            .thenByDescending { it.speaker.recentlyActive }
            .thenBy { it.nameLower },
    )
    SpeakerSort.TALK_COUNT -> entries.sortedWith(
        compareByDescending<SpeakerSearchEntry> { it.speaker.talkCount }
            .thenByDescending { it.speaker.spokeInNorth }
            .thenByDescending { it.speaker.recentlyActive }
            .thenBy { it.nameLower },
    )
    SpeakerSort.RECENT_TALK -> entries.sortedWith(
        compareByDescending<SpeakerSearchEntry> { it.speaker.lastTalkDate }
            .thenByDescending { it.speaker.talkCount }
            .thenBy { it.nameLower },
    )
    SpeakerSort.NAME -> entries.sortedBy { it.nameLower }
}

/**
 * The full main-list query over the index: hidden speakers are already out
 * of the index, «לא רלוונטי» out, filters AND keyword search, then sorting.
 * [includeIrrelevant] is only for tests/other lists. Results and order are
 * identical to the non-indexed [applySpeakerQuery].
 */
fun applySpeakerQuery(
    index: SpeakerSearchIndex,
    filters: SpeakerFilters,
    keywordState: KeywordState,
    synonymGroups: List<List<String>>,
    sort: SpeakerSort = SpeakerSort.SHARON_RATING,
    includeIrrelevant: Boolean = false,
): List<SpeakerSearchResult> {
    val pool = index.entries
        .filter { includeIrrelevant || it.speaker.relevance != Relevance.IRRELEVANT }
        .filter { matchesFilters(it.speaker, filters) }
    val results = searchEntries(
        pool, keywordState.keywords, keywordState.mode, synonymGroups,
    )
    val entryById = pool.associateBy { it.speaker.id }
    val order = sortSearchEntries(
        results.mapNotNull { entryById[it.speaker.id] },
        sort,
    ).map { it.speaker.id }
    val rank = order.withIndex().associate { (position, id) -> id to position }
    return results.sortedBy { rank[it.speaker.id] ?: Int.MAX_VALUE }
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
    customCategories: List<CustomCategory> = emptyList(),
): List<SpeakerSearchResult> = applySpeakerQuery(
    index = buildSpeakerSearchIndex(speakers, blocklist, customCategories),
    filters = filters,
    keywordState = keywordState,
    synonymGroups = synonymGroups,
    sort = sort,
    includeIrrelevant = includeIrrelevant,
)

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
