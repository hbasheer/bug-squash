package com.bugsquash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PuzzlesTest {
    @Test
    fun bankLoadsWithUniqueIds() {
        val ids = PuzzleBank.all.map { it.id }
        assertTrue(ids.size >= 70)
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun everyPuzzleHasAValidAnswer() {
        PuzzleBank.all.forEach { p ->
            when (p.type) {
                PuzzleType.Line -> assertTrue(p.id, p.bug in p.code.indices && p.fix.isNotBlank() && p.code.size >= MIN_BUG_HUNT_LINES)
                PuzzleType.Choice -> assertTrue(p.id, p.answers.isNotEmpty() && p.answers.all { it in p.options.indices })
            }
            assertTrue(p.id, p.level in 1..3 && p.why.isNotBlank())
        }
    }

    @Test
    fun everyFieldHasPuzzles() {
        val counts = PuzzleBank.countByTopic()
        Field.entries.forEach { field ->
            assertTrue(field.label, Topic.entries.filter { it.field == field }.sumOf { counts[it] ?: 0 } >= 5)
        }
    }

    @Test
    fun multiSelectNeedsTheExactSet() {
        val p = PuzzleBank.all.first { it.multi }
        assertTrue(p.isCorrect(p.answers))
        assertFalse(p.isCorrect(p.answers.drop(1).toSet()))
        assertFalse(p.isCorrect(p.answers + p.options.indices.first { it !in p.answers }))
    }

    @Test
    fun findTheLineIsCorrectOnlyOnTheBuggyLine() {
        val p = PuzzleBank.all.first { it.type == PuzzleType.Line }
        assertTrue(p.isCorrect(setOf(p.bug)))
        assertFalse(p.isCorrect(emptySet()))
    }

    @Test
    fun topicFilterKeepsOnlyChosenTopicsAndFallsBackWhenEmpty() {
        val php = PuzzleBank.forTopics(setOf(Topic.PHP))
        assertTrue(php.isNotEmpty() && php.all { it.topic == Topic.PHP })
        assertEquals(PuzzleBank.all.size, PuzzleBank.forTopics(emptySet()).size)
    }

    @Test
    fun deckDealsEveryPuzzleBeforeRepeatingEasiestFirst() {
        val pool = PuzzleBank.forTopics(setOf(Topic.JavaScript))
        val deck = ReviewDeck(pool, Random(4))
        val dealt = List(pool.size) { deck.draw() }
        assertEquals(pool.toSet(), dealt.toSet())
        assertTrue(dealt.first().level <= dealt.last().level)
    }

    @Test
    fun deckShufflesTheWholeBankWithoutBreakingTheSort() {
        repeat(200) { seed ->
            val deck = ReviewDeck(PuzzleBank.all, Random(seed))
            val dealt = List(PuzzleBank.all.size) { deck.draw() }
            assertEquals(PuzzleBank.all.toSet(), dealt.toSet())
        }
    }

    @Test
    fun deckDealsUnseenPuzzlesBeforeOnesSeenInEarlierBattles() {
        val pool = PuzzleBank.forTopics(setOf(Topic.JavaScript))
        val seen = pool.take(3).map { it.id }
        val deck = ReviewDeck(pool, Random(1), seen)
        val dealt = List(pool.size) { deck.draw() }
        assertEquals(seen, dealt.takeLast(3).map { it.id })
        assertTrue(dealt.dropLast(3).none { it.id in seen })
    }

    @Test
    fun deckBringsBackTheLongestUnseenPuzzleFirstOnceAllAreSeen() {
        val pool = PuzzleBank.forTopics(setOf(Topic.JavaScript))
        val seen = pool.map { it.id }.shuffled(Random(2))
        val deck = ReviewDeck(pool, Random(3), seen)
        assertEquals(seen.take(5), List(5) { deck.draw().id })
    }

    @Test
    fun realMapLoadsAndLondonIsOnLand() {
        assertTrue(COUNTRIES.size > 150)
        val london = CITIES.first { it.name == "London" }
        assertTrue(COUNTRIES.any { it.iso == "GBR" && inside(london.x, london.y, it.ring) })
    }

    private fun inside(x: Float, y: Float, ring: FloatArray): Boolean {
        var hit = false
        var j = ring.size - 2
        for (i in 0 until ring.size step 2) {
            val (xi, yi) = ring[i] to ring[i + 1]
            val (xj, yj) = ring[j] to ring[j + 1]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) hit = !hit
            j = i
        }
        return hit
    }

    @Test
    fun harderPuzzlesGiveLessTimeUnlessAPuzzleSetsItsOwn() {
        val p = PuzzleBank.all.first()
        assertEquals(35, p.copy(level = 1).timeLimit)
        assertEquals(25, p.copy(level = 2).timeLimit)
        assertEquals(15, p.copy(level = 3).timeLimit)
        assertEquals(50, p.copy(level = 1, seconds = 50).timeLimit)
    }

    @Test
    fun puzzlesSurviveAYamlRoundTrip() {
        Field.entries.forEach { field ->
            val original = PuzzleBank.all.filter { it.topic.field == field }
            assertEquals(original, PuzzleBank.parse(PuzzleBank.toYaml(field, original), "round-trip"))
        }
    }

    @Test
    fun aBugHuntNeedsEnoughLinesThatGuessingDoesNotPay() {
        val p = PuzzleBank.all.first { it.type == PuzzleType.Line }
        assertEquals(null, p.problem())
        val oneLiner = p.copy(code = listOf("x = 1"), bug = 0)
        assertTrue(oneLiner.problem()!!.contains("at least $MIN_BUG_HUNT_LINES lines"))
    }

    @Test
    fun exportedYamlIsExactlyWhatTheGameLoads() {
        Field.entries.forEach { field ->
            val text = PuzzleBank.builtInYaml(field)!!
            assertEquals(PuzzleBank.all.filter { it.topic.field == field }, PuzzleBank.parse(text, "export"))
        }
    }

    @Test
    fun badYamlExplainsWhatIsWrong() {
        val yaml = """
            field: Backend
            topics:
              Ruby:
                - id: mine-1
                  type: choice
                  level: 1
                  prompt: Pick one
                  options: [a, b]
                  answers: [C]
                  why: because
        """.trimIndent()
        val error = runCatching { PuzzleBank.parse(yaml, "mine.yaml") }.exceptionOrNull()
        assertTrue(error is PuzzleFormatException)
        assertTrue(error!!.message!!, error.message!!.contains("mine.yaml") && error.message!!.contains("mine-1"))
        val wrongField = runCatching { PuzzleBank.parse(yaml.replace("Backend", "Mobile"), "x.yaml") }.exceptionOrNull()
        assertTrue(wrongField?.message.orEmpty().contains("Ruby is Backend"))
    }

    @Test
    fun templateShownToPlayersIsValid() {
        val puzzles = PuzzleBank.parse(PUZZLE_TEMPLATE, "template")
        assertEquals(2, puzzles.size)
        assertEquals(20, puzzles[0].timeLimit)
        assertEquals(setOf(0, 2), puzzles[1].answers)
    }
}
