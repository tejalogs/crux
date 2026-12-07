package org.crux.data.ai.scribe

import kotlinx.serialization.Serializable
import org.crux.common.StructuredFormat

/**
 * Angles for intelligent on-device contextual replies to social posts.
 */
@Serializable
public enum class SmartReplyAngle(
    public val displayName: String,
    public val subtitle: String,
    public val iconEmoji: String,
) {
    Insight(
        displayName = "Add Insight",
        subtitle = "Thoughtful domain perspective that enriches the conversation",
        iconEmoji = "💡",
    ),
    Question(
        displayName = "Curious Question",
        subtitle = "Engaging question that sparks authentic dialogue",
        iconEmoji = "❓",
    ),
    Counterpoint(
        displayName = "Constructive Nuance",
        subtitle = "Respectful alternative angle or subtle edge case",
        iconEmoji = "⚖️",
    ),
    Punchy(
        displayName = "Crisp Takeaway",
        subtitle = "Short, high-signal takeaway that reinforces the core point",
        iconEmoji = "⚡",
    ),
}

/**
 * Persona and tone modifiers for social media response generation.
 */
@Serializable
public enum class SmartReplyTone(
    public val id: String,
    public val displayName: String,
    public val subtitle: String,
    public val iconEmoji: String,
    public val promptDirective: String,
) {
    Practitioner(
        id = "practitioner",
        displayName = "Practitioner",
        subtitle = "Grounded depth & technical precision",
        iconEmoji = "🛠️",
        promptDirective = "You do this kind of work yourself. Talk specifics and trade-offs, not theory.",
    ),
    Casual(
        id = "casual",
        displayName = "Casual & Witty",
        subtitle = "Warm, banter-friendly, conversational",
        iconEmoji = "☕",
        promptDirective = "Relaxed and friendly, like replying to a friend. Light humour is fine if it fits the post.",
    ),
    Socratic(
        id = "socratic",
        displayName = "Socratic / Deep",
        subtitle = "Probing second-order questions & healthy debate",
        iconEmoji = "🧠",
        promptDirective = "Curious and a little challenging. Poke at assumptions and what happens next.",
    ),
    Executive(
        id = "executive",
        displayName = "Executive",
        subtitle = "High-signal, strategic, macro-level impact",
        iconEmoji = "📈",
        promptDirective = "Busy and to the point. You care about cost, people and what this means a year from now.",
    ),
    HumbleLearner(
        id = "learner",
        displayName = "Curious Learner",
        subtitle = "Eager inquiry into methodology & decisions",
        iconEmoji = "🌱",
        promptDirective = "Newer to this and genuinely curious. Ask how and why. Never fawning.",
    ),
}

@Serializable
public data class SmartReplyOption(
    public val angle: SmartReplyAngle,
    public val title: String,
    public val replyText: String,
)

/**
 * Where the post being answered lives. It picks the prompt's framing sentence and, for LinkedIn,
 * the full-sentence style line, and it keeps the full stop on a one-sentence reply (other
 * platforms drop it).
 */
public enum class SmartReplyPlatform(
    /**
     * The longest reply the platform accepts, for the sheet's counter only (drafts are never
     * truncated). X's limit is counted by X's own weighting; null means no known limit.
     */
    public val charLimit: Int?,
) {
    X(280),
    LinkedIn(1250),
    Reddit(10000),
    Mastodon(500),
    Bluesky(300),
    Threads(500),
    Other(null),
    ;

    public companion object {
        /** The platform for a status key host ("x", "linkedin", "reddit", an instance domain...). */
        public fun fromHost(host: String): SmartReplyPlatform {
            val h = host.lowercase()
            return when {
                h == "x" || h.contains("x.com") || h.contains("twitter") -> X
                h.contains("linkedin") -> LinkedIn
                h.contains("reddit") -> Reddit
                h.contains("mastodon") -> Mastodon
                h.contains("bluesky") || h.contains("bsky") -> Bluesky
                h.contains("threads") -> Threads
                else -> Other
            }
        }
    }
}

