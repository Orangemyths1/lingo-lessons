package com.cleanscore.app.ui.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cleanscore.app.audio.Sfx
import com.cleanscore.app.data.PlayerEntry
import com.cleanscore.app.ui.components.PlayerAvatar
import com.cleanscore.app.ui.theme.CleanTheme
import com.cleanscore.app.ui.theme.onColorFor
import com.cleanscore.app.ui.theme.parseHex
import com.cleanscore.app.ui.theme.rememberFeedback
import com.cleanscore.app.ui.theme.scoreStyle
import com.cleanscore.app.ui.theme.tactileClickable
import kotlinx.coroutines.launch

/**
 * Pass-the-phone blind bidding (Pro). Each player privately enters a bid on a masked keypad and
 * locks it in; when everyone is locked, all cards flip simultaneously (3D Y-axis) and the bids
 * are pinned into the round's grid cells.
 */
@Composable
fun SecretBidDialog(
    players: List<PlayerEntry>,
    round: Int,
    onDismiss: () -> Unit,
    onPin: (Map<Long, Int>) -> Unit,
) {
    val feedback = rememberFeedback()
    val scope = rememberCoroutineScope()
    val bids = remember { mutableStateMapOf<Long, Int>() }
    var entering by remember { mutableStateOf<PlayerEntry?>(null) }
    var revealed by remember { mutableStateOf(false) }
    val flip = remember { Animatable(0f) }
    val allLocked = players.isNotEmpty() && players.all { it.id in bids }

    Dialog(
        onDismissRequest = { if (entering != null) entering = null else onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Secret Bid · Round $round", style = MaterialTheme.typography.titleLarge)
                        Text(
                            when {
                                revealed -> "Bids revealed!"
                                allLocked -> "Everyone's locked in. Flip them together."
                                else -> "Pass the phone. Each player taps their card."
                            },
                            color = CleanTheme.colors.muted,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Cancel secret bids") }
                }
                Spacer(Modifier.height(12.dp))
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(players, key = { it.id }) { p ->
                        BidCard(
                            player = p,
                            locked = p.id in bids,
                            bid = bids[p.id],
                            rotation = flip.value,
                            onTap = { if (!revealed) entering = p },
                        )
                    }
                }
                if (!revealed) {
                    Button(
                        onClick = {
                            revealed = true
                            feedback.confirm(Sfx.CLACK)
                            scope.launch { flip.animateTo(180f, tween(650, easing = FastOutSlowInEasing)) }
                        },
                        enabled = allLocked,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(
                            if (allLocked) "Reveal All Bids" else "${bids.size} / ${players.size} locked in",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                } else {
                    Button(
                        onClick = { feedback.confirm(); onPin(bids.toMap()) },
                        enabled = flip.value >= 179f,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Pin bids to Round $round", style = MaterialTheme.typography.titleMedium) }
                }
            }

            // Private entry panel for one player at a time.
            AnimatedVisibility(
                visible = entering != null,
                enter = fadeIn() + slideInVertically { it / 3 },
                exit = fadeOut() + slideOutVertically { it / 3 },
            ) {
                val p = entering
                if (p != null) {
                    PrivateBidEntry(
                        player = p,
                        initial = bids[p.id],
                        onCancel = { entering = null },
                        onLock = { value ->
                            bids[p.id] = value
                            feedback.confirm(Sfx.CLACK)
                            entering = null
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun BidCard(player: PlayerEntry, locked: Boolean, bid: Int?, rotation: Float, onTap: () -> Unit) {
    val color = parseHex(player.colorHex)
    val density = LocalDensity.current.density
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(0.78f)
            .graphicsLayer {
                rotationY = rotation
                cameraDistance = 14f * density
            }
            .clip(RoundedCornerShape(18.dp))
            .tactileClickable(onClick = onTap),
    ) {
        if (rotation <= 90f) {
            // Face-down side
            Column(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(
                        if (locked) 2.dp else 1.dp,
                        if (locked) color else CleanTheme.colors.border,
                        RoundedCornerShape(18.dp),
                    )
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                PlayerAvatar(player.displayName, player.colorHex, size = 44.dp)
                Spacer(Modifier.height(8.dp))
                Text(player.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Spacer(Modifier.height(10.dp))
                if (locked) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Shield, null, tint = color, modifier = Modifier.size(40.dp))
                        Icon(Icons.Rounded.Lock, "Locked in", tint = onColorFor(color), modifier = Modifier.size(16.dp))
                    }
                    Text("Locked in", color = CleanTheme.colors.muted, style = MaterialTheme.typography.labelMedium)
                } else {
                    Icon(Icons.Rounded.TouchApp, null, tint = CleanTheme.colors.muted)
                    Text(
                        "Tap to Enter Secret Bid",
                        color = CleanTheme.colors.muted,
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            // Revealed side (counter-rotated so it reads correctly)
            Column(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationY = 180f }
                    .background(color)
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(player.displayName, color = onColorFor(color), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text("bids", color = onColorFor(color).copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium)
                Text("${bid ?: 0}", color = onColorFor(color), style = scoreStyle(56, FontWeight.Black))
            }
        }
    }
}

@Composable
private fun PrivateBidEntry(player: PlayerEntry, initial: Int?, onCancel: () -> Unit, onLock: (Int) -> Unit) {
    val feedback = rememberFeedback()
    var digits by remember(player.id) { mutableStateOf(initial?.toString() ?: "") }
    var peek by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PlayerAvatar(player.displayName, player.colorHex, size = 36.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("${player.displayName}'s secret bid", style = MaterialTheme.typography.titleLarge)
                Text("Everyone else, look away 👀", color = CleanTheme.colors.muted)
            }
            IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, "Back") }
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .fillMaxWidth()
                .height(96.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, CleanTheme.colors.border, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                when {
                    digits.isEmpty() -> "—"
                    peek -> digits
                    else -> "•".repeat(digits.length)
                },
                style = scoreStyle(48, FontWeight.Black),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            Icon(Icons.Rounded.Visibility, null, tint = CleanTheme.colors.muted, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                "Hold to peek",
                color = CleanTheme.colors.muted,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.pointerInput(Unit) {
                    detectTapGestures(onPress = {
                        peek = true
                        tryAwaitRelease()
                        peek = false
                    })
                },
            )
        }
        Spacer(Modifier.height(16.dp))
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "C"))
        rows.forEach { row ->
            Row(
                Modifier.fillMaxWidth().height(64.dp).padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { k ->
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.dp, CleanTheme.colors.border, RoundedCornerShape(14.dp))
                            .tactileClickable {
                                feedback.tick()
                                digits = when (k) {
                                    "⌫" -> digits.dropLast(1)
                                    "C" -> ""
                                    else -> if (digits.length >= 3) digits else (digits + k).trimStart('0').ifEmpty { "0" }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (k == "⌫") Icon(Icons.AutoMirrored.Rounded.Backspace, "Backspace")
                        else Text(k, style = scoreStyle(24, FontWeight.SemiBold))
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { onLock(digits.toIntOrNull() ?: 0) },
            enabled = digits.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(Icons.Rounded.Lock, null)
            Spacer(Modifier.width(8.dp))
            Text("Lock In", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.weight(1f))
    }
}
