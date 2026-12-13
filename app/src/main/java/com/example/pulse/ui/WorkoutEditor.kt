package com.example.pulse.ui

import androidx.compose.ui.res.stringResource
import com.example.pulse.R

import androidx.compose.foundation.border
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.pulse.workout.Goal
import com.example.pulse.workout.Interval
import com.example.pulse.workout.PaceFormat
import com.example.pulse.workout.Workout
import com.example.pulse.workout.WorkoutBlock
import com.example.pulse.workout.canToggleExclusion
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private data class Draft(
    val id: String,
    val name: String,
    val timed: Boolean,
    val duration: String,
    val goalType: Int,
    val hrMin: String,
    val hrMax: String,
    val paceFrom: String,
    val paceTo: String,
    val speedFrom: String,
    val speedTo: String
)

private data class BlockDraft(
    val id: String,
    val repeat: String,
    val intervals: List<Draft>,
    val excludedFromStats: Boolean = false
)

private val durationTypeRes = listOf(R.string.editor_duration_time, R.string.editor_duration_button)
private val goalTypeRes = listOf(R.string.ui_puls, R.string.ui_temp, R.string.ui_skorost, R.string.editor_goal_none)

internal fun capitalizeFirst(value: String): String = value.replaceFirstChar { it.uppercaseChar() }

private fun newBlockDraft(nameTemplate: String) = BlockDraft(
    id = UUID.randomUUID().toString(),
    repeat = "1",
    intervals = listOf(newDraft(1, nameTemplate))
)

private fun newDraft(index: Int, nameTemplate: String) = Draft(
    id = UUID.randomUUID().toString(),
    name = nameTemplate.replace("%d", index.toString()),
    timed = true,
    duration = "3:00",
    goalType = 3,
    hrMin = "120",
    hrMax = "150",
    paceFrom = "5:00",
    paceTo = "6:00",
    speedFrom = "8,0",
    speedTo = "10,0"
)

private fun draftFrom(interval: Interval): Draft = Draft(
    id = interval.id,
    name = interval.name,
    timed = interval.durationSeconds != null,
    duration = interval.durationSeconds?.let { PaceFormat.format(it) } ?: "3:00",
    goalType = when (interval.goal) {
        is Goal.HeartRate -> 0
        is Goal.Pace -> 1
        is Goal.Speed -> 2
        null -> 3
    },
    hrMin = (interval.goal as? Goal.HeartRate)?.minBpm?.toString() ?: "120",
    hrMax = (interval.goal as? Goal.HeartRate)?.maxBpm?.toString() ?: "150",
    paceFrom = (interval.goal as? Goal.Pace)?.let { PaceFormat.format(it.minSecPerKm) } ?: "5:00",
    paceTo = (interval.goal as? Goal.Pace)?.let { PaceFormat.format(it.maxSecPerKm) } ?: "6:00",
    speedFrom = (interval.goal as? Goal.Speed)?.let { PaceFormat.decimal(it.minKmh, 1) } ?: "8,0",
    speedTo = (interval.goal as? Goal.Speed)?.let { PaceFormat.decimal(it.maxKmh, 1) } ?: "10,0"
)

private fun encodeBlocks(blocks: List<BlockDraft>): String {
    val array = JSONArray()
    for (block in blocks) {
        val intervals = JSONArray()
        for (d in block.intervals) {
            intervals.put(
                JSONObject()
                    .put("id", d.id)
                    .put("name", d.name)
                    .put("timed", d.timed)
                    .put("duration", d.duration)
                    .put("goalType", d.goalType)
                    .put("hrMin", d.hrMin)
                    .put("hrMax", d.hrMax)
                    .put("paceFrom", d.paceFrom)
                    .put("paceTo", d.paceTo)
                    .put("speedFrom", d.speedFrom)
                    .put("speedTo", d.speedTo)
            )
        }
        array.put(
            JSONObject()
                .put("id", block.id)
                .put("repeat", block.repeat)
                .put("intervals", intervals)
                .put("excludedFromStats", block.excludedFromStats)
        )
    }
    return array.toString()
}

