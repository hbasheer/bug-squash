package com.bugsquash

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import androidx.compose.runtime.staticCompositionLocalOf
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val RATE = 22050
private const val SFX_VERSION = 1

enum class Sfx { Tap, Send, Hit, Join, Capture, Lost, Review, Correct, Wrong, Win, Lose }

val LocalSound = staticCompositionLocalOf<SoundFx?> { null }

class SoundFx(context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(12)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val ids = ConcurrentHashMap<Sfx, Int>()
    private val lastPlayed = LongArray(Sfx.entries.size)

    @Volatile var enabled = true

    init {
        val dir = File(context.cacheDir, "sfx").apply { mkdirs() }
        thread(name = "sfx") {
            Sfx.entries.forEach { sfx ->
                val file = File(dir, "v$SFX_VERSION-${sfx.name}.wav")
                if (!file.exists()) file.writeBytes(wav(synth(sfx)))
                ids[sfx] = pool.load(file.path, 1)
            }
        }
    }

    fun play(sfx: Sfx, volume: Float = 1f, pitch: Float = 1f, minGapMillis: Long = 0) {
        if (!enabled) return
        val id = ids[sfx] ?: return
        val now = SystemClock.uptimeMillis()
        if (now - lastPlayed[sfx.ordinal] < minGapMillis) return
        lastPlayed[sfx.ordinal] = now
        val v = volume.coerceIn(0f, 1f)
        pool.play(id, v, v, 1, 0, pitch.coerceIn(0.5f, 2f))
    }

    fun release() = pool.release()
}

private fun synth(sfx: Sfx): DoubleArray = when (sfx) {
    Sfx.Tap -> voice(0.03, { 1500.0 }, { t -> exp(-t * 160) }) * 0.5
    Sfx.Send -> voice(0.13, { t -> 380 + 600 * (t / 0.13) }, { t -> attack(t, 0.006) * exp(-t * 18) }, harmonics = doubleArrayOf(1.0, 0.3)) * 0.7
    Sfx.Hit -> mix(
        noise(0.04) { t -> exp(-t * 110) },
        voice(0.05, { t -> 900 - 5000 * t }, { t -> exp(-t * 70) }),
    ) * 0.55
    Sfx.Join -> voice(0.07, { t -> 620 + 2600 * t }, { t -> attack(t, 0.004) * exp(-t * 45) }) * 0.45
    Sfx.Capture -> notes(listOf(523.25, 659.25, 783.99, 1046.5), 0.07, last = 0.28, harmonics = doubleArrayOf(1.0, 0.35, 0.12))
    Sfx.Lost -> notes(listOf(392.0, 329.63, 261.63), 0.12, last = 0.3, harmonics = doubleArrayOf(1.0, 0.0, 0.35))
    Sfx.Review -> concat(bell(880.0, 0.14), bell(1318.5, 0.32))
    Sfx.Correct -> notes(listOf(783.99, 1174.66), 0.08, last = 0.3, harmonics = doubleArrayOf(1.0, 0.4, 0.15))
    Sfx.Wrong -> voice(0.28, { t -> 170 - 160 * t }, { t -> attack(t, 0.01) * exp(-t * 7) }, harmonics = doubleArrayOf(1.0, 0.5, 0.33, 0.25, 0.2)) * 0.6
    Sfx.Win -> mix(
        notes(listOf(523.25, 659.25, 783.99, 1046.5), 0.12, last = 0.6, harmonics = doubleArrayOf(1.0, 0.3)),
        concat(silence(0.36), voice(0.6, { 523.25 }, { t -> attack(t, 0.02) * exp(-t * 3) }) * 0.35),
    )
    Sfx.Lose -> notes(listOf(392.0, 349.23, 329.63, 261.63), 0.18, last = 0.5, harmonics = doubleArrayOf(1.0, 0.25))
}

private fun attack(t: Double, seconds: Double) = min(1.0, t / seconds)

private fun voice(
    seconds: Double,
    freq: (Double) -> Double,
    amp: (Double) -> Double,
    harmonics: DoubleArray = doubleArrayOf(1.0),
): DoubleArray {
    val out = DoubleArray((seconds * RATE).toInt())
    var phase = 0.0
    for (i in out.indices) {
        val t = i.toDouble() / RATE
        phase += 2 * PI * max(20.0, freq(t)) / RATE
        var s = 0.0
        harmonics.forEachIndexed { h, weight -> s += weight * sin(phase * (h + 1)) }
        out[i] = s / harmonics.sum() * amp(t)
    }
    return out
}

private fun noise(seconds: Double, amp: (Double) -> Double): DoubleArray {
    val rng = Random(7)
    return DoubleArray((seconds * RATE).toInt()) { i -> (rng.nextDouble() * 2 - 1) * amp(i.toDouble() / RATE) }
}

private fun bell(freq: Double, seconds: Double) =
    voice(seconds, { freq }, { t -> attack(t, 0.003) * exp(-t * 9) }, harmonics = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 0.0, 0.25)) * 0.7

private fun notes(freqs: List<Double>, each: Double, last: Double, harmonics: DoubleArray): DoubleArray =
    concat(*freqs.mapIndexed { i, f ->
        val length = if (i == freqs.lastIndex) last else each
        voice(length, { f }, { t -> attack(t, 0.005) * exp(-t * (if (i == freqs.lastIndex) 6.0 else 14.0)) }, harmonics) * 0.7
    }.toTypedArray())

private fun silence(seconds: Double) = DoubleArray((seconds * RATE).toInt())

private fun concat(vararg parts: DoubleArray): DoubleArray {
    val out = DoubleArray(parts.sumOf { it.size })
    var at = 0
    parts.forEach {
        it.copyInto(out, at)
        at += it.size
    }
    return out
}

private fun mix(a: DoubleArray, b: DoubleArray): DoubleArray = DoubleArray(max(a.size, b.size)) { i ->
    (if (i < a.size) a[i] else 0.0) + (if (i < b.size) b[i] else 0.0)
}

private operator fun DoubleArray.times(k: Double) = DoubleArray(size) { this[it] * k }

private fun wav(samples: DoubleArray): ByteArray {
    val fadeOut = min(samples.size, RATE / 200)
    val pcm = ByteArray(samples.size * 2)
    samples.forEachIndexed { i, raw ->
        val tail = samples.size - i
        val s = raw * (if (tail < fadeOut) tail.toDouble() / fadeOut else 1.0)
        val v = (s.coerceIn(-1.0, 1.0) * 32767 * 0.9).toInt()
        pcm[i * 2] = v.toByte()
        pcm[i * 2 + 1] = (v shr 8).toByte()
    }
    return ByteArrayOutputStream().apply {
        fun int(v: Int) = write(byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte()))
        fun short(v: Int) = write(byteArrayOf(v.toByte(), (v shr 8).toByte()))
        write("RIFF".toByteArray())
        int(36 + pcm.size)
        write("WAVEfmt ".toByteArray())
        int(16)
        short(1)
        short(1)
        int(RATE)
        int(RATE * 2)
        short(2)
        short(16)
        write("data".toByteArray())
        int(pcm.size)
        write(pcm)
    }.toByteArray()
}
