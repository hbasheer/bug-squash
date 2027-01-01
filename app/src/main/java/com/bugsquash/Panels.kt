package com.bugsquash

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

@Composable
fun Scrim(
    maxWidth: Dp = 760.dp,
    dim: Float = 0.62f,
    alignment: Alignment = Alignment.Center,
    padding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 340f)) }
    val fromBelow = alignment == Alignment.BottomCenter
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = enter.value.coerceIn(0f, 1f) }
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = dim * 0.5f), Color.Black.copy(alpha = dim))))
            .pointerInput(Unit) { detectTapGestures { } }
            .safeDrawingPadding()
            .padding(12.dp),
        contentAlignment = alignment,
    ) {
        Column(
            Modifier
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .graphicsLayer {
                    val v = enter.value
                    val grow = if (fromBelow) 0.96f + 0.04f * v else 0.88f + 0.12f * v
                    scaleX = grow
                    scaleY = grow
                    translationY = (1f - v) * if (fromBelow) 260f else 80f
                }
                .shadow(24.dp, RoundedCornerShape(22.dp), ambientColor = Color.Black, spotColor = Color.Black)
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.verticalGradient(listOf(C.panelHi, C.panel)))
                .border(1.dp, Brush.verticalGradient(listOf(C.player.copy(alpha = 0.45f), C.line)), RoundedCornerShape(22.dp))
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(if (padding < 18.dp) 8.dp else 10.dp),
            content = content,
        )
    }
}

@Composable
fun ActionButton(
    label: String,
    modifier: Modifier = Modifier,
    color: Color = C.player,
    height: Dp = 46.dp,
    onClick: () -> Unit,
) {
    val ghost = color == C.line
    val press = remember { Animatable(1f) }
    val sound = LocalSound.current
    Box(
        modifier
            .height(height)
            .graphicsLayer {
                scaleX = press.value
                scaleY = press.value
            }
            .clip(RoundedCornerShape(10.dp))
            .background(if (ghost) Color.White.copy(alpha = 0.04f) else color)
            .border(1.dp, if (ghost) C.line else androidx.compose.ui.graphics.lerp(color, Color.White, 0.3f), RoundedCornerShape(10.dp))
            .pointerInput(onClick) {
                detectTapGestures(
                    onPress = {
                        press.animateTo(0.97f, tween(70))
                        tryAwaitRelease()
                        press.animateTo(1f, spring(dampingRatio = 1f, stiffness = 900f))
                    },
                    onTap = {
                        sound?.play(Sfx.Tap, volume = 0.6f)
                        onClick()
                    },
                )
            }
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (ghost) C.ink else contentColorFor(color),
            fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp,
        )
    }
}

fun contentColorFor(background: Color): Color = if (background.luminance() > 0.5f) C.oceanBottom else Color.White

