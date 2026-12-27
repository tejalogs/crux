package org.crux.data.adblock

import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** One answer of [ListServer]. */
internal class Answer(
    val code: Int,
    val body: ByteArray = ByteArray(0),
    val headers: Map<String, String> = emptyMap(),
    /** Tell of a longer body than is sent, as when a connection breaks off. */
    val cutShort: Boolean = false,
)

/** A list publisher on this computer: answers by path and writes down what it was asked. */
internal class ListServer : AutoCloseable {
    class Asked(
        val path: String,
        val headers: Map<String, String>,
    )

    private val socket = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    val asked = CopyOnWriteArrayList<Asked>()

    @Volatile
    var answer: (Asked) -> Answer = { Answer(404) }

    init {
        thread(isDaemon = true) {
            while (!socket.isClosed) runCatching { socket.accept().use(::serve) }
        }
    }

    /** Opens the path of a list's real address here instead. */
    fun connect(url: String): HttpURLConnection =
        URL("http", socket.inetAddress.hostAddress, socket.localPort, URL(url).path).openConnection() as HttpURLConnection

    private fun serve(client: Socket) {
        val input = client.getInputStream().bufferedReader()
        val path =
            input
                .readLine()
                .orEmpty()
                .split(' ')
                .getOrElse(1) { "" }
        val headers =
            generateSequence { input.readLine()?.takeIf { it.isNotEmpty() } }
                .associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
        val request = Asked(path, headers).also { asked += it }
        val answer = answer(request)
        val length = answer.body.size + if (answer.cutShort) 100 else 0
        val head =
            buildString {
                append("HTTP/1.1 ${answer.code} Made up\r\nContent-Length: $length\r\nConnection: close\r\n")
                answer.headers.forEach { (name, value) -> append("$name: $value\r\n") }
                append("\r\n")
            }
        client.getOutputStream().run {
            write(head.toByteArray())
            write(answer.body)
            flush()
        }
    }

    override fun close() = socket.close()
}

/** A connection to a port on this computer where nobody listens. */
internal fun nobodyThere(): HttpURLConnection {
    val free = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { it.localPort }
    return URL("http", InetAddress.getLoopbackAddress().hostAddress, free, "/").openConnection() as HttpURLConnection
}

/** A made-up list long enough to pass for [list]. Its rules are the words [FakeEngineLibrary] blocks by. */
internal fun madeUpList(
    list: BrowserList,
    vararg rules: String,
): String =
    buildString {
        append("! Title: ${list.id}, made up\n")
        rules.forEach { append(it).append('\n') }
        repeat(list.minLines) { append("! line $it\n") }
    }
