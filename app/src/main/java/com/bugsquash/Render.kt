package com.bugsquash

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

const val TERRITORY_REACH = 190f
const val TERRITORY_GROW_SECONDS = 0.9f

class Viewport(val scale: Float, val ox: Float, val oy: Float) {
    fun toScreen(x: Float, y: Float) = Offset(ox + x * scale, oy + y * scale)
    fun toField(o: Offset) = Offset((o.x - ox) / scale, (o.y - oy) / scale)

    companion object {
        fun fit(bounds: Rect, w: Float, h: Float): Viewport {
            val s = min(w / bounds.width, h / bounds.height)
            return Viewport(s, (w - bounds.width * s) / 2 - bounds.left * s, (h - bounds.height * s) / 2 - bounds.top * s)
        }
    }
}

val WORLD_BOUNDS = Rect(0f, 0f, FIELD_W, FIELD_H)

fun battleBounds(world: World): Rect {
    val pad = 95f
    var left = world.nodes.minOf { it.x } - pad
    var right = world.nodes.maxOf { it.x } + pad
    var top = world.nodes.minOf { it.y } - pad
    var bottom = world.nodes.maxOf { it.y } + pad
    if (right - left < 720f) ((left + right) / 2).let { left = it - 360f; right = it + 360f }
    if (bottom - top < 330f) ((top + bottom) / 2).let { top = it - 165f; bottom = it + 165f }
    return Rect(left, top, right, bottom)
}

fun countriesPath(): Path = Path().apply {
    COUNTRIES.forEach { c ->
        moveTo(c.ring[0], c.ring[1])
        for (i in 2 until c.ring.size step 2) lineTo(c.ring[i], c.ring[i + 1])
        close()
    }
}

data class Influence(val x: Float, val y: Float, val color: Color, val reach: Float = TERRITORY_REACH)

fun World.influence(capturedAt: Map<Int, Float> = emptyMap(), now: Float = 0f): List<Influence> =
    nodes.filter { it.owner != NEUTRAL }.map { n ->
        val grow = capturedAt[n.id]?.let { ((now - it) / TERRITORY_GROW_SECONDS).coerceIn(0f, 1f) } ?: 1f
        val eased = 1f - (1f - grow) * (1f - grow) * (1f - grow)
        Influence(n.x, n.y, ownerColor(n.owner), TERRITORY_REACH * (0.25f + 0.75f * eased))
    }

fun DrawScope.drawOcean(vp: Viewport) {
    drawRect(Brush.verticalGradient(listOf(C.oceanTop, C.oceanBottom)))
    val stroke = max(1f, vp.scale)
    var lon = -180f
    while (lon <= 180f) {
        val x = vp.toScreen(projectX(lon), 0f).x
        drawLine(C.grid, Offset(x, 0f), Offset(x, size.height), stroke)
        lon += 30f
    }
    var lat = 60f
    while (lat >= -40f) {
        val y = vp.toScreen(0f, projectY(lat)).y
        drawLine(C.grid, Offset(0f, y), Offset(size.width, y), stroke)
        lat -= 30f
    }
}

fun DrawScope.drawMap(vp: Viewport, land: Path, influence: List<Influence>) {
    drawOcean(vp)
    withTransform({
        translate(vp.ox, vp.oy)
        scale(vp.scale, vp.scale, Offset.Zero)
    }) {
        drawPath(land, C.land)
        clipPath(land) {
            influence.forEach { (x, y, color, reach) ->
                val c = Offset(x, y)
                drawCircle(
                    Brush.radialGradient(listOf(color.copy(alpha = 0.7f), color.copy(alpha = 0.35f), Color.Transparent), c, reach),
                    reach, c,
                )
            }
        }
        drawPath(land, C.border, style = Stroke(1.3f / vp.scale))
    }
}

