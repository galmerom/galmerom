package com.galmerom.meetupspeakers

/**
 * Plain Hebrew text for sharing a speaker list (D1), for example via
 * WhatsApp or email. First line: «שם הרשימה (N)», then one numbered
 * block per speaker separated by a blank line. Missing role/company,
 * city or LinkedIn lines are skipped.
 */
fun listShareText(listName: String, speakers: List<Speaker>): String {
    val builder = StringBuilder()
    builder.append(listName.trim()).append(" (").append(speakers.size).append(")")
    speakers.forEachIndexed { index, speaker ->
        builder.append("\n\n")
        builder.append(index + 1).append(". ").append(speaker.name.trim())
        val companyTitle = speaker.companyTitle.trim()
        if (companyTitle.isNotEmpty()) {
            builder.append("\n").append(companyTitle)
        }
        val city = speaker.displayCity?.trim().orEmpty()
        if (city.isNotEmpty()) {
            builder.append("\n").append(city)
        }
        // R106-7: Sharon's rating only when a valid 1..5 rating exists.
        validRating(speaker.sharonRating)?.let { rating ->
            builder.append("\n").append("ציון של שרון: ").append(rating).append("★")
        }
        val linkedin = speaker.linkedinUrl.trim()
        if (linkedin.isNotEmpty()) {
            builder.append("\n").append(linkedin)
        }
    }
    return builder.toString()
}

/** Position label for previous/next navigation, for example «3 מתוך 8» (D2). */
fun prevNextPositionText(index: Int, total: Int): String = "${index + 1} מתוך $total"
