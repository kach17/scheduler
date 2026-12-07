package sched.app.logic

/** Spoken yes/no while a proposal is waiting. Anything else is treated as a new command. */
object VoiceWords {
    enum class Answer { YES, NO, OTHER }

    private val yes = setOf("yes", "yeah", "yep", "yup", "ok", "okay", "sure", "confirm", "go ahead", "do it", "schedule it", "that works", "sounds good")
    private val no = setOf("no", "nope", "cancel", "never mind", "nevermind", "don't", "dont", "stop", "leave it")

    fun answer(text: String): Answer {
        val t = text.lowercase().replace(Regex("[^a-z' ]"), " ").trim().replace(Regex("\\s+"), " ")
        return when {
            t in yes -> Answer.YES
            t in no -> Answer.NO
            else -> Answer.OTHER
        }
    }
}
