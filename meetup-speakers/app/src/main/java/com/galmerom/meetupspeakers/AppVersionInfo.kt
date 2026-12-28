package com.galmerom.meetupspeakers

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Version helpers reading BuildConfig (requires buildFeatures { buildConfig = true }, already set in app/build.gradle.kts).
 * Use [AppVersionFooter] at the bottom of the drawer or settings screen so Gal can tell which build is installed.
 */
object AppVersionInfo {
    val versionName: String get() = BuildConfig.VERSION_NAME
    val versionCode: Int get() = BuildConfig.VERSION_CODE
    val label: String get() = AppConfig.APP_NAME + " " + versionName + " (" + versionCode + ")"
}

@Composable
fun AppVersionFooter(modifier: Modifier = Modifier) {
    Text(
        text = "גרסה " + BuildConfig.VERSION_NAME,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}
