package com.bugsquash

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    topics: Set<Topic>,
    soundOn: Boolean,
    reviewsOn: Boolean,
    customCount: Int,
    source: PuzzleSource,
    onChallenges: () -> Unit,
    onSound: (Boolean) -> Unit,
    onReviews: (Boolean) -> Unit,
    onTopics: (Set<Topic>) -> Unit,
    onBack: () -> Unit,
) {
    val counts = androidx.compose.runtime.remember { PuzzleBank.countByTopic() }
    val wallets = androidx.compose.runtime.remember { walletsFromBuild() }
    var donating by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var readingPolicy by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val selectedCount = topics.sumOf { counts[it] ?: 0 }

    fun toggle(topic: Topic) {
        val next = if (topic in topics) topics - topic else topics + topic
        if (next.isNotEmpty()) onTopics(next)
    }

    fun toggleField(field: Field) {
        val fieldTopics = Topic.entries.filter { it.field == field }.toSet()
        val next = if (fieldTopics.all { it in topics }) topics - fieldTopics else topics + fieldTopics
        if (next.isNotEmpty()) onTopics(next)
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
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RoundButton("‹", onBack)
                    Text("Settings", color = C.ink, fontSize = 28.sp, fontWeight = FontWeight.Black)
                }
                SectionComment("game", Modifier.padding(top = 6.dp))
                SettingsGroup {
                    SwitchRow("Sound effects", on = soundOn, onChange = onSound)
                    GroupDivider()
                    SwitchRow(
                        "Code review questions",
                        on = reviewsOn,
                        detail = if (reviewsOn) "A puzzle every ${REVIEW_INTERVAL_SECONDS}s. Right answers double production."
                        else "Battles play straight through with no puzzles.",
                        onChange = onReviews,
                    )
                }
                SettingsGroup {
                    LinkRow("Your challenges", challengesDetail(customCount, source), onChallenges)
                    if (wallets.isNotEmpty()) {
                        GroupDivider()
                        LinkRow("Support the dev", "Send any amount of crypto", { donating = true }, accent = C.gold)
                    }
                    GroupDivider()
                    LinkRow("Privacy policy", "No data collected", { readingPolicy = true })
                }
            }
            Column(
                Modifier
                    .weight(1.4f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionComment("puzzle topics")
                    Text(
                        if (reviewsOn) "$selectedCount puzzles from ${topics.size} topics. Battles only ask about these."
                        else "Not used while code review questions are off. Your picks are kept.",
                        color = if (reviewsOn) C.ink else C.gold, fontSize = 15.sp, lineHeight = 20.sp,
                    )
                    Text("Tap a field to pick or drop all of its topics.", color = C.muted, fontSize = 13.sp)
                }
                Column(
                    Modifier.alpha(if (reviewsOn) 1f else 0.45f),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Field.entries.forEach { field ->
                        val fieldTopics = Topic.entries.filter { it.field == field }
                        val all = fieldTopics.all { it in topics }
                        val some = fieldTopics.any { it in topics }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { toggleField(field) }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CheckMark(on = all, partial = some && !all)
                                Text(field.label, color = C.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                Text("${fieldTopics.sumOf { counts[it] ?: 0 }} puzzles", color = C.muted, fontSize = 13.sp)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                fieldTopics.forEach { topic ->
                                    TopicChip(topic.label, counts[topic] ?: 0, topic in topics) { toggle(topic) }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (donating) DonateOverlay(wallets, onClose = { donating = false })
        if (readingPolicy) PrivacyOverlay(onClose = { readingPolicy = false })
    }
}

private fun challengesDetail(count: Int, source: PuzzleSource): String {
    val saved = if (count == 0) "None saved" else "$count saved"
    val used = when (source) {
        PuzzleSource.BuiltIn -> "playing built-in"
        PuzzleSource.Mine -> "playing yours"
        PuzzleSource.Both -> "playing both"
    }
    return "$saved, $used"
}

@Composable
private fun SectionComment(text: String, modifier: Modifier = Modifier) {
    Text("// $text", modifier, color = C.gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
}

@Composable
private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(C.panel.copy(alpha = 0.9f))
            .border(1.dp, C.line, RoundedCornerShape(14.dp)),
        content = content,
    )
}

@Composable
private fun GroupDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(1.dp)
            .background(C.line),
    )
}

@Composable
private fun SwitchRow(label: String, on: Boolean, detail: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = C.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            detail?.let { Text(it, color = C.muted, fontSize = 13.sp, lineHeight = 17.sp) }
        }
        Switch(on)
    }
}

@Composable
private fun Switch(on: Boolean) {
    val track by animateColorAsState(if (on) C.player else C.line, tween(180), label = "track")
    val knob by animateDpAsState(if (on) 20.dp else 0.dp, spring(dampingRatio = 0.7f, stiffness = 700f), label = "knob")
    Box(
        Modifier
            .size(width = 46.dp, height = 26.dp)
            .clip(CircleShape)
            .background(track)
            .padding(3.dp),
    ) {
        Box(
            Modifier
                .offset(x = knob)
                .size(20.dp)
                .clip(CircleShape)
                .background(if (on) Color.White else C.muted),
        )
    }
}

@Composable
private fun LinkRow(label: String, detail: String, onClick: () -> Unit, accent: Color = C.ink) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = C.muted, fontSize = 13.sp, lineHeight = 17.sp)
        }
        Text("›", color = C.muted, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun InputField(
    value: String,
    placeholder: String,
    mono: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    onChange: (String) -> Unit,
) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = singleLine,
        minLines = minLines,
        textStyle = TextStyle(
            color = C.ink, fontSize = if (mono) 13.sp else 15.sp, fontWeight = if (mono) FontWeight.Normal else FontWeight.SemiBold,
            fontFamily = if (mono) androidx.compose.ui.text.font.FontFamily.Monospace else null,
        ),
        cursorBrush = SolidColor(C.player),
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(C.panel)
                    .border(1.dp, C.line, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                if (value.isEmpty()) Text(placeholder, color = C.muted, fontSize = 14.sp, fontFamily = if (mono) androidx.compose.ui.text.font.FontFamily.Monospace else null)
                inner()
            }
        },
    )
}

@Composable
fun CheckMark(on: Boolean, partial: Boolean) {
    val bg by animateColorAsState(if (on || partial) C.player else Color.Transparent, tween(200), label = "check")
    Box(
        Modifier
            .size(22.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(2.dp, if (on || partial) C.player else C.muted, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (on || partial) Text(if (on) "✓" else "–", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
fun TopicChip(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val (press, scale) = rememberPress()
    val bg by animateColorAsState(if (selected) C.player.copy(alpha = 0.22f) else C.panel, tween(200), label = "chip")
    Row(
        Modifier
            .scaled(scale)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, if (selected) C.player else C.line, RoundedCornerShape(8.dp))
            .clickable(interactionSource = press, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label, color = if (selected) C.ink else C.muted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text("$count", color = if (selected) C.player else C.muted, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
    }
}
