package com.cleanscore.app.ui.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cleanscore.app.BuildConfig
import com.cleanscore.app.billing.ProFeature
import com.cleanscore.app.ui.LocalAppContainer
import com.cleanscore.app.ui.LocalProGate
import com.cleanscore.app.ui.components.HairlineCard
import com.cleanscore.app.ui.components.ProChip
import com.cleanscore.app.ui.components.SectionLabel
import com.cleanscore.app.ui.theme.CleanTheme
import com.cleanscore.app.ui.theme.ThemeSpec
import com.cleanscore.app.ui.theme.Themes
import com.cleanscore.app.ui.theme.tactileClickable

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val store = container.settings
    val settings by store.settings.collectAsStateWithLifecycle()
    val gate = LocalProGate.current
    val price by container.proManager.price.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionLabel("Theme")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Themes.all.forEach { spec ->
                    ThemeTile(
                        spec = spec,
                        selected = settings.themeId == spec.id && !settings.dynamicColor,
                        locked = spec.isPro && !gate.isPro,
                        onClick = {
                            if (spec.isPro) {
                                gate.require(ProFeature.THEMES) { store.setTheme(spec.id); store.setDynamicColor(false) }
                            } else {
                                store.setTheme(spec.id); store.setDynamicColor(false)
                            }
                        },
                    )
                }
            }

            HairlineCard(Modifier.fillMaxWidth()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    ToggleRow("Dynamic Color", "Material You colors from your wallpaper", settings.dynamicColor, store::setDynamicColor)
                    Divider()
                }
                ToggleRow("Sound effects", "Key clicks, token clacks and the victory chime", settings.soundEnabled, store::setSound)
                Divider()
                ToggleRow("Haptics", "Tactile ticks and confirms", settings.hapticsEnabled, store::setHaptics)
                Divider()
                ToggleRow("Keep screen on", "Default for new games (toggle per game in the header)", settings.keepScreenOnDefault, store::setKeepScreenOnDefault)
            }

            SectionLabel("CleanScore Pro")
            HairlineCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (gate.isPro) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = CleanTheme.colors.positive)
                            Spacer(Modifier.width(8.dp))
                            Text("Pro unlocked — thank you!", style = MaterialTheme.typography.titleMedium)
                        }
                    } else {
                        Text("One-time unlock · $price", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "7–20 players, rosters & presets, lifetime stats, secret bids, tabletop themes, dice & clocks, clean exports.",
                            color = CleanTheme.colors.muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedButton(onClick = { gate.showUpgrade(ProFeature.MORE_PLAYERS) }) { Text("See Pro") }
                    }
                    OutlinedButton(onClick = { container.proManager.restorePurchases() }) { Text("Restore Purchases") }
                }
            }

            if (BuildConfig.DEBUG) {
                SectionLabel("Developer")
                HairlineCard(Modifier.fillMaxWidth()) {
                    ToggleRow(
                        "Debug Pro override",
                        "Debug builds only: unlock every Pro feature for testing",
                        settings.debugProOverride,
                        store::setDebugProOverride,
                    )
                }
            }

            SectionLabel("Privacy")
            Text(
                "CleanScore works 100% offline. No internet permission, no analytics, no crash reporting, no ads, no accounts. " +
                    "Your games never leave this device unless you share an export.",
                color = CleanTheme.colors.muted,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Version ${BuildConfig.VERSION_NAME}",
                color = CleanTheme.colors.muted,
                style = MaterialTheme.typography.labelSmall,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Divider() = HorizontalDivider(color = CleanTheme.colors.border)

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .tactileClickable { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = CleanTheme.colors.muted)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ThemeTile(spec: ThemeSpec, selected: Boolean, locked: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .width(104.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(spec.background)
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) spec.accent else spec.border,
                RoundedCornerShape(16.dp),
            )
            .tactileClickable(onClick = onClick)
            .padding(10.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(spec.surface)
                .border(1.dp, spec.border, RoundedCornerShape(10.dp))
                .padding(8.dp),
        ) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(spec.accent).align(Alignment.TopStart))
            Text("128", color = spec.text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.align(Alignment.BottomEnd))
        }
        Spacer(Modifier.height(8.dp))
        Text(spec.name, color = spec.text, style = MaterialTheme.typography.labelMedium, maxLines = 2)
        if (locked) {
            Spacer(Modifier.height(4.dp))
            ProChip()
        } else if (selected) {
            Spacer(Modifier.height(4.dp))
            Icon(Icons.Rounded.CheckCircle, null, tint = spec.accent, modifier = Modifier.size(16.dp))
        }
    }
}
