package com.galmerom.karmielnow.domain

import java.security.MessageDigest
import java.text.Normalizer

data class DealBenefit(
    val club: String = "",
    val clubHe: String = "",
    val formHe: String = "",
    val discountPct: Double? = null,
    val limits: String? = null,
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
            if (ch in '\u0591'..'\u05C7') return@forEach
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
    val spaced = bare.replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim().replace(Regex(" +"), " ")
    return if (spaced.startsWith("רשת ")) spaced.removePrefix("רשת ") else spaced
}

fun keyMatches(haystack: String, key: String): Boolean {
    val needle = normKey(key)
    if (needle.isEmpty()) return false
    return " ${normKey(haystack)} ".contains(" $needle ")
}

fun chainMatchTexts(chain: DealChain): List<String> =
    (chain.keys + listOf(chain.nameHe, chain.nameEn) + chain.aliases).filter { it.isNotBlank() }

fun matchChain(text: String, chains: List<DealChain>): DealChain? {
    val hits = chains.mapNotNull { chain ->
        val best = chainMatchTexts(chain).map { normKey(it) }.filter { it.isNotEmpty() && keyMatches(text, it) }
            .maxByOrNull { it.length }
        best?.let { chain to it.length }
    }
    val longest = hits.maxOfOrNull { it.second } ?: return null
    val tied = hits.filter { it.second == longest }.map { it.first }
    return tied.firstOrNull { it.localKarmiel } ?: tied.firstOrNull()
}

fun foodDealChains(chains: List<DealChain>): List<DealChain> =
    chains.filter { it.category.equals("food", ignoreCase = true) }

/**
 * Explicit `deal_chain_ids` win. When that list is absent, match the place name
 * only against chains whose category is food.
 */
fun chainsForPlace(place: Place, chains: List<DealChain>): List<DealChain> {
    if (place.dealChainIds.isNotEmpty()) {
        val wanted = place.dealChainIds.toSet()
        return chains.filter { it.chainId in wanted }
    }
    return listOfNotNull(matchChain(place.name, foodDealChains(chains)))
}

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
        benefits = asMapList(row["benefits"]).map { benefit ->
            DealBenefit(
                club = asString(benefit["club"]).orEmpty(),
                clubHe = asString(benefit["club_he"]).orEmpty(),
                formHe = asString(benefit["form_he"]).orEmpty(),
                discountPct = asDouble(benefit["discount_pct"]),
                limits = asString(benefit["limits"]),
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