fun DrawScope.label(
    measurer: TextMeasurer,
    text: String,
    center: Offset,
    size: TextUnit,
    color: Color,
    bold: Boolean = true,
    shadow: Boolean = false,
) {
    val style = TextStyle(color = color, fontSize = size, fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Medium, textAlign = TextAlign.Center)
    val layout = measurer.measure(text, style)
    val topLeft = center - Offset(layout.size.width / 2f, layout.size.height / 2f)
    if (shadow) drawText(measurer, text, topLeft + Offset(0f, 2f), style.copy(color = Color.Black.copy(alpha = 0.45f)))
    drawText(layout, topLeft = topLeft)
}

private fun easeOutBack(x: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val t = x - 1f
    return 1f + c3 * t * t * t + c1 * t * t
}

data class NodeLook(
    val selected: Boolean = false,
    val hovered: Boolean = false,
    val captureAge: Float? = null,
    val capturedFrom: Int? = null,
    val hitAge: Float? = null,
    val joinAge: Float? = null,
    val boosted: Boolean = false,
)

private const val HIT_SECONDS = 0.28f
private const val JOIN_SECONDS = 0.35f
private const val CAPTURE_SECONDS = 0.55f
private const val PIPS = 12
private const val SWARM_SPREAD = 26f

private fun fade(age: Float?, span: Float): Float = age?.takeIf { it in 0f..span }?.let { 1f - it / span } ?: 0f

private fun hexPath(center: Offset, r: Float, squash: Float = 1f): Path = Path().apply {
    for (i in 0 until 6) {
        val a = (PI / 3 * i - PI / 2).toFloat()
        val x = center.x + cos(a) * r
        val y = center.y + sin(a) * r * squash
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

fun DrawScope.drawNode(n: Node, vp: Viewport, measurer: TextMeasurer, t: Float, look: NodeLook, showName: Boolean = true) {
    val intro = easeOutBack(((t - n.id * 0.05f) / 0.55f).coerceIn(0f, 1f))
    if (intro <= 0f) return
    val hit = fade(look.hitAge, HIT_SECONDS)
    val join = fade(look.joinAge, JOIN_SECONDS)
    val capture = fade(look.captureAge, CAPTURE_SECONDS)
    val owned = n.owner != NEUTRAL
    val s = vp.scale

    val shake = Offset(sin((look.hitAge ?: 0f) * 70f) * 5f * s * hit, 0f)
    val lift = if (owned) sin(t * 2.2f + n.id) * 1.5f * s else 0f
    val at = vp.toScreen(n.x, n.y) + shake - Offset(0f, lift + 10f * s * capture)
    val pop = 1f + 0.35f * capture * capture + 0.07f * join - 0.05f * hit
    val r = n.radius * 0.95f * s * intro * pop
    val depth = r * 0.24f

    val target = ownerColor(n.owner)
    val color = look.capturedFrom?.takeIf { capture > 0f }?.let { lerp(target, ownerColor(it), capture) } ?: target
    val base = if (owned) color else lerp(color, C.oceanBottom, 0.25f)

    drawOval(Color.Black.copy(alpha = 0.38f), at + Offset(-r * 1.05f, r * 0.55f + lift), Size(r * 2.1f, r * 0.75f))
    if (owned) {
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.34f + 0.3f * join), Color.Transparent), at, r * 2.5f), r * 2.5f, at)
        val phase = ((t * 0.55f * n.rate + n.id * 0.37f) % 1f)
        drawPath(hexPath(at, r * (1.05f + phase * 0.7f), 0.92f), color.copy(alpha = 0.4f * (1f - phase)), style = Stroke(2.2f * s))
    }

    if (look.selected) {
        drawPath(
            hexPath(at, r + 10f * s, 0.92f), Color.White.copy(alpha = 0.8f + 0.2f * sin(t * 7f)),
            style = Stroke(3f * s, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f * s, 8f * s), phase = t * 50f)),
        )
    }
    if (look.hovered) {
        drawPath(hexPath(at, (r + 13f * s) * (1f + 0.06f * sin(t * 10f)), 0.92f), Color.White, style = Stroke(4f * s))
    }
    if (look.boosted) {
        drawPath(
            hexPath(at, r + 6f * s, 0.92f), C.good,
            style = Stroke(3f * s, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f * s, 7f * s), phase = -t * 60f)),
        )
    }

    drawPath(hexPath(at + Offset(0f, depth), r, 0.92f), lerp(base, Color.Black, 0.5f))
    val top = hexPath(at, r, 0.92f)
    drawPath(top, Brush.verticalGradient(listOf(lerp(base, Color.White, 0.38f), base, lerp(base, Color.Black, 0.18f)), at.y - r, at.y + r))
    drawPath(hexPath(at, r * 0.8f, 0.92f), Color.White.copy(alpha = if (owned) 0.22f else 0.15f), style = Stroke(1.6f * s))
    drawSkyline(at, r, Color.Black.copy(alpha = 0.16f))
    if (hit > 0f) drawPath(top, Color.White.copy(alpha = 0.5f * hit))
    if (!owned) {
        drawPath(top, Color.White.copy(alpha = 0.4f), style = Stroke(2f * s, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f * s, 6f * s), phase = t * 8f)))
    } else if (n.big) {
        drawPath(top, C.gold.copy(alpha = 0.85f), style = Stroke(2.4f * s))
    }

    if (owned) {
        val filled = ((n.units / n.capacity) * PIPS).toInt().coerceIn(0, PIPS)
        for (i in 0 until PIPS) {
            val a = (2 * PI * i / PIPS - PI / 2).toFloat()
            val p = at + Offset(cos(a) * (r + 7f * s), sin(a) * (r + 7f * s) * 0.92f)
            val on = i < filled
            drawCircle(if (on) Color.White else Color.Black.copy(alpha = 0.35f), (if (on) 2.4f else 1.8f) * max(0.8f, s), p)
        }
    }
    if (n.big) drawCrown(at - Offset(0f, r * 0.92f + 9f * s + sin(t * 3f + n.id) * 1.5f * s), 9f * max(0.85f, s))

    val bump = 1f + 0.3f * maxOf(hit, join) + 0.4f * capture
    label(measurer, n.units.toInt().toString(), at, ((if (n.big) 18 else 16) * bump).sp, Color.White, shadow = true)
    if (showName) nameTag(measurer, n.name, at + Offset(0f, r + depth + 16f * max(1f, s)))
}

