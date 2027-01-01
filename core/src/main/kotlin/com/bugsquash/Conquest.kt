package com.bugsquash

import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.random.Random

const val NEUTRAL = 0
const val PLAYER = 1
const val FIELD_W = 1600f
const val FIELD_H = 720f
const val SQUAD_SPEED = 120f
const val DOT_SPACING = 9f
const val CLASH_RANGE = 12f
private const val MAX_STRIDE = 2.5f
const val BOOST_SECONDS = 10f
const val MAX_LEVEL = 500
const val CHAPTER_SIZE = 20
const val AI_MIN_UNITS = 8f
const val AI_GRACE_SECONDS = 6f

data class LevelSpec(val center: String, val cities: Int, val rivals: Int, val aiThink: Float, val enemyBonus: Float = 0f) {
    val wholeWorld: Boolean get() = cities >= CITIES.size
}

val LEVELS = listOf(
    LevelSpec("London", 7, 1, 4.2f),
    LevelSpec("New York", 9, 1, 4.0f),
    LevelSpec("Dubai", 11, 2, 3.8f),
    LevelSpec("Tokyo", 13, 2, 3.6f),
    LevelSpec("São Paulo", 13, 2, 3.4f),
    LevelSpec("Cairo", 15, 2, 3.2f),
    LevelSpec("Beijing", 15, 3, 3.0f),
    LevelSpec("Mexico City", 17, 3, 2.8f),
    LevelSpec("Singapore", 17, 3, 2.7f),
    LevelSpec("Nairobi", 19, 3, 2.6f),
    LevelSpec("Lisbon", 19, 3, 2.5f),
    LevelSpec("Los Angeles", 21, 3, 2.4f),
    LevelSpec("Manila", 21, 3, 2.3f),
    LevelSpec("Kinshasa", 23, 3, 2.2f),
    LevelSpec("Moscow", 23, 4, 2.1f),
    LevelSpec("Miami", 25, 4, 2.0f),
    LevelSpec("Sydney", 25, 4, 2.0f),
    LevelSpec("Mumbai", 27, 4, 1.9f),
    LevelSpec("Auckland", 27, 4, 1.8f),
)

fun isBossLevel(level: Int) = level == MAX_LEVEL || (level > LEVELS.size && level % 10 == 0)

fun levelSpec(level: Int): LevelSpec {
    val n = level.coerceIn(1, MAX_LEVEL)
    if (n <= LEVELS.size) return LEVELS[n - 1]
    val progress = (n - LEVELS.size).toFloat() / (MAX_LEVEL - LEVELS.size)
    val think = 1.8f - 0.7f * progress
    val bonus = 40f * progress
    if (isBossLevel(n)) return LevelSpec("Cairo", CITIES.size, 4, think - 0.1f, bonus)
    return LevelSpec(
        center = CITIES[(n * 11) % CITIES.size].name,
        cities = 13 + (n * 7) % 15,
        rivals = minOf(4, 2 + n % 3 + if (progress > 0.5f) 1 else 0),
        aiThink = think,
        enemyBonus = bonus,
    )
}

class Node(
    val id: Int,
    val x: Float,
    val y: Float,
    val big: Boolean,
    var owner: Int,
    var units: Float,
    val name: String = "",
) {
    val radius: Float get() = if (big) 40f else 32f
    val capacity: Float get() = if (big) 80f else 45f
    val rate: Float get() = if (big) 1.6f else 1f
}

class Squad(val owner: Int, val from: Node, val to: Node, val count: Int) {
    var travelled = 0f
    var landed = 0
    val fallen = mutableSetOf<Int>()
    val length = hypot(to.x - from.x, to.y - from.y).coerceAtLeast(1f)
    val remaining: Int get() = (landed until count).count { it !in fallen }
    val done: Boolean get() = remaining == 0
    val arrivedDots: Int get() = if (travelled < length) 0 else (((travelled - length) / DOT_SPACING).toInt() + 1).coerceAtMost(count)

    fun progressOf(dot: Int): Float = (travelled - dot * DOT_SPACING) / length

    fun alive(dot: Int) = dot !in fallen

    fun flying(): List<Int> = (landed until count).filter { alive(it) && progressOf(it) in 0f..1f }