/**
 * Smart Reply's prompt and parser for the on-device model. Every reply shown comes from the model:
 * there are no built-in templates, so with no model or no answer the sheet shows none.
 *
 * Each request is one clear task: one reply, for one angle, in one voice. Small on-device models
 * answer that in seconds, where four replies in one go took 20+ seconds and copied the prompt's
 * example word for word, so the prompt has no example.
 */
public object SmartReplyEngine {
    /** The angle's job, in one plain line. */
    private fun SmartReplyAngle.task(): String =
        when (this) {
            SmartReplyAngle.Insight -> "Add one thing the author didn't say. 1-2 short sentences."
            SmartReplyAngle.Question -> "Ask one specific question you'd genuinely want answered. One sentence ending with ?"
            SmartReplyAngle.Counterpoint -> "Give one fair pushback or catch. 1-2 short sentences."
            SmartReplyAngle.Punchy -> "React in under 12 words."
        }

    /**
     * Longest reply, in characters, the angle may write. Writing time grows with length: on a
     * mid-range phone a 268-character reply took 16-20 s and a 95-character one 12 s.
     */
    internal fun maxChars(angle: SmartReplyAngle): Int =
        when (angle) {
            SmartReplyAngle.Insight, SmartReplyAngle.Counterpoint -> 180
            SmartReplyAngle.Question -> 160
            SmartReplyAngle.Punchy -> 90
        }

    /** Output budget for one reply: about one token per three characters, plus a little slack. */
    public fun maxOutputTokens(angle: SmartReplyAngle): Int = maxChars(angle) / 3 + 8

    private fun SmartReplyPlatform.commentNoun(): String =
        when (this) {
            SmartReplyPlatform.X -> "a reply on X"
            SmartReplyPlatform.LinkedIn -> "a comment on LinkedIn"
            SmartReplyPlatform.Reddit -> "a Reddit comment"
            SmartReplyPlatform.Mastodon -> "a reply on Mastodon"
            SmartReplyPlatform.Bluesky -> "a reply on Bluesky"
            SmartReplyPlatform.Threads -> "a reply on Threads"
            SmartReplyPlatform.Other -> "a comment"
        }

    public fun buildReplyPrompt(
        postText: String,
        angle: SmartReplyAngle,
        tone: SmartReplyTone = SmartReplyTone.Practitioner,
        authorName: String = "",
        authorHandle: String = "",
        mediaDescription: String = "",
        parentDiscussionContext: String = "",
        platform: SmartReplyPlatform = SmartReplyPlatform.X,
    ): String =
        buildString {
            // The post comes first and the model is told it is someone else: small models otherwise
            // write as the post's author ("We moved our CI...").
            val author = authorName.ifBlank { authorHandle.takeIf { it.isNotBlank() }?.let { "@$it" }.orEmpty() }
            appendLine(if (author.isBlank()) "Someone posted this:" else "$author posted this:")
            if (parentDiscussionContext.isNotBlank()) {
                appendLine("(In reply to: ${parentDiscussionContext.trim()})")
            }
            if (mediaDescription.isNotBlank()) {
                appendLine("(Image: ${mediaDescription.trim()})")
            }
            appendLine("\"${postText.trim().ifBlank { "[Visual media post with no caption]" }}\"")
            appendLine()
            appendLine(
                if (platform == SmartReplyPlatform.X) {
                    "You are someone else scrolling X who replies to them. Write it the way people really reply on X: " +
                        "short, direct, talking to them as \"you\"."
                } else if (platform == SmartReplyPlatform.LinkedIn) {
                    "You are someone else reading this who writes ${platform.commentNoun()} to them. " +
                        "Write it the way people really comment: brief, clear, full sentences, talking to them as \"you\"."
                } else {
                    "You are someone else reading this who writes ${platform.commentNoun()} to them. " +
                        "Write it the way people really comment: short, direct, talking to them as \"you\"."
                },
            )
            appendLine("Task: ${angle.task()}")
            appendLine("Voice: ${tone.promptDirective}")
            val register =
                if (platform == SmartReplyPlatform.LinkedIn) {
                    "Write in full sentences with normal capitalisation."
                } else {
                    "Fragments and lowercase are fine."
                }
            appendLine(
                "Style: jump straight to your point. Have a real opinion. $register " +
                    "Pick up one specific detail from the post. Never write as the author. No greeting, no thanks, " +
                    "no compliment, no sign-off. Don't invent facts. No hashtags, no emoji.",
            )
            append("Write only the reply.")
        }

