package com.bugsquash

import androidx.compose.ui.graphics.Color

object C {
    val oceanTop = Color(0xFF12234A)
    val oceanBottom = Color(0xFF050A16)
    val grid = Color(0x0FFFFFFF)
    val land = Color(0xFF223B60)
    val border = Color(0xFF3A5A88)
    val panel = Color(0xFF13203A)
    val panelHi = Color(0xFF1B2C4E)
    val code = Color(0xFF0B1529)
    val line = Color(0xFF2A3F64)
    val ink = Color(0xFFEFF4FB)
    val muted = Color(0xFF93A5C3)
    val player = Color(0xFF3D9BFF)
    val neutral = Color(0xFF6B7891)
    val enemies = listOf(Color(0xFFFF5A52), Color(0xFFC058B8), Color(0xFFFFB020), Color(0xFF2ED3B7))
    val good = Color(0xFF39D98A)
    val bad = Color(0xFFFF6464)
    val gold = Color(0xFFFFC94A)
    val goodBg = Color(0xFF173A31)
    val badBg = Color(0xFF45222E)
}

fun ownerColor(owner: Int): Color = when (owner) {
    NEUTRAL -> C.neutral
    PLAYER -> C.player
    else -> C.enemies[(owner - PLAYER - 1) % C.enemies.size]
}
