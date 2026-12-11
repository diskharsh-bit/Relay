package com.example

import com.example.data.security.ImageGenConfig
import com.example.data.security.ProviderPresets
import com.example.data.security.SttConfig
import com.example.data.security.TtsConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderConfigTest {

  @Test
  fun `presets include 9router and FreeLLMAPI ending in v1`() {
    val presets = ProviderPresets.defaults
    assertEquals(2, presets.size)
    assertEquals("9router", presets[0].displayName)
    assertEquals("FreeLLMAPI", presets[1].displayName)
    presets.forEach { preset ->
      assert(preset.baseUrl.endsWith("/v1"))
    }
  }

  @Test
  fun `normalizeBaseUrl trims whitespace and trailing slashes`() {
    assertEquals(
      "http://192.168.1.10:20128/v1",
      ProviderPresets.normalizeBaseUrl("  http://192.168.1.10:20128/v1/  "),
    )
    assertEquals(
      "https://api.example.com/v1",
      ProviderPresets.normalizeBaseUrl("https://api.example.com/v1///"),
    )
  }

  @Test
  fun `default image, tts, and stt configs have valid defaults`() {
    val image = ImageGenConfig()
    val tts = TtsConfig()
    val stt = SttConfig()
    assertEquals(ProviderPresets.NINE_ROUTER_ID, image.providerId)
    assertEquals("dall-e-3", image.modelId)
    assertEquals("tts-1", tts.modelId)
    assertTrue(ProviderPresets.TTS_VOICES.contains(tts.voice))
    assertEquals("whisper-1", stt.modelId)
  }
}
