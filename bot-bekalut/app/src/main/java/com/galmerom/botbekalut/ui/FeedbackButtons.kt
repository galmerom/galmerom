package com.galmerom.botbekalut.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galmerom.botbekalut.domain.FEEDBACK_RATING_DOWN
import com.galmerom.botbekalut.domain.FEEDBACK_RATING_UP
import com.galmerom.botbekalut.domain.FeedbackRating

@Composable
fun FeedbackButtons(
    rating: String?,
    onRate: (FeedbackRating) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FeedbackThumb(
            emoji = "👍",
            selected = rating == FEEDBACK_RATING_UP,
            contentDescription = "דירוג חיובי",
            onClick = { onRate(FeedbackRating.Up) },
        )
        FeedbackThumb(
            emoji = "👎",
            selected = rating == FEEDBACK_RATING_DOWN,
            contentDescription = "דירוג שלילי",
            onClick = { onRate(FeedbackRating.Down) },
        )
    }
}

@Composable
private fun FeedbackThumb(
    emoji: String,
    selected: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .then(
                if (selected) {
                    Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                } else {
                    Modifier
                },
            ),
    ) {
        Text(
            text = emoji,
            fontSize = 22.sp,
            modifier = Modifier
                .padding(2.dp)
                .semantics { this.contentDescription = contentDescription },
        )
    }
}
