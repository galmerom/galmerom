package com.galmerom.karmielnow.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.R

@Composable
fun WazeButton(
    lat: Double? = null,
    lng: Double? = null,
    wazeUrl: String = "",
    label: String = "Waze",
    modifier: Modifier = Modifier,
) {
    if (wazeUrl.isBlank() && (lat == null || lng == null)) return
    val context = LocalContext.current
    TextButton(
        onClick = { openWaze(context, lat, lng, wazeUrl.ifBlank { null }) },
        modifier = modifier,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(R.drawable.ic_waze),
                contentDescription = label,
                modifier = Modifier.size(22.dp),
                tint = Color.Unspecified,
            )
            Text(label, modifier = Modifier.padding(start = 4.dp))
        }
    }
}