package com.galmerom.voicenotebook.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.galmerom.voicenotebook.data.IdeaEntity
import com.galmerom.voicenotebook.data.IdeaStatus

@Composable
fun IdeaCard(
    idea: IdeaEntity,
    categoryName: String?,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val container by animateColorAsState(
        if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
        else MaterialTheme.colorScheme.surface,
        label = "idea-highlight",
    )
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = container),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                text = idea.title.ifBlank { "רעיון חדש" },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (categoryName != null || idea.status == IdeaStatus.DONE.name) {
                val bits = listOfNotNull(categoryName, IdeaStatus.fromStorage(idea.status).label.takeIf { idea.status == IdeaStatus.DONE.name })
                Text(bits.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (idea.text.isNotBlank()) {
                Text(
                    idea.text,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (idea.pendingTranscription) {
                Text("ממתין לתמלול", color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
            }
            idea.transcriptionError?.let { error ->
                Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 4.dp))
            }
            idea.reminderAt?.let { at ->
                Text("תזכורת ${formatWhen(at)}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}
