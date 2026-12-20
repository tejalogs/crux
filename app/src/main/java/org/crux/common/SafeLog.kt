package org.crux.common

import org.crux.BuildConfig

/**
 * Exceptions from decoding or writing saved data can repeat the data itself (a saved title, a
 * feed URL) in their message. Release builds log only the exception's class, so that text never
 * reaches logcat, where other apps with log access or a bug-report capture could read it.
 */
internal object SafeLog {
    /** The exception to attach to a log call: all of it in debug builds, none of it in release. */
    fun error(error: Throwable?): Throwable? = if (BuildConfig.DEBUG) error else null

    /** A short description of [error] that is safe in release logs: its class name only. */
    fun describe(error: Throwable?): String =
        when {
            error == null -> "unknown error"
            BuildConfig.DEBUG -> error.toString()
            else -> error.javaClass.simpleName
        }
}
