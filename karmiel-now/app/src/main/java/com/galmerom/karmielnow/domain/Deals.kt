package com.galmerom.karmielnow.domain

import java.security.MessageDigest
import java.util.Locale
import java.text.Normalizer

private val NORM_NIQQUD = '\u0591'..'\u05C7'
private val NORM_NON_WORD = Regex("[^\\p{L}\\p{N}]+")
private val NORM_RUN_SPACES = Regex(" +")

data class DealBenefit(
    val club: String = "",
    val clubHe: String = "",
    val formHe: String = "",
    val discountPct: Double? = null,
    val limits: String? = null,
    val howToUse: String? = null,
    val onlineHe: String? = null,
    val validUntil: String? = null,
    val url: String? = null,
)

data class DealChain(
    val chainId: String = "",
    val nameHe: String = "",
    val nameEn: String = "",
    val aliases: List<String> = emptyList(),
    val keys: List<String> = emptyList(),
    val localKarmiel: Boolean = false,
    val firstSeenAt: Long? = null,
    val benefits: List<DealBenefit> = emptyList(),
    val category: String = "",
    val categoryHe: String = "",
)

data class DealsCatalog(
    val chains: List<DealChain> = emptyList(),
    val notesHe: String? = null,
    val clubsMissing: List<String> = emptyList(),
)

/** norm_key v1. Hebrew letters stay; punctuation, niqqud, and underscores become spaces. */
fun normKey(raw: String): String {
    val folded = Normalizer.normalize(raw, Normalizer.Form.NFKC).lowercase()
    val bare = buildString {
        folded.forEach { ch ->
            if (ch in NORM_NIQQUD) return@forEach
            append(
                when (ch) {
                    'ך' -> 'כ'
                    'ם' -> 'מ'
                    'ן' -> 'נ'
                    'ף' -> 'פ'
                    'ץ' -> 'צ'
                    else -> ch
                },
            )
        }
    }
    val spaced = bare.replace(NORM_NON_WORD, " ").trim().replace(NORM_RUN_SPACES, " ")
    return if (spaced.startsWith("רשת ")) spaced.removePrefix("רשת ") else spaced
}

fun keyMatchesNormalized(haystackNorm: String, needleNorm: String): Boolean {
    if (needleNorm.isEmpty()) return false
    return " $haystackNorm ".contains(" $needleNorm ")
}

fun keyMatches(haystack: String, key: String): Boolean {
    val needle = normKey(key)
    if (needle.isEmpty()) return false
    return keyMatchesNormalized(normKey(haystack), needle)
}

/**
 * Chain name for the results header (item 11): Hebrew and English, e.g.
 * «מנגו · Mango». If only one name exists, or both are the same (ignoring
 * case and surrounding spaces), that one name is shown once.
 */
fun dealChainDisplayName(chain: DealChain): String {
    val he = chain.nameHe.trim()
    val en = chain.nameEn.trim()
    return when {
        he.isEmpty() -> en
        en.isEmpty() || he.equals(en, ignoreCase = true) -> he
        else -> "$he · $en"
    }
}

fun chainMatchTexts(chain: DealChain): List<String> =
    (chain.keys + listOf(chain.nameHe, chain.nameEn) + chain.aliases).filter { it.isNotBlank() }

fun matchChain(text: String, chains: List<DealChain>): DealChain? =
    DealIndex(chains).matchChain(text, foodOnly = false)

class DealIndex(private val chains: List<DealChain>) {
    private data class Entry(val chain: DealChain, val keysNorm: List<String>)

    private val allEntries: List<Entry> = chains.map { chain ->
        Entry(chain, chainMatchTexts(chain).map(::normKey).filter { it.isNotEmpty() })
    }

    private val foodEntries: List<Entry> = allEntries.filter { it.chain.category.equals("food", ignoreCase = true) }

    fun matchChain(text: String, foodOnly: Boolean = false): DealChain? {
        val haystack = normKey(text)
        if (haystack.isEmpty()) return null
        val entries = if (foodOnly) foodEntries else allEntries
        val hits = entries.mapNotNull { entry ->
            val best = entry.keysNorm.filter { keyMatchesNormalized(haystack, it) }.maxByOrNull { it.length }
            best?.let { entry.chain to it.length }
        }
        val longest = hits.maxOfOrNull { it.second } ?: return null
        val tied = hits.filter { it.second == longest }.map { it.first }
        return tied.firstOrNull { it.localKarmiel } ?: tied.firstOrNull()
    }

    fun chainsForPlace(place: Place): List<DealChain> {
        if (place.dealChainIds.isNotEmpty()) {
            val wanted = place.dealChainIds.toSet()
            return chains.filter { it.chainId in wanted }
        }
        // A stored empty `deal_chain_ids` is authoritative: the server blocked
        // the name match on purpose (for example «W.B.B burger bar» must not
        // match the «בורגרים» chain). Only a missing field falls back to
        // matching the place name.
        if (place.dealChainIdsPresent) return emptyList()
        return listOfNotNull(matchChain(place.name, foodOnly = true))
    }
}

fun foodDealChains(chains: List<DealChain>): List<DealChain> =
    chains.filter { it.category.equals("food", ignoreCase = true) }

/**
 * Explicit `deal_chain_ids` win, including a stored empty list (no deals).
 * Only when the field is missing from the document, match the place name
 * against chains whose category is food.
 */
fun chainsForPlace(place: Place, index: DealIndex): List<DealChain> = index.chainsForPlace(place)

fun chainsForPlace(place: Place, chains: List<DealChain>): List<DealChain> =
    chainsForPlace(place, DealIndex(chains))

