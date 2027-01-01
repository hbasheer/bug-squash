package com.bugsquash

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TileMode
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import kotlin.math.cos
import kotlin.math.sin

@Composable
private fun DemoBackdrop() {
    var seed by remember { mutableIntStateOf(1) }
    var demo by remember { mutableStateOf(World.demo(seed)) }
    var frame by remember { mutableIntStateOf(0) }
    var ownership by remember { mutableIntStateOf(0) }
    val land = remember { countriesPath() }
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            demo.step(((now - last) / 1e9f).coerceAtMost(0.05f))
            if (demo.drainEvents().any { it.kind == Landing.Captured }) ownership++
            demo.drainClashes()
            last = now
            frame++
            if (demo.time > 75f || demo.aiOwners.count(demo::alive) <= 1) {
                demo = World.demo(++seed)
                ownership++
            }
        }
    }
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val idle = NodeLook(selected = false, hovered = false, captureAge = null, boosted = false)
    Box(
        Modifier
            .fillMaxSize()
            .drawWithCache {
                ownership.let { }
                val vp = Viewport.fit(WORLD_BOUNDS, size.width, size.height)
                val influence = demo.influence()
                onDrawBehind { drawMap(vp, land, influence) }
            },
    )
    Canvas(Modifier.fillMaxSize()) {
        frame.let { }
        val vp = Viewport.fit(WORLD_BOUNDS, size.width, size.height)
        demo.squads.forEach { drawSquad(it, vp, measurer, demo.time) }
        demo.nodes.forEach { drawNode(it, vp, measurer, demo.time, idle, showName = false) }
        drawRect(Brush.verticalGradient(listOf(C.oceanBottom.copy(alpha = 0.55f), C.oceanBottom.copy(alpha = 0.35f), C.oceanBottom.copy(alpha = 0.8f))))
    }
}

@Composable
fun Menu(unlocked: Int, topics: Set<Topic>, reviewsOn: Boolean, onPlay: (Int) -> Unit, onSettings: () -> Unit, onQuit: () -> Unit) {
    var selected by remember(unlocked) { mutableIntStateOf(unlocked) }
    val idle = rememberInfiniteTransition(label = "menu")
    val glow by idle.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "glow")
    val shimmer by idle.animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), label = "cursor")
    Box(Modifier.fillMaxSize()) {
        DemoBackdrop()
        Box(
            Modifier
                .fillMaxWidth()
                .height(140.dp)
                .background(Brush.verticalGradient(listOf(C.oceanBottom.copy(alpha = 0.85f), Color.Transparent))),
        )
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                RoundButton("✕", onQuit)
                Reveal(0) { Logo(cursorOn = shimmer < 0.5f) }
                Box(Modifier.weight(1f)) {
                    Reveal(80) {
                        Column {
                            Text("A strategy game for developers", color = C.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Review your coding knowledge while you conquer the world.", color = C.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Reveal(120) { SettingsPill(topics, onSettings) }
            }
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    Reveal(160) { MissionCard(selected, unlocked, reviewsOn, onPlay = { onPlay(selected) }) }
                }
                Box(
                    Modifier
                        .weight(1.05f)
                        .fillMaxHeight(),
                ) {
                    Reveal(240) {
                        CampaignCard(unlocked, selected, glow) { n -> if (n == selected) onPlay(n) else selected = n }
                    }
                }
            }
        }
    }
}

@Composable
private fun Logo(cursorOn: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, Modifier.requiredSize(84.dp))
        }
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = C.muted)) { append("~/") }
                withStyle(SpanStyle(color = C.enemies[0])) { append("bug") }
                withStyle(SpanStyle(color = C.ink)) { append("-squash") }
                withStyle(SpanStyle(color = if (cursorOn) C.player else Color.Transparent)) { append("_") }
            },
            fontFamily = FontFamily.Monospace, fontSize = 24.sp, fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun Glass(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(C.panelHi.copy(alpha = 0.97f), C.panel.copy(alpha = 0.97f))))
            .border(1.dp, Brush.verticalGradient(listOf(C.player.copy(alpha = 0.35f), C.line.copy(alpha = 0.6f))), RoundedCornerShape(20.dp))
            .padding(16.dp),
        content = content,
    )
}

