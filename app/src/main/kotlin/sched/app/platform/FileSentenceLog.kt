package sched.app.platform

import android.content.Context
import sched.app.presentation.SentenceLog
import sched.core.Clock
import java.io.File

/**
 * Keeps the last [MAX] sentences the app did not understand in a private file (`files/unrecognised.txt`).
 * Nothing leaves the device. Read it on a debug build with: adb shell run-as <package> cat files/unrecognised.txt
 */
class FileSentenceLog(context: Context, private val clock: Clock) : SentenceLog {
    private val file = File(context.filesDir, "unrecognised.txt")

    @Synchronized
    override fun add(text: String) {
        val line = "${clock.now()} ${text.replace('\n', ' ').take(300)}"
        val lines = (if (file.exists()) file.readLines() else emptyList()) + line
        file.writeText(lines.takeLast(MAX).joinToString("\n") + "\n")
    }

    private companion object { const val MAX = 200 }
}
