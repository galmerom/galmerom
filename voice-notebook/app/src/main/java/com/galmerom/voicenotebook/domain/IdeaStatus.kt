package com.galmerom.voicenotebook.domain

enum class IdeaStatus {
    NEW,
    IN_PROGRESS,
    DONE,
    ;

    fun label(): String = when (this) {
        NEW -> "חדש"
        IN_PROGRESS -> "בטיפול"
        DONE -> "נעשה"
    }

    companion object {
        fun fromStored(value: String): IdeaStatus = entries.firstOrNull { it.name == value } ?: NEW
    }
}
