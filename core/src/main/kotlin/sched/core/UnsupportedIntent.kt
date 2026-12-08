package sched.core

/**
 * Commands the app does not do yet. Said out loud they must come back as "didn't understand" (and be logged), not become a task
 * titled "Snooze that": the capture bar keeps everything said, so a wrong guess would pile up junk.
 * Add a verb here only when it can never be the start of a real task.
 */
internal val UnsupportedIntent = Intent("unsupported", { UNSUPPORTED.containsMatchIn(it.t) }) { Command.Unknown(it.text) }

private val UNSUPPORTED = Regex(
    """^(?:rename\b.+\bto\b|snooze\b|(?:extend|shorten|lengthen)\b|(?:set|start)(?: me)? (?:a |an )?timer\b|timer for\b|stop\b.+\bseries$)""",
)

/** A correction with nothing to correct ("no, Thursday" as the first thing said) must not become a task titled "No". */
internal val OrphanCorrectionIntent = Intent("correction", { Correction.moment(it.text, it.now) != null }) { Command.Unknown(it.text) }