private fun DrawScope.drawSkyline(at: Offset, r: Float, color: Color) {
    val w = r * 0.16f
    val ground = at.y + r * 0.52f
    listOf(-2.4f to 0.45f, -1.2f to 0.75f, 0f to 0.95f, 1.2f to 0.6f, 2.4f to 0.4f).forEach { (dx, h) ->
        drawRect(color, Offset(at.x + dx * w - w / 2, ground - h * r), Size(w * 0.9f, h * r))
    }
}

private fun DrawScope.drawCrown(center: Offset, r: Float) {
    val crown = Path().apply {
        moveTo(center.x - r, center.y + r * 0.45f)
        lineTo(center.x - r, center.y - r * 0.35f)
        lineTo(center.x - r * 0.5f, center.y + r * 0.05f)
        lineTo(center.x, center.y - r * 0.6f)
        lineTo(center.x + r * 0.5f, center.y + r * 0.05f)
        lineTo(center.x + r, center.y - r * 0.35f)
        lineTo(center.x + r, center.y + r * 0.45f)
        close()
    }
    drawPath(crown, Color.Black.copy(alpha = 0.35f), style = Stroke(r * 0.5f))
    drawPath(crown, C.gold)
}

private fun DrawScope.nameTag(measurer: TextMeasurer, name: String, center: Offset) {
    val layout = measurer.measure(name, TextStyle(color = C.ink, fontSize = 10.sp, fontWeight = FontWeight.Bold))
    val pad = Offset(7f, 3f)
    val size = Size(layout.size.width + pad.x * 2, layout.size.height + pad.y * 2)
    val topLeft = center - Offset(size.width / 2, size.height / 2)
    drawRoundRect(Color.Black.copy(alpha = 0.5f), topLeft, size, CornerRadius(size.height / 2))
    drawText(layout, topLeft = topLeft + pad)
}

