package com.retrobit.app.review

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InAppReviewPolicyTest {

    @Test
    fun blocksPromptUntilMinimumSessionsAndPlaytimeReached() {
        val now = 1_750_000_000_000L
        assertFalse(InAppReviewPolicy.shouldPrompt(false, 5, 3600L, 0, 0L, now))
        assertFalse(InAppReviewPolicy.shouldPrompt(true, 2, 3600L, 0, 0L, now))
        assertFalse(InAppReviewPolicy.shouldPrompt(true, 3, 899L, 0, 0L, now))
        assertTrue(InAppReviewPolicy.shouldPrompt(true, 3, 900L, 0, 0L, now))
    }

    @Test
    fun enforcesCooldownAndLifetimeCap() {
        val last = 1_700_000_000_000L
        val tooSoon = last + InAppReviewPolicy.COOLDOWN_MS - 1_000L
        val afterCooldown = last + InAppReviewPolicy.COOLDOWN_MS
        assertFalse(InAppReviewPolicy.shouldPrompt(true, 6, 4000L, 1, last, tooSoon))
        assertTrue(InAppReviewPolicy.shouldPrompt(true, 6, 4000L, 1, last, afterCooldown))
        assertFalse(InAppReviewPolicy.shouldPrompt(true, 10, 9000L, 3, last, afterCooldown))
    }
}
