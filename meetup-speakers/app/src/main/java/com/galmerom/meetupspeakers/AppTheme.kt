package com.galmerom.meetupspeakers

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * The five light color themes (side menu). There is no dark mode, and the system dark
 * setting must never change the theme. Each theme changes both the accent and the background tint.
 */
enum class AppThemeId(
    val storedValue: String,
    val hebrew: String,
    val accentArgb: Long,
    val backgroundArgb: Long,
    val surfaceTintArgb: Long,
) {
    BLUE("blue", "כחול", 0xFF1565C0, 0xFFF2F6FC, 0xFFE3EDF9),
    OCEAN("ocean", "אוקיינוס", 0xFF00838F, 0xFFEFF8F8, 0xFFD9EFEF),
    SAGE("sage", "מרווה", 0xFF558B2F, 0xFFF4F8EF, 0xFFE4EEDB),
    LILAC("lilac", "לילך", 0xFF7B1FA2, 0xFFF8F2FC, 0xFFEDDFF5),
    WARM("warm", "חמים", 0xFFD84315, 0xFFFCF4EE, 0xFFF7E3D6);

    companion object {
        val DEFAULT = BLUE
        fun fromStored(value: String?): AppThemeId = entries.firstOrNull { it.storedValue == value } ?: DEFAULT
    }
}

/** Four font sizes. Text can only be enlarged, never below the regular size. Default: גדול. */
enum class FontSizeLevel(val storedValue: String, val hebrew: String, val scale: Float) {
    NORMAL("normal", "בינוני", 1.0f),
    LARGE("large", "גדול", 1.15f),
    VERY_LARGE("very_large", "גדול מאוד", 1.32f),
    HUGE("huge", "ענק", 1.52f);

    companion object {
        val DEFAULT = LARGE
        fun fromStored(value: String?): FontSizeLevel = entries.firstOrNull { it.storedValue == value } ?: DEFAULT

        /** A raw stored scale can never shrink text below the regular size. */
        fun clampScale(raw: Float): Float = if (raw.isNaN() || raw < 1.0f) 1.0f else raw
    }
}

/** App text scale. The Android system font scale is intentionally ignored. */
fun effectiveFontScale(fontSize: FontSizeLevel): Float = FontSizeLevel.clampScale(fontSize.scale)

/** Status and badge colors stay constant across all five themes (QA-21). */
object StatusColors {
    val outreachNotContacted = Color(0xFF5A6B84)
    val outreachContacted = Color(0xFF1565C0)
    val outreachAgreed = Color(0xFF2E7D32)
    val outreachDeclined = Color(0xFFC62828)
    val outreachSpokeHere = Color(0xFF6A1B9A)
    val interesting = Color(0xFF2E7D32)
    val irrelevant = Color(0xFFC62828)
    val meetupCountCircle = Color(0xFF2E7D32)
    val northBadge = Color(0xFF2E7D32)
    val newThisWeek = Color(0xFFEF6C00)
    val star = Color(0xFFF5A623)
    val ratingPillBackground = Color(0xFFFFF1D6)
    val searchHighlight = Color(0xFFFFF1A8)
}

/** Calm grey-blue speaker-card tags (1.2.0, R106-3), same in all themes. */
object SpeakerTagColors {
    val background = Color(0xFFEEF2F7)
    val content = Color(0xFF475569)
}

/** Visible light-blue active bottom-navigation tab (1.2.0, R106-5). */
object BottomNavColors {
    val container = Color(0xFFF2F6FC)
    val indicator = Color(0xFFB8DAF8)
    val selectedContent = Color(0xFF0D47A1)
    val unselectedContent = Color(0xFF45556C)
}

fun colorSchemeFor(theme: AppThemeId) = lightColorScheme(
    primary = Color(theme.accentArgb),
    onPrimary = Color.White,
    primaryContainer = Color(theme.surfaceTintArgb),
    onPrimaryContainer = Color(theme.accentArgb),
    secondary = Color(theme.accentArgb),
    onSecondary = Color.White,
    secondaryContainer = Color(theme.surfaceTintArgb),
    onSecondaryContainer = Color(0xFF1B2A4A),
    tertiary = Color(theme.accentArgb),
    onTertiary = Color.White,
    tertiaryContainer = Color(theme.surfaceTintArgb),
    onTertiaryContainer = Color(0xFF1B2A4A),
    background = Color(theme.backgroundArgb),
    onBackground = Color(0xFF1B2A4A),
    surface = Color.White,
    onSurface = Color(0xFF1B2A4A),
    surfaceVariant = Color(theme.surfaceTintArgb),
    onSurfaceVariant = Color(0xFF5A6B84),
    surfaceTint = Color(theme.accentArgb),
    outline = Color(0xFFB9C6D8),
    outlineVariant = Color(0xFFD7E1EF),
    surfaceBright = Color.White,
    surfaceDim = Color(theme.surfaceTintArgb),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(theme.backgroundArgb),
    surfaceContainer = Color(theme.surfaceTintArgb),
    surfaceContainerHigh = Color(theme.surfaceTintArgb),
    surfaceContainerHighest = Color(theme.surfaceTintArgb),
)

@Composable
fun AppTheme(
    theme: AppThemeId = AppThemeId.DEFAULT,
    fontSize: FontSizeLevel = FontSizeLevel.DEFAULT,
    content: @Composable () -> Unit,
) {
    val baseDensity = LocalDensity.current
    // Font size can only enlarge (scale >= 1.0 by construction in FontSizeLevel).
    val scaledDensity = Density(
        density = baseDensity.density,
        fontScale = effectiveFontScale(fontSize),
    )
    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        MaterialTheme(colorScheme = colorSchemeFor(theme), content = content)
    }
}
