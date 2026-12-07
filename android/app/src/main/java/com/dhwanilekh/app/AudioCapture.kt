package com.dhwanilekh.app

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Captures 16 kHz mono PCM audio from the device microphone and emits normalized RMS levels.
 */
class AudioCapture(
    private val sampleRate: Int = 16000,
    private val onLevel: (Float) -> Unit = {},
) {
    @Volatile
    var isRecording: Boolean = false
        private set

    private var recordThread: Thread? = null
    private var audioRecord: AudioRecord? = null
    private val pcmStream = ByteArrayOutputStream()

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (isRecording) return true

        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf == AudioRecord.ERROR || minBuf == AudioRecord.ERROR_BAD_VALUE) {
            return false
        }

        val bufferSize = maxOf(minBuf * 2, sampleRate / 2)
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize,
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return false
        }

        synchronized(pcmStream) {
            pcmStream.reset()
        }

        audioRecord = recorder
        isRecording = true
        recorder.startRecording()

        recordThread = Thread({
            val shortBuf = ShortArray(1024)
            val byteBuf = ByteArray(shortBuf.size * 2)
            while (isRecording) {
                val read = recorder.read(shortBuf, 0, shortBuf.size)
                if (read > 0) {
                    var sumSq = 0.0
                    val bb = ByteBuffer.wrap(byteBuf).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until read) {
                        val s = shortBuf[i]
                        bb.putShort(s)
                        val norm = s / 32768.0
                        sumSq += norm * norm
                    }
                    synchronized(pcmStream) {
                        pcmStream.write(byteBuf, 0, read * 2)
                    }
                    val rms = sqrt(sumSq / read).toFloat()
                    val scaledLevel = min(1.0f, rms * 6.0f)
                    onLevel(scaledLevel)
                }
            }
        }, "DhwaniLekh-AudioRecord").apply {
            isDaemon = true
            start()
        }

        return true
    }

    fun stop(): FloatArray {
        if (!isRecording) return FloatArray(0)
        isRecording = false

        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
        try {
            recordThread?.join(1500)
        } catch (_: InterruptedException) {
        }
        try {
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null
        recordThread = null
        onLevel(0f)

        val bytes = synchronized(pcmStream) {
            val data = pcmStream.toByteArray()
            pcmStream.reset()
            data
        }
        if (bytes.size < 2) return FloatArray(0)

        val count = bytes.size / 2
        val samples = FloatArray(count)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until count) {
            samples[i] = bb.short / 32768.0f
        }
        return samples
    }
}
