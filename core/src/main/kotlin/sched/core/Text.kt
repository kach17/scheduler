package sched.core

import java.util.concurrent.ConcurrentHashMap

private val PATTERNS = ConcurrentHashMap<String, Regex>()

/** A regex compiled once per pattern, however many sentences are read: finders can write patterns inline without recompiling each call. */
internal fun rx(pattern: String): Regex = PATTERNS.getOrPut(pattern) { Regex(pattern) }

private val WHITESPACE = Regex("""\s+""")

/** Runs of spaces become one; ends trimmed. */
internal fun String.squeeze(): String = replace(WHITESPACE, " ").trim()
