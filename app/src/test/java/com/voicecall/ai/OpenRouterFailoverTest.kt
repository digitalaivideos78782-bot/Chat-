package com.voicecall.ai

import com.voicecall.ai.api.ChatMessage
import com.voicecall.ai.api.OpenRouterClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Test

class OpenRouterFailoverTest {

    @Test
    fun retriesWithBackupKeyFor401402And429() {
        listOf(401, 402, 429).forEach { errorCode ->
            val server = MockWebServer()
            try {
                server.start()
                server.enqueue(MockResponse().setResponseCode(errorCode).setBody("""{"error":"retry"}"""))
                server.enqueue(successResponse("Namaste, dost!"))

                val client = OpenRouterClient(apiBaseUrl = server.url("/api/v1/"))
                val reply = client.sendMessage(
                    primaryApiKey = "test-primary-key",
                    backupApiKey = "test-backup-key",
                    model = "openrouter/free",
                    messages = listOf(ChatMessage("user", "Hello"))
                )

                assertEquals("Namaste, dost!", reply)
                assertEquals("Bearer test-primary-key", server.takeRequest().getHeader("Authorization"))
                assertEquals("Bearer test-backup-key", server.takeRequest().getHeader("Authorization"))
            } finally {
                server.shutdown()
            }
        }
    }

    @Test
    fun parsesAssistantReplyFromOpenRouterJson() {
        val server = MockWebServer()
        try {
            server.start()
            server.enqueue(successResponse("Hello from the AI"))
            val client = OpenRouterClient(apiBaseUrl = server.url("/api/v1/"))

            val reply = client.sendMessage(
                primaryApiKey = "test-api-key",
                model = "openrouter/free",
                messages = listOf(
                    ChatMessage("system", "Be concise"),
                    ChatMessage("user", "Hi")
                )
            )

            assertEquals("Hello from the AI", reply)
            val request = server.takeRequest()
            assertEquals("/api/v1/chat/completions", request.path)
            assertEquals("Bearer test-api-key", request.getHeader("Authorization"))
        } finally {
            server.shutdown()
        }
    }

    private fun successResponse(content: String): MockResponse {
        val escaped = content.replace("\\", "\\\\").replace("\"", "\\\"")
        return MockResponse()
            .setResponseCode(200)
            .setBody("""{"choices":[{"message":{"role":"assistant","content":"$escaped"}}]}""")
    }
}
