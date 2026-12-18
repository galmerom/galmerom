package com.galmerom.botbekalut.domain

/** Short key stored on Firestore docs for Gal's account. */
const val GAL_OWNER_KEY = "gal"

const val RINA_EMAIL = "rina.merom@gmail.com"

/** Short key for Gal's mother on shared Firestore data. */
const val RINA_OWNER_KEY = "rina"

const val SHAHAR_EMAIL = "shxboxgames@gmail.com"

/** Short key for Gal's son on shared Firestore data. */
const val SHAHAR_OWNER_KEY = "shahar"

val ALLOWED_SIGN_IN_EMAILS = setOf(ALLOWED_EMAIL, RINA_EMAIL, SHAHAR_EMAIL)

fun isAllowedSignInEmail(email: String?): Boolean {
    val normalized = email?.trim()?.takeIf { it.isNotEmpty() } ?: return false
    return ALLOWED_SIGN_IN_EMAILS.any { normalized.equals(it, ignoreCase = true) }
}

/** Owner key for the signed-in user. */
fun ownerKeyForEmail(email: String?): String {
    val normalized = email?.trim()
    return when {
        normalized.equals(RINA_EMAIL, ignoreCase = true) -> RINA_OWNER_KEY
        normalized.equals(SHAHAR_EMAIL, ignoreCase = true) -> SHAHAR_OWNER_KEY
        else -> GAL_OWNER_KEY
    }
}

/**
 * Normalizes the optional Firestore `owner` field. Missing/blank means Gal (backwards compatible).
 */
fun documentOwnerKey(raw: String?): String {
    val text = raw?.trim().orEmpty()
    return when {
        text.isEmpty() -> GAL_OWNER_KEY
        text.equals(RINA_EMAIL, ignoreCase = true) -> RINA_OWNER_KEY
        text.equals(RINA_OWNER_KEY, ignoreCase = true) -> RINA_OWNER_KEY
        text.equals(SHAHAR_EMAIL, ignoreCase = true) -> SHAHAR_OWNER_KEY
        text.equals(SHAHAR_OWNER_KEY, ignoreCase = true) -> SHAHAR_OWNER_KEY
        text.equals(ALLOWED_EMAIL, ignoreCase = true) -> GAL_OWNER_KEY
        text.equals(GAL_OWNER_KEY, ignoreCase = true) -> GAL_OWNER_KEY
        else -> text.lowercase()
    }
}

fun ownerMatchesDocument(userOwnerKey: String, documentOwner: String?): Boolean =
    documentOwnerKey(documentOwner) == userOwnerKey

fun filterMessagesForOwner(messages: List<ChatMessage>, userOwnerKey: String): List<ChatMessage> =
    messages.filter { ownerMatchesDocument(userOwnerKey, it.owner) }

fun filterPagesForOwner(pages: List<PageEntry>, userOwnerKey: String): List<PageEntry> =
    pages.filter { ownerMatchesDocument(userOwnerKey, it.owner) }

fun filterSavedForOwner(snippets: List<SavedSnippet>, userOwnerKey: String): List<SavedSnippet> =
    snippets.filter { ownerMatchesDocument(userOwnerKey, it.owner) }