private fun decodeBlocks(text: String): SnapshotStateList<BlockDraft>? = runCatching {
    val array = JSONArray(text)
    val result = mutableStateListOf<BlockDraft>()
    for (i in 0 until array.length()) {
        val block = array.getJSONObject(i)
        val intervals = block.getJSONArray("intervals")
        val drafts = ArrayList<Draft>(intervals.length())
        for (j in 0 until intervals.length()) {
            val d = intervals.getJSONObject(j)
            drafts.add(
                Draft(
                    id = d.getString("id"),
                    name = d.getString("name"),
                    timed = d.getBoolean("timed"),
                    duration = d.getString("duration"),
                    goalType = d.getInt("goalType"),
                    hrMin = d.getString("hrMin"),
                    hrMax = d.getString("hrMax"),
                    paceFrom = d.getString("paceFrom"),
                    paceTo = d.getString("paceTo"),
                    speedFrom = d.getString("speedFrom"),
                    speedTo = d.getString("speedTo")
                )
            )
        }
        result.add(
            BlockDraft(
                block.getString("id"),
                block.getString("repeat"),
                drafts,
                block.optBoolean("excludedFromStats", false)
            )
        )
    }
    result
}.getOrNull()

private val blocksSaver = Saver<SnapshotStateList<BlockDraft>, String>(
    save = { encodeBlocks(it) },
    restore = { decodeBlocks(it) }
)

