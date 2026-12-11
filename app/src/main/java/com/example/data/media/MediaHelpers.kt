package com.example.data.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class VoiceRecorder(context: Context) {
  private val appContext = context.applicationContext
  private var recorder: MediaRecorder? = null
  private var outputFile: File? = null

  fun startRecording(): Result<File> {
    stopAndCleanup()
    val file = File(appContext.cacheDir, "relay_stt_${System.currentTimeMillis()}.m4a")
    return try {
      @Suppress("DEPRECATION")
      val mr =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          MediaRecorder(appContext)
        } else {
          MediaRecorder()
        }
      mr.apply {
        setAudioSource(MediaRecorder.AudioSource.MIC)
        setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        setAudioSamplingRate(16000)
        setAudioEncodingBitRate(32000)
        setOutputFile(file.absolutePath)
        prepare()
        start()
      }
      recorder = mr
      outputFile = file
      Result.success(file)
    } catch (e: Exception) {
      recorder?.release()
      recorder = null
      file.delete()
      outputFile = null
      Result.failure(e)
    }
  }

  fun stopRecording(): File? {
    val mr = recorder ?: return null
    val file = outputFile
    recorder = null
    outputFile = null
    return try {
      mr.stop()
      mr.release()
      file?.takeIf { it.exists() && it.length() > 0L }
    } catch (_: Exception) {
      try {
        mr.release()
      } catch (_: Exception) {}
      file?.delete()
      null
    }
  }

  fun stopAndCleanup() {
    val file = stopRecording()
    file?.delete()
  }
}

class TtsAudioPlayer(context: Context) {
  private val appContext = context.applicationContext
  private var mediaPlayer: MediaPlayer? = null
  private var tempFile: File? = null

  fun play(
    audioBytes: ByteArray,
    extension: String,
    onCompleted: () -> Unit,
    onError: (String) -> Unit,
  ) {
    stop()
    try {
      val file = File(appContext.cacheDir, "relay_tts_${System.currentTimeMillis()}.$extension")
      file.writeBytes(audioBytes)
      tempFile = file

      val mp = MediaPlayer()
      mp.setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .build()
      )
      mp.setDataSource(file.absolutePath)
      mp.setOnPreparedListener { it.start() }
      mp.setOnCompletionListener {
        stop()
        onCompleted()
      }
      mp.setOnErrorListener { _, what, extra ->
        stop()
        onError("Audio playback error ($what, $extra).")
        true
      }
      mediaPlayer = mp
      mp.prepareAsync()
    } catch (e: Exception) {
      stop()
      onError(e.localizedMessage ?: "Could not play audio.")
    }
  }

  fun stop() {
    try {
      mediaPlayer?.apply {
        if (isPlaying) stop()
        release()
      }
    } catch (_: Exception) {}
    mediaPlayer = null
    tempFile?.delete()
    tempFile = null
  }
}

sealed interface SaveImageOutcome {
  data class Saved(val label: String) : SaveImageOutcome

  data object NeedsDocumentPicker : SaveImageOutcome

  data class Failure(val errorMessage: String) : SaveImageOutcome
}

object GalleryImageSaver {
  suspend fun saveToGallery(context: Context, imageBytes: ByteArray): SaveImageOutcome =
    withContext(Dispatchers.IO) {
      val bitmap =
        BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
          ?: return@withContext SaveImageOutcome.Failure("Could not decode generated image.")

      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        return@withContext SaveImageOutcome.NeedsDocumentPicker
      }

      val filename = "Relay_${System.currentTimeMillis()}.png"
      val values =
        ContentValues().apply {
          put(MediaStore.Images.Media.DISPLAY_NAME, filename)
          put(MediaStore.Images.Media.MIME_TYPE, "image/png")
          put(
            MediaStore.Images.Media.RELATIVE_PATH,
            "${Environment.DIRECTORY_PICTURES}/Relay",
          )
          put(MediaStore.Images.Media.IS_PENDING, 1)
        }

      val resolver = context.contentResolver
      val uri =
        resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
          ?: return@withContext SaveImageOutcome.Failure("Failed to create MediaStore entry.")

      try {
        val stream =
          resolver.openOutputStream(uri)
            ?: throw IOException("Unable to open gallery output stream.")
        stream.use { out ->
          if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
            throw IOException("Failed to write PNG image.")
          }
        }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        SaveImageOutcome.Saved("Saved to Pictures/Relay")
      } catch (e: Exception) {
        resolver.delete(uri, null, null)
        SaveImageOutcome.Failure(e.localizedMessage ?: "Failed to save image.")
      }
    }

  suspend fun saveToUri(context: Context, uri: Uri, imageBytes: ByteArray): SaveImageOutcome =
    withContext(Dispatchers.IO) {
      val bitmap =
        BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
          ?: return@withContext SaveImageOutcome.Failure("Could not decode generated image.")
      try {
        val stream =
          context.contentResolver.openOutputStream(uri)
            ?: return@withContext SaveImageOutcome.Failure("Could not open selected location.")
        stream.use { out ->
          if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
            return@withContext SaveImageOutcome.Failure("Failed to encode PNG image.")
          }
        }
        SaveImageOutcome.Saved("Saved image")
      } catch (e: Exception) {
        SaveImageOutcome.Failure(e.localizedMessage ?: "Failed to save image.")
      }
    }
}