fun DrawScope.drawSquad(s: Squad, vp: Viewport, measurer: TextMeasurer, t: Float) {
    val color = ownerColor(s.owner)
    val dx = (s.to.x - s.from.x) / s.length
    val dy = (s.to.y - s.from.y) / s.length
    val start = vp.toScreen(s.from.x + dx * s.from.radius, s.from.y + dy * s.from.radius)
    val end = vp.toScreen(s.to.x - dx * s.to.radius, s.to.y - dy * s.to.radius)
    drawLine(
        color.copy(alpha = 0.14f), start, end, 2f * max(1f, vp.scale), StrokeCap.Round,
        PathEffect.dashPathEffect(floatArrayOf(6f, 10f), phase = -t * 40f),
    )
    val r = max(3.2f, 4.4f * vp.scale)
    val heading = atan2(dy, dx) * 180f / PI.toFloat()
    var front: Offset? = null
    for (dot in s.landed until s.count) {
        val p = s.progressOf(dot)
        if (p <= 0f) break
        if (p >= 1f || !s.alive(dot)) continue
        val lane = ((dot * 0.6180339f) % 1f) * 2f - 1f
        val swell = sin(PI.toFloat() * p)
        val side = lane * SWARM_SPREAD * swell + sin(t * 8f + dot * 1.7f) * 2.5f
        val drift = cos(t * 6f + dot) * 3f * swell
        val fx = s.from.x + (s.to.x - s.from.x) * p - dy * side + dx * drift
        val fy = s.from.y + (s.to.y - s.from.y) * p + dx * side + dy * drift
        val at = vp.toScreen(fx, fy)
        val edge = (minOf(p, 1f - p) * 10f).coerceIn(0.4f, 1f)
        val size = r * edge * (0.85f + 0.3f * ((dot * 0.37f) % 1f))
        drawCircle(color.copy(alpha = 0.1f), size * 2.2f, at)
        drawBug(at, size * 1.7f, heading + sin(t * 8f + dot * 1.7f) * 14f, color, t * 22f + dot)
        if (front == null) front = at
    }
    front?.let {
        val offset = Offset(dy * 30f * max(1f, vp.scale), -dx * 30f * max(1f, vp.scale))
        badge(measurer, s.remaining.toString(), it + offset, color)
    }
}

private fun DrawScope.drawBug(at: Offset, size: Float, degrees: Float, color: Color, stride: Float) {
    val light = lerp(color, Color.White, 0.5f)
    val shell = lerp(color, Color.Black, 0.4f)
    withTransform({
        translate(at.x, at.y)
        rotate(degrees, Offset.Zero)
        scale(size, size, Offset.Zero)
    }) {
        for (i in -1..1) {
            val swing = sin(stride + i * 2.1f) * 0.28f
            val x = i * 0.42f - 0.2f
            drawLine(light, Offset(x, -0.5f), Offset(x + i * 0.3f + swing, -1.25f), 0.2f, StrokeCap.Round)
            drawLine(light, Offset(x, 0.5f), Offset(x + i * 0.3f - swing, 1.25f), 0.2f, StrokeCap.Round)
        }
        drawLine(light, Offset(1.1f, -0.15f), Offset(1.65f, -0.6f), 0.13f, StrokeCap.Round)
        drawLine(light, Offset(1.1f, 0.15f), Offset(1.65f, 0.6f), 0.13f, StrokeCap.Round)
        drawOval(shell, Offset(-1.2f, -0.56f), Size(1.75f, 1.24f))
        drawOval(color, Offset(-1.2f, -0.66f), Size(1.75f, 1.24f))
        drawLine(shell, Offset(-1.1f, -0.04f), Offset(0.45f, -0.04f), 0.1f)
        drawCircle(lerp(color, Color.Black, 0.28f), 0.4f, Offset(0.8f, 0f))
    }
}

