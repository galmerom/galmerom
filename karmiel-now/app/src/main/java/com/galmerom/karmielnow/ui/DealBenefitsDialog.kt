package com.galmerom.karmielnow.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import com.galmerom.karmielnow.domain.DealChain
import com.galmerom.karmielnow.domain.sortedDealBenefits

@Composable
fun DealBenefitsDialog(chains: List<DealChain>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val title = chains.map { it.nameHe }.filter { it.isNotBlank() }.distinct().joinToString(" · ").ifBlank { "הטבות" }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = { Text(title) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                chains.forEach { chain ->
                    if (chains.size > 1 && chain.nameHe.isNotBlank()) {
                        Text(chain.nameHe, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                    }
                    if (chain.benefits.isEmpty()) {
                        Text("אין הטבות שמורות לרשת הזאת.")
                    }
                    sortedDealBenefits(chain).forEach { benefit ->
                        val club = benefit.clubHe.ifBlank { benefit.club }
                        if (club.isNotBlank()) Text(club, style = MaterialTheme.typography.titleSmall)
                        val bits = listOfNotNull(
                            benefit.formHe.ifBlank { null },
                            benefit.discountPct?.let { "עד ${it.toInt()}%" },
                            benefit.limits,
                            benefit.onlineHe,
                            benefit.validUntil,
                        )
                        if (bits.isNotEmpty()) Text(bits.joinToString(" · "))
                        benefit.url?.let { url ->
                            TextButton(onClick = { openHttp(context, url) }) { Text("להטבה") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("סגור") } },
    )
}
