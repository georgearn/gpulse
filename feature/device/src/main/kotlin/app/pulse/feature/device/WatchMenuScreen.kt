package app.pulse.feature.device

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.component.SectionLabel
import app.pulse.core.designsystem.component.SettingsRow
import app.pulse.core.designsystem.component.SettingsSwitchRow
import app.pulse.core.model.LinkTarget
import app.pulse.core.model.MenuChange
import app.pulse.core.model.MenuConfirmation
import app.pulse.core.model.MenuRow
import app.pulse.core.model.ReorderAction
import app.pulse.core.model.TextKeyboard
import kotlin.math.roundToInt

/** What the screen is asking the user right now. */
private sealed interface Prompt {
    data class Choose(val row: MenuRow.Link, val target: LinkTarget.Choice) : Prompt
    data class SetTime(val row: MenuRow.Link, val target: LinkTarget.Time) : Prompt
    data class SetNumber(val row: MenuRow.Link, val target: LinkTarget.Number) : Prompt
    data class Confirm(val confirmation: MenuConfirmation, val rowId: Int, val change: MenuChange) : Prompt
    data class Type(val row: MenuRow.EditText) : Prompt
}

/** Rows are drawn in blocks: headers and text stand alone, everything else shares a card. */
private sealed interface Block {
    data class Header(val title: String) : Block
    data class Note(val text: String) : Block
    data object Gap : Block
    data class Card(val rows: List<MenuRow>) : Block
}

private fun blocks(rows: List<MenuRow>): List<Block> {
    val result = ArrayList<Block>()
    var card = ArrayList<MenuRow>()
    fun flush() {
        if (card.isNotEmpty()) result += Block.Card(card)
        card = ArrayList()
    }
    rows.forEach { row ->
        when (row) {
            is MenuRow.Header -> {
                flush()
                result += Block.Header(row.title)
            }
            is MenuRow.Text -> {
                flush()
                if (row.text.isNotBlank()) result += Block.Note(row.text)
            }
            is MenuRow.Spacer -> {
                flush()
                result += Block.Gap
            }
            else -> card += row
        }
    }
    flush()
    return result
}

@Composable
fun WatchMenuRoute(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val viewModel: WatchMenuViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var prompt by remember { mutableStateOf<Prompt?>(null) }
    BackHandler { if (!viewModel.back()) onBack() }
    val compositionId = state.page?.compositionId ?: 0
    val send: (Int, MenuChange) -> Unit = { rowId, change -> viewModel.change(compositionId, rowId, change) }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (!viewModel.back()) onBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.device_close))
            }
            Text(
                state.page?.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.menu_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,            )
        }
        Box(modifier = Modifier.fillMaxSize()) {
            val page = state.page
            when {
                state.loading && page == null -> Loading()
                state.error != null && page == null -> Problem(state.error.orEmpty(), viewModel::connect)
                page != null -> {
                    PageContent(
                        blocks = blocks(page.rows),
                        dimmed = state.applying || state.loading,
                        finding = state.finding,
                        onFind = viewModel::findWatch,
                        ecg = state.ecg,
                        onCheckEcg = viewModel::checkEcg,
                        onEnableEcg = viewModel::enableEcg,
                        onOpen = viewModel::open,
                        onPrompt = { prompt = it },
                        onSend = send,
                    )
                    if (state.loading || state.applying) CircularProgressIndicator(Modifier.align(Alignment.TopCenter))
                    if (state.refused) {
                        Text(
                            stringResource(R.string.menu_refused),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                        )
                    }
                }
            }
        }
    }
    prompt?.let { current ->
        PromptDialog(current, onDismiss = { prompt = null }, onSend = { rowId, change -> send(rowId, change); prompt = null })
    }
}

@Composable
private fun Loading() {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.menu_connecting), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Problem(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.menu_error), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(8.dp))
        Text(message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry) { Text(stringResource(R.string.menu_retry)) }
    }
}

