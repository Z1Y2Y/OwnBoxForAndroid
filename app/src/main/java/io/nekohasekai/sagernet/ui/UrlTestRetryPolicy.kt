package io.nekohasekai.sagernet.ui

internal object UrlTestRetryDefaults {
    const val CONCURRENT = 2
    const val MAX_COUNT = 10
    const val FAIL_PERCENT = 30

    // Small groups get a retry even when the failure share is over the cap.
    const val PERCENT_CAP_MIN_FAILURES = 5

    // Pause between round one and the retry pass so a short network blip can settle.
    const val RETRY_DELAY_MS = 1500L
}

internal data class UrlTestRetryPlan(
    val shouldRetry: Boolean,
    val retryCount: Int,
)

internal fun normalizeUrlTestRetryConcurrent(value: Int?): Int =
    if (value != null && value >= 1) value else UrlTestRetryDefaults.CONCURRENT

internal fun normalizeUrlTestRetryMaxCount(value: Int?): Int =
    if (value != null && value >= 0) value else UrlTestRetryDefaults.MAX_COUNT

internal fun normalizeUrlTestRetryFailPercent(value: Int?): Int =
    if (value != null && value in 0..100) value else UrlTestRetryDefaults.FAIL_PERCENT

// Errors that will fail the same way on a second attempt: certificates, credentials,
// NXDOMAIN, an explicit refusal, missing plugins/unsupported features, bad config.
private val PERMANENT_URL_TEST_ERROR_MARKERS = listOf(
    "x509",
    "certificate",
    "unknown authority",
    "self-signed",
    "self signed",
    "expired",
    "hostname mismatch",
    "doesn't match",
    "not valid for",
    "authenticat",
    "unauthorized",
    "forbidden",
    "invalid user",
    "password",
    "no such host",
    "nxdomain",
    "connection refused",
    "refused",
    "unsupported",
    "not supported",
    "plugin",
    "unknown method",
    "invalid config",
    "config error",
    "parse config",
    "decode config",
)

// Errors that are usually a momentary hiccup: timeouts, dropped streams, resets.
private val TRANSIENT_URL_TEST_ERROR_MARKERS = listOf(
    "timeout",
    "timed out",
    "deadline exceeded",
    "context deadline",
    "eof",
    "connection reset",
    "reset by peer",
    "broken pipe",
    "network is unreachable",
    "network unreachable",
    "no route to host",
    "stream reset",
    "stream error",
    "idle timeout",
    "no recent network activity",
    "handshake did not complete",
    "connection lost",
)

/**
 * Classify a round-one URL-test error as worth a second attempt.
 *
 * Permanent markers win over transient ones, so "x509: certificate has expired" is never
 * retried even if the wrapping message also mentions a dial. Errors that match neither
 * list (including a blank error) are treated as transient: this keeps the previous patch-40
 * behaviour of retrying every status-3 failure for anything we do not recognise.
 */
internal fun isTransientUrlTestError(error: String?): Boolean {
    val text = error?.lowercase()?.trim().orEmpty()
    if (text.isEmpty()) return true
    if (PERMANENT_URL_TEST_ERROR_MARKERS.any { text.contains(it) }) return false
    if (TRANSIENT_URL_TEST_ERROR_MARKERS.any { text.contains(it) }) return true
    return true
}

/** One round-one failure considered for the retry pass. */
internal data class UrlTestRetryCandidate(
    val id: Long,
    val originalIndex: Int,
    /** Latency from the last successful test before this run, or null when it was not good. */
    val previousPing: Int?,
)

/**
 * Order retry candidates so that the first N are the most likely to recover: nodes that
 * were good before this run first (lower previous latency first), then everything else,
 * each in the original group order.
 */
internal fun orderUrlTestRetryCandidates(candidates: List<UrlTestRetryCandidate>): List<UrlTestRetryCandidate> =
    candidates.sortedWith(
        compareBy<UrlTestRetryCandidate> { if (it.previousPing != null && it.previousPing > 0) 0 else 1 }
            .thenBy { it.previousPing?.takeIf { ping -> ping > 0 } ?: Int.MAX_VALUE }
            .thenBy { it.originalIndex }
    )

/**
 * Decide whether a second, low-concurrency pass should retry the transient URL-test
 * failures from round one, and how many of them.
 *
 * eligibleFailureCount counts only status-3 failures whose error is transient.
 * The percentage cap treats a large share of transient failures as a whole-network problem
 * and skips the retry; it only applies to batches with more than five eligible failures, so
 * a small group where most nodes failed still gets one more chance. A limit of 0 or 100
 * disables the cap. maxRetryCount caps how many candidates are retried (the first N in
 * [orderUrlTestRetryCandidates] order); 0 means unlimited.
 */
internal fun planUrlTestRetry(
    enabled: Boolean,
    totalCount: Int,
    passedCount: Int,
    eligibleFailureCount: Int,
    maxRetryCount: Int,
    failPercentLimit: Int,
): UrlTestRetryPlan {
    if (!enabled || eligibleFailureCount <= 0 || passedCount <= 0) {
        return UrlTestRetryPlan(false, 0)
    }
    if (failPercentLimit in 1..99 &&
        eligibleFailureCount > UrlTestRetryDefaults.PERCENT_CAP_MIN_FAILURES &&
        eligibleFailureCount.toLong() * 100L > totalCount.toLong() * failPercentLimit.toLong()
    ) {
        return UrlTestRetryPlan(false, 0)
    }
    val retryCount = if (maxRetryCount > 0) minOf(eligibleFailureCount, maxRetryCount) else eligibleFailureCount
    return UrlTestRetryPlan(true, retryCount)
}
