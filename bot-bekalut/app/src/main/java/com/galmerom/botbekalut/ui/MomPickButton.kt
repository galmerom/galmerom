package com.galmerom.botbekalut.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galmerom.botbekalut.domain.FeedbackRating
import com.galmerom.botbekalut.domain.MomPickStatus
import com.galmerom.botbekalut.domain.momPickExpandedFromState
import com.galmerom.botbekalut.domain.momPickStatusFromState

/** Gap between the thumbs pair and the «לאמא» pill, per the approved mockup. */
val MomPickGap = 56.dp

/**
 * Flat «לאמא» toggle pill (1.0.14), matching the subtle outline style of the
 * feedback thumbs: thin muted border and muted text when unselected, soft
 * `primaryContainer` tint with `primary` text and a ✓ when selected. About
 * 30dp tall at the base font size; it grows with the app font scale instead
 * of clipping. A sent pick stays selected and inactive (the tap only
 * explains «כבר נשלח», handled by the caller).
 */
@Composable
fun MomPickButton(
    status: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongPress: (() -> Unit)? = null,
) {
    val pickStatus = momPickStatusFromState(status)
    val expanded = momPickExpandedFromState(status)
    val isSelected = pickStatus != null
    val shape = RoundedCornerShape(percent = 50)
    val description = when {
        pickStatus == null -> "סמן לאמא"
        pickStatus == MomPickStatus.Sent && expanded -> "כבר נשלח לאמא, הרחבה פתוחה"
        pickStatus == MomPickStatus.Sent -> "כבר נשלח לאמא"
        expanded -> "מסומן לאמא, הרחבה פתוחה, לחיצה לביטול"
        else -> "מסומן לאמא, לחיצה לביטול"
    }
    Box(
        modifier = modifier
            .heightIn(min = 30.dp)
            .clip(shape)
            .then(
                if (isSelected) {
                    Modifier.background(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    )
                } else {
                    Modifier.border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        shape = shape,
                    )
                },
            )
            .then(
                if (onLongPress != null) {
                    // Two-second hold marks «לאמא, פתוח» (R161-20); a
                    // short press is the normal tap, a scroll neither.
                    Modifier.twoSecondLongPress(
                        onTap = onClick,
                        onLongPress = onLongPress,
                    )
                } else {
                    Modifier.clickable(onClick = onClick)
                },
            )
            .semantics {
                role = Role.Button
                contentDescription = description
                selected = isSelected
                onClick(label = description) { onClick(); true }
            }
            .padding(horizontal = 12.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = when {
                isSelected && expanded -> "✓ לאמא ⤢"
                isSelected -> "✓ לאמא"
                else -> "לאמא"
            },
            fontSize = 14.sp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
            },
            maxLines = 1,
        )
    }
}

/**
 * «העתק פוסט» icon (1.0.22): flat outline copy icon in the same style and
 * size as the 👍👎 icons (17dp in a 40dp touch target, muted tint). Tap
 * copies the whole post of its row; long press shares it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CopyPostButton(
    onCopyPost: () -> Unit,
    onSharePost: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .combinedClickable(
                onClick = onCopyPost,
                onLongClick = onSharePost,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.ContentCopy,
            contentDescription = "העתק פוסט",
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.size(17.dp),
        )
    }
}

/**
 * Visible «שיתוף» icon button (A104-2, 1.1.1): one tap opens the Android
 * share sheet for the post, right next to the Copy button — no long press
 * needed. Same flat style/size as [CopyPostButton].
 */
@Composable
fun SharePostButton(
    onSharePost: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clickable(onClick = onSharePost)
            .semantics { contentDescription = "שיתוף" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Share,
            contentDescription = "שיתוף",
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.size(17.dp),
        )
    }
}

/**
 * Visible «שתף כתמונה» icon button (R7-2, 1.1.1), next to «שיתוף»: renders
 * the post as an image card and shares it. Same flat style/size as
 * [CopyPostButton].
 */
@Composable
fun ShareImageButton(
    onShareImage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clickable(onClick = onShareImage)
            .semantics { contentDescription = "שתף כתמונה" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Image,
            contentDescription = "שתף כתמונה",
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.size(17.dp),
        )
    }
}

/**
 * Bottom action row of one article: the flat 👍👎 pair at the physical left
 * (End in RTL) and, when [momStatus] is non-null or [onToggleMomPick] is
 * set, the «לאמא» pill about 56dp to their right. In the RTL row the pill
 * comes first so it lands right of the thumbs.
 *
 * The «העתק פוסט» icon sits at the physical right end of the row (1.0.22):
 * in RTL the first child lands at the right edge, so it comes first, then a
 * weighted spacer pushes «לאמא» and the thumbs to the physical left, where
 * they stay exactly as before.
 */
@Composable
fun ArticleActionRow(
    rating: String?,
    onRate: ((FeedbackRating) -> Unit)?,
    momStatus: String? = null,
    onToggleMomPick: ((expanded: Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
    onCopyPost: (() -> Unit)? = null,
    onSharePost: (() -> Unit)? = null,
    onShareImage: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
    ) {
        if (onCopyPost != null) {
            CopyPostButton(onCopyPost = onCopyPost, onSharePost = onSharePost)
            // Visible «שיתוף» (A104-2) and «שתף כתמונה» (R7-2) right next
            // to Copy; the long press on Copy still shares too.
            if (onSharePost != null) {
                SharePostButton(onSharePost = onSharePost)
            }
            if (onShareImage != null) {
                ShareImageButton(onShareImage = onShareImage)
            }
            Spacer(Modifier.weight(1f))
        }
        if (onToggleMomPick != null) {
            MomPickButton(status = momStatus,
                onClick = { onToggleMomPick(false) },
                onLongPress = { onToggleMomPick(true) })
            Spacer(Modifier.width(MomPickGap))
        }
        if (onRate != null) {
            FeedbackButtons(rating = rating, onRate = onRate)
        }
    }
}
