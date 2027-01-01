package com.bugsquash

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val MAX_IMPORT_BYTES = 512 * 1024
private const val OPTION_SLOTS = 4

private class Notice(val text: String, val ok: Boolean)

@Composable
fun ChallengesScreen(store: CustomPuzzles, source: PuzzleSource, onSource: (PuzzleSource) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var notice by remember { mutableStateOf<Notice?>(null) }
    var editing by remember { mutableStateOf<Puzzle?>(null) }
    var formKey by remember { mutableIntStateOf(0) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        notice = runCatching {
            val resolver = context.contentResolver
            val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: "imported.yaml"
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Couldn't open $name")
            if (bytes.size > MAX_IMPORT_BYTES) error("$name is over ${MAX_IMPORT_BYTES / 1024} KB")
            val added = store.import(name, bytes.decodeToString())
            Notice("Imported ${plural(added, "challenge")} from $name", ok = true)
        }.getOrElse { Notice(it.message ?: "Import failed", ok = false) }
    }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        notice = runCatching {
            context.contentResolver.openOutputStream(uri)?.use(::exportBuiltInPuzzles) ?: error("Couldn't write the file")
            Notice("Exported ${plural(PuzzleBank.all.size, "puzzle")} as one YAML file per field", ok = true)
        }.getOrElse { Notice(it.message ?: "Export failed", ok = false) }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(C.oceanTop, C.oceanBottom))),
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(
                Modifier
                    .weight(0.9f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RoundButton("‹", onBack)
                    Text("Your challenges", color = C.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
                Label("CAMPAIGN USES")
                Segmented(PuzzleSource.entries.map { it.label }, source.ordinal) { onSource(PuzzleSource.entries[it]) }
                Text(
                    when {
                        source == PuzzleSource.Mine && store.all.isEmpty() -> "You have none yet, so built-in puzzles are used."
                        source == PuzzleSource.BuiltIn -> "Only built-in puzzles. Your own are kept but not used."
                        else -> "Your own puzzles play with any topic filter."
                    },
                    color = C.muted, fontSize = 12.sp, lineHeight = 16.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton("Import .yaml", Modifier.weight(1f), height = 40.dp, onClick = { picker.launch(arrayOf("*/*")) })
                    ActionButton("Copy template", Modifier.weight(1f), color = C.line, height = 40.dp, onClick = {
                        clipboard.setText(AnnotatedString(PUZZLE_TEMPLATE))
                        notice = Notice("YAML template copied. Edit it, save as .yaml, then import.", ok = true)
                    })
                }
                ActionButton(
                    "Export built-in puzzles · ${PuzzleBank.all.size}",
                    Modifier.fillMaxWidth(),
                    color = C.line,
                    height = 40.dp,
                    onClick = { exporter.launch("bug-squash-puzzles.zip") },
                )
                notice?.let { Text(it.text, color = if (it.ok) C.good else C.bad, fontSize = 12.sp, fontFamily = FontFamily.Monospace, lineHeight = 16.sp) }
                store.broken.forEach { Text("skipped: $it", color = C.bad, fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
                Label("MINE · ${store.all.size}")
                if (store.all.isEmpty()) Text("Nothing here yet. Write one on the right or import a file.", color = C.muted, fontSize = 13.sp)
                store.all.forEach { p ->
                    MineRow(p, onEdit = {
                        editing = p
                        formKey++
                    }, onDelete = {
                        store.delete(p)
                        if (editing?.id == p.id) {
                            editing = null
                            formKey++
                        }
                        notice = Notice("Deleted ${p.id}", ok = true)
                    })
                }
            }
            Column(
                Modifier
                    .weight(1.3f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                androidx.compose.runtime.key(formKey) {
                    Editor(
                        initial = editing,
                        onSave = { puzzle ->
                            runCatching { store.save(puzzle.copy(id = editing?.id ?: store.newId())) }
                                .onSuccess {
                                    notice = Notice(if (editing == null) "Saved. It joins your next battle." else "Updated ${editing?.id}", ok = true)
                                    editing = null
                                    formKey++
                                }
                                .onFailure { notice = Notice(it.message ?: "Couldn't save", ok = false) }
                        },
                        onCancel = if (editing != null) ({
                            editing = null
                            formKey++
                        }) else null,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Editor(initial: Puzzle?, onSave: (Puzzle) -> Unit, onCancel: (() -> Unit)?) {
    var topic by remember { mutableStateOf(initial?.topic ?: Topic.Ruby) }
    var level by remember { mutableIntStateOf(initial?.level ?: 1) }
    var type by remember { mutableStateOf(initial?.type ?: PuzzleType.Choice) }
    var prompt by remember { mutableStateOf(initial?.prompt.orEmpty()) }
    var code by remember { mutableStateOf(initial?.code?.joinToString("\n").orEmpty()) }
    val options = remember { mutableStateListOf(*Array(OPTION_SLOTS) { initial?.options?.getOrNull(it).orEmpty() }) }
    val correct = remember { mutableStateListOf(*(initial?.answers ?: emptySet()).toTypedArray()) }
    var bugLine by remember { mutableStateOf(initial?.takeIf { it.type == PuzzleType.Line }?.let { "${it.bug + 1}" }.orEmpty()) }
    var fix by remember { mutableStateOf(initial?.fix.orEmpty()) }
    var why by remember { mutableStateOf(initial?.why.orEmpty()) }
    var seconds by remember { mutableStateOf(initial?.seconds?.takeIf { it > 0 }?.toString().orEmpty()) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (initial == null) "New challenge" else "Edit ${initial.id}", color = C.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        onCancel?.let { ActionButton("Cancel", color = C.line, height = 34.dp, onClick = it) }
    }
    Label("TOPIC")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Topic.entries.forEach { t -> SmallChip(t.label, t == topic) { topic = t } }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Label("DIFFICULTY")
            Segmented((1..3).map { "${listOf("Easy", "Medium", "Hard")[it - 1]} ${answerSecondsFor(it)}s" }, level - 1) { level = it + 1 }
        }
        Column(Modifier.width(96.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Label("OWN TIME")
            InputField(seconds, "auto", mono = true) { seconds = it.filter(Char::isDigit).take(3) }
        }
    }
    Label("FORMAT")
    Segmented(listOf("Multiple choice", "Find the buggy line"), if (type == PuzzleType.Choice) 0 else 1) {
        type = if (it == 0) PuzzleType.Choice else PuzzleType.Line
    }
    Label("QUESTION")
    InputField(prompt, "What does this return?") { prompt = it }
    Label(if (type == PuzzleType.Line) "CODE" else "CODE (OPTIONAL)")
    InputField(code, "def total(items)\n  items.sum(&:price)\nend", mono = true, singleLine = false, minLines = 3) { code = it }
    if (type == PuzzleType.Choice) {
        Label("OPTIONS · TICK EVERY CORRECT ONE")
        options.forEachIndexed { i, text ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.clickable { if (i in correct) correct.remove(i) else correct.add(i) }) {
                    CheckMark(on = i in correct, partial = false)
                }
                Text("${'A' + i}", color = C.muted, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                Box(Modifier.weight(1f)) { InputField(text, if (i < 2) "Option ${'A' + i}" else "Option ${'A' + i} (optional)") { options[i] = it } }
            }
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.width(110.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label("BUGGY LINE")
                InputField(bugLine, "2", mono = true) { bugLine = it.filter(Char::isDigit).take(3) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label("FIX")
                InputField(fix, "the corrected line", mono = true) { fix = it }
            }
        }
    }
    Label("TIP")
    InputField(why, "One practical takeaway players should remember", singleLine = false, minLines = 2) { why = it }
    ActionButton(if (initial == null) "Save challenge" else "Save changes", Modifier.fillMaxWidth(), height = 44.dp, onClick = {
        val lines = code.trimEnd().let { if (it.isEmpty()) emptyList() else it.lines() }
        val kept = options.withIndex().filter { it.value.isNotBlank() }
        val answers = kept.mapIndexedNotNull { newIndex, (oldIndex, _) -> newIndex.takeIf { oldIndex in correct } }.toSet()
        onSave(
            Puzzle(
                id = "",
                type = type,
                topic = topic,
                level = level,
                prompt = prompt.trim(),
                code = lines,
                bug = if (type == PuzzleType.Line) (bugLine.toIntOrNull() ?: 0) - 1 else -1,
                fix = if (type == PuzzleType.Line) fix.trim() else "",
                options = if (type == PuzzleType.Choice) kept.map { it.value.trim() } else emptyList(),
                answers = if (type == PuzzleType.Choice) answers else emptySet(),
                why = why.trim(),
                seconds = seconds.toIntOrNull() ?: 0,
            ),
        )
    })
}

@Composable
private fun MineRow(p: Puzzle, onEdit: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(C.panel)
            .border(1.dp, C.line, RoundedCornerShape(10.dp))
            .clickable(onClick = onEdit)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("${p.topic.label} · ${p.difficulty} · ${p.timeLimit}s", color = C.player, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            Text(p.prompt, color = C.ink, fontSize = 13.sp, maxLines = 1)
        }
        Box(
            Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onDelete),
            contentAlignment = Alignment.Center,
        ) { Text("✕", color = C.muted, fontSize = 14.sp) }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, color = C.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, fontFamily = FontFamily.Monospace)
}

@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(C.panel)
            .border(1.dp, C.line, RoundedCornerShape(10.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Text(
                label,
                Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (on) C.player else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { onSelect(i) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                color = if (on) contentColorFor(C.player) else C.muted,
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun SmallChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) C.player.copy(alpha = 0.22f) else C.panel)
            .border(1.dp, if (selected) C.player else C.line, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        color = if (selected) C.ink else C.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
    )
}

private fun plural(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"
