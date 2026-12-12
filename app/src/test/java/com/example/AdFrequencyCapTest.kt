package com.example

import com.example.core.AdFrequencyCapPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdFrequencyCapTest {

    @Test
    fun interstitialPolicy_enforces10MinCooldownMax3PerSessionAndMin10Questions() {
        val policy = AdFrequencyCapPolicy(
            cooldownMs = 10L * 60L * 1000L,
            maxPerSession = 3,
            minQuizQuestionCount = 10
        )

        val t0 = 1_000_000_000L

        // Short drill (< 10 Qs) never shows interstitial
        assertFalse(policy.canShowInterstitial(nowMs = t0, questionCount = 9, isAdFree = false, flagEnabled = true))

        // Disabled flag or ad-free user never shows interstitial
        assertFalse(policy.canShowInterstitial(nowMs = t0, questionCount = 15, isAdFree = true, flagEnabled = true))
        assertFalse(policy.canShowInterstitial(nowMs = t0, questionCount = 15, isAdFree = false, flagEnabled = false))

        // 1st valid completion (>= 10 Qs)
        assertTrue(policy.canShowInterstitial(nowMs = t0, questionCount = 10, isAdFree = false, flagEnabled = true))
        policy.recordImpression(t0)
        assertEquals(1, policy.getSessionCount())

        // Within 10-minute cooldown -> blocked
        val tPlus5Min = t0 + 5L * 60L * 1000L
        assertFalse(policy.canShowInterstitial(nowMs = tPlus5Min, questionCount = 25, isAdFree = false, flagEnabled = true))

        // After 10-minute cooldown -> allowed (#2)
        val tPlus11Min = t0 + 11L * 60L * 1000L
        assertTrue(policy.canShowInterstitial(nowMs = tPlus11Min, questionCount = 25, isAdFree = false, flagEnabled = true))
        policy.recordImpression(tPlus11Min)
        assertEquals(2, policy.getSessionCount())

        // After another 10-minute cooldown -> allowed (#3)
        val tPlus22Min = tPlus11Min + 11L * 60L * 1000L
        assertTrue(policy.canShowInterstitial(nowMs = tPlus22Min, questionCount = 25, isAdFree = false, flagEnabled = true))
        policy.recordImpression(tPlus22Min)
        assertEquals(3, policy.getSessionCount())

        // 4th attempt in same session -> blocked by max 3 per session cap even after cooldown
        val tPlus40Min = tPlus22Min + 18L * 60L * 1000L
        assertFalse(policy.canShowInterstitial(nowMs = tPlus40Min, questionCount = 25, isAdFree = false, flagEnabled = true))
    }
}
