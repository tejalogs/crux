package org.crux.data.adblock

import java.util.Base64

/** A harmless answer for a stopped request: an empty script, a clear picture, a moment of silence. */
internal class StandIn(
    val mimeType: String,
    val body: ByteArray,
)

/**
 * What to answer a request that [PageBlocker.blocks] stopped, where the lists name something for it.
 * Some pages look whether an advert's script or picture arrived, and stop working when it did not.
 */
internal class RequestStandIns(
    private val engine: CurrentEngine,
) {
    /** The answer for [request], or null when an empty one will do. Never throws. */
    fun answerFor(request: PageRequest): StandIn? = runCatching { engine.standIn(request)?.let(::readDataAddress) }.getOrNull()

    /** The engine gives `data:<type>;base64,<body>`. */
    private fun readDataAddress(address: String): StandIn? {
        val (type, body) = DATA_ADDRESS.matchEntire(address)?.destructured ?: return null
        return StandIn(type, Base64.getDecoder().decode(body))
    }

    private companion object {
        val DATA_ADDRESS = Regex("data:([a-z0-9.+/-]+);base64,([A-Za-z0-9+/=]*)")
    }
}