@Composable
private fun PageContent(
    blocks: List<Block>,
    dimmed: Boolean,
    finding: Boolean,
    onFind: (Boolean) -> Unit,
    ecg: EcgState,
    onCheckEcg: () -> Unit,
    onEnableEcg: () -> Unit,
    onOpen: (Int) -> Unit,
    onPrompt: (Prompt) -> Unit,
    onSend: (Int, MenuChange) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().alpha(if (dimmed) DIMMED else 1f),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(blocks) { block ->
            when (block) {
                is Block.Header -> SectionLabel(block.title, Modifier.padding(top = 8.dp))
                is Block.Note -> Text(block.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Block.Gap -> Spacer(Modifier.height(6.dp))
                is Block.Card -> PulseCard(modifier = Modifier.fillMaxWidth()) {
                    block.rows.forEach { row -> RowContent(row, finding, onFind, ecg, onCheckEcg, onEnableEcg, onOpen, onPrompt, onSend) }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun RowContent(
    row: MenuRow,
    finding: Boolean,
    onFind: (Boolean) -> Unit,
    ecg: EcgState,
    onCheckEcg: () -> Unit,
    onEnableEcg: () -> Unit,
    onOpen: (Int) -> Unit,
    onPrompt: (Prompt) -> Unit,
    onSend: (Int, MenuChange) -> Unit,
) {
    when (row) {
        is MenuRow.EcgSetup -> SettingsRow(
            icon = Icons.Filled.Favorite,
            title = row.title,
            supporting = stringResource(
                when (ecg) {
                    EcgState.Unknown -> R.string.menu_ecg_check
                    EcgState.Checking -> R.string.menu_ecg_checking
                    EcgState.Enabled -> R.string.menu_ecg_enabled
                    EcgState.Disabled -> R.string.menu_ecg_disabled
                    EcgState.NoAnswer -> R.string.menu_ecg_no_answer
                    EcgState.EnableRefused -> R.string.menu_ecg_refused
                },
            ),
            onClick = if (ecg == EcgState.Disabled || ecg == EcgState.EnableRefused) onEnableEcg else onCheckEcg,
        )
        is MenuRow.EditText -> SettingsRow(
            icon = menuIcon(row.icon),
            title = row.title,
            value = row.value.ifEmpty { null },
            onClick = if (row.enabled) ({ onPrompt(Prompt.Type(row)) }) else null,
        )
        is MenuRow.FindDevice -> SettingsRow(
            icon = Icons.Filled.Watch,
            title = row.title,
            supporting = stringResource(if (finding) R.string.menu_find_ringing else R.string.menu_find_hint),
            onClick = { onFind(!finding) },
            trailing = { Text(stringResource(if (finding) R.string.menu_find_stop else R.string.menu_find_start), color = MaterialTheme.colorScheme.primary) },
        )
        is MenuRow.Toggle -> SettingsSwitchRow(
            icon = menuIcon(row.icon),
            title = row.title,
            supporting = row.subtext.ifEmpty { null },
            checked = row.checked,
            onCheckedChange = { checked ->
                if (row.enabled) {
                    val change = MenuChange.Toggle(checked)
                    val confirmation = row.confirmation
                    if (confirmation != null) onPrompt(Prompt.Confirm(confirmation, row.rowId, change)) else onSend(row.rowId, change)
                }
            },
        )
        is MenuRow.Action -> SettingsRow(
            icon = menuIcon(row.icon),
            title = row.title,
            supporting = row.subtext.ifEmpty { null },
            onClick = if (row.enabled) {
                {
                    val confirmation = row.confirmation
                    if (confirmation != null) onPrompt(Prompt.Confirm(confirmation, row.rowId, MenuChange.Press)) else onSend(row.rowId, MenuChange.Press)
                }
            } else {
                null
            },
        )
        is MenuRow.Addable -> SettingsRow(
            icon = menuIcon(row.icon),
            title = row.title,
            supporting = row.subtext.ifEmpty { null },
            onClick = if (row.enabled) {
                {
                    val change = MenuChange.Reorder(delete = false)
                    val confirmation = row.confirmation
                    if (confirmation != null) onPrompt(Prompt.Confirm(confirmation, row.rowId, change)) else onSend(row.rowId, change)
                }
            } else {
                null
            },
            trailing = { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.menu_add)) },
        )
        is MenuRow.Info -> SettingsRow(icon = Icons.Filled.Tune, title = row.title, value = row.value.ifEmpty { null })
        is MenuRow.Slider -> SliderRow(row, onSend)
        is MenuRow.Reorder -> row.items.forEachIndexed { index, item ->
            SettingsRow(
                icon = menuIcon(item.icon),
                title = item.title,
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (row.action == ReorderAction.Add) {
                            IconButton(onClick = { onSend(item.itemId, MenuChange.Reorder(delete = false)) }, enabled = item.actionEnabled) {
                                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.menu_add))
                            }
                        } else {
                            IconButton(onClick = { onSend(item.itemId, MenuChange.Reorder(position = index - 1)) }, enabled = index > 0) {
                                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.menu_move_up))
                            }
                            IconButton(onClick = { onSend(item.itemId, MenuChange.Reorder(position = index + 1)) }, enabled = index < row.items.lastIndex) {
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.menu_move_down))
                            }
                            if (row.action == ReorderAction.Delete) {
                                IconButton(
                                    onClick = {
                                        val change = MenuChange.Reorder(delete = true)
                                        val confirmation = row.deleteConfirmation
                                        if (confirmation != null) onPrompt(Prompt.Confirm(confirmation, item.itemId, change)) else onSend(item.itemId, change)
                                    },
                                    enabled = item.actionEnabled,
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.menu_remove))
                                }
                            }
                        }
                    }
                },
            )
        }
        is MenuRow.Link -> SettingsRow(
            icon = menuIcon(row.icon),
            title = row.title,
            supporting = row.subtext.ifEmpty { null },
            onClick = if (row.enabled) {
                {
                    when (val target = row.target) {
                        is LinkTarget.Menu -> onOpen(target.compositionId)
                        is LinkTarget.Choice -> onPrompt(Prompt.Choose(row, target))
                        is LinkTarget.Time -> onPrompt(Prompt.SetTime(row, target))
                        is LinkTarget.Number -> onPrompt(Prompt.SetNumber(row, target))
                        LinkTarget.Unsupported -> Unit
                    }
                }
            } else {
                null
            },
            trailing = { if (row.target is LinkTarget.Menu) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        )
        else -> Unit
    }
}

