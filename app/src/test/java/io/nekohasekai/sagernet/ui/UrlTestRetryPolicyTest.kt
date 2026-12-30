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
    fun overMaxRetryCountRetriesOnlyTheFirstN() {
        val capped = plan(total = 100, passed = 95, eligible = 5, maxRetry = 4)
        assertTrue(capped.shouldRetry)
        assertEquals(4, capped.retryCount)
        val exact = plan(total = 100, passed = 95, eligible = 5, maxRetry = 5)
        assertTrue(exact.shouldRetry)
        assertEquals(5, exact.retryCount)
        val under = plan(total = 100, passed = 95, eligible = 3, maxRetry = 10)
        assertEquals(3, under.retryCount)
    }

    @Test
    fun percentCapStillWinsOverFirstN() {
        // 9 / 20 = 45% > 30%: a whole-network anomaly is not rescued by retrying only the first N.
        val result = plan(total = 20, passed = 11, eligible = 9, maxRetry = 3, failPercent = 30)
        assertFalse(result.shouldRetry)
        assertEquals(0, result.retryCount)
    }

    @Test
    fun transientErrorsAreRetried() {
        listOf(
            "URL test timeout",
            "context deadline exceeded",
            "Get \"https://www.gstatic.com/generate_204\": dial tcp 1.2.3.4:443: i/o timeout",
            "net/http: TLS handshake timeout",
            "EOF",
            "unexpected EOF",
            "read tcp 10.0.0.2:5555->1.2.3.4:443: read: connection reset by peer",
            "write: broken pipe",
            "dial udp: connect: network is unreachable",
            "dial tcp: connect: no route to host",
            "http2: stream reset",
            "timeout: no recent network activity",
            "awg: handshake wait timeout",
            "java.util.concurrent.TimeoutException: URL test timeout",
        ).forEach { error ->
            assertTrue("should retry: $error", isTransientUrlTestError(error))
        }
    }

    @Test
    fun permanentErrorsAreNotRetried() {
        listOf(
            "x509: certificate signed by unknown authority",
            "tls: failed to verify certificate: x509: certificate has expired or is not yet valid",
            "x509: certificate is valid for a.example, not b.example",
            "authentication failed",
            "401 Unauthorized",
            "invalid user",
            "wrong password",
            "dial tcp: lookup bad.example: no such host",
            "NXDOMAIN",
            "dial tcp 1.2.3.4:443: connect: connection refused",
            "unsupported protocol",
            "plugin obfs-local not found",
            "invalid config: missing server",
        ).forEach { error ->
            assertFalse("should not retry: $error", isTransientUrlTestError(error))
        }
    }

    @Test
    fun unknownOrBlankErrorsStayRetriedLikeBefore() {
        assertTrue(isTransientUrlTestError(null))
        assertTrue(isTransientUrlTestError(""))
        assertTrue(isTransientUrlTestError("something odd happened"))
    }

    @Test
    fun retryCandidatesPreferLastKnownGoodThenOriginalOrder() {
        val ordered = orderUrlTestRetryCandidates(
            listOf(
                UrlTestRetryCandidate(id = 10, originalIndex = 0, previousPing = null),
                UrlTestRetryCandidate(id = 11, originalIndex = 1, previousPing = 300),
                UrlTestRetryCandidate(id = 12, originalIndex = 2, previousPing = null),
                UrlTestRetryCandidate(id = 13, originalIndex = 3, previousPing = 80),
                UrlTestRetryCandidate(id = 14, originalIndex = 4, previousPing = 0),
                UrlTestRetryCandidate(id = 15, originalIndex = 5, previousPing = 80),
            )
        ).map { it.id }
        assertEquals(listOf(13L, 15L, 11L, 10L, 12L, 14L), ordered)
    }

    @Test
    fun retryDelayIsShortAndPositive() {
        assertEquals(500L, UrlTestRetryDefaults.RETRY_DELAY_MS)
    }

    @Test
    fun retryWaitsForRoundOneInstancesWithABoundedPoll() {
        assertEquals(100L, UrlTestRetryDefaults.INSTANCE_DRAIN_POLL_MS)
        assertEquals(8000L, UrlTestRetryDefaults.INSTANCE_DRAIN_MAX_WAIT_MS)
    }

    @Test
    fun retryRunsTwoAtATimeByDefault() {
        assertEquals(2, UrlTestRetryDefaults.CONCURRENT)
    }

    @Test
    fun retryTimeoutIsLongerButBounded() {
        // min(2x, +5 s), floored at 5 s.
        assertEquals(5000, urlTestRetryTimeoutMillis(1000))
        assertEquals(5000, urlTestRetryTimeoutMillis(2500))
        assertEquals(6000, urlTestRetryTimeoutMillis(3000))
        assertEquals(10000, urlTestRetryTimeoutMillis(5000))
        assertEquals(13000, urlTestRetryTimeoutMillis(8000))
        assertEquals(35000, urlTestRetryTimeoutMillis(30000))
        assertEquals(5000, urlTestRetryTimeoutMillis(0))
        assertEquals(5000, urlTestRetryTimeoutMillis(-1))
    }

    @Test
    fun secondAttemptOnlyForFastTransientFailureOnFirstAttempt() {
        assertEquals(2, UrlTestRetryDefaults.MAX_ATTEMPTS_PER_NODE)
        assertEquals(300L, UrlTestRetryDefaults.SECOND_ATTEMPT_DELAY_MS)
        // Fast transient failures get one more attempt.
        assertTrue(shouldRetryAttemptAgain(1, 3, "read: connection reset by peer", 120L, 6000))
        assertTrue(shouldRetryAttemptAgain(1, 3, "unexpected EOF", 300L, 6000))
        assertTrue(shouldRetryAttemptAgain(1, 3, "dial tcp 1.2.3.4:443: connect: connection refused", 50L, 6000))
        assertTrue(shouldRetryAttemptAgain(1, 3, "remote error: tls: handshake failure", 400L, 6000))
        assertTrue(shouldRetryAttemptAgain(1, 3, "write: broken pipe", 10L, 6000))
        // Timeouts are final: by message...
        assertFalse(shouldRetryAttemptAgain(1, 3, "URL test timeout", 6100L, 6000))
        assertFalse(shouldRetryAttemptAgain(1, 3, "context deadline exceeded", 100L, 6000))
        assertFalse(shouldRetryAttemptAgain(1, 3, "net/http: TLS handshake timeout", 100L, 6000))
        assertFalse(shouldRetryAttemptAgain(1, 3, "dial tcp: i/o timeout", 100L, 6000))
        // ...or by duration (used at least half of the retry timeout).
        assertFalse(shouldRetryAttemptAgain(1, 3, "connection reset by peer", 3000L, 6000))
        assertFalse(shouldRetryAttemptAgain(1, 3, null, 5900L, 6000))
        // A fast blank/unknown error is treated as transient.
        assertTrue(shouldRetryAttemptAgain(1, 3, null, 200L, 6000))
        // Never a third attempt, never for success/plugin/permanent errors.
        assertFalse(shouldRetryAttemptAgain(2, 3, "connection reset by peer", 100L, 6000))
        assertFalse(shouldRetryAttemptAgain(1, 1, null, 100L, 6000))
        assertFalse(shouldRetryAttemptAgain(1, 2, "plugin not found", 100L, 6000))
        assertFalse(shouldRetryAttemptAgain(1, 3, "x509: certificate signed by unknown authority", 100L, 6000))
    }

    @Test
    fun timeoutErrorsAreRecognised() {
        listOf(
            "URL test timeout",
            "java.util.concurrent.TimeoutException: URL test timeout",
            "context deadline exceeded",
            "net/http: TLS handshake timeout",
            "dial tcp 1.2.3.4:443: i/o timeout",
            "operation timed out",
            "timeout: no recent network activity",
        ).forEach { assertTrue("timeout: $it", isUrlTestTimeoutError(it)) }
        listOf("EOF", "connection reset by peer", "connection refused", "tls: handshake failure", null, "")
            .forEach { assertFalse("not timeout: $it", isUrlTestTimeoutError(it)) }
    }

    @Test
    fun fourTimedOutNodesFinishInAboutTwoRetryTimeoutsAtConcurrencyTwo() {
        // Each timed-out node now costs one attempt (no second attempt, no 300 ms pause), so with
        // two workers four nodes take two rounds of one retry timeout each.
        val retryTimeout = urlTestRetryTimeoutMillis(3000).toLong()
        val perNode = if (shouldRetryAttemptAgain(1, 3, "URL test timeout", retryTimeout, retryTimeout.toInt())) {
            2 * retryTimeout + UrlTestRetryDefaults.SECOND_ATTEMPT_DELAY_MS
        } else {
            retryTimeout
        }
        val rounds = (4 + UrlTestRetryDefaults.CONCURRENT - 1) / UrlTestRetryDefaults.CONCURRENT
        assertEquals(2 * retryTimeout, rounds * perNode)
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
        // A stored value of 1 stays 1.
        assertEquals(1, normalizeUrlTestRetryConcurrent(1))
        assertEquals(2, normalizeUrlTestRetryConcurrent(2))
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