    fun xAt(dot: Int) = from.x + (to.x - from.x) * progressOf(dot)

    fun yAt(dot: Int) = from.y + (to.y - from.y) * progressOf(dot)

    fun crosses(other: Squad): Boolean =
        minOf(from.x, to.x) - CLASH_RANGE <= maxOf(other.from.x, other.to.x) &&
            minOf(other.from.x, other.to.x) - CLASH_RANGE <= maxOf(from.x, to.x) &&
            minOf(from.y, to.y) - CLASH_RANGE <= maxOf(other.from.y, other.to.y) &&
            minOf(other.from.y, other.to.y) - CLASH_RANGE <= maxOf(from.y, to.y)
}

enum class Outcome { Playing, Won, Lost }

enum class Landing { Joined, Hit, Captured }

data class LandingEvent(val node: Node, val by: Int, val kind: Landing, val from: Int = by)

data class ClashEvent(val x: Float, val y: Float, val a: Int, val b: Int)

private data class Boost(val until: Float, val multiplier: Float)

class World(
    val nodes: List<Node>,
    private val aiInterval: Float = Float.MAX_VALUE,
    val title: String = "",
    aiGrace: Float = 0f,
) {
    val squads = mutableListOf<Squad>()
    private val events = mutableListOf<LandingEvent>()
    private val clashes = mutableListOf<ClashEvent>()
    var time = 0f
        private set
    private val boosts = mutableMapOf<Int, Boost>()
    private var nextAi = aiGrace + aiInterval
    val rivals: List<Int> = nodes.map { it.owner }.filter { it != NEUTRAL }.distinct().sorted()
    val aiOwners: List<Int> = rivals.filter { it != PLAYER }

    fun survivors(): List<Int> = rivals.filter(::alive)

    val outcome: Outcome
        get() = when {
            !alive(PLAYER) -> Outcome.Lost
            aiOwners.none(::alive) -> Outcome.Won
            else -> Outcome.Playing
        }

    fun alive(owner: Int) = nodes.any { it.owner == owner } || squads.any { it.owner == owner }

    fun boost(owner: Int, multiplier: Float, seconds: Float = BOOST_SECONDS) {
        boosts[owner] = Boost(time + seconds, multiplier)
    }

    fun boostLeft(owner: Int): Float = ((boosts[owner]?.until ?: 0f) - time).coerceAtLeast(0f)

    fun multiplier(owner: Int): Float = boosts[owner]?.takeIf { it.until > time }?.multiplier ?: 1f

    fun send(from: Node, to: Node, owner: Int = PLAYER): Boolean {
        if (from.owner != owner || from === to) return false
        val count = (from.units / 2).toInt()
        if (count < 1) return false
        from.units -= count
        squads += Squad(owner, from, to, count)
        return true
    }

    fun drainEvents(): List<LandingEvent> = events.toList().also { events.clear() }

    fun drainClashes(): List<ClashEvent> = clashes.toList().also { clashes.clear() }

    fun nodeAt(x: Float, y: Float, slop: Float = 24f): Node? =
        nodes.firstOrNull { hypot(it.x - x, it.y - y) <= it.radius + slop }

    fun step(dt: Float) {
        time += dt
        for (n in nodes) {
            if (n.owner == NEUTRAL || n.units >= n.capacity) continue
            n.units = (n.units + n.rate * multiplier(n.owner) * dt).coerceAtMost(n.capacity)
        }
        val strides = ceil(SQUAD_SPEED * dt / MAX_STRIDE).toInt().coerceAtLeast(1)
        repeat(strides) {
            for (s in squads) {
                s.travelled += SQUAD_SPEED * dt / strides
                while (s.landed < s.arrivedDots) {
                    if (s.alive(s.landed)) landOne(s.owner, s.to)
                    s.landed++
                }
            }
            skirmish()
        }
        squads.removeAll { it.done }
        if (time >= nextAi) {
            nextAi += aiInterval
            aiOwners.forEach(::think)
        }
    }

    private fun skirmish() {
        for (i in squads.indices) {
            for (j in i + 1 until squads.size) {
                val a = squads[i]
                val b = squads[j]
                if (a.owner != b.owner && a.crosses(b)) clash(a, b)
            }
        }
    }

    private fun clash(a: Squad, b: Squad) {
        val theirs = b.flying()
        if (theirs.isEmpty()) return
        for (dot in a.flying()) {
            val x = a.xAt(dot)
            val y = a.yAt(dot)
            val hit = theirs.firstOrNull { b.alive(it) && hypot(b.xAt(it) - x, b.yAt(it) - y) <= CLASH_RANGE } ?: continue
            a.fallen += dot
            b.fallen += hit
            clashes += ClashEvent((x + b.xAt(hit)) / 2, (y + b.yAt(hit)) / 2, a.owner, b.owner)
        }
    }

    private fun landOne(owner: Int, target: Node) {
        if (target.owner == owner) {
            target.units += 1f
            events += LandingEvent(target, owner, Landing.Joined)
            return
        }
        target.units -= 1f
        if (target.units >= 0f) {
            events += LandingEvent(target, owner, Landing.Hit)
            return
        }
        val previous = target.owner
        target.owner = owner
        target.units = -target.units
        events += LandingEvent(target, owner, Landing.Captured, from = previous)
    }

    fun send(fromId: Int, toId: Int, owner: Int): Boolean {
        val from = nodes.getOrNull(fromId) ?: return false
        val to = nodes.getOrNull(toId) ?: return false
        return send(from, to, owner)
    }

    private fun think(owner: Int) {
        val mine = nodes.filter { it.owner == owner && it.units >= AI_MIN_UNITS }
        if (mine.isEmpty()) return
        val target = nodes
            .filter { it.owner != owner }
            .minByOrNull { t -> t.units + mine.minOf { distance(it, t) } / 40f - if (t.owner != NEUTRAL) 6f else 0f }
            ?: return
        val need = target.units + 4f
        val ranked = mine.sortedBy { distance(it, target) }
        if (ranked.sumOf { (it.units / 2).toInt() } <= need) return
        var sent = 0
        for (n in ranked) {
            if (sent > need) break
            val count = (n.units / 2).toInt()
            if (send(n, target, owner)) sent += count
        }
    }

    companion object {
        fun level(level: Int): World {
            val spec = levelSpec(level)
            val rng = Random(level * 7919 + 13)
            val count = spec.cities.coerceAtMost(CITIES.size)
            val center = CITIES.first { it.name == spec.center }
            val picked = CITIES.sortedBy { dist(it, center) }.take(count)
            val player = picked[rng.nextInt(picked.size)]
            val enemies = mutableListOf<City>()
            repeat(spec.rivals) {
                enemies += (picked - player - enemies.toSet()).maxBy { c -> (enemies + player).minOf { dist(it, c) } }
            }
            val nodes = picked.mapIndexed { i, city ->
                val owner = when (city) {
                    player -> PLAYER
                    in enemies -> PLAYER + 1 + enemies.indexOf(city)
                    else -> NEUTRAL
                }
                val units = when (owner) {
                    PLAYER -> 25f
                    NEUTRAL -> rng.nextInt(6, (12 + level * 2).coerceAtMost(40)).toFloat()
                    else -> 20f + level.coerceAtMost(LEVELS.size + 1) + spec.enemyBonus
                }
                Node(i, city.x, city.y, city.big, owner, units, city.name)
            }
            val title = when {
                level >= MAX_LEVEL -> "The whole world"
                count == CITIES.size -> "World war ${level / 10}"
                else -> "Around ${center.name}"
            }
            return World(nodes, aiInterval = spec.aiThink, title = title, aiGrace = AI_GRACE_SECONDS)
        }

        fun demo(seed: Int): World {
            val rng = Random(seed)
            val rivals = CITIES.shuffled(rng).take(4)
            val nodes = CITIES.mapIndexed { i, city ->
                val owner = if (city in rivals) PLAYER + 1 + rivals.indexOf(city) else NEUTRAL
                Node(i, city.x, city.y, city.big, owner, if (owner == NEUTRAL) rng.nextInt(4, 14).toFloat() else 30f, city.name)
            }
            return World(nodes, aiInterval = 0.7f)
        }

        private fun dist(a: City, b: City) = hypot(a.x - b.x, a.y - b.y)
        private fun distance(a: Node, b: Node) = hypot(a.x - b.x, a.y - b.y)
    }
}
