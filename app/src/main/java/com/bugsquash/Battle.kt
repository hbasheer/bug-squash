package com.bugsquash

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private const val TAP_SLOP_PX = 40f
private const val POWER_EASE = 0.12f
private const val POWER_MIN_SHARE = 0.004f

class FxState(private val sound: SoundFx? = null) {
    val effects = mutableListOf<Fx>()
    val captures = mutableMapOf<Int, Float>()
    private val capturedFrom = mutableMapOf<Int, Int>()
    private val hits = mutableMapOf<Int, Float>()
    private val joins = mutableMapOf<Int, Float>()
    private var lastClash = -1f
    var territory by mutableIntStateOf(0)
        private set

    fun react(e: LandingEvent, now: Float, view: View) {
        val id = e.node.id
        val color = ownerColor(e.by)
        when (e.kind) {
            Landing.Captured -> {
                effects += Fx(FxKind.Burst, e.node.x, e.node.y, color, now, e.node.radius)
                captures[id] = now
                capturedFrom[id] = e.from
                territory++
                when {
                    e.by == PLAYER -> {
                        effects += Fx(FxKind.Float, e.node.x, e.node.y, C.good, now, e.node.radius, "Captured!")
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        sound?.play(Sfx.Capture)
                    }
                    e.from == PLAYER -> {
                        effects += Fx(FxKind.Float, e.node.x, e.node.y, C.bad, now, e.node.radius, "Lost!")
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        sound?.play(Sfx.Lost)
                    }
                    else -> sound?.play(Sfx.Capture, volume = 0.3f, pitch = 0.8f)
                }
            }
            Landing.Hit -> {
                if (now - (hits[id] ?: -1f) > 0.09f) effects += Fx(FxKind.Spark, e.node.x, e.node.y, color, now, e.node.radius)
                hits[id] = now
                val near = e.by == PLAYER || e.node.owner == PLAYER
                sound?.play(Sfx.Hit, volume = if (near) 0.4f else 0.15f, pitch = 0.9f + (id % 5) * 0.06f, minGapMillis = 45)
            }
            Landing.Joined -> {
                joins[id] = now
                if (e.by == PLAYER) sound?.play(Sfx.Join, volume = 0.25f, minGapMillis = 70)
            }
        }
    }

    fun clash(e: ClashEvent, now: Float) {
        if (now - lastClash > 0.06f) effects += Fx(FxKind.Spark, e.x, e.y, Color.White, now, 7f)
        lastClash = now
        val near = e.a == PLAYER || e.b == PLAYER
        sound?.play(Sfx.Hit, volume = if (near) 0.3f else 0.1f, pitch = 1.3f, minGapMillis = 60)
    }

    fun look(n: Node, now: Float, selected: Boolean = false, hovered: Boolean = false, boosted: Boolean = false) = NodeLook(
        selected = selected,
        hovered = hovered,
        captureAge = captures[n.id]?.let { now - it },
        capturedFrom = capturedFrom[n.id],
        hitAge = hits[n.id]?.let { now - it },
        joinAge = joins[n.id]?.let { now - it },
        boosted = boosted,
    )

    fun floatOver(nodes: List<Node>, text: String, color: Color, now: Float) {
        nodes.forEach { effects += Fx(FxKind.Float, it.x, it.y, color, now, it.radius, text) }
    }

    fun prune(now: Float) {
        effects.removeAll { now - it.start > it.life }
        if (captures.values.any { now - it < TERRITORY_GROW_SECONDS }) territory++
    }
}

