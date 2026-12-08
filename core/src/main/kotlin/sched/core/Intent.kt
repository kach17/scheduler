package sched.core

import java.time.LocalDateTime

internal class Utterance(val text: String, val t: String, val now: LocalDateTime)

/**
 * One thing the person can mean, in its own file. `claims` is a cheap trigger; `build` makes the command, or declines (null) so
 * the next intent gets a turn. The order of [Parser.intents] is the order of precedence.
 *
 * To add an intent: (1) add a [Command] subclass, (2) write its Intent in a new file here, (3) list it in [Parser.intents],
 * (4) handle the command in ScheduleService (the compiler points at the `when`), (5) add sentences to the corpus.
 */
internal class Intent(val name: String, val claims: (Utterance) -> Boolean, val build: (Utterance) -> Command?)
