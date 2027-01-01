package com.bugsquash

import android.app.Activity
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private const val TAG = "Tips"

data class TipConfig(
    val providers: List<String>,
    val multiplier: Float,
    val perBattle: Int,
) {
    companion object {
        fun fromBuild() = TipConfig(
            providers = BuildConfig.TIP_PROVIDERS.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() },
            multiplier = BuildConfig.TIP_MULTIPLIER,
            perBattle = BuildConfig.TIPS_PER_BATTLE,
        )
    }
}

enum class TipResult { Rewarded, Skipped, Failed }

interface TipProvider {
    val ready: Boolean
    fun load()
    fun show(activity: Activity, onDone: (TipResult) -> Unit)
}

val LocalTips = staticCompositionLocalOf<Tips?> { null }

class Tips(private val activity: Activity, val config: TipConfig) {
    val house = HouseTips()
    private val providers: List<TipProvider> = config.providers.mapNotNull { name ->
        when (name) {
            "house" -> house
            "none", "off" -> null
            else -> {
                Log.w(TAG, "Unknown tip provider '$name' in bugsquash.tips.providers, skipping it")
                null
            }
        }
    }

    val enabled get() = providers.isNotEmpty() && config.multiplier > 1f && config.perBattle > 0
    val ready get() = providers.any { it.ready }

    fun preload() = providers.forEach { it.load() }

    fun showTip(onDone: (rewarded: Boolean) -> Unit) = showFrom(0, onDone)

    private fun showFrom(start: Int, onDone: (rewarded: Boolean) -> Unit) {
        val next = (start until providers.size).firstOrNull { providers[it].ready } ?: return onDone(false)
        providers[next].show(activity) { result ->
            if (result == TipResult.Failed) showFrom(next + 1, onDone) else onDone(result == TipResult.Rewarded)
        }
    }
}

fun Float.label() = if (this % 1f == 0f) toInt().toString() else toString()

data class DevTip(val title: String, val body: String)

private val DEV_TIPS = listOf(
    DevTip("Read the diff, not the description", "Most review bugs hide in the lines nobody mentions in the PR text."),
    DevTip("Name the failure first", "Before fixing a bug, write down what input breaks it. The fix usually follows."),
    DevTip("Off by one?", "Check the first and the last element of every loop. That is where boundaries break."),
    DevTip("Null is a value too", "Ask what happens when it is empty, missing or zero before asking what happens when it works."),
    DevTip("Write your own", "Add your team's real bugs as challenges in Settings, then play them in the campaign."),
    DevTip("Rails: read the SQL log", "If a page logs the same SELECT once per row, that is an N+1. Add includes for the association."),
    DevTip("Rails: find_each for big tables", "each loads every row into memory at once. find_each loads 1,000 at a time."),
    DevTip("Rails: bang methods in transactions", "save returns false and nothing rolls back. Use save! and create! inside a transaction so a failure raises."),
    DevTip("Rails: validations are not constraints", "update_column, insert_all and raw SQL skip validations. Back important rules with null: false and unique indexes."),
    DevTip("Rails: Time.current, not Time.now", "Time.now and Date.today use the server's zone. Time.current, Date.current and Time.zone.parse use the app's zone."),
    DevTip("Rails: halt callbacks with throw", "Returning false from a before_ callback does nothing since Rails 5. Call throw(:abort)."),
    DevTip("Rails: enqueue jobs after commit", "A job enqueued in after_save can run before the row is committed. Use after_commit."),
    DevTip("Rails: params are strings", "params[:page] is \"2\", and \"false\" is truthy. Convert with to_i or ActiveModel::Type::Boolean."),
    DevTip("Rails: permit arrays explicitly", "permit(:tag_ids) silently drops an array. Write permit(tag_ids: [])."),
    DevTip("Rails: where.not skips NULL", "where.not(role: \"admin\") also drops rows where role is NULL. Add .or(where(role: nil)) if you want them."),
    DevTip("Ruby: strings are not symbols", "JSON.parse gives string keys, and \"admin\" never equals :admin. Pick one key type at each boundary."),
    DevTip("Ruby: freeze your constants", "A constant hash can still be changed in place. Call freeze on it and use merge to build a copy."),
    DevTip("Ruby: only nil and false are falsy", "0, \"\" and [] are all truthy. Use any?, empty? or present? when that is what you mean."),
)

class HouseTips(val seconds: Int = 5) : TipProvider {
    var current by mutableStateOf<DevTip?>(null)
        private set
    private var onDone: ((TipResult) -> Unit)? = null

    override val ready = true

    override fun load() = Unit

    override fun show(activity: Activity, onDone: (TipResult) -> Unit) {
        this.onDone = onDone
        current = DEV_TIPS.random()
    }

    fun finish(rewarded: Boolean) {
        current = null
        onDone?.invoke(if (rewarded) TipResult.Rewarded else TipResult.Skipped)
        onDone = null
    }
}

@Composable
fun DevTipOverlay(house: HouseTips, multiplier: Float) {
    val tip = house.current ?: return
    var left by remember(tip) { mutableIntStateOf(house.seconds) }
    LaunchedEffect(tip) {
        while (left > 0) {
            delay(1000)
            left--
        }
    }
    Scrim(maxWidth = 460.dp, dim = 0.8f) {
        TipHeader("DEV TIP", if (left > 0) "Reward in ${left}s" else "Reward ready")
        Text(tip.title, color = C.ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        Text(tip.body, color = C.muted, fontSize = 14.sp, lineHeight = 19.sp)
        RewardButton(left, multiplier) { house.finish(it) }
    }
}

@Composable
private fun TipHeader(kind: String, status: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(kind, color = C.gold, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
        Spacer(Modifier.weight(1f))
        Text(status, color = C.muted, fontSize = 12.sp)
    }
}

@Composable
private fun RewardButton(left: Int, multiplier: Float, onFinish: (rewarded: Boolean) -> Unit) {
    if (left > 0) {
        ActionButton("Skip, no bonus", Modifier.fillMaxWidth(), color = C.line, height = 42.dp, onClick = { onFinish(false) })
    } else {
        ActionButton("Collect x${multiplier.label()}", Modifier.fillMaxWidth(), color = C.good, height = 42.dp, onClick = { onFinish(true) })
    }
}
