package com.galmerom.meetupspeakers

/**
 * Smart search (1.1.0, section E1) and ambiguous-term disambiguation
 * (section E2). Pure logic only: no Android, Compose or network types, so
 * every rule here is unit-testable on the JVM. Regular search in Domain.kt
 * is untouched; these functions only run when the user taps «חיפוש חכם»
 * or picks a disambiguation chip.
 *
 * No Regex is used on purpose, matching Domain.kt: all matching is plain
 * string work, which cannot trip Android's ICU regex engine.
 */

/**
 * Rich built-in Hebrew <-> English domain dictionary for smart search
 * step 1. Separate from [DEFAULT_SYNONYM_GROUPS], so regular search
 * results do not change.
 */
val SMART_SEARCH_SYNONYM_GROUPS: List<List<String>> = listOf(
    listOf(
        "construction", "בנייה", "בניה", "contech", "con-tech",
        "construction tech", "proptech", "פרופטק", "נדל\"ן", "נדל״ן", "נדלן",
        "real estate", "תשתיות", "infrastructure", "הנדסה אזרחית",
        "civil engineering", "אדריכלות", "אדריכל", "אדריכלית", "bim",
        "smart building", "smart buildings", "מבנים חכמים", "מבנה חכם",
    ),
    listOf("cyber", "סייבר", "אבטחת מידע", "cybersecurity"),
    listOf("ai", "בינה מלאכותית", "artificial intelligence"),
    listOf("fintech", "פינטק"),
    listOf("health", "medtech", "רפואה", "בריאות", "מדטק"),
    listOf("product", "מוצר"),
    listOf("cloud", "ענן"),
    listOf("data", "נתונים", "דאטה"),
    listOf("devops", "דבאופס"),
    listOf("climate", "climatetech", "אקלים", "קליימטק"),
    listOf("mobility", "automotive", "תחבורה", "רכב"),
    listOf("robotics", "רובוטיקה"),
    listOf("hardware", "חומרה"),
    listOf("marketing", "שיווק"),
    listOf("hr", "משאבי אנוש"),
    listOf("design", "עיצוב"),
    listOf("education", "edtech", "חינוך", "אדטק"),
    listOf("agritech", "foodtech", "חקלאות", "אגריטק", "פודטק"),
    listOf("gaming", "גיימינג"),
    listOf("legal", "משפט", "משפטים"),
)

/**
 * Related domain terms for smart search step 2, keyed by one representative
 * term of the synonym group they belong to. Step 2 only runs when step 1
 * found 3 or fewer speakers.
 */
