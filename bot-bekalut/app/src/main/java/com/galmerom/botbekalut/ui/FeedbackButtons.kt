package com.galmerom.botbekalut.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.galmerom.botbekalut.domain.FeedbackRating
import com.galmerom.botbekalut.domain.FeedbackUpState
import com.galmerom.botbekalut.domain.feedbackButtonStates

/** Selected אגודל למעלה (good): clear yellow, distinct from blue and dark green. */
val FeedbackGoodYellow = Color(0xFFF9A825)
val FeedbackGoodYellowBackground = Color(0xFFFFF59D)

/** Excellent אגודל למעלה (two-second hold): dark green. */
val FeedbackExcellentGreen = Color(0xFF1B5E20)
val FeedbackExcellentGreenBackground = Color(0xFFC8E6C9)

/**
 * Subtle flat feedback row shown below a message or below one digest item.
 *
 * The row is aligned to the End side, which is the physical left in the app's
 * RTL layout. The thumbs are small monochrome outline icons (17dp inside a
 * 40dp touch target), muted gray when unselected. A selected אגודל למעלה is clear
 * yellow for a good article and dark green for an excellent one (1.1.6,
 * R161-6/R161-7): a normal tap toggles `up`, holding אגודל למעלה for two seconds
 * marks `super_up`, and a normal tap on the dark green clears the rating.
 * אגודל למטה is unchanged. The same row is used everywhere rating buttons appear.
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
        UpThumb(
            upState = states.upState,
            onTap = { onRate(FeedbackRating.Up) },
            onLongPress = { onRate(FeedbackRating.SuperUp) },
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
private fun UpThumb(
    upState: FeedbackUpState,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val (iconTint, background, description) = when (upState) {
        FeedbackUpState.Unselected -> Triple(
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
            Color.Transparent,
            "דירוג חיובי",
        )
        FeedbackUpState.Good -> Triple(
            FeedbackGoodYellow,
            FeedbackGoodYellowBackground,
            "דירוג חיובי, כתבה טובה",
        )
        FeedbackUpState.Excellent -> Triple(
            FeedbackExcellentGreen,
            FeedbackExcellentGreenBackground,
            "כתבה מצוינת",
        )
    }
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(background)
            .twoSecondLongPress(onTap = onTap, onLongPress = onLongPress)
            .semantics {
                role = Role.Button
                selected = upState != FeedbackUpState.Unselected
                stateDescription = description
                onClick(label = description) { onTap(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.ThumbUp,
            contentDescription = description,
            tint = iconTint,
            modifier = Modifier.size(17.dp),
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
            )
            .semantics {
                this.selected = selected
                stateDescription = contentDescription
            },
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
