package com.bugsquash

import android.content.Context

private const val MAX_SEEN_PUZZLES = 3000

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("bug-squash", Context.MODE_PRIVATE)

    var unlocked: Int
        get() = sp.getInt("unlocked", 1)
        set(value) = sp.edit().putInt("unlocked", value).apply()

    var topics: Set<Topic>
        get() = sp.getStringSet("topics", null)
            ?.mapNotNull { name -> Topic.entries.firstOrNull { it.name == name } }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }
            ?: Topic.entries.toSet()
        set(value) = sp.edit().putStringSet("topics", value.map { it.name }.toSet()).apply()

    var sound: Boolean
        get() = sp.getBoolean("sound", true)
        set(value) = sp.edit().putBoolean("sound", value).apply()

    var reviews: Boolean
        get() = sp.getBoolean("reviews", true)
        set(value) = sp.edit().putBoolean("reviews", value).apply()

    val seenPuzzles: List<String>
        get() = sp.getString("seenPuzzles", null)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty()

    fun markSeen(id: String) {
        val recent = (seenPuzzles - id + id).takeLast(MAX_SEEN_PUZZLES)
        sp.edit().putString("seenPuzzles", recent.joinToString("\n")).apply()
    }

    var puzzleSource: PuzzleSource
        get() = sp.getString("puzzleSource", null)?.let { name -> PuzzleSource.entries.firstOrNull { it.name == name } } ?: PuzzleSource.BuiltIn
        set(value) = sp.edit().putString("puzzleSource", value.name).apply()
}