private val SMART_SEARCH_RELATED_TERMS: Map<String, List<String>> = mapOf(
    "construction" to listOf(
        "בטון", "אתרי בנייה", "קבלן", "התחדשות עירונית", "ערים חכמות",
        "smart city", "נדל״ן מסחרי", "digital twin", "תאום דיגיטלי",
        "רחפנים", "drones",
    ),
    "cyber" to listOf(
        "אבטחה", "security", "information security", "infosec", "soc",
        "penetration testing", "threat intelligence", "חולשות",
    ),
    "ai" to listOf(
        "machine learning", "למידת מכונה", "llm", "genai",
        "generative ai", "deep learning", "nlp", "computer vision",
        "ראייה ממוחשבת", "מודלי שפה",
    ),
    "fintech" to listOf(
        "finance", "פיננסים", "בנקאות", "banking", "payments",
        "תשלומים", "insurtech", "ביטוח",
    ),
    "health" to listOf(
        "healthtech", "ביוטק", "biotech", "pharma", "תרופות",
        "בתי חולים", "medical", "רפואי",
    ),
    "product" to listOf(
        "product management", "ניהול מוצר", "product manager",
        "מנהל מוצר", "מנהלת מוצר", "roadmap",
    ),
    "cloud" to listOf(
        "aws", "azure", "gcp", "kubernetes", "saas", "תשתיות ענן",
    ),
    "data" to listOf(
        "analytics", "אנליטיקה", "big data", "data science",
        "מדע נתונים", "business intelligence", "etl",
    ),
    "devops" to listOf(
        "kubernetes", "docker", "ci/cd", "sre", "platform engineering",
    ),
    "climate" to listOf(
        "sustainability", "קיימות", "אנרגיה", "energy", "solar",
        "סולארי", "carbon", "פחמן", "cleantech", "קלינטק",
    ),
    "mobility" to listOf(
        "רכבים", "vehicles", "electric vehicle", "רכב חשמלי",
        "autonomous", "אוטונומי", "transportation",
    ),
    "robotics" to listOf(
        "robots", "רובוטים", "automation", "אוטומציה", "רחפן",
    ),
    "hardware" to listOf(
        "embedded", "electronics", "אלקטרוניקה", "chip", "שבבים",
        "iot", "sensors", "חיישנים",
    ),
    "marketing" to listOf(
        "growth", "צמיחה", "seo", "שיווק דיגיטלי",
        "digital marketing", "brand", "מיתוג", "פרסום", "advertising",
    ),
    "hr" to listOf(
        "recruiting", "גיוס", "talent", "human resources",
        "תרבות ארגונית", "employee experience",
    ),
    "design" to listOf(
        "ux", "ui", "מעצב", "מעצבת", "designer", "חוויית משתמש",
        "ממשק משתמש", "גרפי", "graphic",
    ),
    "education" to listOf(
        "learning", "למידה", "הדרכה", "training", "e-learning",
        "הוראה", "teaching",
    ),
    "agritech" to listOf(
        "agriculture", "מזון", "food", "irrigation", "השקיה",
        "crops", "גידולים", "alternative protein", "חלבון אלטרנטיבי",
    ),
    "gaming" to listOf(
        "games", "משחקים", "game development", "פיתוח משחקים",
        "unity", "unreal", "esports",
    ),
    "legal" to listOf(
        "lawyer", "עורך דין", "עורכת דין", "regulation", "רגולציה",
        "compliance", "ציות", "contracts", "חוזים",
    ),
)

/**
 * Normalizes text for smart matching: lowercase, geresh/gershayim variants
 * (ASCII `"` and `'`, Hebrew ׳ and ״) removed so «נדל"ן», «נדל״ן» and
 * «נדלן» are the same term, `-`/`/`/`_` become spaces, whitespace collapsed.
 */
private fun normalizeSmartText(raw: String): String {
    val sb = StringBuilder(raw.length)
    var lastWasSpace = true
    for (ch in raw.lowercase()) {
        when {
            ch == '"' || ch == '\'' || ch == '׳' || ch == '״' ||
                ch == '‘' || ch == '’' || ch == '“' || ch == '”' -> Unit
            ch.isWhitespace() || ch == '-' || ch == '/' || ch == '_' -> {
                if (!lastWasSpace) {
                    sb.append(' ')
                    lastWasSpace = true
                }
            }
            else -> {
                sb.append(ch)
                lastWasSpace = false
            }
        }
    }
    return sb.toString().trim()
}

private fun isAsciiWord(term: String): Boolean =
    term.isNotEmpty() && term.all { it in 'a'..'z' || it in '0'..'9' }

/**
 * True when [normalizedTerm] appears in [normalizedText] (both already
 * through [normalizeSmartText]). Short English terms (ai, hr, it, bim,
 * ux, ui, ml and any other ASCII term of up to 3 letters) must match as
 * whole words, never as substrings inside other words. Everything else,
 * including Hebrew, matches as a substring, so a Hebrew word with a
 * leading prefix letter (לבנייה, הבנייה) still contains its base term.
 */
private fun smartTermMatches(normalizedText: String, normalizedTerm: String): Boolean {
    if (normalizedTerm.isEmpty()) return false
    val wholeWordOnly = isAsciiWord(normalizedTerm) && normalizedTerm.length <= 3
    if (!wholeWordOnly) return normalizedText.contains(normalizedTerm)
    var from = 0
    while (true) {
        val idx = normalizedText.indexOf(normalizedTerm, from)
        if (idx < 0) return false
        val beforeOk = idx == 0 || !normalizedText[idx - 1].isLetterOrDigit()
        val afterIndex = idx + normalizedTerm.length
        val afterOk = afterIndex >= normalizedText.length ||
            !normalizedText[afterIndex].isLetterOrDigit()
        if (beforeOk && afterOk) return true
        from = idx + 1
    }
}

