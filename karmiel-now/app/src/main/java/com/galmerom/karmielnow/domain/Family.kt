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

const val MED_EMAIL = "energy2@gmail.com"

fun isMedUser(email: String?): Boolean = email != null && MED_EMAIL.equals(email, ignoreCase = true)
