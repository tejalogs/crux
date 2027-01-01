package org.crux.rss

/** Why a feed failed to sync, stored as a stable code so the UI can show localized text. */
internal sealed interface RssSyncError {
    data object Timeout : RssSyncError

    data object Unreachable : RssSyncError

    data object NotAFeed : RssSyncError

    data object CleartextBlocked : RssSyncError

    data class Http(
        val status: Int,
    ) : RssSyncError

    data object Other : RssSyncError
}

internal fun Throwable.toRssSyncError(): RssSyncError {
    val chain = generateSequence(this) { it.cause?.takeIf { c -> c !== it } }.toList()
    return when {
        chain.any { it is java.net.UnknownServiceException } -> RssSyncError.CleartextBlocked

        // The SSRF guard's refusal is not a feed problem; check it before the generic IAE branch.
        chain.any { it is org.crux.data.network.NonPublicUrlException } -> RssSyncError.Unreachable

        chain.any { it is org.xmlpull.v1.XmlPullParserException || it is RssFeedParseException } -> RssSyncError.NotAFeed

        else ->
            when (rssArticleFailureReason()) {
                RssArticleFailureReason.TimedOut -> RssSyncError.Timeout
                RssArticleFailureReason.Unreachable -> RssSyncError.Unreachable
                RssArticleFailureReason.HttpError -> rssArticleHttpStatus()?.let { RssSyncError.Http(it) } ?: RssSyncError.Other
                else -> RssSyncError.Other
            }
    }
}

internal fun RssSyncError.toStoredCode(): String =
    when (this) {
        RssSyncError.Timeout -> "timeout"
        RssSyncError.Unreachable -> "unreachable"
        RssSyncError.NotAFeed -> "not_feed"
        RssSyncError.CleartextBlocked -> "cleartext"
        is RssSyncError.Http -> "http:$status"
        RssSyncError.Other -> "other"
    }

/** Null when there is no error; text stored by older builds (raw messages) maps to Other. */
internal fun parseStoredRssSyncError(code: String?): RssSyncError? =
    when {
        code.isNullOrBlank() -> null
        code == "timeout" -> RssSyncError.Timeout
        code == "unreachable" -> RssSyncError.Unreachable
        code == "not_feed" -> RssSyncError.NotAFeed
        code == "cleartext" -> RssSyncError.CleartextBlocked
        code.startsWith("http:") -> code.removePrefix("http:").toIntOrNull()?.let { RssSyncError.Http(it) } ?: RssSyncError.Other
        else -> RssSyncError.Other
    }