@Composable
private fun SliderRow(row: MenuRow.Slider, onSend: (Int, MenuChange) -> Unit) {
    var value by remember(row.value) { mutableStateOf(row.value) }
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(row.title, style = MaterialTheme.typography.bodyLarge)
        val steps = if (row.granularity > 0f) (((row.maximum - row.minimum) / row.granularity).roundToInt() - 1).coerceAtLeast(0) else 0
        Slider(
            value = value,
            onValueChange = { value = it },
            onValueChangeFinished = { onSend(row.rowId, MenuChange.Slider(value)) },
            valueRange = row.minimum..row.maximum.coerceAtLeast(row.minimum + 1f),
            steps = steps,
            enabled = row.enabled,
        )
    }
}

@Composable
private fun PromptDialog(prompt: Prompt, onDismiss: () -> Unit, onSend: (Int, MenuChange) -> Unit) {
    when (prompt) {
        is Prompt.Confirm -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(prompt.confirmation.title.ifEmpty { stringResource(R.string.menu_title) }) },
            text = { Text(prompt.confirmation.message) },
            confirmButton = {
                TextButton(onClick = { onSend(prompt.rowId, prompt.change) }) {
                    Text(prompt.confirmation.positive.ifEmpty { stringResource(R.string.menu_ok) })
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(prompt.confirmation.negative.ifEmpty { stringResource(R.string.menu_cancel) }) }
            },
        )
        is Prompt.Choose -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(prompt.row.title) },
            text = {
                LazyColumn {
                    items(prompt.target.options.indices.toList()) { index ->
                        val selected = index in prompt.target.selected
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onSend(prompt.row.rowId, MenuChange.Choice(index)) }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (prompt.target.multiple) Checkbox(checked = selected, onCheckedChange = null) else RadioButton(selected = selected, onClick = null)
                            Text(prompt.target.options[index], modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.menu_cancel)) } },
        )
        is Prompt.Type -> TypeDialog(prompt.row, onDismiss, onSend)
        is Prompt.SetTime -> TimeDialog(prompt, onDismiss, onSend)
        is Prompt.SetNumber -> NumberDialog(prompt, onDismiss, onSend)
    }
}

@Composable
private fun TypeDialog(row: MenuRow.EditText, onDismiss: () -> Unit, onSend: (Int, MenuChange) -> Unit) {
    var text by remember { mutableStateOf(row.value) }
    val number = text.trim().replace(',', '.').toDoubleOrNull()
    val valid = when (row.keyboard) {
        TextKeyboard.Text -> true
        TextKeyboard.Integer -> text.trim().toIntOrNull()?.toDouble().let { it != null && it >= (row.minimum ?: Double.NEGATIVE_INFINITY) && it <= (row.maximum ?: Double.POSITIVE_INFINITY) }
        TextKeyboard.Decimal -> number != null && number >= (row.minimum ?: Double.NEGATIVE_INFINITY) && number <= (row.maximum ?: Double.POSITIVE_INFINITY)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(row.title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { next -> text = row.maxLength?.let { next.take(it) } ?: next },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = when (row.keyboard) {
                        TextKeyboard.Text -> KeyboardType.Text
                        TextKeyboard.Integer -> KeyboardType.Number
                        TextKeyboard.Decimal -> KeyboardType.Decimal
                    },
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSend(row.rowId, MenuChange.Typed(text, row.keyboard)) }, enabled = valid) { Text(stringResource(R.string.menu_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.menu_cancel)) } },
    )
}

