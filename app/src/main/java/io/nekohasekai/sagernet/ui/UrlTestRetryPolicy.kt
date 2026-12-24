package io.nekohasekai.sagernet.ui

internal object UrlTestRetryDefaults {
    const val CONCURRENT = 2
    const val MAX_COUNT = 10
    const val FAIL_PERCENT = 30

    // Small groups get a retry even when the failure share is over the cap.
    const val PERCENT_CAP_MIN_FAILURES = 5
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

/**
 * Decide whether a second, low-concurrency pass should retry the transient URL-test
 * failures from round one.
 *
 * Percentage limits only apply to batches with more than five eligible failures, so a
 * small group where most nodes failed transiently still gets one more chance. A limit
 * of 0 or 100 disables the percentage cap; maxRetryCount 0 means unlimited.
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
    if (maxRetryCount > 0 && eligibleFailureCount > maxRetryCount) {
        return UrlTestRetryPlan(false, 0)
    }
    if (failPercentLimit in 1..99 &&
        eligibleFailureCount > UrlTestRetryDefaults.PERCENT_CAP_MIN_FAILURES &&
        eligibleFailureCount.toLong() * 100L > totalCount.toLong() * failPercentLimit.toLong()
    ) {
        return UrlTestRetryPlan(false, 0)
    }
    return UrlTestRetryPlan(true, eligibleFailureCount)
}
