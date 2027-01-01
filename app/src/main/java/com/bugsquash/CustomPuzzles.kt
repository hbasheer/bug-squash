package com.bugsquash

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class PuzzleSource(val label: String) { BuiltIn("Built-in"), Mine("Mine"), Both("Both") }

class CustomPuzzles(context: Context) {
    private val dir = File(context.filesDir, "puzzles").apply { mkdirs() }

    var all by mutableStateOf(emptyList<Puzzle>())
        private set
    var broken by mutableStateOf(emptyList<String>())
        private set

    init {
        reload()
    }

    fun deck(source: PuzzleSource, topics: Set<Topic>): List<Puzzle> {
        val builtIn = PuzzleBank.forTopics(topics)
        return when (source) {
            PuzzleSource.BuiltIn -> builtIn
            PuzzleSource.Mine -> all.ifEmpty { builtIn }
            PuzzleSource.Both -> builtIn + all
        }
    }

    fun import(name: String, text: String): Int {
        val puzzles = PuzzleBank.parse(text, name)
        if (puzzles.isEmpty()) throw PuzzleFormatException("$name has no puzzles in it")
        val taken = all.map { it.id }.toSet()
        val clash = puzzles.firstOrNull { it.id in taken || PuzzleBank.all.any { b -> b.id == it.id } }
        if (clash != null) throw PuzzleFormatException("$name: id '${clash.id}' is already used, give it a new id")
        val safe = name.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9_-]"), "_").take(40).ifEmpty { "puzzles" }
        File(dir, "imported-$safe-${System.currentTimeMillis()}.yaml").writeText(text)
        reload()
        return puzzles.size
    }

    fun save(puzzle: Puzzle) {
        puzzle.problem()?.let { throw PuzzleFormatException(it) }
        val field = puzzle.topic.field
        val file = mineFile(field)
        val existing = if (file.exists()) PuzzleBank.parse(file.readText(), file.name) else emptyList()
        file.writeText(PuzzleBank.toYaml(field, existing.filter { it.id != puzzle.id } + puzzle))
        reload()
    }

    fun delete(puzzle: Puzzle) {
        files().forEach { file ->
            val list = runCatching { PuzzleBank.parse(file.readText(), file.name) }.getOrNull() ?: return@forEach
            if (list.none { it.id == puzzle.id }) return@forEach
            val rest = list.filter { it.id != puzzle.id }
            if (rest.isEmpty()) file.delete() else {
                val field = rest.first().topic.field
                file.writeText(PuzzleBank.toYaml(field, rest))
            }
        }
        reload()
    }

    fun newId(): String = "mine-${System.currentTimeMillis().toString(36)}"

    private fun mineFile(field: Field) = File(dir, "mine-${field.name.lowercase()}.yaml")

    private fun files() = dir.listFiles { f -> f.extension == "yaml" || f.extension == "yml" }.orEmpty().sortedBy { it.name }

    private fun reload() {
        val problems = mutableListOf<String>()
        all = files().flatMap { file ->
            runCatching { PuzzleBank.parse(file.readText(), file.name) }.getOrElse { e ->
                Log.w("CustomPuzzles", "Skipping ${file.name}", e)
                problems += e.message ?: file.name
                emptyList()
            }
        }
        broken = problems
    }
}

fun exportBuiltInPuzzles(out: OutputStream) = ZipOutputStream(out).use { zip ->
    Field.entries.forEach { field ->
        val text = PuzzleBank.builtInYaml(field) ?: return@forEach
        zip.putNextEntry(ZipEntry("${field.name.lowercase()}.yaml"))
        zip.write(text.toByteArray())
        zip.closeEntry()
    }
}
