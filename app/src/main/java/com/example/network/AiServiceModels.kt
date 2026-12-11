package com.example.network

import java.io.File
import kotlinx.coroutines.flow.Flow

data class RemoteModel(
  val id: String,
  val providerId: String,
  val ownedBy: String? = null,
)

data class ChatMessagePayload(
  val role: String,
  val content: String,
)

sealed class AiError(val userMessage: String) {
  class NoInternet(message: String) : AiError(message)

  class Timeout(message: String) : AiError(message)

  class Unauthorized(message: String) : AiError(message)

  class RateLimited(message: String) : AiError(message)

  class InvalidUrl(message: String) : AiError(message)

  class HttpError(val statusCode: Int, message: String) : AiError(message)

  class InvalidResponse(message: String) : AiError(message)

  class NetworkFailure(message: String) : AiError(message)
}

sealed interface ChatCompletionEvent {
  data class Delta(val text: String) : ChatCompletionEvent

  data object Completed : ChatCompletionEvent

  data class Error(val error: AiError) : ChatCompletionEvent
}

sealed interface ConnectionTestResult {
  data class Success(val modelCount: Int) : ConnectionTestResult

  data class Failure(val errorMessage: String) : ConnectionTestResult
}

sealed interface ModelsFetchResult {
  data class Success(val models: List<RemoteModel>) : ModelsFetchResult

  data class Failure(val errorMessage: String) : ModelsFetchResult
}

sealed interface ImageGenerationResult {
  data class Success(
    val imageBytes: ByteArray,
    val revisedPrompt: String? = null,
  ) : ImageGenerationResult

  data class Failure(val errorMessage: String) : ImageGenerationResult
}

sealed interface SpeechSynthesisResult {
  data class Success(
    val audioBytes: ByteArray,
    val fileExtension: String = "mp3",
  ) : SpeechSynthesisResult

  data class Failure(val errorMessage: String) : SpeechSynthesisResult
}

sealed interface TranscriptionResult {
  data class Success(val text: String) : TranscriptionResult

  data class Failure(val errorMessage: String) : TranscriptionResult
}

interface AiChatClient {
  suspend fun fetchModels(providerId: String, baseUrl: String, apiKey: String): ModelsFetchResult

  suspend fun testConnection(baseUrl: String, apiKey: String): ConnectionTestResult

  fun streamChatCompletion(
    baseUrl: String,
    apiKey: String,
    model: String,
    messages: List<ChatMessagePayload>,
  ): Flow<ChatCompletionEvent>

  suspend fun generateImage(
    baseUrl: String,
    apiKey: String,
    model: String,
    prompt: String,
  ): ImageGenerationResult

  suspend fun synthesizeSpeech(
    baseUrl: String,
    apiKey: String,
    model: String,
    input: String,
    voice: String,
  ): SpeechSynthesisResult

  suspend fun transcribeAudio(
    baseUrl: String,
    apiKey: String,
    model: String,
    audioFile: File,
  ): TranscriptionResult
}
