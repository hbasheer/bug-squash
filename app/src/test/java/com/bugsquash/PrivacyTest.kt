package com.bugsquash

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class PrivacyTest {
    @Test
    fun policyInTheAppMatchesTheHostedPage() {
        val page = File("../play-store/privacy-policy.html").readText().substringAfter("<body>").substringBefore("</body>")
        val hosted = page.lines().map { it.replace(Regex("<[^>]+>"), "").trim() }.filter { it.isNotEmpty() }
        val inApp = listOf(POLICY_TITLE, POLICY_UPDATED, POLICY_INTRO) + POLICY_SECTIONS.flatMap { listOf(it.title, it.body) }
        assertEquals(hosted, inApp)
    }
}