    /**
     * One line of reply text, capped at the angle's length, that can't open with punctuation, a
     * label or JSON (the stray ": " and "{" small models start with).
     */
    internal fun replyPattern(angle: SmartReplyAngle): String =
        if (angle == SmartReplyAngle.Question) {
            // A question has to be one: it must end with a question mark.
            "[^\\s{}\\[\\]\"#:;,.\\-?][^\\n?]{0,${maxChars(angle) - 2}}\\?"
        } else {
            "[^\\s{}\\[\\]\"#:;,.\\-][^\\n]{0,${maxChars(angle) - 1}}"
        }

    public fun replyFormat(angle: SmartReplyAngle): StructuredFormat = StructuredFormat.Pattern(replyPattern(angle))

    private val LeadingLabel = Regex("(?i)^(?:reply|answer|insight|question|counterpoint|punchy)\\s*[:\\-]\\s*")

    /**
     * The reply the model wrote for [angle]: its first non-blank line, without a leading label or
     * quotes, cleaned up to sound human; null when nothing usable is left.
     */
    public fun parseReply(
        raw: String?,
        angle: SmartReplyAngle,
        platform: SmartReplyPlatform = SmartReplyPlatform.X,
    ): SmartReplyOption? {
        val line = raw?.lineSequence()?.map { it.trim() }?.firstOrNull { it.isNotEmpty() } ?: return null
        val text = humanizeReply(line.replace(LeadingLabel, "").removeSurrounding("\""), platform)
        if (text.length < 3) return null
        return SmartReplyOption(angle = angle, title = angle.displayName, replyText = text)
    }

    // --- Human-voice cleanup, applied to every reply the model writes ---

    internal const val MAX_REPLY_WORDS: Int = 45

    private val CannedClichés: List<String> =
        listOf(
            "spot on",
            "totally agree",
            "couldn't agree more",
            "could not agree more",
            "great post",
            "love this",
            "thanks for sharing",
            "thank you for sharing",
            "100% this",
            "this is spot on",
            "so true",
            "here is the quiet truth",
            "here's the quiet truth",
        )

    // A first sentence that only praises or summarises the post ("A very sharp take on X.").
    private val PraisePreamble =
        Regex(
            "(?i)^(?:(?:a|an|such a|what a|this is a|this is an|that's a|that is a)\\s+)?" +
                "(?:(?:very|really|truly|so|super|incredibly)\\s+)?" +
                "(?:great|sharp|thoughtful|fantastic|brilliant|insightful|excellent|powerful|fascinating|" +
                "interesting|amazing|important|crucial|refreshing|solid|wonderful|compelling)\\b",
        )
    private val PraisePhrasePreamble =
        Regex(
            "(?i)^(?:it'?s refreshing|really appreciate|i really appreciate|love (?:this|how|that|the)|" +
                "great to see|well said|absolutely|so true|this resonates|what a)\\b",
        )
    // Chat-assistant openers and sign-offs that no one writes in an X reply. Each is removed only
    // from the start (or end) and only when real text is left.
    private val ChatOpeners: List<Regex> =
        listOf(
            Regex("(?i)^(?:hey|hi|hello)(?: there)?\\b[!,.]*\\s+"),
            Regex("(?i)^(?:thanks|thank you)(?: so much)?(?: for [^.!?,]*)?[!,.]*\\s+"),
            Regex("(?i)^(?:great|good|nice|interesting|fair|excellent) (?:point|question|post|take|share|update)[!,.]*\\s+"),
            Regex("(?i)^(?:i'?m glad|glad to see|i appreciate|i can understand|i understand|i see your point|i love that|i love how)[^.!?]*[.!?,]\\s+"),
            Regex("(?i)^(?:so|well|okay|ok),\\s+"),
        )
    private val ChatSignOffs: List<Regex> =
        listOf(
            Regex("(?i)\\s*(?:let me know[^.!?]*|hope this helps|cheers|keep it up|keep up the great work)[.!]*$"),
        )

