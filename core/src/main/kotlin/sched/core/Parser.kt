package sched.core

import java.time.LocalDateTime

/** Deterministic text -> [Command]. Pure: pass `now` in. Each thing a person can mean lives in its own *Intent.kt file. */
class Parser {

    /** The order is the order of precedence: put a new intent where it must win. `create` is last and takes everything left over. */
    private val intents: List<Intent> = listOf(
        NextIntent, QueryIntent, QuestionIntent, CompleteIntent, ShiftIntent, SkipIntent, CancelIntent, RescheduleIntent, UnsupportedIntent, OrphanCorrectionIntent, CreateIntent,
    )

    fun parse(text: String, now: LocalDateTime): Command {
        val t = Phrasing.clean(text)
        if (t.isEmpty() || t in Phrasing.NOISE) return Command.Unknown(text)
        val u = Utterance(text, t, now)
        return intents.firstNotNullOf { if (it.claims(u)) it.build(u) else null }
    }

    /** Names of the specific intents whose trigger fits this sentence (not the catch-all). More than one is an overlap to be declared. */
    internal fun claimedBy(text: String, now: LocalDateTime): List<String> {
        val t = Phrasing.clean(text)
        if (t.isEmpty() || t in Phrasing.NOISE) return emptyList()
        val u = Utterance(text, t, now)
        return intents.filter { it !== CreateIntent && it.claims(u) }.map { it.name }
    }

    internal fun cleanTitle(rest: String) = Phrasing.cleanTitle(rest)

    /** Applies the user's reply to a clarification question. Unfilled slots stay missing. */
    fun answer(cmd: Command, slot: Slot, reply: String, now: LocalDateTime): Command {
        val t = normalize(reply)
        val ex = Extractor.reply(t, now)
        val at = ex.at
        val dur = ex.duration ?: bareDuration(t)
        val text = cleanTitle(t).first.ifBlank { t }

        return when (cmd) {
            is Command.CreateAppointment -> cmd.copy(at = cmd.at.merge(at), duration = cmd.duration ?: dur)
            is Command.CreateTask -> cmd.copy(
                title = if (slot == Slot.TITLE) text else cmd.title,
                at = cmd.at.merge(at).takeIf { slot == Slot.TIME || slot == Slot.WHEN } ?: cmd.at,
            )
            is Command.AddReminder -> cmd.copy(
                title = if (slot == Slot.TITLE) text else cmd.title, at = cmd.at.merge(at),
            )
            is Command.Reschedule -> cmd.copy(
                target = if (slot == Slot.TARGET) t else cmd.target, at = cmd.at.merge(at),
            )
            else -> if (slot == Slot.TARGET) cmd.withTarget(t) else cmd
        }
    }
}
