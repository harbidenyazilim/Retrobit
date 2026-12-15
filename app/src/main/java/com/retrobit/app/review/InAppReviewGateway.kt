package com.retrobit.app.review

/** Pure eligibility rules for triggering the Google Play In-App Review sheet. */
object InAppReviewPolicy {
    const val MIN_COUNTED_SESSION_SECONDS = 60L
    const val MIN_QUALIFYING_SESSION_SECONDS = 120L
    const val MIN_COMPLETED_SESSIONS = 3
    const val MIN_TOTAL_PLAY_SECONDS = 900L // 15 minutes
    const val MAX_LIFETIME_PROMPTS = 3
    const val COOLDOWN_MS = 45L * 24L * 60L * 60L * 1000L // 45 days

    fun countsAsSession(sessionSeconds: Long): Boolean =
        sessionSeconds >= MIN_COUNTED_SESSION_SECONDS

    fun qualifiesForPrompt(sessionSeconds: Long): Boolean =
        sessionSeconds >= MIN_QUALIFYING_SESSION_SECONDS

    fun shouldPrompt(
        pendingPrompt: Boolean,
        completedSessions: Int,
        totalPlaySeconds: Long,
        promptCount: Int,
        lastPromptMs: Long,
        nowMs: Long
    ): Boolean {
        if (!pendingPrompt) return false
        if (completedSessions < MIN_COMPLETED_SESSIONS) return false
        if (totalPlaySeconds < MIN_TOTAL_PLAY_SECONDS) return false
        if (promptCount >= MAX_LIFETIME_PROMPTS) return false
        if (lastPromptMs > 0L && nowMs - lastPromptMs < COOLDOWN_MS) return false
        return true
    }
}