    /** Removes assistant-style openers and sign-offs, repeating until none is left at either end. */
    internal fun stripChatFraming(text: String): String {
        var current = text.trim()
        while (true) {
            val next =
                (ChatOpeners + ChatSignOffs)
                    .fold(current) { acc, regex -> regex.replace(acc, "").trim().ifEmpty { acc } }
            if (next == current) return current
            current = next
        }
    }

    private val SentenceBreak = Regex("(?<=[.!?])\\s+(?=[\\p{Lu}0-9\"'])")

    internal fun humanizeReply(
        text: String,
        platform: SmartReplyPlatform = SmartReplyPlatform.X,
    ): String {
        var result =
            text
                .trim()
                .removeSurrounding("\"")
                .replace("**", "")
                .replace(Regex("#\\w+"), "")
                // Number ranges keep a plain hyphen; dashes between words become commas.
                .replace(Regex("(\\d)\\s*[—–]\\s*(\\d)"), "$1-$2")
                .replace(Regex("\\s*[—–]+\\s*"), ", ")
                .replace(Regex("\\s+--\\s+"), ", ")
                .replace(Regex("\\s+"), " ")
                .trim()

        for (cliche in CannedClichés) {
            result = result.replace(Regex("(?i)^" + Regex.escape(cliche) + "[!.,\\s-]*"), "")
        }

        result = stripChatFraming(result)

        var sentences = result.split(SentenceBreak).map { it.trim() }.filter { it.isNotEmpty() }

        // Drop a praise/summary opener when there's something real after it.
        if (sentences.size > 1 &&
            sentences.first().let { PraisePreamble.containsMatchIn(it) || PraisePhrasePreamble.containsMatchIn(it) }
        ) {
            sentences = sentences.drop(1)
        }

        // Drop whole sentences built around AI tropes; fall back to word removal if that empties it.
        val tropeRegexes = OmniScribeEngine.BannedAiTropes.map { Regex("(?i)\\b" + Regex.escape(it) + "\\b") }
        val withoutTropes = sentences.filter { sentence -> tropeRegexes.none { it.containsMatchIn(sentence) } }
        sentences =
            withoutTropes.ifEmpty {
                sentences.map { sentence -> tropeRegexes.fold(sentence) { acc, regex -> acc.replace(regex, "") } }
            }

        // Keep it reply-sized: whole sentences up to the word cap (always at least one).
        val kept = mutableListOf<String>()
        var words = 0
        for (sentence in sentences) {
            val count = sentence.split(" ").size
            if (kept.isNotEmpty() && words + count > MAX_REPLY_WORDS) break
            kept += sentence
            words += count
        }
        result = kept.joinToString(" ")

        // One exclamation mark reads human; a string of them reads like marketing.
        result = result.replace(Regex("!{2,}"), "!")
        if (result.count { it == '!' } > 1) result = result.replace('!', '.')

        // A one-sentence reply rarely ends with a full stop, except on LinkedIn (full sentences).
        if (platform != SmartReplyPlatform.LinkedIn && kept.size == 1 && result.endsWith(".") && !result.endsWith("..")) result = result.dropLast(1)

        return result
            .replace(Regex("\\s+([,.!?])"), "$1")
            .replace(Regex(",\\s*,"), ",")
            .replace(Regex("\\s+"), " ")
            .trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }
}
