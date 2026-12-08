package sched.core

internal val SkipIntent = Intent("skip", { it.t == "skip" || SKIP.containsMatchIn(it.t) }) { u ->
    if (u.t == "skip") Command.Skip("", null) else SKIP.find(u.t)?.let { m ->
        var rest = m.groupValues[1]
        val d = findDate(rest, u.now.toLocalDate())
        if (d != null) rest = rest.removeRange(d.range)
        Command.Skip(SKIP_NOISE.replace(rest, " ").squeeze(), d?.value)
    }
}

private val SKIP = Regex("""^skip\s+(.+)$""")
private val SKIP_NOISE = Regex("""\b(?:this week|this time|next time|the next one|just|once|for now|the)\b""")