@Composable
fun BattleField(world: World, fx: FxState, clock: Float, frame: Int, live: Boolean, onSend: (List<Node>, Node) -> Unit) {
    val clockHolder = remember { FloatArray(1) }
    clockHolder[0] = clock
    val bounds = remember(world) { battleBounds(world) }
    val land = remember { countriesPath() }
    val selection = remember(world) { mutableStateListOf<Node>() }
    var pointer by remember(world) { mutableStateOf<Offset?>(null) }
    val canAct by rememberUpdatedState(live)
    val sound = LocalSound.current
    val send by rememberUpdatedState<(List<Node>, Node) -> Unit> { from, to ->
        onSend(from, to)
        sound?.play(Sfx.Send, pitch = (1.15f - from.sumOf { (it.units / 2).toInt() } / 120f).coerceIn(0.75f, 1.15f))
    }

    LaunchedEffect(live) {
        if (!live) {
            selection.clear()
            pointer = null
        }
    }

    fun viewport(w: Float, h: Float) = Viewport.fit(bounds, w, h)

    Box(
        Modifier
            .fillMaxSize()
            .drawWithCache {
                fx.territory.let { }
                val vp = viewport(size.width, size.height)
                val influence = world.influence(fx.captures, clockHolder[0])
                onDrawBehind { drawMap(vp, land, influence) }
            },
    )

    val measurer = rememberTextMeasurer(cacheSize = 128)
    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(world) {
                detectTapGestures { o ->
                    if (!canAct) return@detectTapGestures
                    val vp = viewport(size.width.toFloat(), size.height.toFloat())
                    val f = vp.toField(o)
                    val hit = world.nodeAt(f.x, f.y, slop = TAP_SLOP_PX / vp.scale)
                    when {
                        hit != null && selection.isNotEmpty() && hit !in selection -> {
                            send(selection.toList(), hit)
                            selection.clear()
                        }
                        hit != null && hit.owner == PLAYER && hit !in selection -> {
                            selection.clear()
                            selection.add(hit)
                        }
                        else -> selection.clear()
                    }
                }
            }
            .pointerInput(world) {
                fun nodeUnder(o: Offset): Node? {
                    val vp = viewport(size.width.toFloat(), size.height.toFloat())
                    val f = vp.toField(o)
                    return world.nodeAt(f.x, f.y, slop = TAP_SLOP_PX / vp.scale)
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val start = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                        ?: return@awaitEachGesture
                    selection.clear()
                    if (!canAct) return@awaitEachGesture
                    // detectDragGestures only reports where the finger crossed touch slop, which on a quick
                    // swipe is often already outside a small city, so the city comes from the touch-down point.
                    nodeUnder(down.position)?.takeIf { it.owner == PLAYER }?.let(selection::add)
                    pointer = start.position
                    val released = drag(start.id) { change ->
                        if (!canAct || selection.isEmpty()) return@drag
                        change.consume()
                        pointer = change.position
                        nodeUnder(change.position)?.takeIf { it.owner == PLAYER && it !in selection }?.let(selection::add)
                    }
                    if (released) {
                        val target = pointer?.let(::nodeUnder)
                        val from = selection.filter { it !== target }
                        if (canAct && target != null && from.isNotEmpty()) send(from, target)
                    }
                    selection.clear()
                    pointer = null
                }
            },
    ) {
        frame.let { }
        val vp = viewport(size.width, size.height)
        val hover = pointer?.takeIf { selection.isNotEmpty() }?.let { p ->
            vp.toField(p).let { world.nodeAt(it.x, it.y, slop = TAP_SLOP_PX / vp.scale) }
        }
        pointer?.let { p ->
            val end = hover?.let { vp.toScreen(it.x, it.y) } ?: p
            selection.filter { it !== hover }.forEach { n ->
                drawDragArrow(vp.toScreen(n.x, n.y), end, clock, C.player, 4.dp.toPx())
            }
        }
        world.squads.forEach { drawSquad(it, vp, measurer, clock) }
        val boosted = world.boostLeft(PLAYER) > 0f
        world.nodes.forEach { n ->
            drawNode(n, vp, measurer, clock, fx.look(n, clock, n in selection, n === hover, boosted && n.owner == PLAYER))
        }
        fx.effects.forEach { drawFx(it, vp, measurer, clock) }
    }
}

