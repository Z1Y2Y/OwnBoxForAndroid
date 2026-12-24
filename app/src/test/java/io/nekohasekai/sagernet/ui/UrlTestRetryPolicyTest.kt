package io.nekohasekai.sagernet.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlTestRetryPolicyTest {

    private fun plan(
        enabled: Boolean = true,
        total: Int = 20,
        passed: Int = 15,
        eligible: Int = 2,
        maxRetry: Int = 10,
        failPercent: Int = 30,
    ) = planUrlTestRetry(
        enabled = enabled,
        totalCount = total,
        passedCount = passed,
        eligibleFailureCount = eligible,
        maxRetryCount = maxRetry,
        failPercentLimit = failPercent,
    )

    @Test
    fun disabledSkipsRetry() {
        val result = plan(enabled = false)
        assertFalse(result.shouldRetry)
        assertEquals(0, result.retryCount)
    }

    @Test
    fun noEligibleFailuresSkipsRetry() {
        assertFalse(plan(eligible = 0).shouldRetry)
    }

    @Test
    fun allFailedGroupSkipsRetry() {
        assertFalse(plan(total = 5, passed = 0, eligible = 5).shouldRetry)
    }

    @Test
    fun smallGroupUpToFiveFailuresIsExemptFromPercentCap() {
        // 3 / 5 = 60% > 30%, but a batch with at most five eligible failures is exempt.
        val result = plan(total = 5, passed = 2, eligible = 3, failPercent = 30)
        assertTrue(result.shouldRetry)
        assertEquals(3, result.retryCount)

        // Even a 1% cap does not block the small-group retry.
        assertTrue(plan(total = 5, passed = 2, eligible = 3, failPercent = 1).shouldRetry)
    }

    @Test
    fun moreThanFiveFailuresOverPercentCapSkipsRetry() {
        // 9 / 20 = 45% > 30%.
        assertFalse(plan(total = 20, passed = 11, eligible = 9, maxRetry = 0, failPercent = 30).shouldRetry)
    }

    @Test
    fun moreThanFiveFailuresUnderPercentCapRetries() {
        // 8 / 100 = 8% <= 30%.
        val result = plan(total = 100, passed = 92, eligible = 8, maxRetry = 0, failPercent = 30)
        assertTrue(result.shouldRetry)
        assertEquals(8, result.retryCount)
    }

    @Test
    fun failureShareExactlyAtCapRetries() {
        // 6 / 20 = 30%, the rule only skips when strictly over the cap.
        assertTrue(plan(total = 20, passed = 14, eligible = 6, maxRetry = 0, failPercent = 30).shouldRetry)
    }

    @Test
    fun overMaxRetryCountSkipsRetry() {
        assertFalse(plan(total = 100, passed = 95, eligible = 5, maxRetry = 4).shouldRetry)
        assertTrue(plan(total = 100, passed = 95, eligible = 5, maxRetry = 5).shouldRetry)
    }

    @Test
    fun maxRetryCountZeroMeansUnlimited() {
        val result = plan(total = 10, passed = 1, eligible = 9, maxRetry = 0, failPercent = 0)
        assertTrue(result.shouldRetry)
        assertEquals(9, result.retryCount)
    }

    @Test
    fun zeroOrHundredPercentLimitDisablesTheCap() {
        assertTrue(plan(total = 100, passed = 10, eligible = 90, maxRetry = 0, failPercent = 0).shouldRetry)
        assertTrue(plan(total = 100, passed = 10, eligible = 90, maxRetry = 0, failPercent = 100).shouldRetry)
    }

    @Test
    fun invalidPreferenceValuesFallBackToDefaults() {
        assertEquals(2, normalizeUrlTestRetryConcurrent(null))
        assertEquals(2, normalizeUrlTestRetryConcurrent(0))
        assertEquals(2, normalizeUrlTestRetryConcurrent(-3))
        assertEquals(1, normalizeUrlTestRetryConcurrent(1))
        assertEquals(7, normalizeUrlTestRetryConcurrent(7))

        assertEquals(10, normalizeUrlTestRetryMaxCount(null))
        assertEquals(10, normalizeUrlTestRetryMaxCount(-1))
        assertEquals(0, normalizeUrlTestRetryMaxCount(0))
        assertEquals(15, normalizeUrlTestRetryMaxCount(15))

        assertEquals(30, normalizeUrlTestRetryFailPercent(null))
        assertEquals(30, normalizeUrlTestRetryFailPercent(-1))
        assertEquals(30, normalizeUrlTestRetryFailPercent(101))
        assertEquals(0, normalizeUrlTestRetryFailPercent(0))
        assertEquals(100, normalizeUrlTestRetryFailPercent(100))
        assertEquals(30, normalizeUrlTestRetryFailPercent(30))
    }
}
