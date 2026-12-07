package sched.app.presentation

/**
 * The press-and-hold rule for the mic. Press starts, release sends. A press shorter than [minHoldMs] is a tap:
 * it is not a command, it only shows a hint. There is deliberately no hands-free mode.
 */
class HoldToTalk(private val nowMs: () -> Long = System::currentTimeMillis, private val minHoldMs: Long = 350) {
    enum class Release { NOT_HELD, TOO_SHORT, SEND }

    private var startedAt: Long? = null
    val isHeld: Boolean get() = startedAt != null

    fun press() { startedAt = nowMs() }

    fun release(): Release {
        val s = startedAt ?: return Release.NOT_HELD
        startedAt = null
        return if (nowMs() - s < minHoldMs) Release.TOO_SHORT else Release.SEND
    }

    fun cancel() { startedAt = null }
}