@Composable
private fun MissionCard(level: Int, unlocked: Int, reviewsOn: Boolean, onPlay: () -> Unit) {
    val spec = levelSpec(level)
    val final = level == MAX_LEVEL
    val cities = spec.cities.coerceAtMost(CITIES.size)
    val beaten = level < unlocked
    Glass {
        Text(
            when {
                final -> "// FINAL MISSION"
                isBossLevel(level) -> "// BOSS · LEVEL $level"
                beaten -> "// REPLAY · LEVEL $level"
                else -> "// NEXT MISSION · LEVEL $level"
            },
            color = C.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, fontFamily = FontFamily.Monospace,
        )
        Text(
            if (spec.wholeWorld) World.level(level).title else spec.center,
            color = C.ink, fontSize = 34.sp, fontWeight = FontWeight.Black, maxLines = 1,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
            Fact("$cities", "cities", C.player)
            Fact("${spec.rivals}", if (spec.rivals == 1) "bug army" else "bug armies", C.enemies[0])
            Difficulty(level)
        }
        MissionPreview(
            level,
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 10.dp),
        )
        Text(
            if (reviewsOn) "Drag from your blue cities to attack. Every code review you get right doubles your production."
            else "Drag from your blue cities to attack. Code reviews are off in Settings.",
            color = C.muted,
            fontSize = 12.sp,
            lineHeight = 16.sp,
        )
        Spacer(Modifier.height(8.dp))
        ActionButton(if (beaten) "Play again" else "Play level $level", Modifier.fillMaxWidth(), onClick = onPlay)
    }
}

@Composable
private fun MissionPreview(level: Int, modifier: Modifier) {
    val world = remember(level) { World.level(level) }
    val land = remember { countriesPath() }
    Canvas(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(C.oceanBottom)
            .border(1.dp, C.line, RoundedCornerShape(14.dp)),
    ) {
        val vp = Viewport.fit(battleBounds(world), size.width, size.height)
        drawMap(vp, land, world.influence())
        world.nodes.forEach { n ->
            val at = vp.toScreen(n.x, n.y)
            val r = (if (n.big) 7.dp else 5.dp).toPx()
            drawCircle(Color.Black.copy(alpha = 0.4f), r * 1.5f, at)
            drawCircle(ownerColor(n.owner), r, at)
            if (n.owner != NEUTRAL) drawCircle(Color.White.copy(alpha = 0.8f), r, at, style = Stroke(1.5.dp.toPx()))
        }
    }
}

@Composable
private fun Fact(value: String, label: String, color: Color) {
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(value, color = color, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = C.ink, fontSize = 12.sp)
    }
}

@Composable
private fun Difficulty(level: Int) {
    val filled = 1 + listOf(10, 40, 120, 300).count { level >= it }
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(C.gold.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(listOf("Easy", "Normal", "Tricky", "Hard", "Brutal")[filled - 1], color = C.ink, fontSize = 12.sp, modifier = Modifier.padding(end = 4.dp))
        repeat(5) { i ->
            Box(
                Modifier
                    .size(width = 10.dp, height = 6.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (i < filled) C.gold else C.line),
            )
        }
    }
}

@Composable
private fun ChapterProgress(cleared: Int, current: Int, onChapter: (Int) -> Unit) {
    Row(
        Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .height(12.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(MAX_LEVEL / CHAPTER_SIZE) { i ->
            val done = (cleared - i * CHAPTER_SIZE).coerceIn(0, CHAPTER_SIZE) / CHAPTER_SIZE.toFloat()
            val viewing = i == current
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { onChapter(i) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(if (viewing) 8.dp else 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (viewing) C.muted.copy(alpha = 0.45f) else C.line),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(done)
                            .fillMaxHeight()
                            .background(C.good),
                    )
                }
            }
        }
    }
}