@Composable
fun PausePanel(onResume: () -> Unit, onExit: () -> Unit) {
    Scrim(maxWidth = 380.dp) {
        Text("Paused", color = C.ink, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        Text("The bugs are waiting too.", color = C.muted, fontSize = 15.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionButton("Menu", Modifier.weight(1f), C.line, onClick = onExit)
            ActionButton("Resume", Modifier.weight(1f), onClick = onResume)
        }
    }
}

@Composable
fun ReviewPanel(
    puzzle: Puzzle,
    picked: Set<Int>?,
    onAnswer: (Set<Int>) -> Unit,
    wrongHint: String,
    closeLabel: String = "Back to battle",
    tips: Tips? = null,
    onTipReward: () -> Unit = {},
    onClose: () -> Unit,
) {
    var left by remember(puzzle) { mutableFloatStateOf(puzzle.timeLimit.toFloat()) }
    var watching by remember(puzzle) { mutableStateOf(false) }
    var multiplied by remember(puzzle) { mutableStateOf(false) }
    LaunchedEffect(tips) { tips?.preload() }
    LaunchedEffect(puzzle, picked) {
        if (picked != null) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (left > 0f) {
            val now = withFrameNanos { it }
            left -= (now - last) / 1e9f
            last = now
        }
        onAnswer(emptySet())
    }
    val answered = picked != null
    val correct = picked != null && puzzle.isCorrect(picked)
    val shake = remember { Animatable(0f) }
    LaunchedEffect(picked) {
        if (picked == null || correct) return@LaunchedEffect
        shake.animateTo(0f, keyframes {
            durationMillis = 420
            -22f at 60
            18f at 130
            -12f at 200
            7f at 270
            -3f at 340
        })
    }

    Scrim(maxWidth = 640.dp, dim = 0.45f, alignment = Alignment.BottomCenter, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(C.gold),
            )
            Text("CODE REVIEW", color = C.gold, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
            Tag(puzzle.topic.label)
            Tag("${puzzle.difficulty} · ${puzzle.timeLimit}s")
            Text(
                when {
                    puzzle.type == PuzzleType.Line -> "Tap the buggy line"
                    puzzle.multi -> "Select all that apply"
                    else -> "Pick one"
                },
                color = C.muted, fontSize = 12.sp,
            )
            Spacer(Modifier.weight(1f))
            if (!answered) CountdownRing(left, puzzle.timeLimit) else VerdictBadge(correct)
        }
        Text(puzzle.prompt, color = C.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 19.sp)
        Row(
            Modifier.graphicsLayer { translationX = shake.value },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val hasCode = puzzle.code.isNotEmpty()
            if (hasCode) {
                Column(Modifier.weight(1.15f)) {
                    CodeBlock(puzzle, picked, tappable = puzzle.type == PuzzleType.Line, onAnswer)
                }
            }
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(max = 230.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (puzzle.type == PuzzleType.Choice && !answered) ChoiceOptions(puzzle, picked, onAnswer)
                if (!answered) {
                    if (puzzle.type == PuzzleType.Line) {
                        Hint(C.good, "Right: 2x production for ${BOOST_SECONDS.toInt()}s")
                        Hint(C.bad, wrongHint)
                    }
                    return@Column
                }
                if (puzzle.type == PuzzleType.Choice) ChoiceOptions(puzzle, picked, onAnswer)
                Text(
                    when {
                        correct -> "Bug squashed!"
                        picked.isNullOrEmpty() -> "Time's up"
                        else -> "Not quite"
                    },
                    color = if (correct) C.good else C.bad, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold,
                )
                Text("TIP", color = C.gold, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
                Text(puzzle.why, color = C.ink, fontSize = 13.sp, lineHeight = 18.sp)
                if (puzzle.fix.isNotBlank()) {
                    Text(
                        "fix  ${puzzle.fix}",
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(C.code)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        color = C.good, fontFamily = FontFamily.Monospace, fontSize = 12.sp, softWrap = false,
                    )
                }
            }
        }
        if (answered) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (tips != null && correct && !multiplied && tips.ready) {
                    TipBoostButton(tips.config.multiplier, enabled = !watching) {
                        watching = true
                        tips.showTip { rewarded ->
                            watching = false
                            if (!rewarded) return@showTip
                            multiplied = true
                            onTipReward()
                        }
                    }
                }
                ActionButton(closeLabel, Modifier.weight(1f), height = 42.dp, onClick = onClose)
            }
        }
    }
}

