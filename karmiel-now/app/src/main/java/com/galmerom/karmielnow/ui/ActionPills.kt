package com.galmerom.karmielnow.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.R

/** One shared rounded pill action (R109-1). Light green, green content, wraps in [ActionPillRow]. */
@Composable
fun ActionPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    wazeIcon: Boolean = false,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 40.dp),
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            when {
                wazeIcon -> Icon(
                    painterResource(R.drawable.ic_waze),
                    contentDescription = label,
                    modifier = Modifier.size(20.dp),
                    tint = Color.Unspecified,
                )
                icon != null -> Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp))
            }
            Text(label, modifier = Modifier.padding(start = 5.dp), maxLines = 1)
        }
    }
}

/** Wrapping row of [ActionPill]s; pills move to the next line instead of clipping at large fonts. */
@Composable
fun ActionPillRow(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
    }
}

@Composable
fun CallPill(onClick: () -> Unit, modifier: Modifier = Modifier) =
    ActionPill("חיוג", onClick, modifier, icon = Icons.Outlined.Phone)

@Composable
fun SharePill(onClick: () -> Unit, modifier: Modifier = Modifier) =
    ActionPill("שיתוף", onClick, modifier, icon = Icons.Outlined.Share)

@Composable
fun WebsitePill(label: String = "לאתר", onClick: () -> Unit, modifier: Modifier = Modifier) =
    ActionPill(label, onClick, modifier, icon = Icons.AutoMirrored.Outlined.OpenInNew)

@Composable
fun CalendarPill(onClick: () -> Unit, modifier: Modifier = Modifier) =
    ActionPill("ליומן", onClick, modifier, icon = Icons.Outlined.CalendarMonth)

@Composable
fun TicketsPill(onClick: () -> Unit, modifier: Modifier = Modifier) =
    ActionPill("כרטיסים", onClick, modifier, icon = Icons.Outlined.ConfirmationNumber)
