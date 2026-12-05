package org.crux.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PublicHttpCancellableTest {
    @Test
    fun blockingCheckDoesNotHoldUpTheTimeout() {
        val latch = CountDownLatch(1)
        try {
            val start = System.nanoTime()
            val result =
                runBlocking(Dispatchers.Default) {
                    withTimeoutOrNull(100) {
                        requireSafePublicHttpUrlCancellable("https://example.com/feed") {
                            latch.await(30, TimeUnit.SECONDS)
                            it
                        }
                    }
                }
            val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)
            assertNull(result)
            assertTrue(elapsedMs < 5_000, "timeout waited ${elapsedMs}ms for the blocked check")
        } finally {
            latch.countDown()
        }
    }

    @Test
    fun checkResultIsReturnedWhenItFinishes() {
        val result =
            runBlocking {
                requireSafePublicHttpUrlCancellable("https://example.com/feed") { it.uppercase() }
            }
        assertEquals("HTTPS://EXAMPLE.COM/FEED", result)
    }
}
