package com.bugsquash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConquestTest {
    private fun node(id: Int, owner: Int, units: Float, x: Float = id * 300f, big: Boolean = false) =
        Node(id, x, 100f, big, owner, units)

    private fun World.runFor(seconds: Float) = repeat((seconds / 0.05f).toInt()) { step(0.05f) }

    private fun World.runUntilLanded() {
        while (squads.isNotEmpty()) step(0.05f)
    }

    @Test
    fun sendingMovesHalfTheUnits() {
        val a = node(0, PLAYER, 20f)
        val world = World(listOf(a, node(1, NEUTRAL, 5f), node(2, 2, 10f)))
        assertTrue(world.send(a, world.nodes[1]))
        assertEquals(10f, a.units)
        assertEquals(10, world.squads.single().count)
    }

    @Test
    fun enemyDotsMeetingOnTheRoadKnockEachOtherOut() {
        val mine = node(0, PLAYER, 40f)
        val theirs = node(1, 2, 20f, x = 600f)
        val world = World(listOf(mine, theirs))
        world.send(mine, theirs)
        world.send(theirs, mine, owner = 2)
        world.runUntilLanded()
        assertEquals(10, world.drainClashes().size)
        val landings = world.drainEvents()
        assertEquals(10, landings.count { it.node === theirs && it.by == PLAYER })
        assertTrue(landings.none { it.node === mine && it.by == 2 })
    }

    @Test
    fun longFramesDoNotLetDotsSlipPastEachOther() {
        val mine = node(0, PLAYER, 40f)
        val theirs = node(1, 2, 20f, x = 600f)
        val world = World(listOf(mine, theirs))
        world.send(mine, theirs)
        world.send(theirs, mine, owner = 2)
        while (world.squads.isNotEmpty()) world.step(0.25f)
        assertEquals(10, world.drainClashes().size)
    }

    @Test
    fun crossingRoadsFightWhereTheyMeet() {
        val world = World(
            listOf(
                Node(0, 0f, 0f, false, PLAYER, 30f),
                Node(1, 600f, 600f, false, NEUTRAL, 5f),
                Node(2, 600f, 0f, false, 2, 30f),
                Node(3, 0f, 600f, false, NEUTRAL, 5f),
            ),
        )
        world.send(world.nodes[0], world.nodes[1])
        world.send(world.nodes[2], world.nodes[3], owner = 2)
        world.runUntilLanded()
        val clashes = world.drainClashes()
        assertTrue(clashes.isNotEmpty())
        assertTrue(clashes.all { it.x in 260f..340f && it.y in 260f..340f })
    }

    @Test
    fun friendlyDotsPassThroughEachOther() {
        val a = node(0, PLAYER, 40f)
        val b = node(1, PLAYER, 40f, x = 600f)
        val world = World(listOf(a, b, node(2, 2, 10f, x = 2000f)))
        world.send(a, b)
        world.send(b, a)
        world.runUntilLanded()
        assertTrue(world.drainClashes().isEmpty())
    }

    @Test
    fun cannotSendFromSomeoneElsesNode() {
        val world = World(listOf(node(0, PLAYER, 20f), node(1, 2, 20f)))
        assertFalse(world.send(world.nodes[1], world.nodes[0]))
    }

    @Test
    fun strongerSquadCapturesTheNode() {
        val a = node(0, PLAYER, 40f)
        val target = node(1, NEUTRAL, 8f)
        val world = World(listOf(a, target, node(2, 2, 10f, x = 2000f)))
        world.send(a, target)
        world.runUntilLanded()
        assertEquals(PLAYER, target.owner)
        assertTrue("grows while the stream lands: ${target.units}", target.units in 12f..13.5f)
    }

    @Test
    fun landingsAreReportedOnceForAnimation() {
        val a = node(0, PLAYER, 40f)
        val neutral = node(1, NEUTRAL, 30f)
        val world = World(listOf(a, neutral, node(2, 2, 10f, x = 2000f)))
        world.send(a, neutral)
        world.runUntilLanded()
        assertEquals(List(20) { LandingEvent(neutral, PLAYER, Landing.Hit) }, world.drainEvents())
        assertTrue(world.drainEvents().isEmpty())
        world.send(a, neutral)
        world.runUntilLanded()
        val kinds = world.drainEvents().map { it.kind }
        assertEquals(1, kinds.count { it == Landing.Captured })
        assertEquals(List(10) { Landing.Hit }, kinds.take(10))
    }

    @Test
    fun demoWorldIsAllRivalsAndNoPlayer() {
        val world = World.demo(3)
        assertEquals(4, world.aiOwners.size)
        assertFalse(world.alive(PLAYER))
    }

    @Test
    fun unitsLeaveInSingleFileAndLandOneAtATime() {
        val a = node(0, PLAYER, 20f)
        val target = node(1, NEUTRAL, 50f)
        val world = World(listOf(a, target, node(2, 2, 10f, x = 3000f)))
        world.send(a, target)
        val squad = world.squads.single()
        world.runFor(2.6f)
        assertTrue(squad.landed in 1..3)
        assertTrue(squad.progressOf(squad.count - 1) < 1f)
        world.runUntilLanded()
        assertEquals(40f, target.units, 0.01f)
    }

    @Test
    fun captureReportsWhoLostTheCity() {
        val a = node(0, PLAYER, 40f)
        val enemy = node(1, 2, 3f)
        val world = World(listOf(a, enemy, node(2, 2, 10f, x = 3000f)))
        world.send(a, enemy)
        world.runUntilLanded()
        assertEquals(2, world.drainEvents().single { it.kind == Landing.Captured }.from)
    }

    @Test
    fun weakerSquadOnlyWearsTheNodeDown() {
        val a = node(0, PLAYER, 10f)
        val target = node(1, NEUTRAL, 9f)
        val world = World(listOf(a, target, node(2, 2, 10f, x = 2000f)))
        world.send(a, target)
        world.runFor(3f)
        assertEquals(NEUTRAL, target.owner)
        assertEquals(4f, target.units, 0.01f)
    }

    @Test
    fun ownedNodesGrowUpToCapacityButNeutralsDoNot() {
        val mine = node(0, PLAYER, 44f)
        val neutral = node(1, NEUTRAL, 5f)
        val world = World(listOf(mine, neutral, node(2, 2, 1f)))
        world.runFor(5f)
        assertEquals(mine.capacity, mine.units)
        assertEquals(5f, neutral.units)
    }

    @Test
    fun boostDoublesProductionWhileItLasts() {
        val mine = node(0, PLAYER, 0f)
        val world = World(listOf(mine, node(1, 2, 0f)))
        world.boost(PLAYER, 2f, seconds = 5f)
        world.runFor(5f)
        assertEquals(10f, mine.units, 0.1f)
        world.runFor(5f)
        assertEquals(15f, mine.units, 0.1f)
    }

    @Test
    fun winningRequiresNoEnemyNodesOrSquads() {
        val mine = node(0, PLAYER, 40f)
        val enemy = node(1, 2, 5f)
        val world = World(listOf(mine, enemy))
        assertEquals(Outcome.Playing, world.outcome)
        world.send(mine, enemy)
        world.runUntilLanded()
        assertEquals(Outcome.Won, world.outcome)
    }

    @Test
    fun losingAllNodesAndSquadsLoses() {
        val world = World(listOf(node(0, 2, 40f), node(1, PLAYER, 5f)))
        world.send(world.nodes[0], world.nodes[1], owner = 2)
        world.runUntilLanded()
        assertEquals(Outcome.Lost, world.outcome)
    }

    @Test
    fun aiAttacksWhenItHasTheForce() {
        val world = World(listOf(node(0, 2, 40f), node(1, NEUTRAL, 5f), node(2, PLAYER, 30f, x = 2000f)), aiInterval = 1f)
        world.runFor(1.1f)
        assertEquals(2, world.squads.single().owner)
    }

    @Test
    fun aiCombinesCitiesToBreakAFullCity() {
        val target = node(0, PLAYER, 45f)
        val world = World(listOf(target, node(1, 2, 30f), node(2, 2, 30f), node(3, 2, 30f), node(4, 2, 30f)), aiInterval = 1f)
        world.runFor(1.1f)
        assertTrue(world.squads.size >= 2)
        assertTrue(world.squads.all { it.owner == 2 && it.to === target })
        assertTrue(world.squads.sumOf { it.count } > 45)
    }

    @Test
    fun aiHoldsFireDuringTheGracePeriod() {
        val world = World(listOf(node(0, NEUTRAL, 2f), node(1, 2, 40f), node(2, PLAYER, 5f, x = 3000f)), aiInterval = 1f, aiGrace = 5f)
        world.runFor(5.5f)
        assertTrue(world.squads.isEmpty())
        world.runFor(1f)
        assertEquals(1, world.squads.size)
    }

    @Test
    fun aiWaitsWhenItCannotWin() {
        val world = World(listOf(node(0, PLAYER, 45f), node(1, 2, 30f)), aiInterval = 1f)
        world.runFor(1.1f)
        assertTrue(world.squads.isEmpty())
    }

    @Test
    fun everyLevelHasOnePlayerStartAndAtLeastOneEnemy() {
        for (level in 1..MAX_LEVEL) {
            val world = World.level(level)
            assertEquals(1, world.nodes.count { it.owner == PLAYER })
            assertTrue(world.aiOwners.isNotEmpty())
            assertTrue(world.nodes.all { it.x in 0f..FIELD_W && it.y in 0f..FIELD_H })
        }
    }

    @Test
    fun everyHandMadeLevelAndEveryBossHasItsOwnName() {
        val handMade = LEVELS.indices.map { World.level(it + 1).title }
        assertEquals(handMade.size, handMade.toSet().size)
        val bosses = (1..MAX_LEVEL).filter(::isBossLevel).map { World.level(it).title }
        assertEquals(bosses.size, bosses.toSet().size)
    }

    @Test
    fun finalLevelIsTheWholeWorldAgainstFourRivals() {
        val world = World.level(MAX_LEVEL)
        assertEquals(CITIES.size, world.nodes.size)
        assertEquals(4, world.aiOwners.size)
    }

    @Test
    fun levelsGetHarderAsYouGo() {
        LEVELS.zipWithNext().forEach { (a, b) ->
            assertTrue(b.cities >= a.cities && b.rivals >= a.rivals && b.aiThink <= a.aiThink)
        }
        for (level in 1..MAX_LEVEL - CHAPTER_SIZE) {
            val now = levelSpec(level)
            val later = levelSpec(level + CHAPTER_SIZE)
            assertTrue("level $level", later.aiThink <= now.aiThink && later.enemyBonus >= now.enemyBonus)
        }
        assertTrue((1..MAX_LEVEL).all { n -> CITIES.any { it.name == levelSpec(n).center } })
    }

    @Test
    fun campaignHasFiveHundredLevelsInChaptersOfTwenty() {
        assertEquals(500, MAX_LEVEL)
        assertEquals(0, MAX_LEVEL % CHAPTER_SIZE)
        assertTrue((1..MAX_LEVEL).all { World.level(it).aiOwners.size == levelSpec(it).rivals })
    }

    @Test
    fun citiesAreFarEnoughApartToTap() {
        for (a in CITIES) for (b in CITIES) {
            if (a === b) continue
            val gap = kotlin.math.hypot(a.x - b.x, a.y - b.y)
            assertTrue("${a.name} and ${b.name} are $gap apart", gap >= 80f)
        }
    }

    @Test
    fun everyCitySitsInsideTheField() {
        assertTrue(CITIES.all { it.x in 0f..FIELD_W && it.y in 0f..FIELD_H })
    }
}