@Composable
fun WorkoutEditor(
    workout: Workout?,
    onSave: (Workout) -> Unit,
    onCancel: () -> Unit
) {
    val intervalNameTemplate = stringResource(R.string.editor_interval_name)
    var name by rememberSaveable(workout?.id ?: "new") { mutableStateOf(workout?.name ?: "") }
    val blocks = rememberSaveable(workout?.id ?: "new", saver = blocksSaver) {
        mutableStateListOf<BlockDraft>().apply {
            if (workout != null) {
                addAll(workout.blocks.map { block ->
                    BlockDraft(
                        id = UUID.randomUUID().toString(),
                        repeat = block.repeat.toString(),
                        intervals = block.intervals.map { draftFrom(it) },
                        excludedFromStats = block.excludedFromStats
                    )
                })
            } else {
                add(newBlockDraft(intervalNameTemplate))
            }
        }
    }
    var error by remember { mutableStateOf<String?>(null) }
    val validationStrings = EditorValidationStrings(
        nameRequired = stringResource(R.string.editor_err_name_required),
        blockRequired = stringResource(R.string.editor_err_block_required),
        repeatInvalid = stringResource(R.string.editor_err_repeat_invalid),
        intervalRequired = stringResource(R.string.editor_err_interval_required),
        blockIntervalLabel = stringResource(R.string.editor_err_block_interval_label),
        noName = stringResource(R.string.editor_err_no_name),
        badDuration = stringResource(R.string.editor_err_bad_duration),
        badHr = stringResource(R.string.editor_err_bad_hr),
        badPace = stringResource(R.string.editor_err_bad_pace),
        badSpeed = stringResource(R.string.editor_err_bad_speed)
    )
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scrollState = rememberScrollState()
    // id интервала, для которого нужно прокрутить к карточке, выделить имя и открыть клавиатуру
    var pendingFocusId by remember { mutableStateOf<String?>(null) }

    fun addBlock(atIndex: Int) {
        val nb = newBlockDraft(intervalNameTemplate)
        blocks.add(atIndex.coerceIn(0, blocks.size), nb)
        pendingFocusId = nb.intervals.first().id
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(scrollState)) {
            CompactField(
                value = name,
                onValueChange = { name = capitalizeFirst(it) },
                placeholder = stringResource(R.string.ui_nazvanie_trenirovki),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))

            blocks.forEachIndexed { blockIndex, block ->
                AddBlockButton(onClick = { addBlock(blockIndex) })
                key(block.id) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                            // Пиктограмма «не учитывать»: только на первом и последнем ещё не исключённых блоках
                            val exclusionFlags = blocks.map { it.excludedFromStats }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    stringResource(R.string.editor_block_title, blockIndex + 1),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                if (canToggleExclusion(exclusionFlags, blockIndex)) {
                                    IconButton(
                                        onClick = {
                                            val idx = blocks.indexOfFirst { it.id == block.id }
                                            if (idx >= 0) {
                                                blocks[idx] = blocks[idx].copy(
                                                    excludedFromStats = !blocks[idx].excludedFromStats
                                                )
                                            }
                                        },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Block,
                                            contentDescription = if (block.excludedFromStats) stringResource(R.string.editor_block_count, blockIndex + 1)
                                                else stringResource(R.string.editor_block_exclude, blockIndex + 1),
                                            tint = if (block.excludedFromStats) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                IconButton(
                                    onClick = { adjustRepeat(blocks, blockIndex, -1) },
                                    enabled = (block.repeat.toIntOrNull() ?: 1) > 1,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Remove,
                                        contentDescription = stringResource(R.string.editor_repeat_decrease, blockIndex + 1)
                                    )
                                }
                                CompactField(
                                    value = block.repeat,
                                    onValueChange = { entered ->
                                        val digits = entered.filter { it.isDigit() }.take(2)
                                        blocks.getOrNull(blockIndex)?.let { current ->
                                            blocks[blockIndex] = current.copy(repeat = digits)
                                        }
                                    },
                                    textAlign = TextAlign.Center,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Next
                                    ),
                                    contentDescription = stringResource(R.string.editor_repeat_count_label, blockIndex + 1),
                                    modifier = Modifier.width(40.dp)
                                )
                                Text(
                                    repeatWord(
                                block.repeat.toIntOrNull() ?: 1,
                                stringResource(R.string.editor_repeat_one),
                                stringResource(R.string.editor_repeat_few),
                                stringResource(R.string.editor_repeat_many)
                            ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 4.dp)
                                )
                                IconButton(
                                    onClick = { adjustRepeat(blocks, blockIndex, 1) },
                                    enabled = (block.repeat.toIntOrNull() ?: 1) < 99,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Add,
                                        contentDescription = stringResource(R.string.editor_repeat_increase, blockIndex + 1)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val idx = blocks.indexOfFirst { it.id == block.id }
                                        if (idx >= 0) blocks.removeAt(idx)
                                    },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = stringResource(R.string.editor_block_delete, blockIndex + 1),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // включённая пометка — пояснение, что блок не будет учтён
                            if (block.excludedFromStats) {
                                Text(
                                    stringResource(R.string.editor_block_excluded_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                                )
                            }

                            block.intervals.forEachIndexed { index, draft ->
                                key(draft.id) {
                                    IntervalDraftCard(
                                        draft = draft,
                                        onChange = { updated ->
                                            // Резолвим актуальные блок/интервал по id в момент события:
                                            // захваченные block/index могут устареть после других правок.
                                            val bIdx = blocks.indexOfFirst { it.id == block.id }
                                            if (bIdx >= 0) {
                                                val current = blocks[bIdx]
                                                val iIdx = current.intervals.indexOfFirst { it.id == draft.id }
                                                if (iIdx >= 0) {
                                                    blocks[bIdx] = current.copy(
                                                        intervals = current.intervals.toMutableList()
                                                            .also { it[iIdx] = updated }
                                                    )
                                                }
                                            }
                                        },
                                        onDelete = {
                                            val bIdx = blocks.indexOfFirst { it.id == block.id }
                                            if (bIdx >= 0) {
                                                val current = blocks[bIdx]
                                                val iIdx = current.intervals.indexOfFirst { it.id == draft.id }
                                                if (iIdx >= 0) {
                                                    blocks[bIdx] = current.copy(
                                                        intervals = current.intervals.toMutableList()
                                                            .also { it.removeAt(iIdx) }
                                                    )
                                                }
                                            }
                                        },
                                        autoFocusName = pendingFocusId == draft.id,
                                        onAutoFocusConsumed = { pendingFocusId = null },
                                        keyboard = keyboard
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    val bIdx = blocks.indexOfFirst { it.id == block.id }
                                    if (bIdx >= 0) {
                                        val nd = newDraft(blocks[bIdx].intervals.size + 1, intervalNameTemplate)
                                        blocks[bIdx] = blocks[bIdx].copy(
                                            intervals = blocks[bIdx].intervals + nd
                                        )
                                        pendingFocusId = nd.id
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.fillMaxWidth().height(32.dp)
                            ) {
                                Text(stringResource(R.string.ui_dobavit_interval_v_blok), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            AddBlockButton(onClick = { addBlock(blocks.size) })
            Spacer(Modifier.height(8.dp))
        }
        HorizontalDivider()
        error?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    val result = buildWorkout(workout?.id, name, blocks, validationStrings)
                    if (result.first != null) {
                        focusManager.clearFocus()
                        keyboard?.hide()
                        onSave(result.first!!)
                    } else {
                        error = result.second
                    }
                },
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp),
                modifier = Modifier.weight(1f).height(32.dp)
            ) { Text(stringResource(R.string.ui_sohranit)) }
            OutlinedButton(
                onClick = {
                    focusManager.clearFocus()
                    keyboard?.hide()
                    onCancel()
                },
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp),
                modifier = Modifier.weight(1f).height(32.dp)
            ) { Text(stringResource(R.string.ui_otmena)) }
        }
    }
}

