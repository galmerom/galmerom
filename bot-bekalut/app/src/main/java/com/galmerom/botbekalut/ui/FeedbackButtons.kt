package com.galmerom.botbekalut.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.galmerom.botbekalut.domain.FeedbackRating
import com.galmerom.botbekalut.domain.feedbackButtonStates

/**
 * Subtle flat feedback row shown below a message or below one digest item.
 *
 * The row is aligned to the End side, which is the physical left in the app's
 * RTL layout. The thumbs are small monochrome outline icons (17dp inside a
 * 40dp touch target): muted, dimmed gray when unselected so they blend into the white card (1.1.0),
 * softly tinted with the theme primary color when selected. Tapping the
 * selected thumb again clears the rating (see domain `feedbackMutation`);
 * the Firestore write/toggle behavior is unchanged.
 */
@Composable
fun FeedbackButtons(
    rating: String?,
    onRate: (FeedbackRating) -> Unit,
    modifier: Modifier = Modifier,
) {
    val states = feedbackButtonStates(rating)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
    ) {
        FeedbackThumb(
            icon = Icons.Outlined.ThumbUp,
            selected = states.upSelected,
            contentDescription = "דירוג חיובי",
            onClick = { onRate(FeedbackRating.Up) },
        )
        FeedbackThumb(
            icon = Icons.Outlined.ThumbDown,
            selected = states.downSelected,
            contentDescription = "דירוג שלילי",
            onClick = { onRate(FeedbackRating.Down) },
        )
    }
}

@Composable
private fun FeedbackThumb(
    icon: ImageVector,
    selected: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(40.dp)
            .then(
                if (selected) {
                    Modifier
                        .clip(CircleShape)
                        .background(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        )
                } else {
                    Modifier
                },
            ),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
            },
            modifier = Modifier.size(17.dp),
        )
    }
}
