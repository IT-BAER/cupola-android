package com.baer.cupola.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RatePromptTest {
    private val events = mutableListOf<String>()
    private var shown = false
    private val flag = object : RatePrompt.Flag {
        override var reviewRequested: Boolean
            get() = shown
            set(value) { shown = value }
    }

    private fun prompt(review: suspend () -> Unit = { events += "review" }) =
        RatePrompt(flag, review, openStore = { events += "store" })

    @Test
    fun firstTapStartsTheReviewLaterTapsOpenTheStore() = runTest {
        val prompt = prompt()
        prompt.rate()
        prompt.rate()
        prompt.rate()
        assertEquals(listOf("review", "store", "store"), events)
    }

    @Test
    fun reviewErrorFallsBackToTheStore() = runTest {
        prompt(review = { throw IllegalStateException("no Play") }).rate()
        assertEquals(listOf("store"), events)
        assertTrue(shown)
    }

    @Test(expected = CancellationException::class)
    fun cancellationIsNotTreatedAsAnError() = runTest {
        try {
            prompt(review = { throw CancellationException("left the screen") }).rate()
        } finally {
            assertEquals(emptyList<String>(), events)
        }
    }
}
