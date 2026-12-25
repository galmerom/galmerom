package com.galmerom.seriesmovies

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * Light themes only — there is no dark mode and the system dark setting must
 * not change the theme (SPEC 3 / 12.2). Each of the five themes changes both
 * the accent and the background tint; status-tag colors stay constant
 * (see [StatusColors]).
 */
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
    inverseSurface = Color(0xFF1B2A4A),
    inverseOnSurface = Color.White,
    inversePrimary = Color(theme.surfaceTintArgb),
    outline = Color(0xFFB9C6D8),
    outlineVariant = Color(0xFFD7E1EF),
    // Every container level is pinned to the theme tint/white so default
    // Material pink-purple surfaces never leak into bars and cards (075).
    surfaceBright = Color.White,
    surfaceDim = Color(theme.surfaceTintArgb),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(theme.backgroundArgb),
    surfaceContainer = Color(theme.surfaceTintArgb),
    surfaceContainerHigh = Color(theme.surfaceTintArgb),
    surfaceContainerHighest = Color(theme.surfaceTintArgb),
)

/** Status-tag colors: constant across all themes (QA-21). */
object StatusColors {
    val watched = Color(0xFF2E7D32)
    val watching = Color(0xFF1565C0)
    val waiting = Color(0xFF6A1B9A)
    val dropped = Color(0xFF757575)
    val want = Color(0xFF00838F)
    val notForMe = Color(0xFF9E9E9E)
    val newSeason = Color(0xFFEF6C00)
    val moridimAvailable = Color(0xFF2E7D32)
    val moridimMissing = Color(0xFF9E9E9E)
    val withSharon = Color(0xFFAD1457)
    val newBadge = Color(0xFFC62828)
    val canceled = Color(0xFFD84315)
    val navyHeader = Color(0xFF10243E)
    val whatsappGreen = Color(0xFF1FA855)
    val ratingPillBackground = Color(0xFFFFF1D6)
    val ratingPillText = Color(0xFF8A5A00)
    val starAmber = Color(0xFFF5A623)
    val notesCardBackground = Color(0xFFFFF8E1)
    val notesCardBorder = Color(0xFFFF8F00)
    val reasonBoxBackground = Color(0xFFFFFDE7)

    fun forStatus(status: WatchStatus): Color = when (status) {
        WatchStatus.WATCHED -> watched
        WatchStatus.WATCHING -> watching
        WatchStatus.WAITING_NEW_SEASON -> waiting
        WatchStatus.DROPPED -> dropped
        WatchStatus.WANT -> want
        WatchStatus.NOT_FOR_ME -> notForMe
    }
}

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
        fontScale = baseDensity.fontScale * FontSizeLevel.clampScale(fontSize.scale),
    )
    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        MaterialTheme(colorScheme = colorSchemeFor(theme), content = content)
    }
}