@Composable
private fun CampaignCard(unlocked: Int, selected: Int, glow: Float, onPick: (Int) -> Unit) {
    val cleared = (unlocked - 1).coerceAtLeast(0)
    val chapters = MAX_LEVEL / CHAPTER_SIZE
    var chapter by remember { mutableIntStateOf((selected - 1) / CHAPTER_SIZE) }
    val first = chapter * CHAPTER_SIZE + 1
    Glass {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChapterArrow("‹", enabled = chapter > 0) { chapter-- }
            Column(Modifier.weight(1f)) {
                Text("CHAPTER ${chapter + 1}/$chapters", color = C.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, fontFamily = FontFamily.Monospace)
                Text("Levels $first to ${first + CHAPTER_SIZE - 1}", color = C.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.End) {
                Row {
                    Text("$cleared", color = C.good, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    Text(" / $MAX_LEVEL cleared", color = C.muted, fontSize = 12.sp)
                }
            }
            ChapterArrow("›", enabled = chapter < chapters - 1) { chapter++ }
        }
        ChapterProgress(cleared, chapter, onChapter = { chapter = it })
        AnimatedContent(
            chapter,
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(260)) { it / 3 * dir } + fadeIn(tween(260)))
                    .togetherWith(slideOutHorizontally(tween(220)) { -it / 3 * dir } + fadeOut(tween(180)))
            },
            label = "chapter",
        ) { shown ->
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
                (shown * CHAPTER_SIZE + 1..(shown + 1) * CHAPTER_SIZE).chunked(5).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        row.forEach { n -> LevelHex(n, unlocked, n == selected, glow, onPick) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChapterArrow(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, if (enabled) C.line else C.line.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (enabled) C.ink else C.muted.copy(alpha = 0.4f), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold) }
}

@Composable
private fun LevelHex(n: Int, unlocked: Int, selected: Boolean, glow: Float, onPick: (Int) -> Unit) {
    val open = n <= unlocked
    val beaten = n < unlocked
    val current = n == unlocked
    val (press, scale) = rememberPress()
    val boss = isBossLevel(n)
    val fill = when {
        current -> C.player
        beaten -> C.good
        else -> C.panel
    }
    Box(
        Modifier
            .size(width = 50.dp, height = 46.dp)
            .scaled(if (selected) scale * 1.08f else scale)
            .clickable(interactionSource = press, indication = null, enabled = open) { onPick(n) },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val hex = hexPath(size.width / 2f, size.height / 2f, size.height / 2f * 0.98f)
            if (current) drawPath(hexPath(size.width / 2f, size.height / 2f, size.height / 2f * 1.12f), C.player.copy(alpha = 0.3f * glow))
            drawPath(hex, Brush.verticalGradient(listOf(lerp(fill, Color.White, if (open) 0.18f else 0.04f), lerp(fill, Color.Black, 0.3f))))
            val edge = when {
                selected -> Color.White
                boss -> C.gold
                open -> lerp(fill, Color.White, 0.35f)
                else -> C.line
            }
            drawPath(hex, edge, style = Stroke(if (selected || boss) 2.5.dp.toPx() else 1.dp.toPx()))
        }
        Text(
            if (n == MAX_LEVEL) "★" else "$n",
            color = if (open) Color.White else C.muted.copy(alpha = 0.6f),
            fontSize = if (n >= 100) 13.sp else 15.sp, fontWeight = FontWeight.ExtraBold,
        )
        if (beaten) {
            Text(
                "✓",
                Modifier
                    .align(Alignment.TopEnd)
                    .size(15.dp)
                    .clip(CircleShape)
                    .background(C.oceanBottom),
                color = C.good, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
            )
        }
    }
}

private fun hexPath(cx: Float, cy: Float, r: Float) = Path().apply {
    for (i in 0 until 6) {
        val a = Math.toRadians(60.0 * i - 90.0)
        val x = cx + r * cos(a).toFloat()
        val y = cy + r * sin(a).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

@Composable
private fun SettingsPill(topics: Set<Topic>, onClick: () -> Unit) {
    val summary = when {
        topics.size == Topic.entries.size -> "All topics"
        topics.size <= 3 -> topics.joinToString { it.label }
        else -> "${topics.size} topics"
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(C.panel.copy(alpha = 0.85f))
            .border(1.dp, C.line, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("⚙", color = C.muted, fontSize = 15.sp)
        Text("Settings", color = C.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(summary, color = C.muted, fontSize = 12.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
    }
}