/** Tokens of normalized text: maximal letter/digit runs. */
private fun smartTokens(normalizedText: String): List<String> {
    val tokens = mutableListOf<String>()
    val current = StringBuilder()
    for (ch in normalizedText) {
        if (ch.isLetterOrDigit()) {
            current.append(ch)
        } else if (current.isNotEmpty()) {
            tokens += current.toString()
            current.setLength(0)
        }
    }
    if (current.isNotEmpty()) tokens += current.toString()
    return tokens
}

/**
 * English single-word match that also accepts simple inflections of the
 * term (product/products, graphic/graphics, solution/solutions) without
 * accepting a different word that merely starts with it (production is
 * not product: that one is checked exactly by the caller when needed).
 */
private fun englishWordMatches(
    normalizedText: String,
    term: String,
): Boolean {
    val normalizedTerm = normalizeSmartText(term)
    if (normalizedTerm.contains(' ')) {
        return smartTermMatches(normalizedText, normalizedTerm)
    }
    return smartTokens(normalizedText).any { token ->
        token == normalizedTerm ||
            (normalizedTerm.length >= 4 && token.startsWith(normalizedTerm))
    }
}

/** The synonym group(s) containing [keyword], merged; empty when unknown. */
private fun smartGroupsFor(keyword: String): List<List<String>> {
    val normalized = normalizeSmartText(keyword)
    return SMART_SEARCH_SYNONYM_GROUPS.filter { group ->
        group.any { normalizeSmartText(it) == normalized }
    }
}

/** Keyword itself first, then every synonym, de-duplicated by normalized form. */
private fun smartEquivalents(keyword: String): List<String> {
    val seen = mutableSetOf<String>()
    val out = mutableListOf<String>()
    for (term in listOf(keyword) + smartGroupsFor(keyword).flatten()) {
        if (seen.add(normalizeSmartText(term))) out += term
    }
    return out
}

/** Related step-2 terms for the domain(s) [keyword] belongs to. */
private fun smartRelatedTerms(keyword: String): List<String> {
    val groups = smartGroupsFor(keyword)
    if (groups.isEmpty()) return emptyList()
    val groupTerms = groups.flatten().map { normalizeSmartText(it) }.toSet()
    val out = mutableListOf<String>()
    val seen = mutableSetOf<String>()
    for ((key, related) in SMART_SEARCH_RELATED_TERMS) {
        if (normalizeSmartText(key) in groupTerms) {
            for (term in related) {
                if (seen.add(normalizeSmartText(term))) out += term
            }
        }
    }
    return out
}

private val HEBREW_PREFIX_LETTERS = setOf('ו', 'ה', 'ב', 'ל', 'מ', 'ש')

private fun hasHebrew(term: String): Boolean = term.any { it in 'א'..'ת' }

/**
 * Simple morphological variants of one term, used only in step 2:
 * Hebrew leading-prefix stripping (הבנייה -> בנייה), plural endings
 * (קבלן -> קבלנים, חברה -> חברות), plural stripping (קבלנים -> קבלן)
 * and construct state (בנייה -> בניית); English plural/stem variants
 * (buildings -> building/build, designer -> design, design -> designing).
 * Multi-word terms vary their first word (Hebrew prefix) and last word.
 */
