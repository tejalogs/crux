package org.crux.ui.screen.status.action

import java.util.Locale

/** Slide numbers in file names have two digits (01, 02 … 12), so slide 10 sorts after slide 9. */
internal fun slideNumber(number: Int): String = String.format(Locale.ROOT, "%02d", number)
