package com.cleanscore.app.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cleanscore.app.data.PlayerEntry
import com.cleanscore.app.domain.Expression
import com.cleanscore.app.ui.components.PlayerAvatar
import com.cleanscore.app.ui.theme.CleanTheme
import com.cleanscore.app.ui.theme.rememberFeedback
import com.cleanscore.app.ui.theme.scoreStyle
import com.cleanscore.app.ui.theme.tactileClickable

/**
 * Oversized inline math keypad docked at the bottom of the round sheet.
 * Digits 0–9, `+ - ×`, Clear, Backspace, live "12 + 8 - 5 = 15" preview and Next Player.
 */
@Composable
fun ScoreKeypad(
    player: PlayerEntry,
    round: Int,
    bid: Int?,
    tokens: List<String>,
    quickButtons: List<Int>,
    isLastPlayer: Boolean,
    onDigit: (Char) -> Unit,
    onOperator: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onQuick: (Int) -> Unit,
    onDone: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    val feedback = rememberFeedback()
    val preview = Expression.preview(tokens)
    val result = Expression.evaluate(tokens)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, CleanTheme.colors.border, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Header: who + which round
        Row(verticalAlignment = Alignment.CenterVertically) {
            PlayerAvatar(player.displayName, player.colorHex, size = 28.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(player.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "Round $round" + (bid?.let { " · bid $it" } ?: ""),
                    style = MaterialTheme.typography.labelMedium,
                    color = CleanTheme.colors.muted,
                )
            }
            IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, "Close keypad") }
        }

        // Live expression preview
        Box(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.background)
                .border(1.dp, CleanTheme.colors.border, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Text(
                preview.ifEmpty { "0" },
                style = scoreStyle(28),
                color = if (preview.isEmpty()) CleanTheme.colors.muted else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
            )
        }

        if (quickButtons.isNotEmpty()) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                quickButtons.forEach { q ->
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .tactileClickable { feedback.tick(); onQuick(q) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(if (q >= 0) "+$q" else "$q", style = scoreStyle(15, FontWeight.SemiBold))
                    }
                }
            }
        }

        val digit: (Char) -> Unit = { feedback.tick(); onDigit(it) }
        val op: (String) -> Unit = { feedback.tick(); onOperator(it) }
        KeyRow {
            Key("7", onClick = { digit('7') }); Key("8", onClick = { digit('8') }); Key("9", onClick = { digit('9') })
            Key(Expression.TIMES, operator = true, onClick = { op(Expression.TIMES) })
        }
        KeyRow {
            Key("4", onClick = { digit('4') }); Key("5", onClick = { digit('5') }); Key("6", onClick = { digit('6') })
            Key("−", operator = true, onClick = { op(Expression.MINUS) })
        }
        KeyRow {
            Key("1", onClick = { digit('1') }); Key("2", onClick = { digit('2') }); Key("3", onClick = { digit('3') })
            Key("+", operator = true, onClick = { op(Expression.PLUS) })
        }
        KeyRow {
            Key("C", subtle = true, onClick = { feedback.tick(); onClear() })
            Key("0", onClick = { digit('0') })
            Key(icon = { Icon(Icons.AutoMirrored.Rounded.Backspace, "Backspace") }, subtle = true, onClick = { feedback.tick(); onBackspace() })
            Key(
                icon = { Icon(Icons.Rounded.Check, "Save") },
                operator = true,
                onClick = { feedback.confirm(); onDone() },
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primary)
                .tactileClickable { feedback.confirm(); onNext() }
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (result != null) "Save $result" else "Skip",
                color = MaterialTheme.colorScheme.onPrimary,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (isLastPlayer) "Done" else "Next Player",
                color = MaterialTheme.colorScheme.onPrimary,
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                if (isLastPlayer) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward,
                null,
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}

@Composable
private fun KeyRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().height(54.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
private fun RowScope.Key(
    label: String? = null,
    operator: Boolean = false,
    subtle: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val bg: Color = when {
        operator -> MaterialTheme.colorScheme.primaryContainer
        subtle -> MaterialTheme.colorScheme.surfaceContainerHighest
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Box(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, CleanTheme.colors.border, RoundedCornerShape(14.dp))
            .tactileClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) icon()
        else Text(label.orEmpty(), style = scoreStyle(24, if (operator) FontWeight.Black else FontWeight.SemiBold))
    }
}
