package org.crux.update

/**
 * Structured representation of GitHub Release / Crux changelog Markdown so the update sheet can
 * render clean section headers, bullets, bold lead-ins, and inline code spans—and notifications
 * can display clean plain text without raw Markdown syntax.
 */
internal sealed interface ChangelogBlock {
    data class Section(
        val title: String,
    ) : ChangelogBlock

    data class Bullet(
        val runs: List<ChangelogRun>,
    ) : ChangelogBlock

    data class Paragraph(
        val runs: List<ChangelogRun>,
    ) : ChangelogBlock
}

internal sealed interface ChangelogRun {
    data class Plain(
        val text: String,
    ) : ChangelogRun

    data class Bold(
        val text: String,
    ) : ChangelogRun

    data class Code(
        val text: String,
    ) : ChangelogRun
}

private val HEADING_REGEX = Regex("^#{1,6}\\s+(.+)$")
private val BULLET_REGEX = Regex("^\\s*(?:[-*•])\\s+(.+)$")
private val HORIZONTAL_RULE_REGEX = Regex("^[-*_]{3,}$")
private val HTML_TAG_REGEX = Regex("<[^>]+>")
private val LINK_REGEX = Regex("\\[([^\\]]+)]\\(([^)]+)\\)")
private val INLINE_TOKEN_REGEX = Regex("(\\*\\*[^*]+\\*\\*|`[^`]+`)")

internal fun parseChangelogBlocks(raw: String): List<ChangelogBlock> {
    if (raw.isBlank()) return emptyList()
    val blocks = mutableListOf<ChangelogBlock>()
    raw
        .replace("\r\n", "\n")
        .lineSequence()
        .map { it.trimEnd() }
        .forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || HORIZONTAL_RULE_REGEX.matches(trimmed)) return@forEach
            val headingMatch = HEADING_REGEX.matchEntire(trimmed)
            if (headingMatch != null) {
                val title = stripHtmlAndLinks(headingMatch.groupValues[1]).replace("**", "").trim()
                if (title.isNotEmpty()) blocks += ChangelogBlock.Section(title)
                return@forEach
            }
            val bulletMatch = BULLET_REGEX.matchEntire(rawLine)
            if (bulletMatch != null) {
                val runs = parseInlineRuns(bulletMatch.groupValues[1].trim())
                if (runs.isNotEmpty()) blocks += ChangelogBlock.Bullet(runs)
                return@forEach
            }
            val runs = parseInlineRuns(trimmed)
            if (runs.isNotEmpty()) blocks += ChangelogBlock.Paragraph(runs)
        }
    return blocks
}

internal fun parseInlineRuns(text: String): List<ChangelogRun> {
    val cleaned = stripHtmlAndLinks(text)
    if (cleaned.isEmpty()) return emptyList()
    val runs = mutableListOf<ChangelogRun>()
    var cursor = 0
    for (match in INLINE_TOKEN_REGEX.findAll(cleaned)) {
        if (match.range.first > cursor) {
            runs += ChangelogRun.Plain(cleaned.substring(cursor, match.range.first))
        }
        val token = match.value
        when {
            token.startsWith("**") && token.endsWith("**") && token.length > 4 -> {
                runs += ChangelogRun.Bold(token.substring(2, token.length - 2))
            }

            token.startsWith("`") && token.endsWith("`") && token.length > 2 -> {
                runs += ChangelogRun.Code(token.substring(1, token.length - 1))
            }

            else -> {
                runs += ChangelogRun.Plain(token)
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < cleaned.length) {
        runs += ChangelogRun.Plain(cleaned.substring(cursor))
    }
    return runs
}

/** Strips Markdown syntax into crisp plain text suitable for Android update notifications. */
internal fun changelogPlainText(raw: String): String =
    parseChangelogBlocks(raw)
        .joinToString("\n") { block ->
            when (block) {
                is ChangelogBlock.Section -> block.title
                is ChangelogBlock.Bullet -> "• " + block.runs.plainText()
                is ChangelogBlock.Paragraph -> block.runs.plainText()
            }
        }.trim()

/** Formats APK size in MB for the update sheet header pill (e.g., "29.8 MB"). */
internal fun formatApkSizeLabel(bytes: Long): String? {
    if (bytes <= 0L) return null
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(java.util.Locale.US, "%.1f MB", mb)
    } else {
        val kb = (bytes / 1024L).coerceAtLeast(1L)
        "$kb KB"
    }
}

private fun List<ChangelogRun>.plainText(): String =
    joinToString("") { run ->
        when (run) {
            is ChangelogRun.Plain -> run.text
            is ChangelogRun.Bold -> run.text
            is ChangelogRun.Code -> run.text
        }
    }

private fun stripHtmlAndLinks(text: String): String =
    HTML_TAG_REGEX.replace(LINK_REGEX.replace(text) { it.groupValues[1] }, "").trim()
