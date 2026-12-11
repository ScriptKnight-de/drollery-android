package de.scriptknight.drollery

import android.content.Context
import de.scriptknight.drollery.core.DrolleryException

/** What went wrong, in words for people. */
fun Context.explain(error: Throwable): String = when ((error as? DrolleryException)?.status) {
    0 -> getString(R.string.err_unreachable)
    401 -> getString(R.string.err_401)
    403 -> getString(R.string.err_403)
    -1 -> getString(R.string.err_not_drollery)
    else -> getString(R.string.err_other, error.message ?: error.javaClass.simpleName)
}
