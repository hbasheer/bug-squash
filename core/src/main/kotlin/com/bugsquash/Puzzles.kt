package com.bugsquash

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import com.charleskorn.kaml.MultiLineStringStyle
import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import kotlin.random.Random

const val REVIEW_INTERVAL_SECONDS = 20
const val MIN_BUG_HUNT_LINES = 4

fun answerSecondsFor(level: Int) = when (level) {
    1 -> 35
    2 -> 25
    else -> 15
}

enum class Field(val label: String) {
    Backend("Backend"),
    Frontend("Frontend"),
    DevOps("DevOps"),
    Mobile("Mobile"),
}

enum class Topic(val label: String, val field: Field) {
    Ruby("Ruby", Field.Backend),
    Rails("Rails", Field.Backend),
    PHP("PHP", Field.Backend),
    Python("Python", Field.Backend),
    Go("Go", Field.Backend),
    Java("Java", Field.Backend),
    SQL("SQL", Field.Backend),
    HTTP("HTTP & APIs", Field.Backend),
    JavaScript("JavaScript", Field.Frontend),
    TypeScript("TypeScript", Field.Frontend),
    React("React", Field.Frontend),
    CSS("CSS & a11y", Field.Frontend),
    Docker("Docker", Field.DevOps),
    Kubernetes("Kubernetes", Field.DevOps),
    Git("Git", Field.DevOps),
    Bash("Bash & Linux", Field.DevOps),
    CI("CI/CD", Field.DevOps),
    Kotlin("Kotlin", Field.Mobile),
    Swift("Swift", Field.Mobile),
}

@Serializable
enum class PuzzleType {
    @SerialName("line") Line,
    @SerialName("choice") Choice,
}

@Serializable
data class Puzzle(
    val id: String,
    val type: PuzzleType,
    val topic: Topic,
    val level: Int,
    val prompt: String,
    val code: List<String> = emptyList(),
    val bug: Int = -1,
    val fix: String = "",
    val options: List<String> = emptyList(),
    val answers: Set<Int> = emptySet(),
    val why: String,
    val seconds: Int = 0,
) {
    val timeLimit: Int get() = if (seconds > 0) seconds else answerSecondsFor(level)
    val difficulty: String get() = when (level) {
        1 -> "Easy"
        2 -> "Medium"
        else -> "Hard"
    }

    val multi: Boolean get() = type == PuzzleType.Choice && answers.size > 1
    val correct: Set<Int> get() = if (type == PuzzleType.Line) setOf(bug) else answers

    fun isCorrect(picked: Set<Int>): Boolean = picked == correct
}

fun Puzzle.problem(): String? = when {
    prompt.isBlank() -> "Write the question"
    why.isBlank() -> "Write a tip for players in \"why\""
    level !in 1..3 -> "Difficulty must be 1 (easy), 2 (medium) or 3 (hard), not $level"
    seconds < 0 -> "Time limit can't be negative"
    type == PuzzleType.Line && code.isEmpty() -> "A find-the-bug puzzle needs code"
    type == PuzzleType.Line && code.size < MIN_BUG_HUNT_LINES ->
        "A find-the-bug puzzle needs at least $MIN_BUG_HUNT_LINES lines of code, so the buggy line can't just be guessed. This one has ${code.size}."
    type == PuzzleType.Line && bug !in code.indices -> "The buggy line must be between 1 and ${code.size}, not ${bug + 1}"
    type == PuzzleType.Choice && options.size < 2 -> "Give at least 2 options"
    type == PuzzleType.Choice && options.any { it.isBlank() } -> "Options can't be empty"
    type == PuzzleType.Choice && answers.isEmpty() -> "Mark at least one option as correct"
    type == PuzzleType.Choice && answers.any { it !in options.indices } -> "Answers must point at one of the ${options.size} options"
    else -> null
}

class PuzzleFormatException(message: String) : IllegalArgumentException(message)

@Serializable
private class PuzzleFile(val field: Field, val topics: Map<Topic, List<PuzzleEntry>>)

@Serializable
private class PuzzleEntry(
    val id: String,
    val type: PuzzleType,
    val level: Int,
    val prompt: String,
    val code: String = "",
    @SerialName("bug_line") val bugLine: Int = 0,
    val fix: String = "",
    val options: List<String> = emptyList(),
    val answers: List<String> = emptyList(),
    val why: String,
    val seconds: Int = 0,
) {
    fun toPuzzle(topic: Topic, source: String): Puzzle {
        val lines = code.trimEnd('\n').let { if (it.isEmpty()) emptyList() else it.split('\n') }
        val picked = answers.map { letter -> letter.trim().uppercase().singleOrNull()?.minus('A') ?: -1 }.toSet()
        val puzzle = Puzzle(id, type, topic, level, prompt, lines, bugLine - 1, fix, options, picked, why, seconds)
        puzzle.problem()?.let { throw PuzzleFormatException("$source: puzzle '$id': $it") }
        return puzzle
    }

    companion object {
        fun from(p: Puzzle) = PuzzleEntry(
            id = p.id,
            type = p.type,
            level = p.level,
            prompt = p.prompt,
            code = if (p.code.isEmpty()) "" else p.code.joinToString("\n", postfix = "\n"),
            bugLine = if (p.type == PuzzleType.Line) p.bug + 1 else 0,
            fix = p.fix,
            options = p.options,
            answers = p.answers.sorted().map { ('A' + it).toString() },
            why = p.why,
            seconds = p.seconds,
        )
    }
}

