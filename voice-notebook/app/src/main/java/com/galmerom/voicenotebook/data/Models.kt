package com.galmerom.voicenotebook.data

enum class IdeaStatus(val label: String) {
    NEW("חדש"),
    IN_PROGRESS("בטיפול"),
    DONE("נעשה"),
    ;

    companion object {
        fun fromStorage(value: String): IdeaStatus =
            entries.firstOrNull { it.name == value } ?: NEW
    }
}

object Defaults {
    val categories: List<String> = listOf(
        "אפליקציות וסקריפטים",
        "השקעות",
        "בית ומשפחה",
        "קניות",
        "רעיונות לסיפור",
        "תובנות",
        "לא לשכוח",
        "דברים לאמא",
        "דברים לבית",
    )

    const val FALLBACK_CATEGORY = "לא לשכוח"
}
