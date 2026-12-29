package com.galmerom.karmielnow.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.domain.DealBenefit
import com.galmerom.karmielnow.domain.DealChain
import com.galmerom.karmielnow.domain.formatDiscountPct
import com.galmerom.karmielnow.domain.sortedDealBenefits

/**
 * R110-9/R110-5: one benefit in its own rounded box, with the how-to-use
 * text shortened behind «עוד תנאים» and a rounded filled «להטבה» button.
 */
@Composable
fun DealBenefitBox(benefit: DealBenefit, onOpenUrl: (String) -> Unit) {
    var expanded by remember(benefit) { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val club = benefit.clubHe.ifBlank { benefit.club }
        if (club.isNotBlank()) {
            Text(club, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        val bits = listOfNotNull(
            benefit.discountPct?.let { "עד ${formatDiscountPct(it)}%" },
            benefit.formHe.ifBlank { null },
            benefit.limits,
            benefit.onlineHe,
            benefit.validUntil,
        )
        if (bits.isNotEmpty()) Text(bits.joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
        // R110-5: how to use the benefit, shortened with «עוד תנאים» to expand.
        benefit.howToUse?.takeIf { it.isNotBlank() }?.let { howToUse ->
            val shortened = howToUse.length > 90 && !expanded
            Text(
                if (shortened) howToUse.take(90).trimEnd() + "…" else howToUse,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (howToUse.length > 90) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "פחות תנאים" else "עוד תנאים")
                }
            }
        }
        benefit.url?.takeIf { it.isNotBlank() }?.let { url ->
            Button(onClick = { onOpenUrl(url) }, shape = RoundedCornerShape(50)) {
                Text("להטבה", maxLines = 1, softWrap = false)
            }
        }
    }
}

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
                        DealBenefitBox(benefit) { url -> openHttp(context, url) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("סגור") } },
    )
}
