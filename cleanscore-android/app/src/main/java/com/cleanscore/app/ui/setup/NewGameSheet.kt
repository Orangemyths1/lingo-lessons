package com.cleanscore.app.ui.setup

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cleanscore.app.billing.ProFeature
import com.cleanscore.app.billing.ProManager
import com.cleanscore.app.data.GameMode
import com.cleanscore.app.data.GamePreset
import com.cleanscore.app.data.NewGameConfig
import com.cleanscore.app.data.NewPlayer
import com.cleanscore.app.data.SavedRoster
import com.cleanscore.app.data.WinCondition
import com.cleanscore.app.domain.Json
import com.cleanscore.app.ui.LocalProGate
import com.cleanscore.app.ui.components.ProChip
import com.cleanscore.app.ui.components.SectionLabel
import com.cleanscore.app.ui.home.HomeViewModel
import com.cleanscore.app.ui.theme.CleanTheme
import com.cleanscore.app.ui.theme.PlayerPalette
import com.cleanscore.app.ui.theme.onColorFor
import com.cleanscore.app.ui.theme.parseHex

private class PlayerDraft(val key: Long, name: String, colorHex: String) {
    var name by mutableStateOf(name)
    var colorHex by mutableStateOf(colorHex)
}

private fun WinCondition.label() = when (this) {
    WinCondition.HIGHEST_SCORE -> "Highest wins"
    WinCondition.LOWEST_SCORE -> "Lowest wins"
    WinCondition.TARGET_SCORE -> "First to target"
    WinCondition.FIXED_ROUNDS -> "Fixed rounds"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NewGameSheet(vm: HomeViewModel, onDismiss: () -> Unit, onCreate: (NewGameConfig) -> Unit) {
    val gate = LocalProGate.current
    val knownNames by vm.knownNames.collectAsStateWithLifecycle()
    val rosters by vm.rosters.collectAsStateWithLifecycle()
    val presets by vm.presets.collectAsStateWithLifecycle()

    var title by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(GameMode.ROUND_SHEET) }
    var win by remember { mutableStateOf(WinCondition.HIGHEST_SCORE) }
    var targetText by remember { mutableStateOf("") }
    var lowerIsBetter by remember { mutableStateOf(false) }
    var quickButtons by remember { mutableStateOf(listOf(1, 2, 3)) }
    var nextKey by remember { mutableStateOf(3L) }
    val players = remember {
        mutableStateListOf(
            PlayerDraft(1, "", PlayerPalette.swatches[0].hex),
            PlayerDraft(2, "", PlayerPalette.swatches[1].hex),
        )
    }
    var colorPickerFor by remember { mutableStateOf<Long?>(null) }
    var showRosterMenu by remember { mutableStateOf(false) }
    var showPresetMenu by remember { mutableStateOf(false) }
    var showSaveRoster by remember { mutableStateOf(false) }

    fun addPlayer(name: String = "", colorHex: String? = null) {
        if (players.size >= ProManager.MAX_PLAYERS) return
        if (players.size >= ProManager.FREE_PLAYER_LIMIT && !gate.isPro) {
            gate.showUpgrade(ProFeature.MORE_PLAYERS)
            return
        }
        val color = colorHex ?: PlayerPalette.nextUnused(players.map { it.colorHex }).hex
        players += PlayerDraft(nextKey++, name, color)
    }

    fun applyRoster(roster: SavedRoster) {
        val names = Json.stringList(roster.playerNamesJson)
        val colors = Json.stringList(roster.playerColorsJson)
        val limit = if (gate.isPro) ProManager.MAX_PLAYERS else ProManager.FREE_PLAYER_LIMIT
        players.clear()
        names.take(limit).forEachIndexed { i, n ->
            players += PlayerDraft(nextKey++, n, colors.getOrNull(i) ?: PlayerPalette.forIndex(i).hex)
        }
    }

    fun applyPreset(p: GamePreset) {
        if (title.isBlank()) title = p.presetName
        mode = p.mode
        win = p.winCondition
        targetText = p.targetValue?.toString() ?: ""
        lowerIsBetter = p.lowerIsBetter
        quickButtons = Json.intList(p.quickButtonsJson).ifEmpty { listOf(1, 2, 3) }
    }

    val needsTarget = win == WinCondition.TARGET_SCORE || win == WinCondition.FIXED_ROUNDS
    val target = targetText.toIntOrNull()
    val canStart = players.size >= 1 && (!needsTarget || (target != null && target > 0))

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("New Game", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Close") }
            }

            // Presets & rosters (Pro)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Box {
                    OutlinedButton(onClick = { gate.require(ProFeature.ROSTERS_PRESETS) { showPresetMenu = true } }) {
                        Icon(Icons.Rounded.Style, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Load Preset")
                        if (!gate.isPro) { Spacer(Modifier.width(6.dp)); ProChip() }
                    }
                    DropdownMenu(expanded = showPresetMenu, onDismissRequest = { showPresetMenu = false }) {
                        presets.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.presetName) },
                                onClick = { applyPreset(p); showPresetMenu = false },
                            )
                        }
                        if (title.isNotBlank()) {
                            DropdownMenuItem(
                                text = { Text("Save current rules as “$title”") },
                                leadingIcon = { Icon(Icons.Rounded.BookmarkAdd, null) },
                                onClick = {
                                    vm.savePreset(
                                        GamePreset(
                                            presetName = title.trim(), mode = mode, winCondition = win,
                                            targetValue = if (needsTarget) target else null,
                                            quickButtonsJson = Json.fromInts(quickButtons), lowerIsBetter = lowerIsBetter,
                                        ),
                                    )
                                    showPresetMenu = false
                                },
                            )
                        }
                    }
                }
                Box {
                    OutlinedButton(onClick = { gate.require(ProFeature.ROSTERS_PRESETS) { showRosterMenu = true } }) {
                        Icon(Icons.Rounded.Groups, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Load Roster")
                        if (!gate.isPro) { Spacer(Modifier.width(6.dp)); ProChip() }
                    }
                    DropdownMenu(expanded = showRosterMenu, onDismissRequest = { showRosterMenu = false }) {
                        if (rosters.isEmpty()) {
                            DropdownMenuItem(text = { Text("No saved rosters yet") }, onClick = { showRosterMenu = false }, enabled = false)
                        }
                        rosters.forEach { r ->
                            DropdownMenuItem(
                                text = { Text("${r.rosterName} (${Json.stringList(r.playerNamesJson).size})") },
                                onClick = { applyRoster(r); showRosterMenu = false },
                                trailingIcon = {
                                    IconButton(onClick = { vm.deleteRoster(r) }) { Icon(Icons.Rounded.Close, "Delete roster") }
                                },
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(40) },
                label = { Text("Game title") },
                placeholder = { Text(if (mode == GameMode.ROUND_SHEET) "Friday Card Night" else "Driveway Hoops") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )

            SectionLabel("Mode")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = mode == GameMode.ROUND_SHEET,
                    onClick = { mode = GameMode.ROUND_SHEET },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                ) { Text("Round Sheet", maxLines = 1) }
                SegmentedButton(
                    selected = mode == GameMode.SPORTS_FLIPBOARD,
                    onClick = {
                        mode = GameMode.SPORTS_FLIPBOARD
                        if (players.all { it.name.isBlank() } && players.size == 2) {
                            players[0].name = "Home"; players[1].name = "Away"
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                ) { Text("Sports Flipboard", maxLines = 1) }
            }
            Text(
                if (mode == GameMode.ROUND_SHEET) "Card & board games: a row per round with a math keypad."
                else "2-team / live scoring: giant tap zones, swipe down to undo a point.",
                style = MaterialTheme.typography.bodySmall,
                color = CleanTheme.colors.muted,
            )

            SectionLabel("Win rule")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WinCondition.entries.forEach { w ->
                    FilterChip(
                        selected = win == w,
                        onClick = {
                            win = w
                            if (w == WinCondition.LOWEST_SCORE) lowerIsBetter = true
                            if (w == WinCondition.HIGHEST_SCORE) lowerIsBetter = false
                        },
                        label = { Text(w.label()) },
                        leadingIcon = if (win == w) ({ Icon(Icons.Rounded.Check, null, Modifier.size(16.dp)) }) else null,
                    )
                }
            }
            AnimatedVisibility(needsTarget) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = targetText,
                        onValueChange = { v -> targetText = v.filter { it.isDigit() }.take(5) },
                        label = {
                            Text(
                                when {
                                    win == WinCondition.TARGET_SCORE -> "Target score"
                                    mode == GameMode.SPORTS_FLIPBOARD -> "Number of periods"
                                    else -> "Number of rounds"
                                },
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Lowest score wins", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (win == WinCondition.TARGET_SCORE) "Game ends when anyone hits the target (e.g. Hearts, Skyjo)"
                                else "e.g. Golf",
                                style = MaterialTheme.typography.bodySmall, color = CleanTheme.colors.muted,
                            )
                        }
                        Switch(checked = lowerIsBetter, onCheckedChange = { lowerIsBetter = it })
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel(
                    if (mode == GameMode.ROUND_SHEET) "Players (${players.size})" else "Teams (${players.size})",
                    Modifier.weight(1f),
                )
                if (players.isNotEmpty()) {
                    TextButton(onClick = { gate.require(ProFeature.ROSTERS_PRESETS) { showSaveRoster = true } }) {
                        Text("Save roster")
                        if (!gate.isPro) { Spacer(Modifier.width(6.dp)); ProChip() }
                    }
                }
            }

            players.forEachIndexed { index, draft ->
                val usedNames = players.filter { it !== draft }.map { it.name.trim().lowercase() }.toSet()
                PlayerRow(
                    index = index,
                    draft = draft,
                    count = players.size,
                    suggestions = knownNames.filter { it.trim().lowercase() !in usedNames },
                    pickerOpen = colorPickerFor == draft.key,
                    onTogglePicker = { colorPickerFor = if (colorPickerFor == draft.key) null else draft.key },
                    onMoveUp = { if (index > 0) players.add(index - 1, players.removeAt(index)) },
                    onMoveDown = { if (index < players.lastIndex) players.add(index + 1, players.removeAt(index)) },
                    onRemove = { players.removeAt(index) },
                )
            }

            OutlinedButton(
                onClick = { addPlayer() },
                enabled = players.size < ProManager.MAX_PLAYERS,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Add, null)
                Spacer(Modifier.width(6.dp))
                Text(if (mode == GameMode.ROUND_SHEET) "Add Player" else "Add Team")
                if (players.size >= ProManager.FREE_PLAYER_LIMIT && !gate.isPro) {
                    Spacer(Modifier.width(8.dp)); ProChip()
                }
            }

            Button(
                onClick = {
                    onCreate(
                        NewGameConfig(
                            title = title.trim().ifBlank { if (mode == GameMode.ROUND_SHEET) "Game Night" else "Match" },
                            mode = mode,
                            winCondition = win,
                            targetValue = if (needsTarget) target else null,
                            lowerIsBetter = when (win) {
                                WinCondition.LOWEST_SCORE -> true
                                WinCondition.HIGHEST_SCORE -> false
                                else -> lowerIsBetter
                            },
                            players = players.mapIndexed { i, p ->
                                NewPlayer(
                                    p.name.trim().ifBlank { if (mode == GameMode.ROUND_SHEET) "Player ${i + 1}" else "Team ${i + 1}" },
                                    p.colorHex,
                                )
                            },
                            quickButtons = quickButtons,
                        ),
                    )
                },
                enabled = canStart,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(14.dp),
            ) { Text("Start Game", style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showSaveRoster) {
        var rosterName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveRoster = false },
            title = { Text("Save roster") },
            text = {
                OutlinedTextField(
                    value = rosterName, onValueChange = { rosterName = it.take(32) },
                    label = { Text("Roster name") }, singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.saveRoster(rosterName, players.map { NewPlayer(it.name, it.colorHex) })
                        showSaveRoster = false
                    },
                    enabled = rosterName.isNotBlank(),
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showSaveRoster = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PlayerRow(
    index: Int,
    draft: PlayerDraft,
    count: Int,
    suggestions: List<String>,
    pickerOpen: Boolean,
    onTogglePicker: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val swatch = parseHex(draft.colorHex)
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(swatch)
                    .clickable(onClickLabel = "Change color", onClick = onTogglePicker),
                contentAlignment = Alignment.Center,
            ) {
                Text("${index + 1}", color = onColorFor(swatch), style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.width(10.dp))

            var expanded by remember { mutableStateOf(false) }
            val matches = remember(draft.name, suggestions) {
                val q = draft.name.trim().lowercase()
                if (q.isEmpty()) suggestions.take(6)
                else suggestions.filter { it.lowercase().startsWith(q) && it.lowercase() != q }.take(6)
            }
            ExposedDropdownMenuBox(
                expanded = expanded && matches.isNotEmpty(),
                onExpandedChange = { expanded = it },
                modifier = Modifier.weight(1f),
            ) {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { draft.name = it.take(24); expanded = true },
                    placeholder = { Text("Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable).fillMaxWidth(),
                )
                ExposedDropdownMenu(
                    expanded = expanded && matches.isNotEmpty(),
                    onDismissRequest = { expanded = false },
                ) {
                    matches.forEach { name ->
                        DropdownMenuItem(text = { Text(name) }, onClick = { draft.name = name; expanded = false })
                    }
                }
            }
            Column {
                IconButton(onClick = onMoveUp, enabled = index > 0, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.KeyboardArrowUp, "Move up")
                }
                IconButton(onClick = onMoveDown, enabled = index < count - 1, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.KeyboardArrowDown, "Move down")
                }
            }
            IconButton(onClick = onRemove, enabled = count > 1) { Icon(Icons.Rounded.Close, "Remove") }
        }
        AnimatedVisibility(pickerOpen) {
            FlowRow(
                Modifier.padding(start = 50.dp, top = 8.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PlayerPalette.swatches.forEach { s ->
                    val selected = s.hex.equals(draft.colorHex, ignoreCase = true)
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(s.color)
                            .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                            .clickable(onClickLabel = s.name) { draft.colorHex = s.hex; onTogglePicker() },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) Icon(Icons.Rounded.Check, null, tint = s.onColor, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
