package com.example.data.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject

enum class ThemeMode(val key: String, val label: String) {
  SYSTEM("system", "System"),
  LIGHT("light", "Light"),
  DARK("dark", "Dark");

  companion object {
    fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
  }
}

data class ProviderConfig(
  val id: String,
  val displayName: String,
  val baseUrl: String,
  val defaultBaseUrl: String,
)

data class ModelReference(val providerId: String, val modelId: String)

data class ImageGenConfig(
  val providerId: String = ProviderPresets.NINE_ROUTER_ID,
  val modelId: String = "dall-e-3",
)

data class TtsConfig(
  val providerId: String = ProviderPresets.NINE_ROUTER_ID,
  val modelId: String = "tts-1",
  val voice: String = "alloy",
)

data class SttConfig(
  val providerId: String = ProviderPresets.NINE_ROUTER_ID,
  val modelId: String = "whisper-1",
)

interface AppSettingsStore {
  fun getThemeMode(): ThemeMode

  fun setThemeMode(mode: ThemeMode)

  fun getProviders(): List<ProviderConfig>

  fun updateProviderBaseUrl(providerId: String, baseUrl: String)

  fun getApiKey(providerId: String): String

  fun setApiKey(providerId: String, apiKey: String)

  fun getSelectedModel(): ModelReference?

  fun setSelectedModel(model: ModelReference?)

  fun getRecentModels(): List<ModelReference>

  fun recordRecentModel(model: ModelReference)

  fun getImageGenConfig(): ImageGenConfig

  fun setImageGenConfig(config: ImageGenConfig)

  fun getTtsConfig(): TtsConfig

  fun setTtsConfig(config: TtsConfig)

  fun getSttConfig(): SttConfig

  fun setSttConfig(config: SttConfig)
}

object ProviderPresets {
  const val NINE_ROUTER_ID = "9router"
  const val FREE_LLM_API_ID = "freellmapi"

  val TTS_VOICES = listOf("alloy", "echo", "fable", "onyx", "nova", "shimmer")

  val defaults: List<ProviderConfig> =
    listOf(
      ProviderConfig(
        id = NINE_ROUTER_ID,
        displayName = "9router",
        baseUrl = "http://localhost:20128/v1",
        defaultBaseUrl = "http://localhost:20128/v1",
      ),
      ProviderConfig(
        id = FREE_LLM_API_ID,
        displayName = "FreeLLMAPI",
        baseUrl = "http://localhost:3001/v1",
        defaultBaseUrl = "http://localhost:3001/v1",
      ),
    )

  fun normalizeBaseUrl(raw: String): String = raw.trim().trimEnd('/')
}

class AndroidSecureSettingsStore(context: Context) : AppSettingsStore {
  private val appContext = context.applicationContext
  private val prefs: SharedPreferences =
    appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val keyAlias = KEY_ALIAS

