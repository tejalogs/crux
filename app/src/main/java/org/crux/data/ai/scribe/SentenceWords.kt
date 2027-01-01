package org.crux.data.ai.scribe

private val StopWords =
    (
        "a an the and or but if of to in on at by for with from as is are was were be been being it its this that these " +
            "those he she they we you i his her their our your my me him them us not no so than then there here what " +
            "which who whom when where why how all any both each few more most other some such only own same too very " +
            "can will just should now do does did have has had having would could may might must about into over after " +
            "before between through during out up down off again also because while until against under above don't " +
            "it's isn't doesn't didn't can't won't"
    ).split(' ').toSet()

/** Words nearly every English text is full of and other languages seldom use. */
private val EnglishMarks = setOf("the", "of", "and", "to", "is", "that", "with", "for", "was", "are", "this", "it")

private const val WORDS_TO_JUDGE_LANGUAGE = 400
private const val ENGLISH_SHARE = 0.12

private val WordRun = Regex("[\\p{L}\\p{N}][\\p{L}\\p{M}\\p{N}'’]*")
private val Endings = listOf("ing", "ies", "ed", "es", "s")

/** Whether the English word lists apply. Other languages are scored without them. */
internal fun isEnglish(text: String): Boolean {
    val words = WordRun.findAll(text).take(WORDS_TO_JUDGE_LANGUAGE).map { it.value.lowercase() }.toList()
    return words.isNotEmpty() && words.count { it in EnglishMarks } >= words.size * ENGLISH_SHARE
}

/** The words that carry meaning, cut to their stem so that "banks" meets "bank". */
internal fun contentWords(
    text: String,
    isEnglish: Boolean = true,
): List<String> =
    WordRun
        .findAll(text)
        .flatMap { match ->
            val word = match.value.lowercase().replace('’', '\'')
            when {
                word.any(::isUnspacedScript) -> letterPairs(word)
                !isEnglish -> listOf(word).filter { it.length > 1 }
                word.length < 2 || word in StopWords -> emptyList()
                else -> listOf(stem(word.removeSuffix("'s")))
            }
        }.toList()

/** Without spaces there are no words to compare, but pairs of letters do nearly the same job. */
private fun letterPairs(run: String): List<String> = if (run.length < 2) listOf(run) else run.windowed(2)

private fun stem(word: String): String {
    val ending = Endings.firstOrNull { word.endsWith(it) && word.length - it.length >= 4 } ?: return word
    return word.dropLast(ending.length)
}

internal fun isStopWord(word: String): Boolean = word.lowercase().replace('’', '\'') in StopWords

private val FullName =
    Regex("\\p{Lu}[\\p{L}’'-]+(?:\\s\\p{Lu}\\.)?(?:\\s(?:de|van|von|der|al|bin|da|la|le))?(?:\\s\\p{Lu}[\\p{L}’'-]+){1,2}")

/** Two or three capitalised words in a row, without a "The" or "When" in front or an "’s" behind. */
internal fun fullNamesIn(text: String): List<String> =
    FullName
        .findAll(text)
        .map { withoutLeadingSmallWords(it.value.removeSuffix("’s").removeSuffix("'s")) }
        .filter { ' ' in it }
        .toList()

internal fun withoutLeadingSmallWords(name: String): String =
    name.split(' ').dropWhile { isStopWord(it.trimEnd('.')) || it.endsWith("ly") }.joinToString(" ")
