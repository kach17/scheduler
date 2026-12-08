package sched.core

/**
 * What carrying out a command does to the person's schedule. Declared once, here, for every command;
 * [ScheduleService] obeys it, and a check runs one example of each command to prove the outcome matches.
 *
 * A new command does not compile until it is listed, and its example in the checks must behave as declared.
 */
enum class Effect {
    /** Applied at once and returned with Undo. For additions and low-risk, reversible changes. A clash with something else asks first. */
    APPLY,

    /** Moving or removing something that already exists is never silent: shown as a proposal, applied only when confirmed. */
    CONFIRM,

    /** Nothing changes. Answers a question or says it was not understood. */
    READ,
}

fun effectOf(c: Command): Effect = when (c) {
    is Command.CreateAppointment, is Command.CreateTask, is Command.AddReminder -> Effect.APPLY
    is Command.Complete, is Command.Skip -> Effect.APPLY
    is Command.Reschedule, is Command.Shift, is Command.Cancel -> Effect.CONFIRM
    is Command.Query, is Command.Unknown -> Effect.READ
}
