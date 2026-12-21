package com.voicecall.ai.api

import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class FreeModel(
    val id: String,
    val name: String
)

class OpenRouterException(
    val httpStatusCode: Int,
    message: String = "OpenRouter request failed (HTTP $httpStatusCode)"
) : IOException(message)

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
private val OPENROUTER_API_BASE_URL = "https://openrouter.ai/api/v1/".toHttpUrl()

private fun createDefaultHttpClient(): OkHttpClient {
    return OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()
}

/** Direct HTTPS client for OpenRouter. No third-party backend is involved. */
class OpenRouterClient(
    private val httpClient: OkHttpClient = createDefaultHttpClient(),
    private val apiBaseUrl: HttpUrl = OPENROUTER_API_BASE_URL
) {

    @Throws(IOException::class)
    fun sendMessage(
        primaryApiKey: String,
        backupApiKey: String? = null,
        model: String,
        messages: List<ChatMessage>
    ): String {
        require(primaryApiKey.isNotBlank()) { "A primary API key is required." }
        require(model.isNotBlank()) { "A model ID is required." }
        require(messages.isNotEmpty()) { "At least one chat message is required." }

        val requestBody = JSONObject()
            .put("model", model)
            .put("stream", false)
            .put("messages", JSONArray().apply {
                messages.forEach { message ->
                    put(JSONObject()
                        .put("role", message.role)
                        .put("content", message.content))
                }
            })
            .toString()
            .toRequestBody(JSON_MEDIA_TYPE)

        val response = executeWithFailover(primaryApiKey, backupApiKey) { key ->
            Request.Builder()
                .url(endpoint("chat/completions"))
                .header("Authorization", "Bearer $key")
                .header("Content-Type", "application/json")
                .header("X-Title", "Voice Call AI")
                .post(requestBody)
                .build()
        }

        return response.use { parseAssistantReply(readSuccessfulBody(it)) }
    }

    @Throws(IOException::class)
    fun fetchFreeModels(
        primaryApiKey: String,
        backupApiKey: String? = null
    ): List<FreeModel> {
        require(primaryApiKey.isNotBlank()) { "An API key is required." }

        val response = executeWithFailover(primaryApiKey, backupApiKey) { key ->
            Request.Builder()
                .url(endpoint("models"))
                .header("Authorization", "Bearer $key")
                .get()
                .build()
        }

        return response.use {
            val root = JSONObject(readSuccessfulBody(it))
            val data = root.optJSONArray("data") ?: JSONArray()
            buildList {
                for (index in 0 until data.length()) {
                    val item = data.optJSONObject(index) ?: continue
                    val id = item.optString("id").trim()
                    if (id.endsWith(":free", ignoreCase = true)) {
                        val name = item.optString("name").takeIf(String::isNotBlank) ?: id
                        add(FreeModel(id = id, name = name))
                    }
                }
            }
        }
    }

    private fun executeWithFailover(
        primaryApiKey: String,
        backupApiKey: String?,
        requestFactory: (String) -> Request
    ): Response {
        val firstResponse = httpClient.newCall(requestFactory(primaryApiKey)).execute()
        val shouldRetry = firstResponse.code in RETRYABLE_STATUS_CODES &&
            !backupApiKey.isNullOrBlank() &&
            backupApiKey != primaryApiKey

        if (shouldRetry) {
            firstResponse.close()
            return httpClient.newCall(requestFactory(backupApiKey!!)).execute()
        }
        return firstResponse
    }

    private fun readSuccessfulBody(response: Response): String {
        val body = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            throw OpenRouterException(response.code)
        }
        if (body.isBlank()) {
            throw IOException("OpenRouter returned an empty response.")
        }
        return body
    }

    private fun parseAssistantReply(json: String): String {
        val root = JSONObject(json)
        val choices = root.optJSONArray("choices")
            ?: throw IOException("OpenRouter response did not contain choices.")
        val message = choices.optJSONObject(0)?.optJSONObject("message")
            ?: throw IOException("OpenRouter response did not contain an assistant message.")
        val content = message.optString("content").trim()
        if (content.isBlank()) {
            throw IOException("OpenRouter returned an empty assistant reply.")
        }
        return content
    }

    private fun endpoint(path: String): HttpUrl {
        return apiBaseUrl.newBuilder()
            .addPathSegments(path)
            .build()
    }

    companion object {
        private val RETRYABLE_STATUS_CODES = setOf(401, 402, 429)
    }
}
