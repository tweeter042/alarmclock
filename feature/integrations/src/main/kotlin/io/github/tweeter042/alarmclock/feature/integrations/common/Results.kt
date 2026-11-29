package io.github.tweeter042.alarmclock.feature.integrations.common

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/**
 * Runs [block] and wraps the outcome for a `Result`-returning service: integration failures stay
 * as they are, other I/O errors become [OfflineException], anything else [ParseException].
 * Cancellation is never swallowed; time limits inside [block] use [withTimeoutOrNull] and throw
 * [TimeoutException] themselves (see [bounded]).
 */
internal suspend inline fun <T> integrationResult(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: IntegrationException) {
    Result.failure(e)
} catch (e: IOException) {
    Result.failure(OfflineException(e))
} catch (e: RuntimeException) {
    // SecurityException (permission revoked mid-call), SerializationException, provider bugs, …
    Result.failure(ParseException(e))
}

/** [block] limited to [timeoutMillis]; throws [TimeoutException] when it does not finish in time. */
internal suspend fun <T : Any> bounded(timeoutMillis: Long, block: suspend () -> T): T =
    withTimeoutOrNull(timeoutMillis) { block() } ?: throw TimeoutException()

/** Runs [block], returning null (and logging) instead of throwing. Cancellation propagates. */
internal suspend inline fun <T> orNull(log: IntegLog, what: String, block: () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    log.w("$what failed", e)
    null
}
