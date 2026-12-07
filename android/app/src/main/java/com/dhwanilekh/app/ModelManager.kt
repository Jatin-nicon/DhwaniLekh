package com.dhwanilekh.app

import android.content.Context
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class WhisperModelOption(
    val id: String,
    val displayName: String,
    val language: String,
    val archiveUrl: String,
)

data class ResolvedWhisperFiles(
    val encoderPath: String,
    val decoderPath: String,
    val tokensPath: String,
    val language: String,
)

object ModelManager {

    private const val PREFS_NAME = "dhwanilekh_prefs"
    private const val KEY_SELECTED_MODEL = "selected_model_id"
    private const val KEY_LAST_DICTATION = "last_dictation"

    val AVAILABLE_MODELS: List<WhisperModelOption> = listOf(
        WhisperModelOption(
            id = "tiny.en",
            displayName = "Tiny English (~112 MB • Fastest)",
            language = "en",
            archiveUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-tiny.en.tar.bz2"
        ),
        WhisperModelOption(
            id = "tiny",
            displayName = "Tiny Multilingual (~110 MB • EN/HI/99+ langs)",
            language = "",
            archiveUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-tiny.tar.bz2"
        ),
        WhisperModelOption(
            id = "base.en",
            displayName = "Base English (~198 MB • Higher Accuracy)",
            language = "en",
            archiveUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-base.en.tar.bz2"
        ),
    )

    fun getSelectedModelId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_SELECTED_MODEL, AVAILABLE_MODELS.first().id)
            ?: AVAILABLE_MODELS.first().id
    }

    fun setSelectedModelId(context: Context, modelId: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SELECTED_MODEL, modelId)
            .apply()
    }

    fun getLastDictation(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_DICTATION, "") ?: ""
    }

    fun setLastDictation(context: Context, text: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_DICTATION, text)
            .apply()
    }

    fun getOption(modelId: String): WhisperModelOption {
        return AVAILABLE_MODELS.firstOrNull { it.id == modelId } ?: AVAILABLE_MODELS.first()
    }

    private fun modelDir(context: Context, modelId: String): File {
        return File(File(context.filesDir, "models"), modelId)
    }

    fun resolveModelFiles(context: Context, modelId: String): ResolvedWhisperFiles? {
        val dir = modelDir(context, modelId)
        if (!dir.exists()) return null

        val allFiles = dir.walkTopDown().filter { it.isFile }.toList()
        val encoder = allFiles.firstOrNull { it.name.contains("encoder") && it.name.endsWith(".int8.onnx") }
            ?: allFiles.firstOrNull { it.name.contains("encoder") && it.name.endsWith(".onnx") }
        val decoder = allFiles.firstOrNull { it.name.contains("decoder") && it.name.endsWith(".int8.onnx") }
            ?: allFiles.firstOrNull { it.name.contains("decoder") && it.name.endsWith(".onnx") }
        val tokens = allFiles.firstOrNull { it.name.endsWith("tokens.txt") }

        if (encoder == null || decoder == null || tokens == null) return null

        return ResolvedWhisperFiles(
            encoderPath = encoder.absolutePath,
            decoderPath = decoder.absolutePath,
            tokensPath = tokens.absolutePath,
            language = getOption(modelId).language,
        )
    }

    fun isModelDownloaded(context: Context, modelId: String): Boolean {
        return resolveModelFiles(context, modelId) != null
    }

    fun deleteModel(context: Context, modelId: String) {
        modelDir(context, modelId).deleteRecursively()
    }

    fun downloadAndExtractModel(
        context: Context,
        modelId: String,
        onProgress: (percent: Int, statusText: String) -> Unit,
    ) {
        val option = getOption(modelId)
        val targetDir = modelDir(context, modelId)
        val tempArchive = File(context.cacheDir, "${modelId}.tar.bz2")

        try {
            onProgress(0, "Connecting...")
            val conn = URL(option.archiveUrl).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = true
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.connect()

            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("Download failed (HTTP ${conn.responseCode})")
            }

            val totalBytes = conn.contentLengthLong
            var downloaded = 0L

            conn.inputStream.use { input ->
                tempArchive.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0) {
                            val pct = ((downloaded * 85) / totalBytes).toInt().coerceIn(0, 85)
                            val mbDone = downloaded / (1024 * 1024)
                            val mbTotal = totalBytes / (1024 * 1024)
                            onProgress(pct, "Downloading... $mbDone / $mbTotal MB")
                        }
                    }
                }
            }

            onProgress(88, "Extracting offline model...")
            if (targetDir.exists()) {
                targetDir.deleteRecursively()
            }
            targetDir.mkdirs()

            tempArchive.inputStream().use { fileIn ->
                BufferedInputStream(fileIn).use { bufIn ->
                    BZip2CompressorInputStream(bufIn).use { bzIn ->
                        TarArchiveInputStream(bzIn).use { tarIn ->
                            val canonicalRoot = targetDir.canonicalPath + File.separator
                            while (true) {
                                val entry = tarIn.nextEntry ?: break
                                val outFile = File(targetDir, entry.name)
                                if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                                    throw SecurityException("Invalid archive path: ${entry.name}")
                                }
                                if (entry.isDirectory) {
                                    outFile.mkdirs()
                                } else {
                                    outFile.parentFile?.mkdirs()
                                    outFile.outputStream().use { out ->
                                        tarIn.copyTo(out)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (resolveModelFiles(context, modelId) == null) {
                throw IllegalStateException("Extracted archive did not contain Whisper ONNX model files.")
            }

            onProgress(100, "Offline model ready")
        } finally {
            if (tempArchive.exists()) {
                tempArchive.delete()
            }
        }
    }
}
