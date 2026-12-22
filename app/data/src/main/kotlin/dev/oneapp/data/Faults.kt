package dev.oneapp.data

import java.io.File

/**
 * Writes a fault down as status "fault:<File.kt>:<line>", the first frame of this app's own code. The detail is the exception's class only:
 * a message can hold a note's words, a name or a key, so it is never kept.
 */
suspend fun fault(status: StatusBook, e: Throwable) = status.bad(faultId(e), e::class.simpleName ?: "Throwable")

/** "fault:Night.kt:88", or "fault:unknown" when no frame of this app is in the trace. */
internal fun faultId(e: Throwable): String {
    val frame = e.stackTrace.firstOrNull { it.className.startsWith("dev.oneapp.") }
    return if (frame == null) "fault:unknown" else "fault:${frame.fileName ?: "unknown"}:${frame.lineNumber}"
}

/**
 * The last crash, kept in a file until the next start: the class and the place, two lines, never the message.
 * The crash handler calls write(); at start, recordPending() turns a file left behind into a fault and deletes it.
 */
class CrashFile(private val file: File) {
    val pending: Boolean get() = file.exists()

    fun write(e: Throwable) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText("${e::class.simpleName ?: "Throwable"}\n${faultId(e).removePrefix("fault:")}")
        }
    }

    /** Records a crash from the last run as a fault and removes the file. Returns false when there was none. */
    suspend fun recordPending(status: StatusBook): Boolean {
        val text = runCatching { file.readText() }.getOrNull() ?: return false
        val lines = text.lines()
        val whole = lines.size >= 2 && lines[0].isNotBlank()
        if (whole) status.bad("fault:${lines[1]}", lines[0])
        file.delete()                                        // only now: a stop before this keeps the crash for the next start
        return whole
    }
}
