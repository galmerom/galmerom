@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.galmerom.voicenotebook.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun RecordBar(
    recording: Boolean,
    elapsedLabel: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (recording) {
            Text("מקליט $elapsedLabel", color = MaterialTheme.colorScheme.primary)
        }
        Surface(
            onClick = onToggle,
            modifier = Modifier.padding(top = 6.dp).size(88.dp).clip(CircleShape),
            shape = CircleShape,
            color = if (recording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (recording) Icons.Filled.Stop else Icons.Filled.Mic,
                    contentDescription = if (recording) "עצור" else "הקלט רעיון",
                    tint = Color.White,
                    modifier = Modifier.size(42.dp),
                )
            }
        }
    }
}
