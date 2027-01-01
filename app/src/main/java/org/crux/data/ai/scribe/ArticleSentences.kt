package org.crux.data.ai.scribe

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.nodes.Node
import com.fleeksoft.ksoup.nodes.TextNode

/** [Speech] is what somebody says in an interview or a transcript. */
internal enum class BlockKind { Paragraph, ListItem, Quote, Speech, Heading }

/** One paragraph, list item, quoted passage or heading, with its spaces tidied and nothing else changed. */
internal data class ArticleBlock(
    val kind: BlockKind,
    val text: String,
    /** Who is speaking, for [BlockKind.Speech]. */
    val speaker: String = "",
)

internal data class ArticleSentence(
    val text: String,
    /** Which block it came from, counting from 0. */
    val block: Int,
    val placeInBlock: Int,
    val kind: BlockKind,
    /** Where it begins in its block's text. */
    val start: Int,
)

/** A source taken apart: what is left after menus, credits and sign-up lines are gone. */
internal data class Article(
    val source: PostSource,
    val blocks: List<ArticleBlock>,
    val sentences: List<ArticleSentence>,
    val words: Int,
    val isEnglish: Boolean,
) {
    /** A post from a social site has no title of its own, only somebody who wrote it. */
    val isSocialPost: Boolean get() = isSocialPost(source)

    /** The people (and other full names) in the text, by surname. */
    val fullNames: Map<String, Set<String>> by lazy {
        blocks
            .filter { it.kind != BlockKind.Heading }
            .flatMap { fullNamesIn(it.text) }
            .groupBy { it.substringAfterLast(' ') }
            .mapValues { (_, names) -> names.toSet() }
    }

    /** For each sentence that a later one answers ("But…", "That is wrong"), the place of its answer. */
    val answers: Map<Int, Int> by lazy { SentenceContext.answers(this) }

    /** The places of the sentences that would say something else on their own than they do in the text. */
    val disowned: Set<Int> by lazy { SentenceContext.disowned(this) }

    val copiedWordLimit: Int
        get() = if (isSocialPost) PostLimits.copiedWordsOfSocialPost(words) else PostLimits.copiedWords(words)

    companion object {
        private val TagsAtTheEnd = Regex("(?:\\s+(?:#[\\p{L}\\p{N}_]{1,80}|https?://\\S{1,500}))+$|^(?:#[\\p{L}\\p{N}_]{1,80}|" +
            "https?://\\S{1,500})$")

        private fun isSocialPost(source: PostSource): Boolean = source.title.isBlank() && source.author.isNotBlank()

        /** Hashtags and links after the last sentence are for finding the post, not part of what it says. */
        private fun withoutTags(blocks: List<ArticleBlock>): List<ArticleBlock> =
            blocks.map { it.copy(text = TagsAtTheEnd.replace(it.text, "")) }.filter { it.text.isNotEmpty() }

        private fun sentencesOf(
            block: ArticleBlock,
            index: Int,
            isEnglish: Boolean,
        ): List<ArticleSentence> =
            splitSentences(block.text, isEnglish)
                .runningFold(null as ArticleSentence?) { last, text ->
                    val start = block.text.indexOf(text, last?.let { it.start + it.text.length } ?: 0)
                    ArticleSentence(text, index, last?.let { it.placeInBlock + 1 } ?: 0, block.kind, start)
                }.filterNotNull()

        fun of(source: PostSource): Article {
            val blocks = ArticleBlocks.of(source).let { if (isSocialPost(source)) withoutTags(it) else it }
            val english = isEnglish(source.title + " " + blocks.joinToString(" ") { it.text })
            val sentences =
                blocks.flatMapIndexed { index, block ->
                    if (block.kind == BlockKind.Heading) return@flatMapIndexed emptyList()
                    sentencesOf(block, index, english)
                }
            return Article(source, blocks, sentences, blocks.sumOf { wordCount(it.text) }, english)
        }
    }
}

/** Finds the paragraphs of a source, from its HTML when that holds the text, else from the plain text. */
internal object ArticleBlocks {
    private const val MAX_DEPTH = 150
    private const val PLAIN_HEADING = 70

    /** Stands in for a formula or a raised number: text alone would change what it says ("10⁶", "106"). */
    const val UNREADABLE: Char = '\uFFFC'

    private val Dropped =
        setOf(
            "script", "style", "head", "title", "figure", "figcaption", "table", "pre", "aside", "form", "nav",
            "footer", "iframe", "svg", "noscript", "template", "button", "select", "video", "audio", "object",
            // Struck out: the writer took it back.
            "del", "s", "strike",
        )
    private val BlockTags =
        setOf(
            "p", "div", "li", "ul", "ol", "blockquote", "h1", "h2", "h3", "h4", "h5", "h6", "section", "article",
            "main", "header", "dl", "dt", "dd", "hr", "details", "summary", "address", "center",
        )
    private val HiddenClass = Regex("(?:^|\\s)(?:screen-reader-text|sr-only|visually-hidden)(?:\\s|$)")
    private val FootnoteMark = Regex("\\[?(?:\\d{1,3}|[a-z*†‡])]?")
    private val BlankLine = Regex("\\n[ \\t\\u00A0\\r]*\\n")
    private val SentenceEnd = Regex("[.!?…。！？।॥:;,][\"'”’“»)\\]」』]*$")

