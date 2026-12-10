package com.baer.cupola.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewPromptTest {
    private val day = 86_400_000L
    private var now = 1_000L * day
    private var wallpaperSet = true
    private var reviews = 0
    private val store = object : ReviewPrompt.Store {
        override var firstOpenMs = 0L
        override var opens = 0
        override var reviewRequested = false
    }

    private fun prompt(review: suspend () -> Unit = { reviews++ }) =
        ReviewPrompt(store, now = { now }, isWallpaperSet = { wallpaperSet }, review = review)

    private suspend fun openOnDays(vararg days: Int, review: suspend () -> Unit = { reviews++ }) {
        val start = now
        for (d in days) {
            now = start + d * day
            prompt(review).onAppOpened()
        }
    }

    @Test
    fun asksOnTheThirdOpenAfterSevenDays() = runTest {
        openOnDays(0, 3, 7)
        assertEquals(1, reviews)
    }

    @Test
    fun notBeforeSevenDays() = runTest {
        openOnDays(0, 1, 2, 3, 6)
        assertEquals(0, reviews)
    }

    @Test
    fun notBeforeTheThirdOpen() = runTest {
        openOnDays(0, 8)
        assertEquals(0, reviews)
    }

    @Test
    fun notWhileCupolaIsNotTheWallpaper() = runTest {
        wallpaperSet = false
        openOnDays(0, 3, 7, 8)
        assertEquals(0, reviews)
        wallpaperSet = true
        openOnDays(9)
        assertEquals(1, reviews)
    }

    @Test
    fun asksOnlyOnce() = runTest {
        openOnDays(0, 3, 7, 8, 30)
        assertEquals(1, reviews)
    }

    @Test
    fun reviewErrorIsNotRetried() = runTest {
        openOnDays(0, 3, 7, review = { throw IllegalStateException("no Play") })
        openOnDays(8)
        assertEquals(0, reviews)
        assertTrue(store.reviewRequested)
    }

    @Test(expected = CancellationException::class)
    fun cancellationIsPassedOn() = runTest {
        openOnDays(0, 3)
        openOnDays(7, review = { throw CancellationException("left the screen") })
    }
}