@Composable
private fun AddBlockButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).height(32.dp)
    ) {
        Text(stringResource(R.string.ui_dobavit_blok_povtorov), style = MaterialTheme.typography.labelLarge)
    }
}

private fun repeatWord(
    value: Int,
    one: String = "раз",
    few: String = "раза",
    many: String = "раз"
): String = com.example.pulse.workout.RuNumerals.pluralForm(value, one, few, many)

/**
 * Поле «Название интервала». При autoFocusAndSelect прокручивается к полю,
 * ставит курсор, выделяет весь текст (ввод сразу заменяет), открывает клавиатуру.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun IntervalNameField(
    name: String,
    onNameChange: (String) -> Unit,
    autoFocusAndSelect: Boolean,
    onAutoFocusConsumed: () -> Unit,
    keyboard: SoftwareKeyboardController?,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    val bringIntoView = remember { BringIntoViewRequester() }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    var field by remember { mutableStateOf(TextFieldValue(name)) }

    LaunchedEffect(name) { if (name != field.text) field = field.copy(text = name) }

    LaunchedEffect(autoFocusAndSelect) {
        if (autoFocusAndSelect) {
            field = field.copy(selection = TextRange(0, field.text.length))
            runCatching { focusRequester.requestFocus() }
            runCatching { bringIntoView.bringIntoView() }
            keyboard?.show()
            onAutoFocusConsumed()
        }
    }

    BasicTextField(
        value = field,
        onValueChange = { field = it; onNameChange(it.text) },
        singleLine = true,
        interactionSource = interaction,
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Next
        ),
        modifier = modifier
            .height(32.dp)
            .focusRequester(focusRequester)
            .bringIntoViewRequester(bringIntoView),
        decorationBox = { innerTextField ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .border(
                        width = if (focused) 2.dp else 1.dp,
                        color = if (focused) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f)) {
                    if (field.text.isEmpty()) {
                        Text(
                            stringResource(R.string.editor_interval_name_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    innerTextField()
                }
            }
        }
    )
}

/** Компактное текстовое поле высотой с чип (32 dp). */
@Composable
private fun CompactField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    textAlign: TextAlign = TextAlign.Start,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    contentDescription: String? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        interactionSource = interaction,
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = textAlign
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = keyboardOptions,
        modifier = modifier
            .height(32.dp)
            .then(
                if (contentDescription == null) Modifier
                else Modifier.semantics { this.contentDescription = contentDescription }
            ),
        decorationBox = { innerTextField ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .border(
                        width = if (focused) 2.dp else 1.dp,
                        color = if (focused) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty() && placeholder != null) {
                        Text(
                            placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    innerTextField()
                }
            }
        }
    )
}

