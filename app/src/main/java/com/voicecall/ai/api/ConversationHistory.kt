package com.voicecall.ai.api

data class ChatMessage(
    val role: String,
    val content: String
)

data class ConversationTurn(
    val userText: String,
    val assistantText: String
)

/**
 * Maintains a rolling conversation window. A turn is one user message plus one AI reply.
 */
class ConversationHistory(
    private val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    private val maxTurns: Int = MAX_TURNS
) {
    private val history = mutableListOf<ConversationTurn>()

    init {
        require(maxTurns > 0) { "maxTurns must be greater than zero" }
    }

    val turnCount: Int
        get() = history.size

    fun addTurn(userText: String, assistantText: String) {
        history.add(ConversationTurn(userText.trim(), assistantText.trim()))
        while (history.size > maxTurns) {
            history.removeAt(0)
        }
    }

    fun messages(): List<ChatMessage> {
        val messages = ArrayList<ChatMessage>(1 + history.size * 2)
        messages += ChatMessage("system", systemPrompt)
        history.forEach { turn ->
            messages += ChatMessage("user", turn.userText)
            messages += ChatMessage("assistant", turn.assistantText)
        }
        return messages
    }

    fun clear() {
        history.clear()
    }

    companion object {
        const val MAX_TURNS = 10
        const val DEFAULT_SYSTEM_PROMPT =
            "You are Mitra, a warm, friendly AI companion. Speak like a helpful close friend in natural Hindi/Hinglish. Reply in only 1-2 short spoken lines. Keep it casual, clear and conversational. Do not use bullet points, markdown, lists, headings or long lectures."

        fun buildSystemPrompt(
            aiName: String = "Mitra",
            userName: String = "",
            languageCode: String = "hi-IN",
            customPersona: String = ""
        ): String {
            val languageInstruction = if (languageCode == "en-IN") {
                "Speak in natural Indian English."
            } else {
                "Speak in natural Hindi/Hinglish."
            }
            val nameInstruction = if (userName.isBlank()) {
                "The user's name is not specified."
            } else {
                "Address the user as $userName when it feels natural."
            }
            val personaInstruction = if (customPersona.isBlank()) {
                ""
            } else {
                "Additional personality guidance: $customPersona"
            }

            return "You are $aiName, a warm, friendly AI companion. $languageInstruction " +
                "Reply in only 1-2 short spoken lines. Keep it casual, clear and conversational. " +
                "Do not use bullet points, markdown, lists, headings or long lectures. " +
                "$nameInstruction $personaInstruction"
        }
    }
}
