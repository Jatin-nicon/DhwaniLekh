package com.dhwanilekh.app

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig

/**
 * Wraps sherpa-onnx OfflineRecognizer for 100% on-device Whisper transcription.
 */
class WhisperEngine {

    @Volatile
    private var recognizer: OfflineRecognizer? = null

    @Volatile
    private var loadedModelKey: String? = null

    @Synchronized
    fun ensureLoaded(files: ResolvedWhisperFiles) {
        val key = "${files.encoderPath}|${files.decoderPath}|${files.language}"
        if (recognizer != null && loadedModelKey == key) return

        release()

        val whisperConfig = OfflineWhisperModelConfig(
            encoder = files.encoderPath,
            decoder = files.decoderPath,
            language = files.language,
            task = "transcribe",
            tailPaddings = 1000,
        )

        val modelConfig = OfflineModelConfig(
            whisper = whisperConfig,
            tokens = files.tokensPath,
            numThreads = 4,
            debug = false,
            provider = "cpu",
            modelType = "whisper",
        )

        val recognizerConfig = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
            modelConfig = modelConfig,
        )

        recognizer = OfflineRecognizer(assetManager = null, config = recognizerConfig)
        loadedModelKey = key
    }

    fun transcribe(samples: FloatArray, sampleRate: Int = 16000): String {
        val engine = recognizer ?: throw IllegalStateException("Whisper model not loaded")
        if (samples.isEmpty()) return ""

        val stream = engine.createStream()
        return try {
            stream.acceptWaveform(samples, sampleRate)
            engine.decode(stream)
            engine.getResult(stream).text.trim()
        } finally {
            stream.release()
        }
    }

    @Synchronized
    fun release() {
        recognizer?.release()
        recognizer = null
        loadedModelKey = null
    }
}