@Composable
fun Battle(
    level: Int,
    reviewsOn: Boolean,
    puzzles: List<Puzzle>,
    seen: List<String>,
    onSeen: (Puzzle) -> Unit,
    onWin: () -> Unit,
    onNext: () -> Unit,
    onRetry: () -> Unit,
    onExit: () -> Unit,
) {
    val world = remember { World.level(level) }
    val deck = remember { ReviewDeck(puzzles, seen = seen, onDraw = onSeen) }
    val sound = LocalSound.current
    val fx = remember { FxState(sound) }
    val view = LocalView.current

    var frame by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    var review by remember { mutableStateOf<Puzzle?>(null) }
    var picked by remember { mutableStateOf<Set<Int>?>(null) }
    val schedule = remember { ReviewSchedule(reviewsOn) }
    var outcome by remember { mutableStateOf(Outcome.Playing) }
    var reviewsRight by remember { mutableIntStateOf(0) }
    var reviewsTotal by remember { mutableIntStateOf(0) }
    val tips = LocalTips.current
    var tipsWatched by remember { mutableIntStateOf(0) }

    val running = !paused && review == null && outcome == Outcome.Playing

    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            world.step(((now - last) / 1e9f).coerceAtMost(0.05f))
            last = now
            world.drainEvents().forEach { fx.react(it, world.time, view) }
            world.drainClashes().forEach { fx.clash(it, world.time) }
            fx.prune(world.time)
            frame++
            if (world.outcome != Outcome.Playing) {
                outcome = world.outcome
                if (outcome == Outcome.Won) onWin()
                break
            }
            if (schedule.isDue(world.time)) {
                picked = null
                review = deck.draw()
                sound?.play(Sfx.Review)
                break
            }
        }
    }

    fun answer(choice: Set<Int>) {
        val puzzle = review ?: return
        if (picked != null) return
        picked = choice
        reviewsTotal++
        val ok = puzzle.isCorrect(choice)
        if (ok) {
            reviewsRight++
            world.boost(PLAYER, 2f)
            fx.floatOver(world.nodes.filter { it.owner == PLAYER }, "2x", C.good, world.time)
        } else {
            world.aiOwners.forEach { world.boost(it, 1.5f) }
        }
        view.performHapticFeedback(if (ok) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.REJECT)
        sound?.play(if (ok) Sfx.Correct else Sfx.Wrong)
    }

    Box(Modifier.fillMaxSize()) {
        BattleField(world, fx, world.time, frame, running) { from, to -> from.forEach { world.send(it, to) } }

        Hud(
            eyebrow = if (level == MAX_LEVEL) "FINAL" else "LEVEL $level",
            title = world.title,
            world = world,
            frame = frame,
            boost = world.boostLeft(PLAYER),
            boostLabel = "x${world.multiplier(PLAYER).label()}",
            rivalBoost = world.aiOwners.maxOfOrNull(world::boostLeft) ?: 0f,
            rivalBoostLabel = "Bugs fast",
            secondsToReview = schedule.secondsLeft(world.time),
            onPause = { paused = true },
            onExit = onExit,
        )

        AnimatedVisibility(paused, enter = fadeIn(), exit = fadeOut()) {
            PausePanel(onResume = { paused = false }, onExit = onExit)
        }

        review?.let { puzzle ->
            ReviewPanel(
                puzzle, picked, ::answer,
                wrongHint = "Wrong or too slow: the bugs speed up.",
                tips = tips?.takeIf { tipsWatched < it.config.perBattle },
                onTipReward = {
                    val multiplier = tips?.config?.multiplier ?: 1f
                    tipsWatched++
                    world.boost(PLAYER, multiplier)
                    fx.floatOver(world.nodes.filter { it.owner == PLAYER }, "x${multiplier.label()}", C.gold, world.time)
                },
            ) {
                schedule.restart(world.time)
                review = null
            }
        }

        if (outcome != Outcome.Playing) {
            ResultPanel(level, outcome, world, reviewsOn, reviewsRight, reviewsTotal, onNext, onRetry, onExit)
        }
    }
}

