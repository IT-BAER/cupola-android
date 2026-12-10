package com.baer.cupola.ui

import android.app.Activity
import android.app.WallpaperManager
import android.content.Context
import androidx.core.content.edit
import com.google.android.play.core.ktx.launchReview
import com.google.android.play.core.ktx.requestReview
import com.google.android.play.core.review.ReviewManagerFactory
import kotlinx.coroutines.CancellationException

/**
 * Starts the Play in-app review once, on an app open at least [MIN_OPENS] opens and [MIN_DAYS] days after the
 * first one, while Cupola is the active wallpaper. Never from a button: the API never reports whether its
 * dialog appeared (quota), so a button could do nothing.
 */
class ReviewPrompt(
    private val store: Store,
    private val now: () -> Long,
    private val isWallpaperSet: () -> Boolean,
    private val review: suspend () -> Unit,
) {
    interface Store {
        var firstOpenMs: Long
        var opens: Int
        var reviewRequested: Boolean
    }

    suspend fun onAppOpened() {
        val t = now()
        if (store.firstOpenMs == 0L) store.firstOpenMs = t
        store.opens += 1
        if (store.reviewRequested || store.opens < MIN_OPENS || t - store.firstOpenMs < MIN_DAYS * DAY_MS) return
        if (!isWallpaperSet()) return
        store.reviewRequested = true
        try {
            review()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // No Play Store or no review service: not retried.
        }
    }

    companion object {
        const val MIN_OPENS = 3
        const val MIN_DAYS = 7L
        private const val DAY_MS = 86_400_000L

        fun forActivity(activity: Activity): ReviewPrompt {
            val prefs = activity.getSharedPreferences("rate_prompt", Context.MODE_PRIVATE)
            val store = object : Store {
                override var firstOpenMs: Long
                    get() = prefs.getLong("first_open_ms", 0L)
                    set(value) = prefs.edit { putLong("first_open_ms", value) }
                override var opens: Int
                    get() = prefs.getInt("opens", 0)
                    set(value) = prefs.edit { putInt("opens", value) }
                override var reviewRequested: Boolean
                    get() = prefs.getBoolean("review_requested", false)
                    set(value) = prefs.edit { putBoolean("review_requested", value) }
            }
            val manager = ReviewManagerFactory.create(activity)
            return ReviewPrompt(
                store,
                now = System::currentTimeMillis,
                isWallpaperSet = {
                    WallpaperManager.getInstance(activity).wallpaperInfo?.packageName == activity.packageName
                },
                review = { manager.launchReview(activity, manager.requestReview()) },
            )
        }
    }
}