object PuzzleBank {
    private val yaml = Yaml(
        configuration = YamlConfiguration(
            strictMode = true,
            encodeDefaults = false,
            multiLineStringStyle = MultiLineStringStyle.Literal,
        ),
    )

    val all: List<Puzzle> by lazy {
        Field.entries.flatMap { field ->
            val source = resourceOf(field)
            val text = builtInYaml(field)
            if (text == null) emptyList() else parse(text, source).also { list ->
                require(list.all { it.topic.field == field }) { "$source must only hold ${field.label} topics" }
            }
        }
    }

    fun builtInYaml(field: Field): String? =
        PuzzleBank::class.java.getResourceAsStream("/${resourceOf(field)}")?.bufferedReader()?.use { it.readText() }

    private fun resourceOf(field: Field) = "puzzles/${field.name.lowercase()}.yaml"

    fun parse(text: String, source: String): List<Puzzle> {
        val file = try {
            yaml.decodeFromString(PuzzleFile.serializer(), text)
        } catch (e: SerializationException) {
            throw PuzzleFormatException("$source: ${e.message}")
        }
        return file.topics.flatMap { (topic, entries) ->
            if (topic.field != file.field) {
                throw PuzzleFormatException("$source: topic $topic is ${topic.field.label}, but the file says field: ${file.field}")
            }
            entries.map { it.toPuzzle(topic, source) }
        }
    }

    fun toYaml(field: Field, puzzles: List<Puzzle>): String {
        val topics = puzzles.filter { it.topic.field == field }.groupBy { it.topic }.mapValues { (_, list) -> list.map(PuzzleEntry::from) }
        return yaml.encodeToString(PuzzleFile.serializer(), PuzzleFile(field, topics))
    }

    fun forTopics(topics: Set<Topic>): List<Puzzle> = all.filter { it.topic in topics }.ifEmpty { all }

    fun countByTopic(): Map<Topic, Int> = all.groupingBy { it.topic }.eachCount()
}

class ReviewSchedule(val enabled: Boolean, private val interval: Float = REVIEW_INTERVAL_SECONDS.toFloat()) {
    private var next = interval

    fun isDue(time: Float) = enabled && time >= next

    fun secondsLeft(time: Float): Float? = if (enabled) (next - time).coerceAtLeast(0f) else null

    fun restart(time: Float) {
        next = time + interval
    }
}

class ReviewDeck(
    private val puzzles: List<Puzzle> = PuzzleBank.all,
    private val random: Random = Random.Default,
    seen: List<String> = emptyList(),
    private val onDraw: (Puzzle) -> Unit = {},
) {
    private val lastSeen = seen.withIndex().associateTo(HashMap()) { (i, id) -> id to i }
    private var clock = seen.size
    private var pile = ArrayDeque<Puzzle>()

    fun draw(): Puzzle {
        if (pile.isEmpty()) pile = ArrayDeque(order())
        return pile.removeFirst().also {
            lastSeen[it.id] = clock++
            onDraw(it)
        }
    }

    private fun order(): List<Puzzle> {
        val (fresh, old) = puzzles.partition { it.id !in lastSeen }
        val jitter = fresh.associateWith { it.level + random.nextFloat() * 1.5f }
        return fresh.sortedBy { jitter.getValue(it) } + old.sortedBy { lastSeen.getValue(it.id) }
    }
}

val PUZZLE_TEMPLATE = """
field: Backend
topics:
  Ruby:
    - id: my-first-puzzle
      type: line
      level: 1
      seconds: 20
      prompt: Return the user's full name
      code: |
        def full_name(user)
          return "Guest" if user.nil?
          user.first_name + " " + user.last_nme
        end
      bug_line: 3
      fix: user.first_name + " " + user.last_name
      why: Read the NoMethodError message. It names the method Ruby could not find, here the typo last_nme.
    - id: my-second-puzzle
      type: choice
      level: 2
      prompt: Which of these are falsy in Ruby?
      options:
        - nil
        - "0"
        - "false"
        - an empty string
      answers: [A, C]
      why: Only nil and false are falsy in Ruby. 0 and "" are truthy, so check zero? or empty? when you mean that.
""".trimIndent()
