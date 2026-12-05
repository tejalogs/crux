package org.crux.data.network

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLBuilder
import io.ktor.http.takeFrom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext

private const val MAX_PUBLIC_REDIRECTS = 5

/**
 * Runs the validator's blocking DNS lookups outside the caller's job. A stalled resolver ignores
 * cancellation, so if the lookup ran inside the caller, a withTimeoutOrNull around getPublic would
 * wait for the resolver instead of giving up on time. Detached, the caller stops waiting at once and
 * the stuck lookup finishes later on its own, with its result thrown away.
 */
private val publicDnsCheckScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

internal suspend fun <T> runPublicDnsCheckCancellable(check: () -> T): T {
    val job = publicDnsCheckScope.async { check() }
    try {
        return job.await()
    } finally {
        job.cancel()
    }
}

internal suspend fun requireSafePublicHttpUrlCancellable(
    url: String,
    check: (String) -> String = PublicUrlValidator::requireSafePublicHttpUrl,
): String = runPublicDnsCheckCancellable { check(url) }

/** Full (DNS-resolving) public-URL check that the caller can stop waiting on at any time. */
internal suspend fun isSafePublicHttpUrlCancellable(url: String): Boolean =
    runPublicDnsCheckCancellable { PublicUrlValidator.isSafePublicHttpUrl(url) }

private val REDIRECT_STATUSES =
    setOf(
        HttpStatusCode.MovedPermanently,
        HttpStatusCode.Found,
        HttpStatusCode.SeeOther,
        HttpStatusCode.TemporaryRedirect,
        HttpStatusCode.PermanentRedirect,
    )

/**
 * A client for untrusted, user- or feed-supplied URLs. Redirects are followed by [getPublic],
 * never by the engine, so every hop is checked against [PublicUrlValidator].
 */
public fun publicWebClient(): HttpClient =
    ktorClient {
        followRedirects = false
    }

/**
 * GET [url] following up to [MAX_PUBLIC_REDIRECTS] redirects, refusing any hop that points at
 * localhost, a private network or another non-public address. Without this, a feed or article
 * host could answer with a redirect into the user's home network.
 */
public suspend fun HttpClient.getPublic(
    url: String,
    block: HttpRequestBuilder.() -> Unit = {},
): HttpResponse =
    // The validator resolves DNS, which Android forbids on the main thread; the request itself
    // also stays off Main.
    withContext(Dispatchers.IO) {
        var current = requireSafePublicHttpUrlCancellable(url)
        repeat(MAX_PUBLIC_REDIRECTS + 1) {
            val response = get(current, block)
            if (response.status !in REDIRECT_STATUSES) return@withContext response
            val location =
                response.headers[HttpHeaders.Location]
                    ?: return@withContext response
            current = requireSafePublicHttpUrlCancellable(resolveRedirect(current, location))
        }
        throw IllegalStateException("Too many redirects.")
    }

internal fun resolveRedirect(
    base: String,
    location: String,
): String = URLBuilder(base).takeFrom(location).buildString()