private fun smartTermVariants(term: String): List<String> {
    val normalized = normalizeSmartText(term)
    if (normalized.isEmpty()) return emptyList()
    val variants = linkedSetOf(normalized)
    val words = normalized.split(' ')
    // Vary the last word (plural/stem usually sits there), keep the head.
    val head = words.dropLast(1).joinToString(" ")
    fun addWithHead(variantLast: String) {
        if (variantLast.isEmpty()) return
        variants += if (head.isEmpty()) variantLast else head + " " + variantLast
    }
    val last = words.last()
    if (hasHebrew(last)) {
        if (last.length >= 3 && last.first() in HEBREW_PREFIX_LETTERS) {
            addWithHead(last.drop(1))
        }
        addWithHead(last + "ים")
        addWithHead(last + "ות")
        if (last.endsWith("ה")) {
            addWithHead(last.dropLast(1) + "ות")
            addWithHead(last.dropLast(1) + "ת")
        }
        if (last.endsWith("ים") && last.length > 3) addWithHead(last.dropLast(2))
        if (last.endsWith("ות") && last.length > 3) {
            addWithHead(last.dropLast(2))
            addWithHead(last.dropLast(2) + "ה")
        }
    } else if (isAsciiWord(last)) {
        addWithHead(last + "s")
        addWithHead(last + "es")
        addWithHead(last + "ing")
        addWithHead(last + "ed")
        addWithHead(last + "er")
        addWithHead(last + "ers")
        if (last.endsWith("y") && last.length > 2) {
            addWithHead(last.dropLast(1) + "ies")
        }
        if (last.endsWith("ies") && last.length > 4) {
            addWithHead(last.dropLast(3) + "y")
        }
        if (last.endsWith("es") && last.length > 3) addWithHead(last.dropLast(2))
        if (last.endsWith("s") && last.length > 3) addWithHead(last.dropLast(1))
        if (last.endsWith("ing") && last.length > 5) {
            addWithHead(last.dropLast(3))
            addWithHead(last.dropLast(3) + "e")
        }
        if (last.endsWith("ed") && last.length > 4) addWithHead(last.dropLast(2))
        if (last.endsWith("er") && last.length > 4) addWithHead(last.dropLast(2))
        if (last.endsWith("ers") && last.length > 5) addWithHead(last.dropLast(3))
    }
    // Hebrew prefix on the first word of a phrase (לבתי חולים -> בתי חולים).
    if (words.size > 1 && hasHebrew(words.first()) &&
        words.first().length >= 3 && words.first().first() in HEBREW_PREFIX_LETTERS
    ) {
        variants += (listOf(words.first().drop(1)) + words.drop(1)).joinToString(" ")
    }
    return variants.toList()
}

/** Outcome of [smartSearch]: ordered results plus step-2 marking. */
data class SmartSearchOutcome(
    val results: List<SpeakerSearchResult>,
    /** True when step 2 ran (step 1 found 3 or fewer speakers). */
    val expandedUsed: Boolean,
    /** Ids of the speakers step 2 added, after the step-1 results. */
    val expandedIds: Set<String>,
)

/** One keyword's step-1 terms and step-2 terms, normalized once. */
private class SmartKeywordPlan(
    val keyword: String,
    val step1Terms: List<Pair<String, String>>, // (display term, normalized)
    val step2Terms: List<Pair<String, String>>,
)

private fun smartKeywordPlan(keyword: String): SmartKeywordPlan {
    val equivalents = smartEquivalents(keyword)
    val step1 = equivalents.map { it to normalizeSmartText(it) }
    val step1Normalized = step1.map { it.second }.toSet()
    val step2Seen = mutableSetOf<String>()
    val step2 = mutableListOf<Pair<String, String>>()
    // Related terms first (they carry the meaning), then morphological
    // variants of the keyword, its synonyms and the related terms.
    val related = smartRelatedTerms(keyword)
    for (term in related) {
        val normalized = normalizeSmartText(term)
        if (normalized !in step1Normalized && step2Seen.add(normalized)) {
            step2 += term to normalized
        }
    }
    for (term in equivalents + related) {
        for (variant in smartTermVariants(term)) {
            if (variant !in step1Normalized && step2Seen.add(variant)) {
                step2 += variant to variant
            }
        }
    }
    return SmartKeywordPlan(keyword, step1, step2)
}

/** First term of [terms] matching [normalizedText], or null. */
private fun firstMatchingTerm(
    normalizedText: String,
    terms: List<Pair<String, String>>,
): String? = terms.firstOrNull { (_, normalized) ->
    smartTermMatches(normalizedText, normalized)
}?.first

