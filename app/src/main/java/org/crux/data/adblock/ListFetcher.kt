package org.crux.data.adblock

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** The publisher's host did not even take the call, so asking it for another list is no use just now. */
internal class HostUnreachable(
    cause: IOException,
) : IOException(cause)

/**
 * Fetches one list from its publisher, by the rules `CommunityListsUpdater` keeps for the five
 * sites: encrypted and only from the publishers' own hosts, no redirects, nothing in the request
 * that tells one phone from another, only when the text changed, and never in place of a good copy
 * unless the new one looks like a filter list.
 */
internal class ListFetcher(
    private val store: ListStore,
    private val now: () -> Long = System::currentTimeMillis,
    private val connect: (String) -> HttpURLConnection = { URL(it).openConnection() as HttpURLConnection },
    private val allowed: (URL) -> Boolean = ::isListAddress,
) {
    /** Brings the saved copy of [list] up to date, or throws and leaves it as it was. Waits for the network. */
    fun fetch(list: BrowserList) {
        check(allowed(URL(list.url))) { "Not a list's address" }
        val connection = connect(list.url)
        try {
            prepare(connection, store.etag(list))
            reach(connection)
            val code = connection.responseCode
            check(allowed(connection.url)) { "Answered by another address" }
            when (code) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> {
                    check(store.has(list)) { "Nothing saved that could be unchanged" }
                    store.confirm(list, now())
                }

                HttpURLConnection.HTTP_OK -> {
                    val look = receive(connection.inputStream, store.arriving(list))
                    // Android checks this itself for a plain answer, and tells no length for a compressed one.
                    val promised = connection.contentLengthLong
                    check(promised < 0 || promised == look.bytes) { "The list broke off" }
                    check(look.isFilterList && look.lines >= list.minLines) { "Not a filter list" }
                    store.keep(list, connection.getHeaderField("ETag"), now())
                }

                else -> {
                    error("Server returned code $code")
                }
            }
        } finally {
            connection.disconnect()
            store.arriving(list).delete()
        }
    }

    private fun prepare(
        connection: HttpURLConnection,
        etag: String?,
    ) {
        connection.requestMethod = "GET"
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.instanceFollowRedirects = false
        // Android's own default would name the phone's model.
        connection.setRequestProperty("User-Agent", USER_AGENT)
        if (etag != null) connection.setRequestProperty("If-None-Match", etag)
    }

    private fun reach(connection: HttpURLConnection) =
        try {
            connection.connect()
        } catch (e: IOException) {
            throw HostUnreachable(e)
        }

    /** Writes the text to [target] as it comes, so a large list never sits in memory whole. */
    private fun receive(
        input: InputStream,
        target: File,
    ): ListLook {
        val look = ListLook()
        input.use { from ->
            target.outputStream().use { to ->
                val buffer = ByteArray(BUFFER_BYTES)
                while (true) {
                    val count = from.read(buffer)
                    if (count < 0) break
                    look.see(buffer, count)
                    check(look.bytes <= MAX_BYTES) { "List is too large" }
                    to.write(buffer, 0, count)
                }
            }
        }
        return look
    }

    private companion object {
        const val USER_AGENT = "Crux-Android-App"

        /** For each of the host's addresses, and these hosts have four or more. */
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 20_000
        const val BUFFER_BYTES = 32 * 1024

        /** The largest list today has 2.2 MB. */
        const val MAX_BYTES = 12L * 1024 * 1024
    }
}

/** What an arriving text looks like so far. */
private class ListLook {
    var bytes = 0L
        private set
    var lines = 0
        private set
    private var first: Char? = null

    /** Every list begins with its header, `[Adblock Plus 2.0]` or `! Title: ...`; an error page does not. */
    val isFilterList: Boolean get() = first == '[' || first == '!'

    fun see(
        buffer: ByteArray,
        count: Int,
    ) {
        bytes += count
        for (index in 0 until count) {
            val char = buffer[index].toInt().toChar()
            if (char == '\n') lines++
            // A byte order mark (three bytes above 127) may stand in front.
            if (first == null && char in '!'..'~') first = char
        }
    }
}