@Composable
private fun TipBoostButton(multiplier: Float, enabled: Boolean, onClick: () -> Unit) {
    val (source, scale) = rememberPress()
    Row(
        Modifier
            .scaled(scale)
            .clip(RoundedCornerShape(10.dp))
            .background(C.gold.copy(alpha = if (enabled) 1f else 0.5f))
            .clickable(source, indication = null, enabled = enabled, onClick = onClick)
            .height(42.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Text("▶", color = C.oceanBottom, fontSize = 12.sp)
        Text("Make it x${multiplier.label()}", color = C.oceanBottom, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        Text("TIP", color = C.oceanBottom.copy(alpha = 0.6f), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun Hint(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(text, color = C.muted, fontSize = 12.sp, lineHeight = 16.sp)
    }
}

@Composable
private fun Tag(text: String) {
    Text(
        text,
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(C.line)
            .padding(horizontal = 8.dp, vertical = 1.dp),
        color = C.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun CodeBlock(puzzle: Puzzle, picked: Set<Int>?, tappable: Boolean, onAnswer: (Set<Int>) -> Unit) {
    val answered = picked != null
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(C.code)
            .border(1.dp, C.line, RoundedCornerShape(10.dp))
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
    ) {
        Column(Modifier.width(IntrinsicSize.Max)) {
            puzzle.code.forEachIndexed { n, line ->
                val target = when {
                    !tappable || !answered -> Color.Transparent
                    n == puzzle.bug -> C.goodBg
                    n in picked.orEmpty() -> C.badBg
                    else -> Color.Transparent
                }
                val bg by animateColorAsState(target, tween(300), label = "line")
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(bg)
                        .clickable(enabled = tappable && !answered) { onAnswer(setOf(n)) }
                        .padding(vertical = if (tappable) 4.dp else 2.dp)
                        .padding(end = 14.dp),
                ) {
                    Text(
                        "${n + 1}",
                        Modifier
                            .width(28.dp)
                            .padding(end = 10.dp),
                        color = C.muted, fontFamily = FontFamily.Monospace, fontSize = 12.sp, textAlign = TextAlign.End,
                    )
                    Text(line.ifEmpty { " " }, color = C.ink, fontFamily = FontFamily.Monospace, fontSize = 12.5.sp, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun ChoiceOptions(puzzle: Puzzle, picked: Set<Int>?, onAnswer: (Set<Int>) -> Unit) {
    val order = remember(puzzle) { puzzle.options.indices.shuffled() }
    val chosen = remember(puzzle) { androidx.compose.runtime.mutableStateListOf<Int>() }
    val answered = picked != null
    order.forEachIndexed { slot, i ->
        val isAnswer = i in puzzle.answers
        val wasPicked = if (answered) i in picked.orEmpty() else i in chosen
        if (answered && !isAnswer && !wasPicked) return@forEachIndexed
        val target = when {
            answered && isAnswer -> C.goodBg
            answered && wasPicked -> C.badBg
            wasPicked -> C.player.copy(alpha = 0.22f)
            else -> C.code
        }
        val bg by animateColorAsState(target, tween(250), label = "option")
        val edge = when {
            answered && isAnswer -> C.good
            answered && wasPicked -> C.bad
            wasPicked -> C.player
            else -> C.line
        }
        val (press, scale) = rememberPress()
        Row(
            Modifier
                .fillMaxWidth()
                .scaled(scale)
                .clip(RoundedCornerShape(10.dp))
                .background(bg)
                .border(1.dp, edge, RoundedCornerShape(10.dp))
                .clickable(interactionSource = press, indication = null, enabled = !answered) {
                    when {
                        !puzzle.multi -> onAnswer(setOf(i))
                        i in chosen -> chosen.remove(i)
                        else -> chosen.add(i)
                    }
                }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(if (puzzle.multi) RoundedCornerShape(5.dp) else CircleShape)
                    .background(if (wasPicked || (answered && isAnswer)) edge else C.line),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    when {
                        answered && isAnswer -> "✓"
                        answered && wasPicked -> "✕"
                        puzzle.multi && wasPicked -> "✓"
                        else -> "ABCDEF"[slot].toString()
                    },
                    color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
                )
            }
            Text(puzzle.options[i], color = C.ink, fontSize = 13.sp, lineHeight = 17.sp)
        }
    }
    if (puzzle.multi && !answered) {
        ActionButton(
            if (chosen.isEmpty()) "Select at least one" else "Submit ${chosen.size}",
            Modifier.fillMaxWidth(),
            color = if (chosen.isEmpty()) C.line else C.player,
            height = 40.dp,
        ) { if (chosen.isNotEmpty()) onAnswer(chosen.toSet()) }
    }
}

@Composable
private fun CountdownRing(seconds: Float, total: Int) {
    Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 3.5.dp.toPx()
            drawCircle(C.line, style = Stroke(stroke))
            drawArc(
                if (seconds < 6f) C.bad else C.gold, -90f, 360f * (seconds / total).coerceIn(0f, 1f), false,
                topLeft = Offset(stroke / 2, stroke / 2), size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Text("${seconds.toInt() + 1}", color = C.ink, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun VerdictBadge(correct: Boolean) {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 400f)) }
    Box(
        Modifier
            .size(34.dp)
            .scaled(pop.value)
            .clip(CircleShape)
            .background(if (correct) C.good else C.bad),
        contentAlignment = Alignment.Center,
    ) { Text(if (correct) "✓" else "✕", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold) }
}

fun stars(won: Boolean, reviewsRight: Int, reviewsTotal: Int, seconds: Float): Int {
    if (!won) return 0
    val sharp = reviewsTotal == 0 || reviewsRight * 2 >= reviewsTotal
    val fast = seconds < 150f
    return 1 + (if (sharp) 1 else 0) + (if (fast) 1 else 0)
}

@Composable
fun ResultPanel(
    level: Int,
    outcome: Outcome,
    world: World,
    reviewsOn: Boolean,
    reviewsRight: Int,
    reviewsTotal: Int,
    onNext: () -> Unit,
    onRetry: () -> Unit,
    onExit: () -> Unit,
) {
    val won = outcome == Outcome.Won
    val earned = stars(won, reviewsRight, reviewsTotal, world.time)
    val sound = LocalSound.current
    LaunchedEffect(outcome) { sound?.play(if (won) Sfx.Win else Sfx.Lose) }
    Box(Modifier.fillMaxSize()) {
        Scrim(maxWidth = 460.dp) {
            Text(
                when {
                    won && level == MAX_LEVEL -> "You conquered the world"
                    won -> "Region secured"
                    else -> "The bugs took over"
                },
                color = if (won) C.good else C.bad, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold,
            )
            if (won) StarRow(earned)
            Text(
                if (reviewsOn) "${world.title}. Cleared in ${world.time.toInt()}s. Code reviews: $reviewsRight of $reviewsTotal right."
                else "${world.title}. Cleared in ${world.time.toInt()}s. Code reviews are off.",
                color = C.ink, fontSize = 15.sp,
            )
            if (won) Text(if (reviewsOn) "Stars: win, half the reviews right, finish under 150s." else "Stars: win, finish under 150s.", color = C.muted, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton("Menu", Modifier.weight(1f), C.line, onClick = onExit)
                when {
                    won && level < MAX_LEVEL -> ActionButton("Next level", Modifier.weight(1f), onClick = onNext)
                    won -> ActionButton("Play again", Modifier.weight(1f), onClick = onRetry)
                    else -> ActionButton("Try again", Modifier.weight(1f), onClick = onRetry)
                }
            }
        }
        if (won) Confetti()
    }
}

@Composable
private fun StarRow(count: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(3) { i ->
            val pop = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(250L + i * 220L)
                pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 380f))
            }
            Text(
                "★",
                Modifier.graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                },
                color = if (i < count) C.gold else C.line, fontSize = 40.sp,
            )
        }
    }
}

private class Piece(val x: Float, val speed: Float, val drift: Float, val spin: Float, val color: Color, val delay: Float)

@Composable
fun Confetti() {
    val pieces = remember {
        val palette = listOf(C.player, C.gold, C.good) + C.enemies
        List(90) { Piece(Random.nextFloat(), 0.25f + Random.nextFloat() * 0.35f, Random.nextFloat() * 2f - 1f, Random.nextFloat() * 720f - 360f, palette.random(), Random.nextFloat() * 0.8f) }
    }
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (t < 6f) t = (withFrameNanos { it } - start) / 1e9f
    }
    Canvas(Modifier.fillMaxSize()) {
        pieces.forEach { p ->
            val age = t - p.delay
            if (age < 0f) return@forEach
            val y = -20f + age * p.speed * size.height
            if (y > size.height + 20f) return@forEach
            val x = p.x * size.width + kotlin.math.sin(age * 3f + p.drift * 5f) * 30f * p.drift
            rotate(age * p.spin, Offset(x, y)) {
                drawRect(p.color, Offset(x - 6f, y - 3f), Size(12f, 6f))
            }
        }
    }
}
