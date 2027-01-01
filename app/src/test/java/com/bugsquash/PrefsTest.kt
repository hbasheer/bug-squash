package com.bugsquash

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PrefsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun reviewQuestionsAreOnForNewPlayers() {
        assertTrue(Prefs(context).reviews)
    }

    @Test
    fun turningReviewQuestionsOffSurvivesARestart() {
        Prefs(context).reviews = false
        assertFalse(Prefs(context).reviews)
    }

    @Test
    fun turningReviewQuestionsBackOnSurvivesARestart() {
        Prefs(context).reviews = false
        Prefs(context).reviews = true
        assertTrue(Prefs(context).reviews)
    }
}
