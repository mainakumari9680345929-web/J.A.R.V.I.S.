package com.example.jarvis.tools

/**
 * Explicit allow-list router for local JARVIS actions.
 *
 * It never invokes arbitrary code, shell commands, URLs, or Android intents.
 * Navigation is read-only. Actions that could change app state are returned as
 * confirmation-required and are not executed by this router.
 */
enum class ToolRisk { READ_ONLY, CONFIRMATION_REQUIRED }

data class ToolDefinition(
    val id: String,
    val description: String,
    val risk: ToolRisk
)

sealed class ToolRoute {
    data class Navigate(val destination: String, val toolId: String, val query: String? = null) : ToolRoute()
    data class NeedsConfirmation(val action: String, val message: String) : ToolRoute()
    data class NotMatched(val message: String = "No approved tool matched this request.") : ToolRoute()
}

class ToolRouter {
    private val tools = listOf(
        ToolDefinition("open_home", "Open the JARVIS home screen", ToolRisk.READ_ONLY),
        ToolDefinition("open_assistant", "Open the assistant chat", ToolRisk.READ_ONLY),
        ToolDefinition("open_notes", "Open local notes", ToolRisk.READ_ONLY),
        ToolDefinition("open_code_lab", "Open the local code editor", ToolRisk.READ_ONLY),
        ToolDefinition("open_settings", "Open assistant settings", ToolRisk.READ_ONLY),
        ToolDefinition("web_search", "Open the web search screen with an optional query", ToolRisk.READ_ONLY),
        ToolDefinition("lock_app", "Pause the JARVIS interface", ToolRisk.CONFIRMATION_REQUIRED)
    )

    fun availableTools(): List<ToolDefinition> = tools.toList()

    fun route(rawInput: String): ToolRoute {
        val input = normalize(rawInput)
        if (input.isBlank()) return ToolRoute.NotMatched()

        val aiCommands = listOf(
            Triple("ask chatgpt ", "cloud_ai_openai", "OpenAI"),
            Triple("ask openai ", "cloud_ai_openai", "OpenAI"),
            Triple("ask claude ", "cloud_ai_claude", "Claude"),
            Triple("ask online ai ", "cloud_ai_auto", "online AI"),
            Triple("ask jarvis ai ", "cloud_ai_auto", "online AI")
        )
        for ((prefix, toolId, providerName) in aiCommands) {
            if (input.startsWith(prefix)) {
                val prompt = input.removePrefix(prefix).trim()
                if (prompt.isNotBlank()) {
                    return ToolRoute.Navigate(
                        "AI Brain",
                        toolId,
                        prompt
                    )
                }
            }
        }

        val searchPrefix = listOf(
            "search the web for ",
            "search web for ",
            "web search for ",
            "google for ",
            "search for "
        ).firstOrNull { input.startsWith(it) }
        if (searchPrefix != null) {
            val query = input.removePrefix(searchPrefix).trim()
            if (query.isNotBlank()) return ToolRoute.Navigate("Web Search", "web_search", query)
        }
        if (input in listOf("web search", "open web search", "search the web", "open google")) {
            return ToolRoute.Navigate("Web Search", "web_search")
        }

        val destinations = listOf(
            Triple("open_notes", "Notes", listOf("open notes", "show notes", "go to notes", "my notes")),
            Triple("open_code_lab", "Code", listOf("open code", "open code lab", "code lab", "go to coding")),
            Triple("open_settings", "Settings", listOf("open settings", "assistant settings", "go to settings")),
            Triple("open_assistant", "Assistant", listOf("open assistant", "open chat", "go to assistant")),
            Triple("open_home", "Home", listOf("open home", "go home", "home screen"))
        )

        for ((toolId, destination, phrases) in destinations) {
            if (phrases.any { input == it || input.startsWith("$it ") }) {
                val definition = tools.firstOrNull { it.id == toolId }
                    ?: return ToolRoute.NotMatched()
                if (definition.risk != ToolRisk.READ_ONLY) return ToolRoute.NotMatched()
                return ToolRoute.Navigate(destination, toolId)
            }
        }

        if (input in listOf("lock jarvis", "lock app", "pause jarvis", "secure jarvis")) {
            val definition = tools.firstOrNull { it.id == "lock_app" }
                ?: return ToolRoute.NotMatched()
            if (definition.risk == ToolRisk.CONFIRMATION_REQUIRED) {
                return ToolRoute.NeedsConfirmation(
                    definition.id,
                    "This action is not automatic. Use the visible Lock button to pause the app."
                )
            }
        }
        return ToolRoute.NotMatched()
    }

    private fun normalize(value: String): String =
        value.lowercase().trim().replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .removePrefix("jarvis ")
            .trim()
}