fun suggestChains(query: String, chains: List<DealChain>): List<DealChain> {
    val needle = normKey(query)
    if (needle.isEmpty()) return emptyList()
    return chains.filter { chain ->
        (listOf(chain.nameHe, chain.nameEn) + chain.aliases).any { name ->
            val normalized = normKey(name)
            normalized.startsWith(needle) || normalized.split(' ').any { it.startsWith(needle) }
        }
    }
}

/** Exact `name_he` from a sign model, or the same name after norm_key. */
fun chainByListedName(name: String?, chains: List<DealChain>): DealChain? {
    val raw = name?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) } ?: return null
    return chains.firstOrNull { it.nameHe == raw }
        ?: chains.firstOrNull { normKey(it.nameHe) == normKey(raw) }
}

fun noBenefitMessage(seen: String): String = "אין לנו הטבות על ${seen.trim()}"

fun parseDealsChunk(raw: Map<String, Any?>): List<DealChain> = asMapList(raw["chains"]).mapNotNull { row ->
    val name = asString(row["name_he"]) ?: return@mapNotNull null
    DealChain(
        chainId = asString(row["chain_id"]).orEmpty(),
        nameHe = name,
        nameEn = asString(row["name_en"]).orEmpty(),
        aliases = asStringList(row["aliases"]),
        keys = asStringList(row["keys"]),
        localKarmiel = asBool(row["local_karmiel"]) == true,
        firstSeenAt = epochMillis(row["first_seen_at"]),
        category = asString(row["category"]).orEmpty(),
        categoryHe = asString(row["category_he"]).orEmpty(),
        benefits = asMapList(row["benefits"]).map { benefit ->
            DealBenefit(
                club = asString(benefit["club"]).orEmpty(),
                clubHe = asString(benefit["club_he"]).orEmpty(),
                formHe = asString(benefit["form_he"]).orEmpty(),
                discountPct = asDouble(benefit["discount_pct"]),
                limits = asString(benefit["limits"]),
                howToUse = asString(benefit["how_to_use"]),
                onlineHe = asString(benefit["online_he"]),
                validUntil = asString(benefit["valid_until"]),
                url = asString(benefit["url"]),
            )
        },
    )
}

fun sha256Hex(text: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

/** True when the typed password matches any stored hash. An empty hash list falls back to the legacy single hash. */
fun checkCardPassword(typed: String, hashes: List<String>, legacy: String): Boolean {
    val hex = sha256Hex("kn|" + typed.trim())
    val list = hashes.filter { it.isNotBlank() }
    if (list.isEmpty()) return legacy.isNotBlank() && legacy.equals(hex, ignoreCase = true)
    return list.any { it.equals(hex, ignoreCase = true) }
}
/** R110-6: Hebrew category label; filtering still uses the raw category id. */
fun dealCategoryLabel(chain: DealChain): String = chain.categoryHe.ifBlank { chain.category }

/** R110-6: distinct (category id, Hebrew label) pairs, sorted by label. */
fun dealCategories(chains: List<DealChain>): List<Pair<String, String>> =
    chains.filter { it.category.isNotBlank() }
        .groupBy { it.category }
        .map { (id, group) -> id to group.firstNotNullOfOrNull { it.categoryHe.ifBlank { null } }.orEmpty().ifBlank { id } }
        .sortedBy { it.second }

/** R110-9: one decimal digit when the discount has one (14.4, not 14); whole percents stay whole. */
fun formatDiscountPct(pct: Double): String =
    String.format(Locale.US, "%.1f", pct).removeSuffix(".0")

/** Benefits of a chain for one club; a blank club means all benefits (R110-8). */
fun dealChainBenefits(chain: DealChain, club: String = ""): List<DealBenefit> =
    chain.benefits.filter { club.isBlank() || it.clubHe.ifBlank { it.club } == club }

/** Highest discount percent among a chain's benefits, or null when none is known (R4-4, R110-8). */
fun dealChainTopDiscount(chain: DealChain, club: String = ""): Double? =
    dealChainBenefits(chain, club).mapNotNull { it.discountPct }.maxOrNull()

/** R110-8: number of a chain's benefits for the selected club. */
fun dealChainBenefitCount(chain: DealChain, club: String = ""): Int =
    dealChainBenefits(chain, club).size

/**
 * Chains for the deals entry list (R4-4): optionally only local-in-Karmiel
 * chains, one club and/or one category, best discount first (unknown last),
 * then by Hebrew name. A blank club/category means no filter on it.
 */
fun filterDealChains(
    chains: List<DealChain>,
    localOnly: Boolean,
    club: String,
    category: String,
): List<DealChain> = chains
    .filter { chain ->
        (!localOnly || chain.localKarmiel) &&
            (category.isBlank() || chain.category == category) &&
            (club.isBlank() || chain.benefits.any { it.clubHe.ifBlank { it.club } == club })
    }
    .sortedWith(
        compareByDescending<DealChain> { dealChainTopDiscount(it, club) ?: Double.NEGATIVE_INFINITY }
            .thenBy { it.nameHe },
    )

/**
 * A chain's benefits for display (R4-5): highest discount first, benefits
 * without a known percent last, optionally only one club.
 */
fun sortedDealBenefits(chain: DealChain, club: String = ""): List<DealBenefit> =
    chain.benefits
        .filter { club.isBlank() || it.clubHe.ifBlank { it.club } == club }
        .sortedWith(compareByDescending { it.discountPct ?: Double.NEGATIVE_INFINITY })
