package com.bugsquash

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import android.app.Activity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        thread(name = "warmup") {
            COUNTRIES.size
            PuzzleBank.all.size
        }
        setContent { BugSquashApp() }
    }
}

private sealed interface Screen {
    data object Menu : Screen
    data object Settings : Screen
    data object Challenges : Screen
    data class Battle(val level: Int, val attempt: Int = 0) : Screen
}

@Composable
fun BugSquashApp() {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    var unlocked by remember { mutableIntStateOf(prefs.unlocked) }
    var topics by remember { mutableStateOf(prefs.topics) }
    var soundOn by remember { mutableStateOf(prefs.sound) }
    var reviewsOn by remember { mutableStateOf(prefs.reviews) }
    var puzzleSource by remember { mutableStateOf(prefs.puzzleSource) }
    val custom = remember { CustomPuzzles(context.applicationContext) }
    val sound = remember { SoundFx(context.applicationContext) }
    sound.enabled = soundOn
    DisposableEffect(sound) { onDispose { sound.release() } }
    val tips = remember { (context as? Activity)?.let { Tips(it, TipConfig.fromBuild()) }?.takeIf { it.enabled } }
    var screen by remember { mutableStateOf<Screen>(Screen.Menu) }

    BackHandler(enabled = screen != Screen.Menu) { screen = if (screen == Screen.Challenges) Screen.Settings else Screen.Menu }

    CompositionLocalProvider(LocalSound provides sound, LocalTips provides tips) {
        Box(
            Modifier
                .fillMaxSize()
                .background(C.oceanBottom),
        ) {
            AnimatedContent(
                screen,
                transitionSpec = {
                    (fadeIn(tween(380, delayMillis = 90)) + scaleIn(tween(420, delayMillis = 90), initialScale = 0.94f))
                        .togetherWith(fadeOut(tween(220)) + scaleOut(tween(260), targetScale = 1.04f))
                },
                label = "screen",
            ) { s ->
                when (s) {
                    Screen.Menu -> Menu(
                        unlocked = unlocked,
                        topics = topics,
                        reviewsOn = reviewsOn,
                        onPlay = { screen = Screen.Battle(it) },
                        onSettings = { screen = Screen.Settings },
                        onQuit = { (context as? Activity)?.finish() },
                    )
                    Screen.Settings -> SettingsScreen(
                        topics = topics,
                        soundOn = soundOn,
                        reviewsOn = reviewsOn,
                        customCount = custom.all.size,
                        source = puzzleSource,
                        onChallenges = { screen = Screen.Challenges },
                        onSound = {
                            soundOn = it
                            prefs.sound = it
                        },
                        onReviews = {
                            reviewsOn = it
                            prefs.reviews = it
                        },
                        onTopics = {
                            topics = it
                            prefs.topics = it
                        },
                        onBack = { screen = Screen.Menu },
                    )
                    Screen.Challenges -> ChallengesScreen(
                        store = custom,
                        source = puzzleSource,
                        onSource = {
                            puzzleSource = it
                            prefs.puzzleSource = it
                        },
                        onBack = { screen = Screen.Settings },
                    )
                    is Screen.Battle -> Battle(
                        level = s.level,
                        reviewsOn = reviewsOn,
                        puzzles = custom.deck(puzzleSource, topics),
                        seen = prefs.seenPuzzles,
                        onSeen = { prefs.markSeen(it.id) },
                        onWin = {
                            if (s.level >= unlocked && s.level < MAX_LEVEL) {
                                unlocked = s.level + 1
                                prefs.unlocked = unlocked
                            }
                        },
                        onNext = { screen = Screen.Battle(s.level + 1) },
                        onRetry = { screen = Screen.Battle(s.level, s.attempt + 1) },
                        onExit = { screen = Screen.Menu },
                    )
                }
            }
            tips?.let { DevTipOverlay(it.house, it.config.multiplier) }
        }
    }
}
