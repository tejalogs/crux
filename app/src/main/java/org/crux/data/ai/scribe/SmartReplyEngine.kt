package org.crux.data.ai.scribe

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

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
 * Smart Reply's prompt and parser for the on-device model. Every reply shown comes from the model:
 * there are no built-in templates, so with no model or no answer the sheet shows none.
 */
public object SmartReplyEngine {
    /**
     * Builds a prompt for on-device Gemma / Ollama / AICore inference when available.
     */
    public fun buildGemmaPrompt(
        postText: String,
        authorName: String = "",
        authorHandle: String = "",
        mediaDescription: String = "",
        parentDiscussionContext: String = "",
        tone: SmartReplyTone = SmartReplyTone.Practitioner,
    ): String =
        buildString {
            // Small on-device models copy what they see, so this prompt shows the target voice with one
            // example and plain rules instead of listing phrases to avoid (which primes them).
            appendLine("Write 4 replies to the social media post below, the way a real person types a quick reply on their phone.")
            appendLine()
            appendLine("Voice: ${tone.displayName}. ${tone.promptDirective}")
            appendLine()
            appendLine("How real replies sound:")
            appendLine("- No warm-up. Start with your actual reaction or point. Don't compliment the post or summarise it back.")
            appendLine("- Respond to ONE specific detail from the post: a name, a number, a claim, or something in the image.")
            appendLine("- Plain everyday words and contractions. Short sentences and fragments are fine.")
            appendLine("- Only say what the post supports. Don't invent facts or numbers.")
            appendLine("- No hashtags, no em dashes, at most one exclamation mark. No emoji unless the post uses them.")
            appendLine("- Don't sound like a press release, a LinkedIn post or a motivational quote.")
            appendLine()
            appendLine("The 4 replies:")
            appendLine("insight: adds one thing the author didn't say. 1-2 sentences, under $MAX_REPLY_WORDS words.")
            appendLine("question: one specific question you'd genuinely want answered. Under 25 words, ends with ?")
            appendLine("counterpoint: a fair pushback or catch. 1-2 sentences, under $MAX_REPLY_WORDS words.")
            appendLine("punchy: a quick reaction, under 12 words.")
            appendLine()
            appendLine("Example")
            appendLine("Post: Moved our CI to self-hosted runners. Build time went from 14 min to 3.")
            appendLine(
                "{\"insight\": \"14 to 3 is huge. I'd bet most of that is warm caches, not the hardware.\", " +
                    "\"question\": \"Who gets paged when a runner dies at 2am?\", " +
                    "\"counterpoint\": \"Worth it at your size, but now someone maintains runners instead of shipping.\", " +
                    "\"punchy\": \"3 minute builds would change my whole day.\"}",
            )
            appendLine()
            appendLine("Now the real post.")
            if (authorName.isNotBlank() || authorHandle.isNotBlank()) {
                appendLine("POST AUTHOR: ${authorName.ifBlank { "@$authorHandle" }}")
            }
            if (parentDiscussionContext.isNotBlank()) {
                appendLine("PARENT THREAD / CONTEXT:")
                appendLine(parentDiscussionContext.trim())
                appendLine()
            }
            if (mediaDescription.isNotBlank()) {
                appendLine("ATTACHED MEDIA / VISUAL CONTENT:")
                appendLine(mediaDescription.trim())
                appendLine()
            }
            appendLine("SOURCE POST:")
            appendLine(postText.trim().ifBlank { "[Visual media post with no caption]" })
            appendLine()
            appendLine("OUTPUT FORMAT: one JSON object with the keys insight, question, counterpoint and punchy, nothing else.")
        }

    /** Smart Reply's answer shape, enforced by constrained decoding where the backend supports it. */
    public const val REPLIES_JSON_SCHEMA: String =
        "{\"type\":\"object\",\"properties\":{" +
            "\"insight\":{\"type\":\"string\"}," +
            "\"question\":{\"type\":\"string\"}," +
            "\"counterpoint\":{\"type\":\"string\"}," +
            "\"punchy\":{\"type\":\"string\"}}," +
            "\"required\":[\"insight\",\"question\",\"counterpoint\",\"punchy\"]," +
            "\"additionalProperties\":false}"