private fun DrawScope.badge(measurer: TextMeasurer, text: String, center: Offset, color: Color) {
    val layout = measurer.measure(text, TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold))
    val w = max(layout.size.width + 12f, layout.size.height + 4f)
    val size = Size(w, layout.size.height + 4f)
    val topLeft = center - Offset(size.width / 2, size.height / 2)
    drawRoundRect(lerp(color, Color.Black, 0.35f), topLeft, size, CornerRadius(size.height / 2))
    drawText(layout, topLeft = center - Offset(layout.size.width / 2f, layout.size.height / 2f))
}

fun DrawScope.drawDragArrow(from: Offset, to: Offset, t: Float, color: Color, width: Float) {
    drawLine(color.copy(alpha = 0.22f), from, to, width * 2.6f, StrokeCap.Round)
    drawLine(color, from, to, width, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(width * 4f, width * 3f), phase = -t * 90f))
    val angle = atan2(to.y - from.y, to.x - from.x) * 180f / PI.toFloat()
    rotate(angle, to) {
        val head = Path().apply {
            moveTo(to.x + width * 3.5f, to.y)
            lineTo(to.x - width * 2.5f, to.y - width * 3f)
            lineTo(to.x - width * 2.5f, to.y + width * 3f)
            close()
        }
        drawPath(head, color)
    }
}

enum class FxKind { Burst, Ripple, Spark, Float }

class Fx(val kind: FxKind, val x: Float, val y: Float, val color: Color, val start: Float, val size: Float = 40f, val text: String = "") {
    val life: Float get() = when (kind) {
        FxKind.Burst -> 0.8f
        FxKind.Ripple -> 0.4f
        FxKind.Spark -> 0.35f
        FxKind.Float -> 1.4f
    }
}

fun DrawScope.drawFx(fx: Fx, vp: Viewport, measurer: TextMeasurer, t: Float) {
    val age = ((t - fx.start) / fx.life).coerceIn(0f, 1f)
    val at = vp.toScreen(fx.x, fx.y)
    val r = fx.size * vp.scale
    when (fx.kind) {
        FxKind.Burst -> {
            drawCircle(fx.color.copy(alpha = 0.8f * (1f - age)), r * (1f + age * 1.8f), at, style = Stroke(6f * vp.scale * (1f - age) + 1f))
            drawCircle(Color.White.copy(alpha = 0.5f * (1f - age) * (1f - age)), r * (0.6f + age), at)
            for (i in 0 until 12) {
                val a = i * PI.toFloat() / 6f + fx.start
                val d = r * (0.9f + age * 2.4f)
                drawCircle(fx.color.copy(alpha = 1f - age), max(2f, 5f * vp.scale * (1f - age)), at + Offset(cos(a) * d, sin(a) * d))
            }
        }
        FxKind.Ripple -> drawCircle(fx.color.copy(alpha = 0.7f * (1f - age)), r * (1f + age * 0.6f), at, style = Stroke(4f * vp.scale))
        FxKind.Spark -> for (i in 0 until 5) {
            val a = fx.start * 37f + i * 1.256f
            val d = r * (0.95f + age * 0.9f)
            drawCircle(fx.color.copy(alpha = 1f - age), max(1.5f, 3f * vp.scale * (1f - age)), at + Offset(cos(a) * d, sin(a) * d))
        }
        FxKind.Float -> label(
            measurer, fx.text, at - Offset(0f, (r + 30f * age * 3f) * max(1f, vp.scale) * 0.6f), 14.sp,
            fx.color.copy(alpha = 1f - age * age), shadow = true,
        )
    }
}