/** Поле с единицей измерения и необязательной подписью «от»/«до» за рамкой. */
@Composable
private fun UnitField(
    value: String,
    onValueChange: (String) -> Unit,
    unit: String,
    modifier: Modifier = Modifier,
    prefix: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    contentDescription: String? = null
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (prefix != null) {
            Text(
                prefix,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(6.dp))
        }
        CompactField(
            value = value,
            onValueChange = onValueChange,
            keyboardOptions = keyboardOptions,
            contentDescription = contentDescription,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            unit,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun adjustRepeat(blocks: SnapshotStateList<BlockDraft>, index: Int, delta: Int) {
    val block = blocks.getOrNull(index) ?: return
    val value = block.repeat.toIntOrNull() ?: 1
    blocks[index] = block.copy(repeat = (value + delta).coerceIn(1, 99).toString())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IntervalDraftCard(
    draft: Draft,
    onChange: (Draft) -> Unit,
    onDelete: () -> Unit,
    autoFocusName: Boolean = false,
    onAutoFocusConsumed: () -> Unit = {},
    keyboard: SoftwareKeyboardController? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IntervalNameField(
                    name = draft.name,
                    onNameChange = { onChange(draft.copy(name = capitalizeFirst(it))) },
                    autoFocusAndSelect = autoFocusName,
                    onAutoFocusConsumed = onAutoFocusConsumed,
                    keyboard = keyboard,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.ui_udalit_interval),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                durationTypeRes.forEachIndexed { typeIndex, labelRes ->
                    FilterChip(
                        selected = draft.timed == (typeIndex == 0),
                        onClick = { onChange(draft.copy(timed = typeIndex == 0)) },
                        label = { Text(stringResource(labelRes), style = MaterialTheme.typography.labelSmall) }
                    )
                }
                if (draft.timed) {
                    UnitField(
                        value = draft.duration,
                        onValueChange = { onChange(draft.copy(duration = it)) },
                        unit = stringResource(R.string.unit_mmss),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Next
                        ),
                        contentDescription = stringResource(R.string.ui_dlitelnost_intervala_minuty_i_sekundy),
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Text(
                        stringResource(R.string.editor_until_button),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Text(
                    stringResource(R.string.editor_goal_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                goalTypeRes.forEachIndexed { typeIndex, labelRes ->
                    FilterChip(
                        selected = draft.goalType == typeIndex,
                        onClick = { onChange(draft.copy(goalType = typeIndex)) },
                        label = { Text(stringResource(labelRes), style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            when (draft.goalType) {
                0 -> Row {
                    UnitField(
                        value = draft.hrMin,
                        onValueChange = { onChange(draft.copy(hrMin = it)) },
                        prefix = stringResource(R.string.ui_ot),
                        unit = stringResource(R.string.unit_bpm),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    UnitField(
                        value = draft.hrMax,
                        onValueChange = { onChange(draft.copy(hrMax = it)) },
                        prefix = stringResource(R.string.ui_do),
                        unit = stringResource(R.string.unit_bpm),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                        modifier = Modifier.weight(1f)
                    )
                }
                1 -> Row {
                    UnitField(
                        value = draft.paceFrom,
                        onValueChange = { onChange(draft.copy(paceFrom = it)) },
                        prefix = stringResource(R.string.ui_ot),
                        unit = stringResource(R.string.unit_mmss),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    UnitField(
                        value = draft.paceTo,
                        onValueChange = { onChange(draft.copy(paceTo = it)) },
                        prefix = stringResource(R.string.ui_do),
                        unit = stringResource(R.string.unit_mmss),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
                        modifier = Modifier.weight(1f)
                    )
                }
                2 -> Row {
                    UnitField(
                        value = draft.speedFrom,
                        onValueChange = { onChange(draft.copy(speedFrom = it)) },
                        prefix = stringResource(R.string.ui_ot),
                        unit = stringResource(R.string.unit_kmh),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    UnitField(
                        value = draft.speedTo,
                        onValueChange = { onChange(draft.copy(speedTo = it)) },
                        prefix = stringResource(R.string.ui_do),
                        unit = stringResource(R.string.unit_kmh),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

private data class EditorValidationStrings(
    val nameRequired: String,
    val blockRequired: String,
    val repeatInvalid: String,
    val intervalRequired: String,
    val blockIntervalLabel: String,
    val noName: String,
    val badDuration: String,
    val badHr: String,
    val badPace: String,
    val badSpeed: String
)

private fun buildWorkout(
    id: String?,
    name: String,
    blocks: List<BlockDraft>,
    strings: EditorValidationStrings
): Pair<Workout?, String?> {
    if (name.isBlank()) return null to strings.nameRequired
    if (blocks.isEmpty()) return null to strings.blockRequired

    val resultBlocks = mutableListOf<WorkoutBlock>()
    blocks.forEachIndexed { blockIndex, block ->
        val blockNumber = blockIndex + 1
        val repeat = block.repeat.toIntOrNull()
        if (repeat == null || repeat < 1 || repeat > 99) {
            return null to String.format(java.util.Locale.getDefault(), strings.repeatInvalid, blockNumber)
        }
        if (block.intervals.isEmpty()) {
            return null to String.format(java.util.Locale.getDefault(), strings.intervalRequired, blockNumber)
        }
        val intervals = mutableListOf<Interval>()
        block.intervals.forEachIndexed { index, draft ->
            val label = String.format(java.util.Locale.getDefault(), strings.blockIntervalLabel, blockNumber, index + 1)
            if (draft.name.isBlank()) return null to String.format(java.util.Locale.getDefault(), strings.noName, label)
            val durationSeconds = if (draft.timed) {
                val seconds = PaceFormat.parse(draft.duration)
                if (seconds == null || seconds <= 0) {
                    return null to String.format(java.util.Locale.getDefault(), strings.badDuration, label)
                }
                seconds
            } else {
                null
            }
            val goal: Goal? = when (draft.goalType) {
                0 -> {
                    val min = draft.hrMin.toIntOrNull()
                    val max = draft.hrMax.toIntOrNull()
                    if (min == null || max == null || min < 30 || max > 230 || min > max) {
                        return null to String.format(java.util.Locale.getDefault(), strings.badHr, label)
                    }
                    Goal.HeartRate(min, max)
                }
                1 -> {
                    val min = PaceFormat.parse(draft.paceFrom)
                    val max = PaceFormat.parse(draft.paceTo)
                    if (min == null || max == null || !PaceFormat.isValidGoalRange(min, max)) {
                        return null to String.format(java.util.Locale.getDefault(), strings.badPace, label)
                    }
                    Goal.Pace(min, max)
                }
                2 -> {
                    val min = draft.speedFrom.replace(',', '.').toFloatOrNull()
                    val max = draft.speedTo.replace(',', '.').toFloatOrNull()
                    if (min == null || max == null || !min.isFinite() || !max.isFinite() || min <= 0f || max > 60f || min > max) {
                        return null to String.format(java.util.Locale.getDefault(), strings.badSpeed, label)
                    }
                    Goal.Speed(min, max)
                }
                else -> null
            }
            intervals.add(Interval(draft.id, draft.name.trim(), durationSeconds, goal))
        }
        resultBlocks.add(WorkoutBlock(repeat, intervals, block.excludedFromStats))
    }

    return Workout(id ?: UUID.randomUUID().toString(), name.trim(), resultBlocks) to null
}
