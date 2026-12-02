package com.galmerom.voicenotebook.ui.theme

import androidx.compose.ui.graphics.Color
import com.galmerom.voicenotebook.data.DEFAULT_THEME_ID

data class NotebookPalette(
    val id: String,
    val name: String,
    val accent: Color,
    val background: Color,
    val surface: Color,
    val ink: Color,
)

val notebookPalettes: List<NotebookPalette> = listOf(
    NotebookPalette("sea", "ים", Color(0xFF0F6E6E), Color(0xFFE5F4F3), Color(0xFFF7FBFB), Color(0xFF123331)),
    NotebookPalette("forest", "יער", Color(0xFF2E7D32), Color(0xFFE7F6E9), Color(0xFFF6FBF6), Color(0xFF1B3A1E)),
    NotebookPalette("sunset", "שקיעה", Color(0xFFC65D12), Color(0xFFFFF1E6), Color(0xFFFFF9F4), Color(0xFF4A2A12)),
    NotebookPalette("grape", "ענב", Color(0xFF6A3E9A), Color(0xFFF4EAFB), Color(0xFFFBF7FD), Color(0xFF2E1844)),
    NotebookPalette("ink", "דיו", Color(0xFF1F4E8C), Color(0xFFE7F0FA), Color(0xFFF6F9FD), Color(0xFF14283F)),
    NotebookPalette("rose", "ורד", Color(0xFFB04262), Color(0xFFFDECEF), Color(0xFFFFF8F8), Color(0xFF4A2030)),
)

fun paletteById(id: String): NotebookPalette =
    notebookPalettes.firstOrNull { it.id == id } ?: notebookPalettes.first { it.id == DEFAULT_THEME_ID }
