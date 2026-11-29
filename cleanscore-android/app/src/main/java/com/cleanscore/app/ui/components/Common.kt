package com.cleanscore.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cleanscore.app.ui.theme.CleanTheme
import com.cleanscore.app.ui.theme.onColorFor
import com.cleanscore.app.ui.theme.parseHex

/** Elevated card with the theme's 1dp hairline border. */
@Composable
fun HairlineCard(
    modifier: Modifier = Modifier,
    corner: Dp = 16.dp,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    borderColor: Color = CleanTheme.colors.border,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(corner)
    Column(
        modifier
            .clip(shape)
            .background(color)
            .border(1.dp, borderColor, shape),
        content = content,
    )
}

@Composable
fun PlayerDot(colorHex: String, modifier: Modifier = Modifier, size: Dp = 12.dp) {
    Box(modifier.size(size).clip(CircleShape).background(parseHex(colorHex)))
}

/** Circular avatar with the player's initial on their swatch color. */
@Composable
fun PlayerAvatar(name: String, colorHex: String, modifier: Modifier = Modifier, size: Dp = 32.dp) {
    val bg = parseHex(colorHex)
    Box(
        modifier.size(size).clip(CircleShape).background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().firstOrNull()?.uppercase() ?: "?",
            color = onColorFor(bg),
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.45f).sp,
        )
    }
}

@Composable
fun ProChip(modifier: Modifier = Modifier, locked: Boolean = true) {
    Row(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(CleanTheme.colors.leader.copy(alpha = 0.18f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (locked) Icon(Icons.Rounded.Lock, null, tint = CleanTheme.colors.leader, modifier = Modifier.size(11.dp))
        Text("PRO", color = CleanTheme.colors.leader, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier = modifier,
        style = MaterialTheme.typography.labelMedium,
        color = CleanTheme.colors.muted,
        letterSpacing = 1.2.sp,
    )
}
