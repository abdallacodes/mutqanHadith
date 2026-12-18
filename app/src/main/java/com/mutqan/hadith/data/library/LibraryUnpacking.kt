package com.mutqan.hadith.data.library

import java.io.FilterInputStream
import java.io.InputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How far the bundled library has been unpacked, measured from the bytes of the packed file read so far, never from
 * time: it depends on the phone. Null while no unpacking is going on (the usual case: it happens on the first open
 * after the app is installed or its library refreshed); [UNKNOWN] when the packed file's size cannot be known.
 */
object LibraryUnpacking {
    const val UNKNOWN = -1f

    private val state = MutableStateFlow<Float?>(null)
    val progress: StateFlow<Float?> = state.asStateFlow()

    /** [packed] reporting what has been read of it to [progress]; closing it ends the unpacking. */
    internal fun track(packed: InputStream): InputStream {
        // An asset's stream says how much of it is left, which at the start is all of it.
        val total = packed.available().toLong()
        state.value = if (total > 0) 0f else UNKNOWN
        return object : FilterInputStream(packed) {
            private var read = 0L
            private var percent = 0

            override fun read(): Int = super.read().also { if (it >= 0) advance(1) }

            override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) advance(it.toLong()) }

            override fun close() {
                super.close()
                state.value = null
            }

            private fun advance(n: Long) {
                if (total <= 0) return
                read += n
                // One update a percent is plenty for a progress bar.
                val now = (read * 100 / total).toInt().coerceAtMost(100)
                if (now != percent) {
                    percent = now
                    state.value = now / 100f
                }
            }
        }
    }
}