/**
 * Smart search over the existing index. Respects the active [filters],
 * keeps «לא רלוונטי» hidden, and follows the OR/AND [KeywordState.mode]
 * exactly like regular search.
 *
 * Step 1 expands each keyword through [SMART_SEARCH_SYNONYM_GROUPS];
 * speakers matching the typed keyword itself rank before synonym-only
 * matches, with the current [sort] inside each group. When step 1 finds
 * 3 or fewer speakers, step 2 automatically broadens by related domain
 * terms plus Hebrew prefix and English plural/stem variants, appending
 * the extra speakers after the step-1 results without duplicates and
 * marking them in [SmartSearchOutcome.expandedIds].
 */
fun smartSearch(
    index: SpeakerSearchIndex,
    filters: SpeakerFilters,
    keywordState: KeywordState,
    sort: SpeakerSort,
): SmartSearchOutcome {
    val keywords = keywordState.keywords
    if (keywords.isEmpty()) {
        return SmartSearchOutcome(emptyList(), expandedUsed = false, emptySet())
    }
    val plans = keywords.map { smartKeywordPlan(it) }
    val pool = index.entries
        .filter { it.speaker.relevance != Relevance.IRRELEVANT }
        .filter { matchesFilters(it.speaker, filters) }
    // Normalize each speaker's searchable text once per query.
    val normalizedTexts = pool.map { normalizeSmartText(it.searchableText) }

    fun sortedResults(
        picked: List<Pair<Speaker, List<KeywordMatch>>>,
    ): List<SpeakerSearchResult> {
        if (picked.isEmpty()) return emptyList()
        val matchesById = picked.associate { it.first.id to it.second }
        return sortSpeakers(picked.map { it.first }, sort).map { speaker ->
            SpeakerSearchResult(speaker, matchesById[speaker.id].orEmpty())
        }
    }

    // ---- Step 1: typed keyword first, then synonym matches.
    val exact = mutableListOf<Pair<Speaker, List<KeywordMatch>>>()
    val synonymOnly = mutableListOf<Pair<Speaker, List<KeywordMatch>>>()
    val step1Ids = mutableSetOf<String>()
    for ((position, entry) in pool.withIndex()) {
        val text = normalizedTexts[position]
        val matches = mutableListOf<KeywordMatch>()
        var exactCount = 0
        for (plan in plans) {
            val matched = firstMatchingTerm(text, plan.step1Terms) ?: continue
            matches += KeywordMatch(plan.keyword, matched)
            if (normalizeSmartText(matched) == normalizeSmartText(plan.keyword)) {
                exactCount++
            }
        }
        val ok = when (keywordState.mode) {
            KeywordMode.ANY -> matches.isNotEmpty()
            KeywordMode.ALL -> matches.size == plans.size
        }
        if (!ok) continue
        step1Ids += entry.speaker.id
        val isExact = when (keywordState.mode) {
            KeywordMode.ANY -> exactCount > 0
            KeywordMode.ALL -> exactCount == plans.size
        }
        if (isExact) exact += entry.speaker to matches
        else synonymOnly += entry.speaker to matches
    }
    val step1Results = sortedResults(exact) + sortedResults(synonymOnly)
    if (step1Results.size > 3) {
        return SmartSearchOutcome(step1Results, expandedUsed = false, emptySet())
    }

    // ---- Step 2: related terms and morphological variants, appended.
    val expanded = mutableListOf<Pair<Speaker, List<KeywordMatch>>>()
    for ((position, entry) in pool.withIndex()) {
        if (entry.speaker.id in step1Ids) continue
        val text = normalizedTexts[position]
        val matches = mutableListOf<KeywordMatch>()
        for (plan in plans) {
            val matched = firstMatchingTerm(text, plan.step1Terms)
                ?: firstMatchingTerm(text, plan.step2Terms)
                ?: continue
            matches += KeywordMatch(plan.keyword, matched)
        }
        val ok = when (keywordState.mode) {
            KeywordMode.ANY -> matches.isNotEmpty()
            KeywordMode.ALL -> matches.size == plans.size
        }
        if (ok) expanded += entry.speaker to matches
    }
    val expandedResults = sortedResults(expanded)
    return SmartSearchOutcome(
        results = step1Results + expandedResults,
        expandedUsed = true,
        expandedIds = expandedResults.map { it.speaker.id }.toSet(),
    )
}

