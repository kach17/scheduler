package sched.core

internal val CancelIntent = Intent("cancel", { it.t in BARE_CANCEL || CANCEL.containsMatchIn(it.t) }) { u ->
    CANCEL.find(u.t)?.let { Command.Cancel(it.groupValues[1].trim()) } ?: Command.Cancel("")
}

private val BARE_CANCEL = setOf("cancel", "delete", "remove")
private val CANCEL = Regex("""^(?:cancel|delete|remove|drop|scrap|get rid of)\s+(.+)$""")
