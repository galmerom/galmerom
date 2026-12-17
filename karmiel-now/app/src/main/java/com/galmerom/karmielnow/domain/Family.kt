package com.galmerom.karmielnow.domain

/**
 * Google accounts that may open the app. The same addresses belong in
 * `firestore.rules` (`isFamily`). Other kids' addresses are not listed yet.
 */
val FAMILY_EMAILS: Set<String> = setOf(
    "energy2@gmail.com",
    "sharon.gold@gmail.com",
    "meromayelet@gmail.com",
    "shxboxgames@gmail.com",
)

/** Web client of Firebase project `bot-bekalut`. Public OAuth client id, not an API key. */
const val WEB_CLIENT_ID = "797629258178-bg0gokehgjnhubeq10iv3fuj38vm8uls.apps.googleusercontent.com"

const val PLACEHOLDER_API_KEY = "REPLACE_AFTER_FIREBASE_APP_REGISTRATION"

fun isFamilyEmail(email: String?): Boolean =
    email != null && FAMILY_EMAILS.any { it.equals(email, ignoreCase = true) }

enum class UserRole {
    FAMILY,
    RELATIVE,
}

/** FAMILY_EMAILS always win; otherwise use the `kn_roles` doc role when present. */
fun resolveRole(email: String?, rolesDocRole: String?): UserRole? {
    if (isFamilyEmail(email)) return UserRole.FAMILY
    return when (rolesDocRole?.trim()?.lowercase()) {
        "family" -> UserRole.FAMILY
        "relative" -> UserRole.RELATIVE
        else -> null
    }
}

fun canSeeDeals(role: UserRole?): Boolean = role == UserRole.FAMILY

const val MED_EMAIL = "energy2@gmail.com"

fun isMedUser(role: UserRole?): Boolean = role != null
