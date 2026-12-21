package com.voicecall.ai

import com.voicecall.ai.api.TtsTextCleaner
import org.junit.Assert.assertEquals
import org.junit.Test

class TtsTextCleanerTest {

    @Test
    fun removesMarkdownAndKeepsLinkLabel() {
        val input = "**नमस्ते**, *दोस्त*! [OpenRouter](https://openrouter.ai) `Hello` #सुनो 🚀"
        assertEquals("नमस्ते, दोस्त! OpenRouter Hello सुनो", TtsTextCleaner.clean(input))
    }

    @Test
    fun removesRawUrlsAndDecorativeSymbols() {
        val input = "Try https://example.com now ✨ — ठीक है!"
        assertEquals("Try now ठीक है!", TtsTextCleaner.clean(input))
    }

    @Test
    fun collapsesWhitespaceAndRemovesListMarkers() {
        val input = "  - पहला जवाब  \n  - दूसरा जवाब  "
        assertEquals("पहला जवाब दूसरा जवाब", TtsTextCleaner.clean(input))
    }
}
