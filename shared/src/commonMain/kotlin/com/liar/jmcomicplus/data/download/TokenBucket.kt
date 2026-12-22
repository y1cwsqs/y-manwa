package com.liar.jmcomicplus.data.download

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.TimeSource

/**
 * 令牌桶限速器。
 * 并发下载时会有多个协程同时 acquire，内部状态必须加锁，否则 tokens 会竞态透支。
 */
class TokenBucket(
    private val limitBytesPerSecond: () -> Long,
) {
    private var tokens = 0.0
    private var lastRefillAt: TimeSource.Monotonic.ValueTimeMark? = null
    private val mutex = Mutex()

    suspend fun acquire(bytes: Int) {
        var remaining = bytes.toLong()
        while (remaining > 0) {
            val limit = limitBytesPerSecond()
            if (limit <= 0L) return
            val granted = mutex.withLock {
                val last = lastRefillAt
                if (last == null) {
                    lastRefillAt = TimeSource.Monotonic.markNow()
                    tokens = limit.toDouble()
                } else {
                    val elapsedMillis = last.elapsedNow().inWholeMilliseconds
                    if (elapsedMillis > 0) {
                        tokens += elapsedMillis / 1000.0 * limit
                        lastRefillAt = TimeSource.Monotonic.markNow()
                        if (tokens > limit) tokens = limit.toDouble()
                    }
                }
                // A page can be bigger than the one-second bucket. Consume available
                // chunks rather than waiting for a token balance that can never exist.
                val amount = minOf(remaining, tokens.toLong(), limit)
                tokens -= amount
                amount
            }
            remaining -= granted
            if (remaining > 0) delay(REFILL_INTERVAL_MILLIS)
        }
    }

    private companion object {
        const val REFILL_INTERVAL_MILLIS = 50L
    }
}
