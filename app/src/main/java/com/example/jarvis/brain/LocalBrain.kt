package com.example.jarvis.brain

import java.math.BigDecimal
import java.math.RoundingMode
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
    TIME, DATE, GREETING, IDENTITY, HELP, THANKS, REPEAT, MATH, KNOWLEDGE, STUDY_TIP, UNKNOWN
}

private data class IntentMatch(
    val type: IntentType,
    val confidence: Float
)

private class IntentClassifier {
    fun classify(input: String): IntentMatch {
        val q = normalize(input)
        if (q.isBlank()) return IntentMatch(IntentType.UNKNOWN, 0f)

        // Deliberately limited to one basic arithmetic operation; no code is evaluated.
        val arithmetic = Regex(
            """(?:calculate|solve|what is|what's)?\s*(-?\d+(?:\.\d+)?)\s*([+*/x×-])\s*(-?\d+(?:\.\d+)?)""",
            RegexOption.IGNORE_CASE
        )
        if (arithmetic.matches(q)) return IntentMatch(IntentType.MATH, 0.99f)

        if (listOf(
                "photosynthesis", "mitochondria", "dna", "atom", "gravity",
                "force", "cell", "ecosystem", "artificial intelligence",
                "machine learning", "solar system", "evaporation", "democracy"
            ).any { q.contains(it) }) {
            return IntentMatch(IntentType.KNOWLEDGE, 0.86f)
        }

        if (listOf("how to study", "study tips", "active recall", "remember what i study")
                .any { q.contains(it) }) {
            return IntentMatch(IntentType.STUDY_TIP, 0.9f)
        }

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
        value.lowercase(Locale.ROOT).trim().replace(Regex("[^\\p{L}\\p{N}\\s.+*/x×-]"), " ")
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
            IntentType.HELP -> "Offline mode can answer greetings, time and date questions, simple arithmetic, selected science topics, and study-method questions. Notes and Code Lab are also available. For open-ended answers, connect an approved AI provider with a parent or guardian's help."
            IntentType.THANKS -> "You're welcome. What would you like to work on next?"
            IntentType.REPEAT -> if (lastReply.isNotBlank()) lastReply else "There is no earlier reply in this session to repeat."
            IntentType.MATH -> calculate(clean)
            IntentType.KNOWLEDGE -> knowledgeAnswer(clean)
            IntentType.STUDY_TIP -> "Try active recall: read a small section, close the book, explain the idea from memory, then check what you missed. Review it again later and practise a few questions. Short, focused sessions are more useful than simply rereading."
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

    private fun calculate(input: String): String {
        val match = Regex(
            """(?:calculate|solve|what is|what's)?\s*(-?\d+(?:\.\d+)?)\s*([+*/x×-])\s*(-?\d+(?:\.\d+)?)""",
            RegexOption.IGNORE_CASE
        ).matchEntire(input.lowercase(Locale.ROOT).trim())
            ?: return "I can calculate one basic operation at a time, such as 24 + 6 or 8 × 7."

        val left = match.groupValues[1].toBigDecimalOrNull()
            ?: return "I couldn't read the first number."
        val operator = match.groupValues[2]
        val right = match.groupValues[3].toBigDecimalOrNull()
            ?: return "I couldn't read the second number."

        val result = when (operator) {
            "+" -> left.add(right)
            "-" -> left.subtract(right)
            "*", "x", "×" -> left.multiply(right)
            "/" -> {
                if (right.compareTo(BigDecimal.ZERO) == 0) return "Division by zero is undefined."
                left.divide(right, 8, RoundingMode.HALF_UP).stripTrailingZeros()
            }
            else -> return "I can only calculate addition, subtraction, multiplication, and division offline."
        }
        return "The answer is ${result.stripTrailingZeros().toPlainString()}."
    }

    private fun knowledgeAnswer(input: String): String {
        val q = input.lowercase(Locale.ROOT)
        return when {
            "photosynthesis" in q -> "Photosynthesis is the process by which green plants use light energy to make glucose from carbon dioxide and water. Oxygen is released as a by-product. It mainly takes place in chloroplasts."
            "mitochondria" in q -> "Mitochondria are cell organelles where most aerobic cellular respiration takes place. They help produce ATP, the cell's usable energy currency."
            Regex("\\bdna\\b").containsMatchIn(q) -> "DNA (deoxyribonucleic acid) is the molecule that stores hereditary instructions in most living organisms. Sections of DNA called genes help guide cell functions and inherited traits."
            Regex("\\batom\\b").containsMatchIn(q) -> "An atom is the basic unit of a chemical element. It has a nucleus containing protons and usually neutrons, with electrons occupying regions around the nucleus."
            "gravity" in q -> "Gravity is the attractive interaction between objects that have mass. On Earth, it gives objects weight and makes unsupported objects fall toward the ground."
            Regex("\\bforce\\b").containsMatchIn(q) -> "A force is a push or pull that can change an object's motion or shape. In the SI system, force is measured in newtons."
            Regex("\\bcell\\b").containsMatchIn(q) -> "A cell is the basic structural and functional unit of life. Some organisms consist of one cell, while plants and animals are made of many cells."
            "ecosystem" in q -> "An ecosystem includes living organisms and the non-living parts of their environment interacting in a place. Examples include forests, ponds, and grasslands."
            "artificial intelligence" in q || Regex("\\bmachine learning\\b").containsMatchIn(q) -> "Artificial intelligence is a field of computing that builds systems able to perform tasks such as recognizing patterns, understanding language, or making predictions. Machine learning is one approach in which systems learn patterns from data."
            "solar system" in q -> "The Solar System consists of the Sun and the objects held by its gravity, including eight planets, dwarf planets, moons, asteroids, and comets."
            "evaporation" in q -> "Evaporation is the change of a liquid into a gas from its surface. It can happen below the liquid's boiling point and generally becomes faster when the liquid is warmer."
            "democracy" in q -> "Democracy is a form of government in which people have a role in choosing their representatives or making public decisions, usually through voting."
            else -> "I have a small offline science and general-knowledge library, but I don't have a reliable stored answer for that topic yet."
        }
    }

    private fun unknownReply(input: String): String {
        val lower = input.lowercase(Locale.ROOT)
        return when {
            lower.startsWith("why ") -> "I don't have enough knowledge available offline to explain that reliably. An approved AI provider would be needed."
            lower.startsWith("how ") -> "I need more information to answer that accurately while offline. Try asking one specific step or enable an AI provider later."
            else -> "I understood your message, but my offline knowledge is limited. I won't guess. Try a basic calculation, a supported science topic, or connect an approved AI provider for open-ended questions."
        }
    }
}

/** Future cloud providers must implement this contract and be explicitly enabled by the owner. */
interface AiProvider {
    val providerName: String
    suspend fun generate(prompt: String, conversationContext: List<String>): String
}
