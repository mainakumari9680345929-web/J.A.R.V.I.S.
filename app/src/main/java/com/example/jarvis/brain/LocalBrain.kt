package com.example.jarvis.brain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Offline-first reasoning shell for JARVIS.
 *
 * This is deterministic local intent handling, not a generative language model.
 * It deliberately has no network, microphone, file, or device-control access.
 */
data class BrainReply(
    val text: String,
    val intent: String,
    val confidence: Float,
    val source: String = "LOCAL"
)

private enum class IntentType {
    TIME, DATE, GREETING, IDENTITY, HELP, THANKS, REPEAT, UNKNOWN
}

private data class IntentMatch(
    val type: IntentType,
    val confidence: Float
)

private class IntentClassifier {
    fun classify(input: String): IntentMatch {
        val q = normalize(input)
        if (q.isBlank()) return IntentMatch(IntentType.UNKNOWN, 0f)

        val patterns = listOf(
            IntentType.TIME to listOf("what time", "current time", "time now", "samay kya", "kitne baje"),
            IntentType.DATE to listOf("today date", "what date", "which day", "date today", "aaj ki date", "aaj kya din"),
            IntentType.IDENTITY to listOf("who are you", "your name", "tum kaun", "aap kaun"),
            IntentType.HELP to listOf("what can you do", "help", "your features", "commands"),
            IntentType.THANKS to listOf("thank you", "thanks", "shukriya", "dhanyavaad"),
            IntentType.REPEAT to listOf("repeat that", "say again", "what did you say", "phir se bolo"),
            IntentType.GREETING to listOf("hello", "hi", "hey", "namaste", "good morning", "good evening")
        )

        for ((type, phrases) in patterns) {
            if (phrases.any { phrase -> q == phrase || q.startsWith("$phrase ") || q.endsWith(" $phrase") }) {
                return IntentMatch(type, if (q == phrases.firstOrNull { q == it }) 0.98f else 0.88f)
            }
        }

        if (Regex("\\b(time|clock)\\b").containsMatchIn(q)) return IntentMatch(IntentType.TIME, 0.72f)
        if (Regex("\\b(date|today|day)\\b").containsMatchIn(q)) return IntentMatch(IntentType.DATE, 0.72f)
        return IntentMatch(IntentType.UNKNOWN, 0.25f)
    }

    private fun normalize(value: String): String =
        value.lowercase(Locale.ROOT).trim().replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
}

/**
 * Session memory stays in RAM and is discarded when the app process ends.
 * No conversation is persisted or sent to a server.
 */
class LocalBrain {
    private val classifier = IntentClassifier()
    private val recentTurns = ArrayDeque<Pair<String, String>>()
    private var lastReply: String = ""

    fun respond(input: String, assistantName: String): BrainReply {
        val clean = input.trim()
        if (clean.isBlank()) {
            return BrainReply("Please type or speak a question.", "EMPTY", 1f)
        }

        val match = classifier.classify(clean)
        val answer = when (match.type) {
            IntentType.TIME -> "The current time is " +
                SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date()) + "."
            IntentType.DATE -> "Today is " +
                SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date()) + "."
            IntentType.GREETING -> "Hello. $assistantName is ready. What would you like help with?"
            IntentType.IDENTITY -> "I am $assistantName, an offline-first Android assistant. I am software, not a conscious being."
            IntentType.HELP -> "I can answer a small set of offline commands, speak replies, keep your app-local notes, and open Code Lab. A real generative AI provider is not connected yet."
            IntentType.THANKS -> "You're welcome. What would you like to work on next?"
            IntentType.REPEAT -> if (lastReply.isNotBlank()) lastReply else "There is no earlier reply in this session to repeat."
            IntentType.UNKNOWN -> unknownReply(clean)
        }

        recentTurns.addLast(clean to answer)
        while (recentTurns.size > 8) recentTurns.removeFirst()
        lastReply = answer
        return BrainReply(answer, match.type.name, match.confidence)
    }

    fun clearSessionMemory() {
        recentTurns.clear()
        lastReply = ""
    }

    fun sessionTurnCount(): Int = recentTurns.size

    private fun unknownReply(input: String): String {
        val lower = input.lowercase(Locale.ROOT)
        return when {
            lower.startsWith("why ") -> "I don't have enough knowledge available offline to explain that reliably. An approved AI provider would be needed."
            lower.startsWith("how ") -> "I need more information to answer that accurately while offline. Try asking one specific step or enable an AI provider later."
            else -> "I understood your message, but my offline knowledge is limited. I won't guess. A generative AI provider is not connected, so I can't answer this reliably yet."
        }
    }
}

/** Future cloud providers must implement this contract and be explicitly enabled by the owner. */
interface AiProvider {
    val providerName: String
    suspend fun generate(prompt: String, conversationContext: List<String>): String
}
