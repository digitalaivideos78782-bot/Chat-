package com.voicecall.ai.api

/** Converts model markdown into short, speakable plain text. */
object TtsTextCleaner {

    fun clean(input: String): String {
        val fence = 0x60.toChar().toString().repeat(3)
        return input
            .replace(Regex("(?s)" + Regex.escape(fence) + ".*?" + Regex.escape(fence)), " ")
            .replace(Regex("!\\[[^\\]]*]\\([^)]+\\)"), " ")
            .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)")) { match -> match.groupValues[1] }
            .replace(Regex("<https?://[^>]+>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("(?i)\\b(?:https?://|www\\.)\\S+"), " ")
            .replace(Regex("(?m)^\\s*[-+•]\\s+"), "")
            .replace("*", "")
            .replace("#", "")
            .replace("_", "")
            .replace("~", "")
            .replace(fence.first().toString(), "")
            .replace(">", "")
            .replace(Regex("[^\\p{L}\\p{N}\\p{M}\\s.,!?;:'’\"()\\-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
