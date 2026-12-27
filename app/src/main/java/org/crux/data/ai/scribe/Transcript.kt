package org.crux.data.ai.scribe

/**
 * Tells an interview from an article. In "Ana Ruiz: We began in May." the words are hers, so they
 * may be quoted with her name but never passed off as what the page itself says.
 */
internal object Transcript {
    private const val FEWEST_TURNS = 4
    private const val TURNS_OF_ONE = 2

    private val Label = Regex("^(\\p{Lu}[\\p{L}.’'-]*(?: \\p{Lu}[\\p{L}.’'-]*){0,2}):\\s+(?=\\S)")

    /** [blocks] with each speaker's turns marked, the label taken off; unchanged when it is no interview. */
    fun marked(blocks: List<ArticleBlock>): List<ArticleBlock> {
        val turns = blocks.mapNotNull(::label).groupingBy { it }.eachCount()
        val speakers = turns.filterValues { it >= TURNS_OF_ONE }.keys
        if (turns.filterKeys { it in speakers }.values.sum() < FEWEST_TURNS) return blocks
        val speakerOf =
            blocks.runningFold("") { current, block -> label(block)?.takeIf { it in speakers } ?: current }.drop(1)
        return blocks.zip(speakerOf) { block, speaker ->
            if (speaker.isEmpty() || block.kind == BlockKind.Heading) return@zip block
            val words = if (label(block) == speaker) block.text.substringAfter(':').trim() else block.text
            ArticleBlock(BlockKind.Speech, words, speaker)
        }
    }

    private fun label(block: ArticleBlock): String? =
        if (block.kind == BlockKind.Heading) null else Label.find(block.text)?.groupValues?.get(1)
}
