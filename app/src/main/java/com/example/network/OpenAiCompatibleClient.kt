package com.example.network

import android.util.Base64
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject

class OpenAiCompatibleClient(
  private val okHttpClient: OkHttpClient = defaultOkHttpClient(),
) : AiChatClient {

  override suspend fun fetchModels(
    providerId: String,
    baseUrl: String,
    apiKey: String,
  ): ModelsFetchResult =
    withContext(Dispatchers.IO) {
      val endpoint = buildEndpointUrl(baseUrl, "models")
      if (endpoint == null) {
        return@withContext ModelsFetchResult.Failure(
          "Invalid base URL. Use http:// or https:// ending in /v1."
        )
      }

      val requestBuilder =
        Request.Builder().url(endpoint).get().header("Accept", "application/json")
      if (apiKey.isNotBlank()) {
        requestBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
      }

      try {
        okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
          val bodyString = response.body?.string().orEmpty()
          if (!response.isSuccessful) {
            val error = parseHttpError(response.code, response.message, bodyString)
            return@withContext ModelsFetchResult.Failure(error.userMessage)
          }

          val models = parseModelsResponse(providerId, bodyString)
          if (models.isEmpty()) {
            return@withContext ModelsFetchResult.Failure(
              "Connected, but no models were returned by /models."
            )
          }
          ModelsFetchResult.Success(models)
        }
      } catch (t: Throwable) {
        ModelsFetchResult.Failure(mapThrowableToAiError(t).userMessage)
      }
    }

  override suspend fun testConnection(baseUrl: String, apiKey: String): ConnectionTestResult {
    return when (val result = fetchModels("test", baseUrl, apiKey)) {
      is ModelsFetchResult.Success -> ConnectionTestResult.Success(result.models.size)
      is ModelsFetchResult.Failure -> ConnectionTestResult.Failure(result.errorMessage)
    }
  }

  override fun streamChatCompletion(
    baseUrl: String,
    apiKey: String,
    model: String,
    messages: List<ChatMessagePayload>,
  ): Flow<ChatCompletionEvent> =
    callbackFlow {
        val endpoint = buildEndpointUrl(baseUrl, "chat/completions")
        if (endpoint == null) {
          trySend(
            ChatCompletionEvent.Error(
              AiError.InvalidUrl("Invalid base URL. Check your provider settings.")
            )
          )
          close()
          return@callbackFlow
        }

        val payloadJson =
          JSONObject().apply {
            put("model", model)
            put("stream", true)
            put(
              "messages",
              JSONArray().apply {
                messages.forEach { msg ->
                  put(
                    JSONObject().apply {
                      put("role", msg.role)
                      put("content", msg.content)
                    }
                  )
                }
              },
            )
          }

        val requestBuilder =
          Request.Builder()
            .url(endpoint)
            .header("Accept", "text/event-stream, application/json")
            .post(payloadJson.toString().toRequestBody(JSON_MEDIA_TYPE))

        if (apiKey.isNotBlank()) {
          requestBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
        }

        val call = okHttpClient.newCall(requestBuilder.build())

        try {
          val response = call.execute()
          response.use { resp -> handleChatResponse(resp) }
        } catch (t: Throwable) {
          if (!call.isCanceled()) {
            trySend(ChatCompletionEvent.Error(mapThrowableToAiError(t)))
          }
        } finally {
          close()
        }

        awaitClose { call.cancel() }
      }
      .flowOn(Dispatchers.IO)

  override suspend fun generateImage(
    baseUrl: String,
    apiKey: String,
    model: String,
    prompt: String,
  ): ImageGenerationResult =
    withContext(Dispatchers.IO) {
      val endpoint = buildEndpointUrl(baseUrl, "images/generations")
      if (endpoint == null) {
        return@withContext ImageGenerationResult.Failure(
          "Invalid base URL. Check your provider settings."
        )
      }

      val payloadJson =
        JSONObject().apply {
          put("model", model.trim())
          put("prompt", prompt.trim())
          put("n", 1)
        }

      val requestBuilder =
        Request.Builder()
          .url(endpoint)
          .header("Accept", "application/json")
          .post(payloadJson.toString().toRequestBody(JSON_MEDIA_TYPE))

      if (apiKey.isNotBlank()) {
        requestBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
      }

      try {
        okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
          val bodyString = response.body?.string().orEmpty()
          if (!response.isSuccessful) {
            val error = parseHttpError(response.code, response.message, bodyString)
            return@withContext ImageGenerationResult.Failure(error.userMessage)
          }

          val json = JSONObject(bodyString)
          extractErrorMessageFromJson(json)?.let { errMsg ->
            return@withContext ImageGenerationResult.Failure(errMsg)
          }

          val dataArray = json.optJSONArray("data")
          val first = dataArray?.optJSONObject(0)
          if (first == null) {
            return@withContext ImageGenerationResult.Failure(
              "No image data returned from /images/generations."
            )
          }

          val revisedPrompt =
            first.optString("revised_prompt").takeIf { it.isNotBlank() && it != "null" }
          val b64 = first.optString("b64_json").takeIf { it.isNotBlank() && it != "null" }
          if (b64 != null) {
            val decoded = decodeBase64Image(b64)
            return@withContext if (decoded != null && decoded.isNotEmpty()) {
              ImageGenerationResult.Success(decoded, revisedPrompt)
            } else {
              ImageGenerationResult.Failure("Failed to decode base64 image data.")
            }
          }

          val url = first.optString("url").takeIf { it.isNotBlank() && it != "null" }
          if (url != null) {
            if (url.startsWith("data:image", ignoreCase = true)) {
              val decoded = decodeBase64Image(url)
              return@withContext if (decoded != null && decoded.isNotEmpty()) {
                ImageGenerationResult.Success(decoded, revisedPrompt)
              } else {
                ImageGenerationResult.Failure("Failed to decode inline image URI.")
              }
            }
            val imageUrl = url.toHttpUrlOrNull()
            if (imageUrl == null) {
              return@withContext ImageGenerationResult.Failure("Invalid image URL returned.")
            }
            val imgReq = Request.Builder().url(imageUrl).get().build()
            okHttpClient.newCall(imgReq).execute().use { imgResp ->
              if (!imgResp.isSuccessful) {
                return@withContext ImageGenerationResult.Failure(
                  "Failed to download generated image (HTTP ${imgResp.code})."
                )
              }
              val bytes = imgResp.body?.bytes()
              return@withContext if (bytes != null && bytes.isNotEmpty()) {
                ImageGenerationResult.Success(bytes, revisedPrompt)
              } else {
                ImageGenerationResult.Failure("Downloaded image was empty.")
              }
            }
          }

          ImageGenerationResult.Failure("Response did not include url or b64_json image data.")
        }
      } catch (t: Throwable) {
        ImageGenerationResult.Failure(mapThrowableToAiError(t).userMessage)
      }
    }

  override suspend fun synthesizeSpeech(
    baseUrl: String,
    apiKey: String,
    model: String,
    input: String,
    voice: String,
  ): SpeechSynthesisResult =
    withContext(Dispatchers.IO) {
      val endpoint = buildEndpointUrl(baseUrl, "audio/speech")
      if (endpoint == null) {
        return@withContext SpeechSynthesisResult.Failure(
          "Invalid base URL. Check your provider settings."
        )
      }

      val payloadJson =
        JSONObject().apply {
          put("model", model.trim())
          put("input", input)
          put("voice", voice.trim())
        }

      val requestBuilder =
        Request.Builder()
          .url(endpoint)
          .header("Accept", "audio/*, application/json")
          .post(payloadJson.toString().toRequestBody(JSON_MEDIA_TYPE))

      if (apiKey.isNotBlank()) {
        requestBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
      }

      try {
        okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
          if (!response.isSuccessful) {
            val errorBody = response.body?.string().orEmpty()
            val error = parseHttpError(response.code, response.message, errorBody)
            return@withContext SpeechSynthesisResult.Failure(error.userMessage)
          }

          val contentType = response.header("Content-Type")?.lowercase().orEmpty()
          val bytes = response.body?.bytes()
          if (bytes == null || bytes.isEmpty()) {
            return@withContext SpeechSynthesisResult.Failure(
              "Server returned empty audio from /audio/speech."
            )
          }

          if (contentType.contains("application/json")) {
            val maybeError =
              try {
                extractErrorMessageFromJson(JSONObject(String(bytes, Charsets.UTF_8)))
              } catch (_: Exception) {
                null
              }
            if (maybeError != null) {
              return@withContext SpeechSynthesisResult.Failure(maybeError)
            }
          }

          val ext =
            when {
              contentType.contains("wav") -> "wav"
              contentType.contains("ogg") || contentType.contains("opus") -> "ogg"
              contentType.contains("aac") || contentType.contains("mp4") -> "m4a"
              contentType.contains("flac") -> "flac"
              else -> "mp3"
            }

          SpeechSynthesisResult.Success(bytes, ext)
        }
      } catch (t: Throwable) {
        SpeechSynthesisResult.Failure(mapThrowableToAiError(t).userMessage)
      }
    }

  override suspend fun transcribeAudio(
    baseUrl: String,
    apiKey: String,
    model: String,
    audioFile: File,
  ): TranscriptionResult =
    withContext(Dispatchers.IO) {
      val endpoint = buildEndpointUrl(baseUrl, "audio/transcriptions")
      if (endpoint == null) {
        return@withContext TranscriptionResult.Failure(
          "Invalid base URL. Check your provider settings."
        )
      }

      if (!audioFile.exists() || audioFile.length() == 0L) {
        return@withContext TranscriptionResult.Failure("Recorded audio file is empty.")
      }

      val body =
        MultipartBody.Builder()
          .setType(MultipartBody.FORM)
          .addFormDataPart(
            "file",
            audioFile.name,
            audioFile.asRequestBody(AUDIO_M4A_MEDIA_TYPE),
          )
          .addFormDataPart("model", model.trim())
          .build()

      val requestBuilder =
        Request.Builder()
          .url(endpoint)
          .header("Accept", "application/json, text/plain")
          .post(body)

      if (apiKey.isNotBlank()) {
        requestBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
      }

      try {
        okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
          val bodyString = response.body?.string().orEmpty()
          if (!response.isSuccessful) {
            val error = parseHttpError(response.code, response.message, bodyString)
            return@withContext TranscriptionResult.Failure(error.userMessage)
          }

          val trimmed = bodyString.trim()
          if (trimmed.isEmpty()) {
            return@withContext TranscriptionResult.Failure("No speech was transcribed.")
          }

          if (trimmed.startsWith("{")) {
            val json = JSONObject(trimmed)
            extractErrorMessageFromJson(json)?.let { errMsg ->
              return@withContext TranscriptionResult.Failure(errMsg)
            }
            val text = json.optString("text").trim()
            return@withContext if (text.isNotEmpty()) {
              TranscriptionResult.Success(text)
            } else {
              TranscriptionResult.Failure("No speech text returned by /audio/transcriptions.")
            }
          }

          TranscriptionResult.Success(trimmed)
        }
      } catch (t: Throwable) {
        TranscriptionResult.Failure(mapThrowableToAiError(t).userMessage)
      }
    }

  private fun decodeBase64Image(raw: String): ByteArray? {
    return try {
      val clean = raw.substringAfter("base64,", raw).trim()
      Base64.decode(clean, Base64.DEFAULT)
    } catch (_: Exception) {
      null
    }
  }

  private fun kotlinx.coroutines.channels.ProducerScope<ChatCompletionEvent>.handleChatResponse(
    response: Response
  ) {
    val body = response.body
    if (!response.isSuccessful) {
      val errorBody = body?.string().orEmpty()
      trySend(
        ChatCompletionEvent.Error(parseHttpError(response.code, response.message, errorBody))
      )
      return
    }

    if (body == null) {
      trySend(
        ChatCompletionEvent.Error(AiError.InvalidResponse("Server returned an empty response."))
      )
      return
    }

    val contentType = response.header("Content-Type")?.lowercase().orEmpty()
    val source = body.source()

    if (contentType.contains("application/json") && !contentType.contains("text/event-stream")) {
      val rawJson = source.readUtf8()
      emitSingleJsonReply(rawJson)
      return
    }

    var emittedAny = false
    var sawDone = false
    val jsonBuffer = StringBuilder()
    var readingPlainJson = false

    while (!isClosedForSend) {
      val line = source.readUtf8Line() ?: break

      if (readingPlainJson) {
        jsonBuffer.append(line).append('\n')
        continue
      }

      val trimmed = line.trim()
      if (trimmed.isEmpty()) continue
      if (trimmed.startsWith(":")) continue

      if (!emittedAny && trimmed.startsWith("{")) {
        readingPlainJson = true
        jsonBuffer.append(line).append('\n')
        continue
      }

      if (trimmed.startsWith("data:")) {
        val data = trimmed.removePrefix("data:").trim()
        if (data == "[DONE]") {
          sawDone = true
          break
        }
        if (data.isEmpty()) continue

        when (val parsed = parseSseChunk(data)) {
          is SseChunkResult.Text -> {
            if (parsed.text.isNotEmpty()) {
              emittedAny = true
              trySend(ChatCompletionEvent.Delta(parsed.text))
            }
          }
          is SseChunkResult.Error -> {
            trySend(ChatCompletionEvent.Error(parsed.error))
            return
          }
          SseChunkResult.Ignore -> Unit
        }
      }
    }

    if (readingPlainJson) {
      emitSingleJsonReply(jsonBuffer.toString())
      return
    }

    if (sawDone || emittedAny) {
      trySend(ChatCompletionEvent.Completed)
    } else if (!isClosedForSend) {
      trySend(
        ChatCompletionEvent.Error(
          AiError.InvalidResponse("No reply content received from the server.")
        )
      )
    }
  }

  private fun kotlinx.coroutines.channels.ProducerScope<ChatCompletionEvent>.emitSingleJsonReply(
    rawJson: String
  ) {
    if (rawJson.isBlank()) {
      trySend(
        ChatCompletionEvent.Error(AiError.InvalidResponse("Server returned an empty JSON body."))
      )
      return
    }
    try {
      val json = JSONObject(rawJson)
      extractErrorMessageFromJson(json)?.let { errMsg ->
        trySend(ChatCompletionEvent.Error(AiError.HttpError(200, errMsg)))
        return
      }
      val choices = json.optJSONArray("choices")
      val firstChoice = choices?.optJSONObject(0)
      val messageObj = firstChoice?.optJSONObject("message")
      val content =
        when {
          messageObj != null && !messageObj.isNull("content") -> messageObj.optString("content")
          firstChoice != null && !firstChoice.isNull("text") -> firstChoice.optString("text")
          else -> ""
        }
      if (content.isEmpty()) {
        trySend(
          ChatCompletionEvent.Error(
            AiError.InvalidResponse("Response JSON did not contain message content.")
          )
        )
      } else {
        trySend(ChatCompletionEvent.Delta(content))
        trySend(ChatCompletionEvent.Completed)
      }
    } catch (e: Exception) {
      trySend(
        ChatCompletionEvent.Error(
          AiError.InvalidResponse("Invalid JSON response: ${e.localizedMessage ?: "parse error"}")
        )
      )
    }
  }

  private sealed interface SseChunkResult {
    data class Text(val text: String) : SseChunkResult

    data class Error(val error: AiError) : SseChunkResult

    data object Ignore : SseChunkResult
  }

  private fun parseSseChunk(data: String): SseChunkResult {
    return try {
      val json = JSONObject(data)
      extractErrorMessageFromJson(json)?.let { errMsg ->
        return SseChunkResult.Error(AiError.HttpError(500, errMsg))
      }
      val choices = json.optJSONArray("choices") ?: return SseChunkResult.Ignore
      if (choices.length() == 0) return SseChunkResult.Ignore
      val choice = choices.optJSONObject(0) ?: return SseChunkResult.Ignore
      val delta = choice.optJSONObject("delta")
      val deltaText =
        if (delta != null && delta.has("content") && !delta.isNull("content")) {
          delta.optString("content", "")
        } else {
          val msg = choice.optJSONObject("message")
          if (msg != null && msg.has("content") && !msg.isNull("content")) {
            msg.optString("content", "")
          } else {
            ""
          }
        }
      if (deltaText.isNotEmpty()) SseChunkResult.Text(deltaText) else SseChunkResult.Ignore
    } catch (_: Exception) {
      SseChunkResult.Ignore
    }
  }

  private fun parseModelsResponse(providerId: String, rawJson: String): List<RemoteModel> {
    if (rawJson.isBlank()) return emptyList()
    return try {
      val trimmed = rawJson.trim()
      val array: JSONArray? =
        if (trimmed.startsWith("[")) {
          JSONArray(trimmed)
        } else {
          val obj = JSONObject(trimmed)
          obj.optJSONArray("data") ?: obj.optJSONArray("models")
        }
      if (array == null) return emptyList()

      val seen = LinkedHashSet<String>()
      val models = ArrayList<RemoteModel>(array.length())
      for (i in 0 until array.length()) {
        val item = array.opt(i)
        val modelId: String
        val ownedBy: String?
        when (item) {
          is JSONObject -> {
            modelId = item.optString("id", item.optString("name", "")).trim()
            ownedBy = item.optString("owned_by").takeIf { it.isNotBlank() && it != "null" }
          }
          is String -> {
            modelId = item.trim()
            ownedBy = null
          }
          else -> {
            modelId = ""
            ownedBy = null
          }
        }
        if (modelId.isNotEmpty() && seen.add(modelId)) {
          models.add(RemoteModel(id = modelId, providerId = providerId, ownedBy = ownedBy))
        }
      }
      models.sortedBy { it.id.lowercase() }
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun parseHttpError(statusCode: Int, statusMessage: String, body: String): AiError {
    val parsedMessage =
      try {
        if (body.isNotBlank()) extractErrorMessageFromJson(JSONObject(body)) else null
      } catch (_: Exception) {
        null
      }
        ?: body.trim().take(220).takeIf { it.isNotEmpty() && !it.startsWith("<") }
        ?: statusMessage.takeIf { it.isNotBlank() }
        ?: "Request failed"

    return when (statusCode) {
      401,
      403 -> AiError.Unauthorized("Authentication failed (HTTP $statusCode): $parsedMessage")
      429 -> AiError.RateLimited("Rate limit exceeded (HTTP 429): $parsedMessage")
      else -> AiError.HttpError(statusCode, "HTTP $statusCode: $parsedMessage")
    }
  }

  private fun extractErrorMessageFromJson(json: JSONObject): String? {
    val errorVal = json.opt("error")
    when (errorVal) {
      is JSONObject -> {
        val msg = errorVal.optString("message").trim()
        if (msg.isNotEmpty()) return msg
        val code = errorVal.optString("code").trim()
        if (code.isNotEmpty()) return code
      }
      is String -> if (errorVal.isNotBlank()) return errorVal.trim()
    }
    val detail = json.optString("detail").trim()
    if (detail.isNotEmpty()) return detail
    val message = json.optString("message").trim()
    if (message.isNotEmpty() && !json.has("choices") && !json.has("data")) return message
    return null
  }

  private fun mapThrowableToAiError(t: Throwable): AiError =
    when (t) {
      is UnknownHostException ->
        AiError.NoInternet(
          "No internet connection or host unreachable (${t.message ?: "unknown host"})."
        )
      is ConnectException ->
        AiError.NetworkFailure("Connection failed: ${t.message ?: "server refused connection"}")
      is SocketTimeoutException ->
        AiError.Timeout("Request timed out. Check your connection or try again.")
      is SSLException ->
        AiError.NetworkFailure("SSL connection error: ${t.message ?: "handshake failed"}")
      is IOException ->
        AiError.NetworkFailure("Network error: ${t.message ?: "connection interrupted"}")
      else -> AiError.NetworkFailure(t.localizedMessage ?: "Unexpected network failure")
    }

  private fun buildEndpointUrl(baseUrl: String, pathSegment: String): okhttp3.HttpUrl? {
    val normalized = baseUrl.trim().trimEnd('/')
    if (normalized.isEmpty()) return null
    val parsed = normalized.toHttpUrlOrNull() ?: return null
    if (parsed.scheme != "http" && parsed.scheme != "https") return null
    return "$normalized/$pathSegment".toHttpUrlOrNull()
  }

  companion object {
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val AUDIO_M4A_MEDIA_TYPE = "audio/mp4".toMediaType()

    fun defaultOkHttpClient(): OkHttpClient =
      OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
  }
}
