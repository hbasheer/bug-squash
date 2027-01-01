package com.bugsquash

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class PolicySection(val title: String, val body: String)

const val POLICY_TITLE = "Bug Squash privacy policy"
const val POLICY_UPDATED = "Last updated: 1 January 2027"
const val POLICY_INTRO = "Bug Squash is a game for Android. This page explains what the app does with your data."

val POLICY_SECTIONS = listOf(
    PolicySection(
        "Data we collect",
        "None. Bug Squash does not collect, store on a server, sell or share any personal or device data. It has no accounts, no analytics and no third-party advertising.",
    ),
    PolicySection(
        "Data stored on your phone",
        "The app keeps your game progress, settings, the puzzles you have already seen and any challenges you write yourself. The app itself never sends it anywhere. If Android backup is turned on for your Google account, Android may include it in your device backup, which only you can restore. It is removed from the phone when you clear the app's data or uninstall it.",
    ),
    PolicySection(
        "Files you export or import",
        "When you export puzzles or import challenges, the app only reads or writes the file you pick. That file goes where you choose to save or share it.",
    ),
    PolicySection(
        "Internet",
        "The game works offline and does not send anything over the internet.",
    ),
    PolicySection(
        "Children",
        "The app is made for developers aged 16 and over, and it does not knowingly collect data from anyone, including children.",
    ),
    PolicySection(
        "Changes",
        "If this policy changes, the new version will be posted on this page with a new date.",
    ),
    PolicySection(
        "Contact",
        "Questions about this policy: hasanbasher1989@gmail.com",
    ),
)

@Composable
fun PrivacyOverlay(onClose: () -> Unit) {
    Scrim(maxWidth = 640.dp, dim = 0.85f) {
        Text(POLICY_TITLE, color = C.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        SelectionContainer(Modifier.weight(1f, fill = false)) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(POLICY_UPDATED, color = C.muted, fontSize = 12.sp)
                Text(POLICY_INTRO, color = C.ink, fontSize = 14.sp, lineHeight = 19.sp)
                POLICY_SECTIONS.forEach { section ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(section.title, color = C.gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(section.body, color = C.ink, fontSize = 14.sp, lineHeight = 19.sp)
                    }
                }
            }
        }
        ActionButton("Close", Modifier.fillMaxWidth(), color = C.line, height = 42.dp, onClick = onClose)
    }
}
