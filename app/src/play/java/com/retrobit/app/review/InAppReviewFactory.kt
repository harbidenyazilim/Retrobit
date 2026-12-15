package com.retrobit.app.review

import android.app.Activity
import com.google.android.play.core.review.ReviewManagerFactory

object InAppReview {
    fun requestAndLaunch(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        runCatching {
            val manager = ReviewManagerFactory.create(activity)
            manager.requestReviewFlow().addOnCompleteListener { task ->
                if (!task.isSuccessful || activity.isFinishing || activity.isDestroyed) return@addOnCompleteListener
                runCatching {
                    manager.launchReviewFlow(activity, task.result)
                }
            }
        }
    }
}
