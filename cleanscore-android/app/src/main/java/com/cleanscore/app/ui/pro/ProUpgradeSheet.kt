package com.cleanscore.app.ui.pro

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cleanscore.app.billing.ProFeature
import com.cleanscore.app.ui.theme.CleanTheme

private fun ProFeature.icon(): ImageVector = when (this) {
    ProFeature.MORE_PLAYERS -> Icons.Rounded.Groups
    ProFeature.ROSTERS_PRESETS -> Icons.Rounded.Style
    ProFeature.STATS -> Icons.Rounded.Insights
    ProFeature.SECRET_BIDS -> Icons.Rounded.VisibilityOff
    ProFeature.THEMES -> Icons.Rounded.Palette
    ProFeature.PRO_TOOLS -> Icons.Rounded.Casino
    ProFeature.CLEAN_EXPORTS -> Icons.Rounded.Image
}

/** Single-screen, dismissible upgrade sheet. Shown only when the user taps something Pro. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProUpgradeSheet(
    highlighted: ProFeature,
    price: String,
    busy: Boolean,
    onBuy: () -> Unit,
    onRestore: () -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(56.dp)
                    .background(CleanTheme.colors.leader.copy(alpha = 0.18f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = CleanTheme.colors.leader, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text("CleanScore Pro", style = MaterialTheme.typography.headlineMedium)
            Text(
                "One-time unlock. No subscription, no ads, no account — ever.",
                style = MaterialTheme.typography.bodyMedium,
                color = CleanTheme.colors.muted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            ProFeature.entries.forEach { feature ->
                val isHighlighted = feature == highlighted
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .then(
                            if (isHighlighted) {
                                Modifier
                                    .background(CleanTheme.colors.leader.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                                    .border(1.dp, CleanTheme.colors.leader.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(
                        feature.icon(), null,
                        tint = if (isHighlighted) CleanTheme.colors.leader else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        feature.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isHighlighted) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onBuy,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("Unlock Pro — $price", style = MaterialTheme.typography.titleMedium)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onRestore, enabled = !busy) { Text("Restore Purchases") }
                TextButton(onClick = onDismiss) { Text("Not now") }
            }
            Text(
                "Your game is untouched — close this anytime. Everything free stays free.",
                style = MaterialTheme.typography.bodySmall,
                color = CleanTheme.colors.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 16.dp),
            )
        }
    }
}