// ---------------------------------------------------------------- E2 chips

/** Ambiguous search terms that get disambiguation chips (section E2). */
enum class AmbiguousKind { ARCHITECT, DESIGNER }

/** The four disambiguation chip choices (section E2). */
enum class DisambiguationChoice { BUILDING, TECH, PRODUCT_UX, INTERIOR_INDUSTRIAL }

private val ARCHITECT_AMBIGUOUS_TERMS = setOf(
    "ארכיטקט", "ארכיטקטית", "ארכיטקטים", "architect", "architects",
)
private val DESIGNER_AMBIGUOUS_TERMS = setOf(
    "מעצב", "מעצבת", "מעצבים", "designer", "designers",
)

/**
 * The ambiguous kind contained in [text], or null. Matching is per word
 * (a Hebrew leading prefix letter is allowed, so הארכיטקט counts), and
 * when both kinds appear the first one in the text wins.
 */
fun ambiguousKindFor(text: String): AmbiguousKind? {
    for (token in smartTokens(normalizeSmartText(text))) {
        val candidates = listOf(token) +
            if (token.length >= 3 && token.first() in HEBREW_PREFIX_LETTERS) {
                listOf(token.drop(1))
            } else {
                emptyList()
            }
        if (candidates.any { it in ARCHITECT_AMBIGUOUS_TERMS }) {
            return AmbiguousKind.ARCHITECT
        }
        if (candidates.any { it in DESIGNER_AMBIGUOUS_TERMS }) {
            return AmbiguousKind.DESIGNER
        }
    }
    return null
}

/** Normalized searchable text of one speaker, through [searchableFields]. */
private fun speakerSmartText(
    speaker: Speaker,
    customCategories: List<CustomCategory>,
): String = normalizeSmartText(
    searchableFields(
        speaker,
        customCategoryNamesFor(speaker, customCategories),
    ).joinToString("\n"),
)

private val TECH_ARCHITECT_ENGLISH_INDICATORS = listOf(
    "software", "cloud", "solution", "solutions", "system", "systems",
    "data", "security", "enterprise", "devops", "ai", "ml", "platform",
    "network", "frontend", "backend", "fullstack", "full stack",
    "application", "it",
)
private val TECH_ARCHITECT_HEBREW_INDICATORS = listOf(
    "תוכנה", "ענן", "מערכות", "נתונים", "אבטחה", "פתרונות",
)
private val BUILDING_ARCHITECT_TERMS = listOf(
    "אדריכל", "אדריכלית", "אדריכלים", "אדריכליות", "אדריכלות",
)

/** Exact «architect»/«architects» word; «architecture» alone does not count. */
private fun hasArchitectWord(normalizedText: String): Boolean =
    smartTokens(normalizedText).any { it == "architect" || it == "architects" }

/** Tech/software architect: architect wording plus a tech indicator. */
private fun isTechArchitect(normalizedText: String): Boolean {
    // Substring on purpose: «cloud architecture» is tech wording too,
    // even without the exact word «architect».
    val englishArchitect = normalizedText.contains("architect")
    if (englishArchitect && TECH_ARCHITECT_ENGLISH_INDICATORS.any { indicator ->
            // Short indicators (ai, ml, it) are whole words only.
            if (indicator.length <= 3) {
                smartTermMatches(normalizedText, indicator)
            } else {
                englishWordMatches(normalizedText, indicator)
            }
        }
    ) return true
    val hebrewArchitect = normalizedText.contains("ארכיטקט") ||
        normalizedText.contains("ארכיטקטית")
    return hebrewArchitect && TECH_ARCHITECT_HEBREW_INDICATORS.any {
        normalizedText.contains(it)
    }
}

/**
 * Clearly an architect of buildings: «אדריכל» wording, or «architect»
 * together with «בנייה»/«בניה»/«architecture». Such speakers stay in the
 * «אדריכלות ובנייה» results even when a tech indicator also appears.
 */
