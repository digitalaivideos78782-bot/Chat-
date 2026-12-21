package com.voicecall.ai

import com.voicecall.ai.api.ConversationHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationHistoryTest {

    @Test
    fun keepsOnlyTheLastTenTurns() {
        val history = ConversationHistory()
        for (index in 1..12) {
            history.addTurn("user-$index", "assistant-$index")
        }

        assertEquals(10, history.turnCount)
        val messages = history.messages()
        assertEquals(21, messages.size)
        assertEquals("system", messages.first().role)
        assertEquals("user-3", messages[1].content)
        assertEquals("assistant-12", messages.last().content)
    }

    @Test
    fun defaultPromptRequestsShortSpokenFriendLikeReplies() {
        val prompt = ConversationHistory.DEFAULT_SYSTEM_PROMPT
        assertTrue(prompt.contains("Hindi/Hinglish"))
        assertTrue(prompt.contains("1-2 short spoken lines"))
        assertTrue(prompt.contains("Do not use bullet points"))
    }

    @Test
    fun clearRemovesConversationButKeepsSystemPrompt() {
        val history = ConversationHistory()
        history.addTurn("hello", "hi")
        history.clear()

        assertEquals(0, history.turnCount)
        assertEquals(1, history.messages().size)
        assertEquals("system", history.messages().first().role)
    }
}
