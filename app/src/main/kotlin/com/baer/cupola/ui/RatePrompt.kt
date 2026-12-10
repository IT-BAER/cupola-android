package com.baer.cupola.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import androidx.core.net.toUri
import com.google.android.play.core.ktx.launchReview
import com.google.android.play.core.ktx.requestReview
import com.google.android.play.core.review.ReviewManagerFactory
import kotlinx.coroutines.CancellationException

/**
 * The first tap starts the Play in-app review, every later tap opens the store page.
 * The review API never reports whether its dialog appeared (quota), so later taps cannot wait for it.
 */
class RatePrompt(
    private val flag: Flag,
    private val review: suspend () -> Unit,
    private val openStore: () -> Unit,
) {
    interface Flag {
        var reviewRequested: Boolean
    }

    suspend fun rate() {
        if (flag.reviewRequested) return openStore()
        flag.reviewRequested = true
        try {
            review()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            openStore()
        }
    }

    companion object {
        const val STORE_URL = "https://play.google.com/store/apps/details?id=com.baer.cupola"

        fun forActivity(activity: Activity): RatePrompt {
            val prefs = activity.getSharedPreferences("rate_prompt", Context.MODE_PRIVATE)
            val flag = object : Flag {
                override var reviewRequested: Boolean
                    get() = prefs.getBoolean("review_requested", false)
                    set(value) = prefs.edit { putBoolean("review_requested", value) }
            }
            val manager = ReviewManagerFactory.create(activity)
            return RatePrompt(
                flag,
                review = { manager.launchReview(activity, manager.requestReview()) },
                openStore = { activity.startActivity(Intent(Intent.ACTION_VIEW, STORE_URL.toUri())) },
            )
        }
    }
}