@Composable
fun Hud(
    eyebrow: String,
    title: String,
    world: World,
    frame: Int,
    boost: Float,
    boostLabel: String = "2x",
    rivalBoost: Float,
    rivalBoostLabel: String,
    secondsToReview: Float?,
    onPause: (() -> Unit)?,
    onExit: () -> Unit,
) {
    frame.let { }
    Row(
        Modifier
            .fillMaxWidth()
            .safeDrawingPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundButton("‹", onExit)
        Column {
            Text(eyebrow, color = C.player, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
            Text(title, color = C.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        PowerBar(
            world,
            Modifier
                .weight(1f)
                .widthIn(max = 420.dp)
                .height(18.dp),
        )
        AnimatedVisibility(boost > 0f, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
            Chip("${boostLabel}  ${boost.toInt() + 1}s", C.good)
        }
        AnimatedVisibility(rivalBoost > 0f, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
            Chip("$rivalBoostLabel  ${rivalBoost.toInt() + 1}s", C.bad)
        }
        secondsToReview?.let { ReviewTimer(it) }
        onPause?.let { RoundButton("II", it) }
    }
}

@Composable
private fun PowerBar(world: World, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val shown = remember { mutableMapOf<Int, Float>() }
    val labelStyle = TextStyle(color = C.oceanBottom, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp)
    Canvas(modifier) {
        val owners = world.rivals.sortedBy { if (it == PLAYER) 0 else it }
        val strength = owners.associateWith { o ->
            world.nodes.filter { it.owner == o }.sumOf { it.units.toDouble() }.toFloat() +
                world.squads.filter { it.owner == o }.sumOf { it.remaining }
        }
        val sum = strength.values.sum().coerceAtLeast(1f)
        owners.forEach { o ->
            val target = strength.getValue(o) / sum
            shown[o] = shown[o]?.let { it + (target - it) * POWER_EASE } ?: target
        }
        val live = owners.filter { shown.getValue(it) > POWER_MIN_SHARE }
        val gap = 2.dp.toPx()
        val usable = size.width - gap * (live.size - 1).coerceAtLeast(0)
        val shownSum = live.sumOf { shown.getValue(it).toDouble() }.toFloat().coerceAtLeast(0.0001f)
        val track = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(size.height / 2))) }
        clipPath(track) {
            drawRect(C.panel.copy(alpha = 0.9f))
            var x = 0f
            live.forEach { o ->
                val share = shown.getValue(o) / shownSum
                val w = usable * share
                drawRect(ownerColor(o), Offset(x, 0f), Size(w, size.height))
                val text = "${(strength.getValue(o) / sum * 100).roundToInt()}%".let { if (o == PLAYER) "YOU $it" else it }
                val layout = measurer.measure(text, labelStyle)
                if (layout.size.width + 8.dp.toPx() < w) {
                    drawText(layout, topLeft = Offset(x + (w - layout.size.width) / 2, (size.height - layout.size.height) / 2))
                }
                x += w + gap
            }
        }
        val notch = 3.dp.toPx()
        val mid = size.width / 2
        drawLine(C.ink.copy(alpha = 0.7f), Offset(mid, -notch - 1.dp.toPx()), Offset(mid, -1.dp.toPx()), 1.5.dp.toPx(), StrokeCap.Round)
        drawLine(C.ink.copy(alpha = 0.7f), Offset(mid, size.height + 1.dp.toPx()), Offset(mid, size.height + notch + 1.dp.toPx()), 1.5.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
private fun ReviewTimer(seconds: Float) {
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 4.dp.toPx()
            val inset = stroke / 2
            drawCircle(Color.Black.copy(alpha = 0.4f))
            drawArc(
                if (seconds < 4f) C.gold else C.player, -90f, 360f * (seconds / REVIEW_INTERVAL_SECONDS).coerceIn(0f, 1f), false,
                topLeft = Offset(inset, inset), size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Text("${seconds.toInt() + 1}", color = C.ink, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
fun RoundButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(C.panel.copy(alpha = 0.85f))
            .border(1.dp, C.line, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = C.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun Chip(text: String, color: Color) {
    Text(
        text,
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.25f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        color = color, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
    )
}