    /** Room for four short replies plus the JSON around them. */
    public const val MAX_OUTPUT_TOKENS: Int = 320

    /**
     * The replies the on-device model wrote, one per angle it answered, in angle order: from its JSON
     * answer, or from [INSIGHT]-style tagged lines when a backend could not constrain the output.
     * Nothing is invented for an angle the model left out. Output without any tags counts as one
     * Insight reply when it has a reply-sized line. Null when nothing usable came back.
     */
    public fun parseGemmaReplies(raw: String): List<SmartReplyOption>? {
        if (raw.isBlank()) return null
        // A JSON answer is final: its blank fields are not replies, and its text is never shown raw.
        parseJsonObject(raw)?.let { return jsonReplies(it) }
        val lines = raw.lines()

        fun extractAngle(patterns: List<String>): String? {
            for (line in lines) {
                val trimmed = line.trim()
                for (p in patterns) {
                    val regex = Regex("""(?i)^(?:[-*•\d.]+\s*)?(?:\*{1,2})?\[?$p\]?(?:\*{1,2})?\s*[:\-]\s*(.+)""")
                    val text =
                        regex.find(trimmed)?.groupValues?.get(1)
                            ?.trim()
                            ?.removeSurrounding("\"")
                            ?.removeSurrounding("*")
                            ?.trim()
                    if (!text.isNullOrBlank()) return text
                }
            }
            return null
        }

        val found =
            linkedMapOf(
                SmartReplyAngle.Insight to extractAngle(listOf("INSIGHT", "PERSPECTIVE", "NUANCE")),
                SmartReplyAngle.Question to extractAngle(listOf("QUESTION", "INQUIRY", "PROMPT")),
                SmartReplyAngle.Counterpoint to
                    extractAngle(listOf("COUNTERPOINT", "ALTERNATIVE", "CRITIQUE", "TRADE-OFF", "TRADEOFF")),
                SmartReplyAngle.Punchy to extractAngle(listOf("PUNCHY", "TAKEAWAY", "SYNTHESIS", "SUMMARY", "BRIEF")),
            )
        if (found.values.all { it == null }) {
            val paragraph = lines.firstOrNull { it.trim().length in 10..280 && !it.trimStart().startsWith("#") }?.trim()
            found[SmartReplyAngle.Insight] = paragraph
        }

        return found
            .mapNotNull { (angle, text) ->
                text?.let(::humanizeReply)?.takeIf { it.isNotBlank() }?.let {
                    SmartReplyOption(angle = angle, title = angle.displayName, replyText = it)
                }
            }.ifEmpty { null }
    }


    private val JsonKeys: List<Pair<SmartReplyAngle, String>> =
        listOf(
            SmartReplyAngle.Insight to "insight",
            SmartReplyAngle.Question to "question",
            SmartReplyAngle.Counterpoint to "counterpoint",
            SmartReplyAngle.Punchy to "punchy",
        )

    /**
     * The JSON object in an answer (what constrained decoding produces), also when a model wraps it in
     * a code fence or a sentence; null when the answer holds none.
     */
    private fun parseJsonObject(raw: String): JsonObject? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return runCatching { Json.parseToJsonElement(raw.substring(start, end + 1)).jsonObject }.getOrNull()
    }

    /** One reply per non-blank angle field, in angle order; null when every field is blank or missing. */
    private fun jsonReplies(obj: JsonObject): List<SmartReplyOption>? {
        val byKey = obj.entries.associate { (key, value) -> key.lowercase() to value }
        return JsonKeys
            .mapNotNull { (angle, key) ->
                val text = (byKey[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
                text?.let(::humanizeReply)?.takeIf { it.isNotBlank() }?.let {
                    SmartReplyOption(angle = angle, title = angle.displayName, replyText = it)
                }
            }.ifEmpty { null }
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
    private val SentenceBreak = Regex("(?<=[.!?])\\s+(?=[\\p{Lu}0-9\"'])")

    internal fun humanizeReply(text: String): String {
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

        return result
            .replace(Regex("\\s+([,.!?])"), "$1")
            .replace(Regex(",\\s*,"), ",")
            .replace(Regex("\\s+"), " ")
            .trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }
}
