package com.dhwanilekh.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class FloatingPillService : Service() {

    companion object {
        const val ACTION_START = "com.dhwanilekh.app.ACTION_START"
        const val ACTION_STOP = "com.dhwanilekh.app.ACTION_STOP"
        const val ACTION_DICTATION_RESULT = "com.dhwanilekh.app.DICTATION_RESULT"
        const val EXTRA_TEXT = "extra_text"

        private const val CHANNEL_ID = "dhwanilekh_overlay_channel"
        private const val NOTIFICATION_ID = 1001

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        private var activeService: FloatingPillService? = null

        fun updateInputVisibility(active: Boolean) {
            activeService?.setInputActive(active)
        }
    }

    private lateinit var windowManager: WindowManager
    private lateinit var layoutParams: WindowManager.LayoutParams
    private var pillView: FloatingPillView? = null

    private val whisperEngine = WhisperEngine()
    private lateinit var audioCapture: AudioCapture
    private val workerExecutor = Executors.newSingleThreadExecutor()
    private val isProcessing = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var currentPillState: PillState = PillState.IDLE

    @Volatile
    private var inputFieldActive: Boolean = true

    private var anchorCenterX: Int = 0
    private var anchorBottomY: Int = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        activeService = this
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        audioCapture = AudioCapture(
            sampleRate = 16000,
            onLevel = { level -> pillView?.pushAudioLevel(level) },
        )

        setupOverlayView()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun setupOverlayView() {
        val view = FloatingPillView(
            context = this,
            onToggleDictation = { toggleDictation() },
            onCloseClicked = { stopSelf() },
            onDragDelta = { dx, dy -> moveOverlayBy(dx, dy) },
            onMeasuredSizeChange = { newW, newH -> updateOverlaySize(newW, newH) },
            onStateChanged = { newState ->
                currentPillState = newState
                refreshVisibility()
            },
        )
        pillView = view

        val metrics = resources.displayMetrics
        anchorCenterX = metrics.widthPixels / 2
        anchorBottomY = metrics.heightPixels - (56 * metrics.density).toInt()

        val params = WindowManager.LayoutParams(
            view.compactWidthPx,
            view.compactHeightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = anchorCenterX - view.compactWidthPx / 2
            y = anchorBottomY - view.compactHeightPx
        }
        layoutParams = params

        val a11y = DhwaniLekhAccessibilityService.instance
        if (a11y != null) {
            a11y.evaluateInputFocus()
            inputFieldActive = DhwaniLekhAccessibilityService.isTextInputActive
        } else {
            inputFieldActive = true
        }

        windowManager.addView(view, params)
        refreshVisibility()
    }

    private fun setInputActive(active: Boolean) {
        mainHandler.post {
            inputFieldActive = active
            refreshVisibility()
        }
    }

    private fun refreshVisibility() {
        val view = pillView ?: return
        val a11yRunning = DhwaniLekhAccessibilityService.instance != null
        val shouldShow = !a11yRunning ||
            inputFieldActive ||
            currentPillState != PillState.IDLE ||
            audioCapture.isRecording ||
            isProcessing.get()

        val targetVisibility = if (shouldShow) View.VISIBLE else View.GONE
        if (view.visibility != targetVisibility) {
            view.visibility = targetVisibility
        }
    }

    private fun moveOverlayBy(dx: Int, dy: Int) {
        val view = pillView ?: return
        val metrics = resources.displayMetrics
        val newX = (layoutParams.x + dx).coerceIn(0, maxOf(0, metrics.widthPixels - view.width))
        val newY = (layoutParams.y + dy).coerceIn(0, maxOf(0, metrics.heightPixels - view.height))

        layoutParams.x = newX
        layoutParams.y = newY
        anchorCenterX = newX + layoutParams.width / 2
        anchorBottomY = newY + layoutParams.height

        try {
            windowManager.updateViewLayout(view, layoutParams)
        } catch (_: Exception) {
        }
    }

    private fun updateOverlaySize(newW: Int, newH: Int) {
        val view = pillView ?: return
        val metrics = resources.displayMetrics
        layoutParams.width = newW
        layoutParams.height = newH
        layoutParams.x = (anchorCenterX - newW / 2).coerceIn(0, maxOf(0, metrics.widthPixels - newW))
        layoutParams.y = (anchorBottomY - newH).coerceIn(0, maxOf(0, metrics.heightPixels - newH))

        try {
            windowManager.updateViewLayout(view, layoutParams)
        } catch (_: Exception) {
        }
    }

    private fun toggleDictation() {
        if (isProcessing.get()) return

        if (audioCapture.isRecording) {
            stopAndTranscribe()
        } else {
            startRecording()
        }
    }

    private fun startRecording() {
        val modelId = ModelManager.getSelectedModelId(this)
        if (!ModelManager.isModelDownloaded(this, modelId)) {
            pillView?.setState(PillState.WARNING, "Download model first")
            mainHandler.post {
                Toast.makeText(
                    this,
                    "Open DhwaniLekh and download an offline Whisper model first.",
                    Toast.LENGTH_LONG,
                ).show()
            }
            return
        }

        val started = audioCapture.start()
        if (!started) {
            pillView?.setState(PillState.ERROR, "Mic unavailable")
            return
        }
        pillView?.setState(PillState.LISTENING)
    }

    private fun stopAndTranscribe() {
        if (!isProcessing.compareAndSet(false, true)) return

        pillView?.setState(PillState.TRANSCRIBING, "Transcribing...")

        workerExecutor.execute {
            try {
                val samples = audioCapture.stop()
                if (samples.isEmpty()) {
                    pillView?.setState(PillState.WARNING, "No audio captured")
                    return@execute
                }

                val modelId = ModelManager.getSelectedModelId(this)
                val resolved = ModelManager.resolveModelFiles(this, modelId)
                if (resolved == null) {
                    pillView?.setState(PillState.ERROR, "Model missing")
                    return@execute
                }

                pillView?.setState(PillState.LOADING, "Loading model...")
                whisperEngine.ensureLoaded(resolved)

                pillView?.setState(PillState.TRANSCRIBING, "Transcribing...")
                val rawText = whisperEngine.transcribe(samples, 16000)

                if (rawText.isBlank()) {
                    pillView?.setState(PillState.WARNING, "No speech detected")
                    return@execute
                }

                val cleanText = TextCleaner.clean(rawText)
                deliverText(cleanText)
            } catch (t: Throwable) {
                pillView?.setState(PillState.ERROR, "Error")
                mainHandler.post {
                    Toast.makeText(
                        this,
                        "Transcription failed: ${t.message ?: "unknown error"}",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            } finally {
                isProcessing.set(false)
            }
        }
    }

    private fun deliverText(text: String) {
        ModelManager.setLastDictation(this, text)
        mainHandler.post {
            val pastedDirectly = DhwaniLekhAccessibilityService.instance?.insertTextDirectly(text) == true
            if (pastedDirectly) {
                pillView?.setState(PillState.DONE, "Pasted!")
            } else {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("DhwaniLekh Dictation", text))
                pillView?.setState(PillState.DONE, "Copied!")
                Toast.makeText(
                    this,
                    "Copied! Enable Accessibility for direct auto-paste.",
                    Toast.LENGTH_SHORT,
                ).show()
            }

            val updateIntent = Intent(ACTION_DICTATION_RESULT).apply {
                setPackage(packageName)
                putExtra(EXTRA_TEXT, text)
            }
            sendBroadcast(updateIntent)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "DhwaniLekh Floating Pill",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Shows the DhwaniLekh dictation pill when a text field is focused"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingPillService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("DhwaniLekh is active")
            .setContentText("Pill appears automatically when typing")
            .setContentIntent(openAppIntent)
            .addAction(0, "Stop Pill", stopIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        isRunning = false
        activeService = null
        try {
            if (audioCapture.isRecording) {
                audioCapture.stop()
            }
        } catch (_: Exception) {
        }
        whisperEngine.release()
        workerExecutor.shutdownNow()
        pillView?.let {
            it.destroy()
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        pillView = null
        super.onDestroy()
    }
}
