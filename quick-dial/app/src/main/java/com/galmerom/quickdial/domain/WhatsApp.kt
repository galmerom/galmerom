package com.galmerom.quickdial.domain

const val WHATSAPP_PACKAGE = "com.whatsapp"
const val WHATSAPP_BUSINESS_PACKAGE = "com.whatsapp.w4b"
const val WHATSAPP_MIME = "vnd.android.cursor.item/vnd.com.whatsapp.profile"
const val WHATSAPP_BUSINESS_MIME = "vnd.android.cursor.item/vnd.com.whatsapp.w4b.profile"

/** One WhatsApp data row of a contact, as read from the contacts provider. */
data class WhatsAppRow(
    val rowId: Long,
    val mimeType: String,
    val data1: String?,
) {
    val packageName: String
        get() = if (mimeType == WHATSAPP_BUSINESS_MIME) {
            WHATSAPP_BUSINESS_PACKAGE
        } else {
            WHATSAPP_PACKAGE
        }

    val isBusiness: Boolean get() = mimeType == WHATSAPP_BUSINESS_MIME

    /** Content URI of this row, opened only as the last fallback. */
    val dataUri: String get() = "content://com.android.contacts/data/$rowId"
}

/** Another phone number of the same contact. */
data class ContactNumber(
    val number: String,
    val mobile: Boolean = false,
    val primary: Boolean = false,
)

/** One concrete way to open WhatsApp, tried in plan order. */
sealed interface WhatsAppAttempt {
    /**
     * Open a chat by number. [url] is a `https://wa.me/<digits>` link or a
     * `whatsapp://send?phone=<digits>` link. [packageName] pins the attempt
     * to WhatsApp or WhatsApp Business; null leaves the choice to Android.
     */
    data class Phone(
        val digits: String,
        val url: String,
        val packageName: String?,
    ) : WhatsAppAttempt

    /** Open the contact's own WhatsApp profile row in Contacts. */
    data class Profile(
        val dataUri: String,
        val mimeType: String,
        val packageName: String,
    ) : WhatsAppAttempt
}

/**
 * Ordered attempts for one double-tap. An empty plan means WhatsApp is not
 * defined for the contact: no usable number and no WhatsApp row.
 */
data class WhatsAppPlan(val attempts: List<WhatsAppAttempt> = emptyList()) {
    val isEmpty: Boolean get() = attempts.isEmpty()
}

/** At most this many distinct numbers are tried, best first. */
private const val MAX_NUMBER_CANDIDATES = 5

/**
 * Build the attempt plan for a double-tap. Opening by phone number is
 * preferred over the Contacts profile row, which can be stale, duplicated
 * after a contact merge, or point at a removed account:
 *
 * 1. the WhatsApp row `DATA1` jid number (regular rows before Business rows,
 *    then by row id, so the choice is deterministic),
 * 2. the tile's stored number,
 * 3. another mobile number of the contact, then any other number.
 *
 * Each number is tried as `wa.me` pinned to the matching WhatsApp package
 * (when a row says which one), then `whatsapp://send` pinned the same way,
 * then `wa.me` with no package. The profile rows come last, so they are
 * reached only when no valid number exists or every number attempt failed.
 */
fun whatsAppPlan(
    rows: List<WhatsAppRow>,
    tileNumber: String,
    contactNumbers: List<ContactNumber> = emptyList(),
): WhatsAppPlan {
    val sortedRows = rows.sortedWith(compareBy({ it.isBusiness }, { it.rowId }))
    val preferredPackage = sortedRows.firstOrNull()?.packageName

    // Distinct numbers in priority order, each with the package it came from.
    val numbers = mutableListOf<Pair<String, String?>>()
    fun addNumber(digits: String?, packageName: String?) {
        if (digits.isNullOrBlank()) return
        if (numbers.any { it.first == digits }) return
        numbers += digits to packageName
    }
    for (row in sortedRows) {
        addNumber(whatsAppDigitsFromData1(row.data1), row.packageName)
    }
    addNumber(whatsAppDigits(tileNumber), preferredPackage)
    val orderedContactNumbers = contactNumbers.withIndex()
        .sortedWith(
            compareBy(
                { if (it.value.mobile) 0 else 1 },
                { if (it.value.primary) 0 else 1 },
                { it.index },
            ),
        )
        .map { it.value }
    for (contactNumber in orderedContactNumbers) {
        addNumber(whatsAppDigits(contactNumber.number), preferredPackage)
    }

    val attempts = mutableListOf<WhatsAppAttempt>()
    for ((digits, packageName) in numbers.take(MAX_NUMBER_CANDIDATES)) {
        if (packageName != null) {
            attempts += WhatsAppAttempt.Phone(digits, "https://wa.me/$digits", packageName)
            attempts += WhatsAppAttempt.Phone(
                digits,
                "whatsapp://send?phone=$digits",
                packageName,
            )
        }
        attempts += WhatsAppAttempt.Phone(digits, "https://wa.me/$digits", null)
    }
    for (row in sortedRows) {
        attempts += WhatsAppAttempt.Profile(row.dataUri, row.mimeType, row.packageName)
    }
    return WhatsAppPlan(attempts.distinct())
}

/**
 * Try each attempt in order until one starts. [tryStart] returns false when
 * starting that attempt failed (no such app, security refusal, or any other
 * failure); the next attempt is then tried automatically, in either
 * direction: a failed number attempt falls through to the profile row, and a
 * failed profile attempt falls through to a number attempt. Returns true when
 * an attempt started, false when every attempt failed (or there were none),
 * which is when the caller shows an error.
 */
fun tryWhatsAppAttempts(
    attempts: List<WhatsAppAttempt>,
    tryStart: (WhatsAppAttempt) -> Boolean,
): Boolean {
    for (attempt in attempts) {
        if (tryStart(attempt)) return true
    }
    return false
}
