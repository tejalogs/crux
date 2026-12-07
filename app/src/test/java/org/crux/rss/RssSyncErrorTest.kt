package org.crux.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.crux.data.network.NonPublicUrlException
import org.crux.data.network.PublicUrlValidator
import kotlin.test.assertFailsWith
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownServiceException

class RssSyncErrorTest {
    @Test
    fun classifiesCommonFailures() {
        assertEquals(RssSyncError.Timeout, SocketTimeoutException().toRssSyncError())
        assertEquals(RssSyncError.Unreachable, IOException("boom").toRssSyncError())
        assertEquals(RssSyncError.CleartextBlocked, IOException(UnknownServiceException("cleartext")).toRssSyncError())
        assertEquals(RssSyncError.NotAFeed, RssFeedParseException("Unsupported feed root tag: <html>").toRssSyncError())
        assertEquals(RssSyncError.Other, IllegalArgumentException("bad url").toRssSyncError())
        assertEquals(RssSyncError.Other, IllegalStateException("x").toRssSyncError())
    }

    @Test
    fun publicUrlRefusalIsUnreachableNotNotAFeed() {
        assertEquals(RssSyncError.Unreachable, NonPublicUrlException().toRssSyncError())
        assertEquals(RssSyncError.Unreachable, RuntimeException(NonPublicUrlException()).toRssSyncError())
        assertTrue(NonPublicUrlException() is IllegalArgumentException)
        assertFailsWith<NonPublicUrlException> { PublicUrlValidator.requireSafePublicHttpUrl("http://127.0.0.1/feed") }
    }

    @Test
    fun storedCodesRoundTrip() {
        listOf(
            RssSyncError.Timeout,
            RssSyncError.Unreachable,
            RssSyncError.NotAFeed,
            RssSyncError.CleartextBlocked,
            RssSyncError.Http(404),
            RssSyncError.Other,
        ).forEach { assertEquals(it, parseStoredRssSyncError(it.toStoredCode())) }
        assertNull(parseStoredRssSyncError(null))
        assertEquals(RssSyncError.Other, parseStoredRssSyncError("HTTP 404 legacy text"))
    }
}