private fun isClearlyBuildingArchitect(normalizedText: String): Boolean {
    if (BUILDING_ARCHITECT_TERMS.any { normalizedText.contains(it) }) return true
    return hasArchitectWord(normalizedText) &&
        (normalizedText.contains("בנייה") || normalizedText.contains("בניה") ||
            englishWordMatches(normalizedText, "architecture"))
}

private fun isProductUxDesigner(normalizedText: String): Boolean =
    // «product» exactly (or products): production design is not product.
    smartTokens(normalizedText).any { it == "product" || it == "products" } ||
        smartTermMatches(normalizedText, "ux") ||
        smartTermMatches(normalizedText, "ui") ||
        normalizedText.contains("מוצר") ||
        normalizedText.contains("חוויית משתמש") ||
        normalizedText.contains("ממשק") ||
        normalizedText.contains("service design") ||
        englishWordMatches(normalizedText, "digital")

private fun isInteriorIndustrialDesigner(normalizedText: String): Boolean =
    englishWordMatches(normalizedText, "interior") ||
        normalizedText.contains("פנים") ||
        englishWordMatches(normalizedText, "industrial") ||
        normalizedText.contains("תעשייתי") ||
        englishWordMatches(normalizedText, "graphic") ||
        normalizedText.contains("גרפי") ||
        normalizedText.contains("אדריכלות") ||
        englishWordMatches(normalizedText, "architecture") ||
        normalizedText.contains("אופנה") ||
        englishWordMatches(normalizedText, "fashion")

/**
 * Applies a disambiguation chip choice to the current [results]
 * (section E2). A null [choice] returns [results] unchanged, which is
 * also what tapping the active chip again does.
 *
 * [DisambiguationChoice.BUILDING] removes tech/software architects from
 * [results] (unless clearly building architects) and adds speakers from
 * [pool] matching «אדריכל»/«אדריכלית»/«אדריכלים»/«אדריכליות»/«אדריכלות»,
 * even when they never contain «ארכיטקט». [pool] is the already-filtered
 * pool (active filters, «לא רלוונטי» hidden), so additions respect the
 * filters. [DisambiguationChoice.TECH] keeps only tech architects. The
 * designer choices keep only their side of the designer split. Order of
 * the kept results is preserved; additions follow in pool order, without
 * duplicates. Text matching goes through [searchableFields] (including
 * custom category names from [customCategories]).
 */
fun applyDisambiguation(
    results: List<SpeakerSearchResult>,
    choice: DisambiguationChoice?,
    pool: List<SpeakerSearchResult>,
    customCategories: List<CustomCategory> = emptyList(),
): List<SpeakerSearchResult> {
    if (choice == null) return results
    fun textOf(result: SpeakerSearchResult): String =
        speakerSmartText(result.speaker, customCategories)
    return when (choice) {
        DisambiguationChoice.BUILDING -> {
            val kept = results.filter { result ->
                val text = textOf(result)
                !isTechArchitect(text) || isClearlyBuildingArchitect(text)
            }
            // Anyone already in the results is either kept above or was
            // removed as a tech architect and must not come back through
            // the addition.
            val resultIds = results.map { it.speaker.id }.toSet()
            val added = pool.mapNotNull { candidate ->
                if (candidate.speaker.id in resultIds) return@mapNotNull null
                val text = textOf(candidate)
                val matched = BUILDING_ARCHITECT_TERMS.firstOrNull {
                    text.contains(it)
                } ?: return@mapNotNull null
                SpeakerSearchResult(
                    candidate.speaker,
                    listOf(KeywordMatch("אדריכל", matched)),
                )
            }
            kept + added
        }
        DisambiguationChoice.TECH ->
            results.filter { isTechArchitect(textOf(it)) }
        DisambiguationChoice.PRODUCT_UX ->
            results.filter { isProductUxDesigner(textOf(it)) }
        DisambiguationChoice.INTERIOR_INDUSTRIAL ->
            results.filter { isInteriorIndustrialDesigner(textOf(it)) }
    }
}
