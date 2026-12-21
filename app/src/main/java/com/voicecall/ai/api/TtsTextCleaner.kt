package com.voicecall.ai.api

/** Converts model markdown into short, speakable plain text. */
object TtsTextCleaner {

    fun clean(input: String): String {
        return input
            .replace(Regex("(?s)\\u0060\\u0060\\u0060.*?\\u0060\\u0060\\u0060"), " ")
            .replace(Regex("!\\[([^\\]]*)]\\([^)]+\\)"), " ")
            .replace(Regex("""\\[([^\\]]+)]\\([^)]+\\)"""), "$1")
            .replace(Regex("""<https?://[^>]+>""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""(?i)\\b(?:https?://|www\\.)\\S+"""), " ")
            .replace(Regex("(?m)^\\s*[-+•]\\s+"), "")
            .replace("*", "")
            .replace("#", "")
            .replace("_", "")
            .replace("~", "")
            .replace(0x60.toChar().toString(), "")
            .replace(">", "")
            .replace(Regex("[^\\p{L}\\p{N}\\p{M}\\s.,!?;:'’\"()\\-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
