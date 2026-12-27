package org.crux.ui.screen.browser

import android.os.SystemClock

/**
 * How far a page may go by itself. A question from a page (a script's alert, confirm or prompt) lies
 * over everything, the way out included, and a file sends people to another app. So both are counted:
 * a page that keeps asking the moment it was answered is no longer heard, and one tap is good for
 * one file, for a while. Main thread only.
 */
internal class PageManners(
    private val now: () -> Long = SystemClock::elapsedRealtime,
) {
    private var questions = 0
    private var askedAt = 0L
    private var fileMayLeave = false
    private var touchedAt = 0L
    private var fileRefusalSaid = false

    /** The person tapped something on the page, so what it does next may be the answer to that. */
    fun touched() {
        questions = 0
        fileMayLeave = true
        touchedAt = now()
        fileRefusalSaid = false
    }

    /** Whether the page may put a question over the screen now. */
    fun mayAsk(): Boolean {
        // Time counts as well as touches: a screen reader's taps never reach the page as a finger.
        if (now() - askedAt > PAUSE_MS) questions = 0
        askedAt = now()
        questions += 1
        return questions <= QUESTIONS_IN_A_ROW
    }

    /** Whether a file of this page may go to another app now. The touch it needs is used up by it. */
    fun mayPassFileOn(): Boolean = (fileMayLeave && now() - touchedAt <= FILE_WAIT_MS).also { fileMayLeave = false }

    /** Whether to say that a file was left where it is: once per touch, however often the page tries. */
    fun maySayNoFile(): Boolean = !fileRefusalSaid.also { fileRefusalSaid = true }

    companion object {
        const val QUESTIONS_IN_A_ROW = 3
        const val PAUSE_MS = 10_000L

        /** Long enough for "your download starts in a moment" and a server that has yet to write the file. */
        const val FILE_WAIT_MS = 60_000L
    }
}