@Composable
private fun TimeDialog(prompt: Prompt.SetTime, onDismiss: () -> Unit, onSend: (Int, MenuChange) -> Unit) {
    val target = prompt.target
    val initial = if (target.timeOfDay) {
        "%02d:%02d".format(target.seconds / SECONDS_PER_HOUR, target.seconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE)
    } else {
        (target.seconds / SECONDS_PER_MINUTE).toString()
    }
    var text by remember { mutableStateOf(initial) }
    val seconds = parseTime(text, target.timeOfDay)?.coerceIn(target.minimum, target.maximum)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(prompt.row.title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(if (target.timeOfDay) R.string.menu_time_label else R.string.menu_minutes_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = if (target.timeOfDay) KeyboardType.Text else KeyboardType.Number),
            )
        },
        confirmButton = {
            TextButton(onClick = { seconds?.let { onSend(prompt.row.rowId, MenuChange.Time(it, target.timeOfDay)) } }, enabled = seconds != null) {
                Text(stringResource(R.string.menu_ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.menu_cancel)) } },
    )
}

private fun parseTime(text: String, timeOfDay: Boolean): Int? {
    if (!timeOfDay) return text.trim().toIntOrNull()?.times(SECONDS_PER_MINUTE)
    val parts = text.trim().split(':')
    val hours = parts.getOrNull(0)?.toIntOrNull() ?: return null
    val minutes = parts.getOrNull(1)?.toIntOrNull() ?: 0
    if (hours !in 0 until HOURS_PER_DAY || minutes !in 0 until SECONDS_PER_MINUTE) return null
    return hours * SECONDS_PER_HOUR + minutes * SECONDS_PER_MINUTE
}

@Composable
private fun NumberDialog(prompt: Prompt.SetNumber, onDismiss: () -> Unit, onSend: (Int, MenuChange) -> Unit) {
    val target = prompt.target
    var text by remember { mutableStateOf(if (target.integer) target.value.toInt().toString() else target.value.toString()) }
    val value = text.replace(',', '.').toDoubleOrNull()?.takeIf { it in target.minimum..target.maximum }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(prompt.row.title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("${target.minimum.toInt()} – ${target.maximum.toInt()}") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = if (target.integer) KeyboardType.Number else KeyboardType.Decimal),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { value?.let { onSend(prompt.row.rowId, MenuChange.Number(it, target.integer, target.input)) } },
                enabled = value != null,
            ) { Text(stringResource(R.string.menu_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.menu_cancel)) } },
    )
}

private const val DIMMED = 0.5f
private const val SECONDS_PER_MINUTE = 60
private const val SECONDS_PER_HOUR = 3_600
private const val HOURS_PER_DAY = 24

/** Maps the watch's icon ids (GDIRealtimeSettings.Icon) onto Material icons; anything unknown gets a neutral one. */
private fun menuIcon(code: Int) = when (code) {
    1, 79, 80 -> Icons.Filled.Apps
    2 -> Icons.Filled.Widgets
    4 -> Icons.Filled.Watch
    5, 46 -> Icons.Filled.Sensors
    6, 17 -> Icons.Filled.Map
    7 -> Icons.Filled.MusicNote
    9, 10, 11 -> Icons.Filled.Bluetooth
    12, 30, 44, 59 -> Icons.Filled.Favorite
    14 -> Icons.Filled.Person
    15, 49 -> Icons.Filled.Shield
    19 -> Icons.Filled.Settings
    20 -> Icons.Filled.CreditCard
    21 -> Icons.Filled.Sms
    27 -> Icons.Filled.Notifications
    37, 43, 60 -> Icons.Filled.VolumeUp
    38 -> Icons.Filled.Alarm
    42, 61 -> Icons.Filled.Brightness6
    63 -> Icons.Filled.Accessibility
    74 -> Icons.Filled.FitnessCenter
    86 -> Icons.Filled.Upload
    else -> Icons.Filled.Tune
}
