package com.galmerom.botbekalut.domain

/** Short key stored on Firestore docs for Gal's account. */
const val GAL_OWNER_KEY = "gal"

const val RINA_EMAIL = "rina.merom@gmail.com"

/** Short key for Gal's mother on shared Firestore data. */
const val RINA_OWNER_KEY = "rina"

val ALLOWED_SIGN_IN_EMAILS = setOf(ALLOWED_EMAIL, RINA_EMAIL)

fun isAllowedSignInEmail(email: String?): Boolean =
    email != null && ALLOWED_SIGN_IN_EMAILS.any { email.equals(it, ignoreCase = true) }

/** Owner key for the signed-in user. */
fun ownerKeyForEmail(email: String?): String =
    when {
        email.equals(RINA_EMAIL, ignoreCase = true) -> RINA_OWNER_KEY
        else -> GAL_OWNER_KEY
    }

/**
 * Normalizes the optional Firestore `owner` field. Missing/blank means Gal (backwards compatible).
 */
fun documentOwnerKey(raw: String?): String =
    when {
        raw.isNullOrBlank() -> GAL_OWNER_KEY
        raw.equals(RINA_EMAIL, ignoreCase = true) -> RINA_OWNER_KEY
        raw.equals(RINA_OWNER_KEY, ignoreCase = true) -> RINA_OWNER_KEY
        raw.equals(ALLOWED_EMAIL, ignoreCase = true) -> GAL_OWNER_KEY
        raw.equals(GAL_OWNER_KEY, ignoreCase = true) -> GAL_OWNER_KEY
        else -> raw.trim().lowercase()
    }

fun ownerMatchesDocument(userOwnerKey: String, documentOwner: String?): Boolean =
    documentOwnerKey(documentOwner) == userOwnerKey

fun filterMessagesForOwner(messages: List<ChatMessage>, userOwnerKey: String): List<ChatMessage> =
    messages.filter { ownerMatchesDocument(userOwnerKey, it.owner) }

fun filterPagesForOwner(pages: List<PageEntry>, userOwnerKey: String): List<PageEntry> =
    pages.filter { ownerMatchesDocument(userOwnerKey, it.owner) }

fun filterSavedForOwner(snippets: List<SavedSnippet>, userOwnerKey: String): List<SavedSnippet> =
    snippets.filter { ownerMatchesDocument(userOwnerKey, it.owner) }