    fun of(source: PostSource): List<ArticleBlock> {
        val plain = fromText(source.text)
        val marked = source.html?.takeIf { it.isNotBlank() }?.let(::fromHtml).orEmpty()
        // A feed's HTML can be a teaser while the reader found the whole text.
        val blocks = if (words(marked) * 2 >= words(plain)) marked else plain
        return Transcript.marked(Boilerplate.remove(blocks), source)
    }

    private fun words(blocks: List<ArticleBlock>): Int = blocks.sumOf { wordCount(it.text) }

    fun fromText(text: String): List<ArticleBlock> {
        val lines = text.replace("\r\n", "\n")
        val parts = if (BlankLine.containsMatchIn(lines)) lines.split(BlankLine) else lines.split('\n')
        return parts.map(::tidy).filter { it.isNotEmpty() }.map { ArticleBlock(plainKind(it), it) }
    }

    /** Plain text does not say what is a heading; a short line that no sentence ends is taken for one. */
    private fun plainKind(line: String): BlockKind =
        if (line.length <= PLAIN_HEADING && !SentenceEnd.containsMatchIn(line)) BlockKind.Heading else BlockKind.Paragraph

    fun fromHtml(html: String): List<ArticleBlock> = BlockCollector().collect(Ksoup.parseBodyFragment(html).body())

    /** Gathers text until a block starts or ends, so stray text in a div or around breaks is kept too. */
    private class BlockCollector {
        private val blocks = mutableListOf<ArticleBlock>()
        private val line = StringBuilder()
        private var lastWasBreak = false

        fun collect(body: Element): List<ArticleBlock> {
            walk(body, BlockKind.Paragraph, 0)
            endBlock(BlockKind.Paragraph)
            return blocks.toList()
        }

        private fun walk(
            node: Node,
            kind: BlockKind,
            depth: Int,
        ) {
            if (node is TextNode) return addText(node.getWholeText())
            if (node !is Element) return
            val name = node.normalName()
            when {
                name in Dropped || HiddenClass.containsMatchIn(node.className()) -> Unit
                name == "br" -> addBreak(kind)
                name == "math" -> line.append(UNREADABLE)
                name == "sup" -> addRaised(node)
                name == "q" -> addQuoted(node, kind, depth)
                depth >= MAX_DEPTH -> addText(node.text())
                name in BlockTags -> {
                    endBlock(kind)
                    val inner = kindOf(name, kind)
                    node.childNodes().forEach { walk(it, inner, depth + 1) }
                    endBlock(inner)
                }
                else -> node.childNodes().forEach { walk(it, kind, depth + 1) }
            }
        }

        /** A browser shows quotation marks around these words, though the page has none in its text. */
        private fun addQuoted(
            element: Element,
            kind: BlockKind,
            depth: Int,
        ) {
            addText("“")
            element.childNodes().forEach { walk(it, kind, depth + 1) }
            addText("”")
        }

        private fun addText(text: String) {
            line.append(text)
            if (text.isNotBlank()) lastWasBreak = false
        }

        private fun addBreak(kind: BlockKind) {
            if (lastWasBreak) endBlock(kind) else line.append(' ')
            lastWasBreak = true
        }

        /** A footnote number is not part of the sentence; a power or "th" is. */
        private fun addRaised(element: Element) {
            val raised = element.text().trim()
            when {
                raised.isEmpty() -> Unit
                line.lastOrNull()?.isDigit() == true && raised.all(Char::isLetter) -> line.append(raised)
                element.selectFirst("a") != null || line.lastOrNull()?.isDigit() != true && FootnoteMark.matches(raised) -> Unit
                else -> line.append(UNREADABLE)
            }
        }

        private fun endBlock(kind: BlockKind) {
            val text = tidy(line.toString())
            line.clear()
            lastWasBreak = false
            if (text.isNotEmpty()) blocks += ArticleBlock(kind, text)
        }

        private fun kindOf(
            name: String,
            outer: BlockKind,
        ): BlockKind =
            when {
                outer == BlockKind.Quote || name == "blockquote" -> BlockKind.Quote
                name.length == 2 && name[0] == 'h' && name[1].isDigit() -> BlockKind.Heading
                name == "li" -> BlockKind.ListItem
                else -> outer
            }
    }

    /** One space between words, and no marks that only tell a browser where to break a line. */
    fun tidy(text: String): String =
        buildString(text.length) {
            for (char in text) {
                when {
                    char == '\u00AD' || char == '\u200B' || char == '\uFEFF' || char == '\u2060' -> Unit
                    char.isWhitespace() || char == '\u00A0' -> if (isNotEmpty() && last() != ' ') append(' ')
                    else -> append(char)
                }
            }
        }.trim()
}
