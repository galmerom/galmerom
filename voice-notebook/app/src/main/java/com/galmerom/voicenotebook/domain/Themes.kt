package com.galmerom.voicenotebook.domain

data class ThemeOption(
    val id: String,
    val name: String,
    val accent: Long,
    val background: Long,
    val surface: Long,
)

object Themes {
    val options: List<ThemeOption> = listOf(
        ThemeOption("blue", "כחול", 0xFF1565C0, 0xFFE7F1FB, 0xFFF8FBFF),
        ThemeOption("green", "ירוק", 0xFF2E7D32, 0xFFE7F6EA, 0xFFF7FBF7),
        ThemeOption("purple", "סגול", 0xFF6A1B9A, 0xFFF6E9FA, 0xFFFDF9FE),
        ThemeOption("orange", "כתום", 0xFFE65100, 0xFFFFF1E6, 0xFFFFFBF7),
        ThemeOption("teal", "טורקיז", 0xFF00796B, 0xFFE5F6F4, 0xFFF6FCFB),
        ThemeOption("rose", "ורוד", 0xFFC2185B, 0xFFFDE7EF, 0xFFFFF8FA),
    )

    fun byId(id: String): ThemeOption = options.firstOrNull { it.id == id } ?: options.first()
}