  override fun getThemeMode(): ThemeMode = ThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, null))

  override fun setThemeMode(mode: ThemeMode) {
    prefs.edit().putString(KEY_THEME_MODE, mode.key).apply()
  }

  override fun getProviders(): List<ProviderConfig> =
    ProviderPresets.defaults.map { preset ->
      val saved = prefs.getString("$KEY_BASE_URL_PREFIX${preset.id}", null)
      val baseUrl =
        if (saved.isNullOrBlank()) preset.defaultBaseUrl
        else ProviderPresets.normalizeBaseUrl(saved)
      preset.copy(baseUrl = baseUrl)
    }

  override fun updateProviderBaseUrl(providerId: String, baseUrl: String) {
    val normalized = ProviderPresets.normalizeBaseUrl(baseUrl)
    prefs.edit().putString("$KEY_BASE_URL_PREFIX$providerId", normalized).apply()
  }

  override fun getApiKey(providerId: String): String {
    val encoded = prefs.getString("$KEY_API_KEY_PREFIX$providerId", null) ?: return ""
    if (encoded.isBlank()) return ""
    return decrypt(encoded) ?: ""
  }

  override fun setApiKey(providerId: String, apiKey: String) {
    val trimmed = apiKey.trim()
    if (trimmed.isEmpty()) {
      prefs.edit().remove("$KEY_API_KEY_PREFIX$providerId").apply()
      return
    }
    val encrypted = encrypt(trimmed)
    prefs.edit().putString("$KEY_API_KEY_PREFIX$providerId", encrypted).apply()
  }

  override fun getSelectedModel(): ModelReference? {
    val providerId = prefs.getString(KEY_SELECTED_PROVIDER, null) ?: return null
    val modelId = prefs.getString(KEY_SELECTED_MODEL, null) ?: return null
    if (providerId.isBlank() || modelId.isBlank()) return null
    return ModelReference(providerId = providerId, modelId = modelId)
  }

  override fun setSelectedModel(model: ModelReference?) {
    if (model == null) {
      prefs.edit().remove(KEY_SELECTED_PROVIDER).remove(KEY_SELECTED_MODEL).apply()
    } else {
      prefs
        .edit()
        .putString(KEY_SELECTED_PROVIDER, model.providerId)
        .putString(KEY_SELECTED_MODEL, model.modelId)
        .apply()
    }
  }

  override fun getRecentModels(): List<ModelReference> {
    val raw = prefs.getString(KEY_RECENT_MODELS, null) ?: return emptyList()
    return try {
      val array = JSONArray(raw)
      buildList {
        for (i in 0 until array.length()) {
          val obj = array.optJSONObject(i) ?: continue
          val providerId = obj.optString("providerId")
          val modelId = obj.optString("modelId")
          if (providerId.isNotBlank() && modelId.isNotBlank()) {
            add(ModelReference(providerId, modelId))
          }
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  override fun recordRecentModel(model: ModelReference) {
    val updated =
      (listOf(model) + getRecentModels().filterNot { it == model }).take(MAX_RECENT_MODELS)
    val array = JSONArray()
    updated.forEach { item ->
      array.put(
        JSONObject().apply {
          put("providerId", item.providerId)
          put("modelId", item.modelId)
        }
      )
    }
    prefs.edit().putString(KEY_RECENT_MODELS, array.toString()).apply()
  }

  override fun getImageGenConfig(): ImageGenConfig =
    ImageGenConfig(
      providerId =
        prefs.getString(KEY_IMAGE_PROVIDER, null)?.takeIf { it.isNotBlank() }
          ?: ProviderPresets.NINE_ROUTER_ID,
      modelId = prefs.getString(KEY_IMAGE_MODEL, null)?.takeIf { it.isNotBlank() } ?: "dall-e-3",
    )

  override fun setImageGenConfig(config: ImageGenConfig) {
    prefs
      .edit()
      .putString(KEY_IMAGE_PROVIDER, config.providerId)
      .putString(KEY_IMAGE_MODEL, config.modelId.trim())
      .apply()
  }

  override fun getTtsConfig(): TtsConfig =
    TtsConfig(
      providerId =
        prefs.getString(KEY_TTS_PROVIDER, null)?.takeIf { it.isNotBlank() }
          ?: ProviderPresets.NINE_ROUTER_ID,
      modelId = prefs.getString(KEY_TTS_MODEL, null)?.takeIf { it.isNotBlank() } ?: "tts-1",
      voice = prefs.getString(KEY_TTS_VOICE, null)?.takeIf { it.isNotBlank() } ?: "alloy",
    )

  override fun setTtsConfig(config: TtsConfig) {
    prefs
      .edit()
      .putString(KEY_TTS_PROVIDER, config.providerId)
      .putString(KEY_TTS_MODEL, config.modelId.trim())
      .putString(KEY_TTS_VOICE, config.voice.trim())
      .apply()
  }

  override fun getSttConfig(): SttConfig =
    SttConfig(
      providerId =
        prefs.getString(KEY_STT_PROVIDER, null)?.takeIf { it.isNotBlank() }
          ?: ProviderPresets.NINE_ROUTER_ID,
      modelId = prefs.getString(KEY_STT_MODEL, null)?.takeIf { it.isNotBlank() } ?: "whisper-1",
    )

  override fun setSttConfig(config: SttConfig) {
    prefs
      .edit()
      .putString(KEY_STT_PROVIDER, config.providerId)
      .putString(KEY_STT_MODEL, config.modelId.trim())
      .apply()
  }

  private fun getOrCreateSecretKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = keyStore.getKey(keyAlias, null) as? SecretKey
    if (existing != null) return existing

    val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec =
      KeyGenParameterSpec.Builder(
          keyAlias,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build()
    keyGenerator.init(spec)
    return keyGenerator.generateKey()
  }

  private fun encrypt(plaintext: String): String {
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
    val iv = cipher.iv
    val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
    val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
    val dataB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
    return "$ivB64:$dataB64"
  }

  private fun decrypt(payload: String): String? {
    return try {
      val parts = payload.split(':', limit = 2)
      if (parts.size != 2) return null
      val iv = Base64.decode(parts[0], Base64.NO_WRAP)
      val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
      val cipher = Cipher.getInstance(TRANSFORMATION)
      val spec = GCMParameterSpec(128, iv)
      cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), spec)
      val plainBytes = cipher.doFinal(ciphertext)
      String(plainBytes, StandardCharsets.UTF_8)
    } catch (_: Exception) {
      null
    }
  }

  companion object {
    private const val PREFS_NAME = "relay_secure_prefs"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "relay_api_key_aes_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_BASE_URL_PREFIX = "base_url_"
    private const val KEY_API_KEY_PREFIX = "enc_api_key_"
    private const val KEY_SELECTED_PROVIDER = "selected_provider"
    private const val KEY_SELECTED_MODEL = "selected_model"
    private const val KEY_RECENT_MODELS = "recent_models"
    private const val KEY_IMAGE_PROVIDER = "image_provider"
    private const val KEY_IMAGE_MODEL = "image_model"
    private const val KEY_TTS_PROVIDER = "tts_provider"
    private const val KEY_TTS_MODEL = "tts_model"
    private const val KEY_TTS_VOICE = "tts_voice"
    private const val KEY_STT_PROVIDER = "stt_provider"
    private const val KEY_STT_MODEL = "stt_model"
    private const val MAX_RECENT_MODELS = 6
  }
}
