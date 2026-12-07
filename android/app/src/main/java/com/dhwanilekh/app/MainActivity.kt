package com.dhwanilekh.app

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var txtMicStatus: TextView
    private lateinit var txtOverlayStatus: TextView
    private lateinit var txtNotifStatus: TextView
    private lateinit var txtAccessibilityStatus: TextView
    private lateinit var rowNotificationPerm: View
    private lateinit var btnGrantMic: Button
    private lateinit var btnGrantOverlay: Button
    private lateinit var btnGrantNotif: Button
    private lateinit var btnGrantAccessibility: Button
    private lateinit var boxRestrictedHint: View
    private lateinit var btnOpenAppInfo: Button

    private lateinit var spinnerModel: Spinner
    private lateinit var txtModelStatus: TextView
    private lateinit var progressModelDownload: ProgressBar
    private lateinit var btnDownloadModel: Button
    private lateinit var btnDeleteModel: Button

    private lateinit var btnTogglePill: Button
    private lateinit var txtLastResult: TextView
    private lateinit var btnCopyLast: Button

    private val downloadExecutor = Executors.newSingleThreadExecutor()
    @Volatile
    private var isDownloading = false

    private val requestMicLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refreshUi() }

    private val requestNotifLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refreshUi() }

    private val dictationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val text = intent?.getStringExtra(FloatingPillService.EXTRA_TEXT).orEmpty()
            if (text.isNotEmpty()) {
                txtLastResult.text = text
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        txtMicStatus = findViewById(R.id.txtMicStatus)
        txtOverlayStatus = findViewById(R.id.txtOverlayStatus)
        txtNotifStatus = findViewById(R.id.txtNotifStatus)
        txtAccessibilityStatus = findViewById(R.id.txtAccessibilityStatus)
        rowNotificationPerm = findViewById(R.id.rowNotificationPerm)
        btnGrantMic = findViewById(R.id.btnGrantMic)
        btnGrantOverlay = findViewById(R.id.btnGrantOverlay)
        btnGrantNotif = findViewById(R.id.btnGrantNotif)
        btnGrantAccessibility = findViewById(R.id.btnGrantAccessibility)
        boxRestrictedHint = findViewById(R.id.boxRestrictedHint)
        btnOpenAppInfo = findViewById(R.id.btnOpenAppInfo)

        spinnerModel = findViewById(R.id.spinnerModel)
        txtModelStatus = findViewById(R.id.txtModelStatus)
        progressModelDownload = findViewById(R.id.progressModelDownload)
        btnDownloadModel = findViewById(R.id.btnDownloadModel)
        btnDeleteModel = findViewById(R.id.btnDeleteModel)

        btnTogglePill = findViewById(R.id.btnTogglePill)
        txtLastResult = findViewById(R.id.txtLastResult)
        btnCopyLast = findViewById(R.id.btnCopyLast)

        setupPermissionsActions()
        setupModelSpinner()
        setupModelActions()
        setupPillButton()
    }

    override fun onResume() {
        super.onResume()
        refreshUi()
        val filter = IntentFilter(FloatingPillService.ACTION_DICTATION_RESULT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(dictationReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(dictationReceiver, filter)
        }
    }

    override fun onPause() {
        super.onPause()
        try {
            unregisterReceiver(dictationReceiver)
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        downloadExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun setupPermissionsActions() {
        btnGrantMic.setOnClickListener {
            requestMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }

        btnGrantOverlay.setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName"),
            )
            startActivity(intent)
        }

        btnOpenAppInfo.setOnClickListener {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName"),
            )
            startActivity(intent)
        }

        btnGrantAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            btnGrantNotif.setOnClickListener {
                requestNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            rowNotificationPerm.visibility = View.GONE
        }
    }

    private fun setupModelSpinner() {
        val labels = ModelManager.AVAILABLE_MODELS.map { it.displayName }
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        spinnerModel.adapter = adapter

        val currentId = ModelManager.getSelectedModelId(this)
        val index = ModelManager.AVAILABLE_MODELS.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
        spinnerModel.setSelection(index)

        spinnerModel.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                val chosen = ModelManager.AVAILABLE_MODELS[pos]
                ModelManager.setSelectedModelId(this@MainActivity, chosen.id)
                refreshModelState()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun setupModelActions() {
        btnDownloadModel.setOnClickListener {
            if (isDownloading) return@setOnClickListener
            val modelId = ModelManager.getSelectedModelId(this)
            isDownloading = true
            progressModelDownload.visibility = View.VISIBLE
            progressModelDownload.progress = 0
            btnDownloadModel.isEnabled = false
            spinnerModel.isEnabled = false

            downloadExecutor.execute {
                try {
                    ModelManager.downloadAndExtractModel(this, modelId) { pct, statusText ->
                        runOnUiThread {
                            progressModelDownload.progress = pct
                            txtModelStatus.text = "Status: $statusText"
                            txtModelStatus.setTextColor(getColor(R.color.accent_sky))
                        }
                    }
                    runOnUiThread {
                        Toast.makeText(this, "Offline model ready!", Toast.LENGTH_SHORT).show()
                    }
                } catch (t: Throwable) {
                    runOnUiThread {
                        txtModelStatus.text = "Download failed: ${t.message}"
                        txtModelStatus.setTextColor(getColor(R.color.accent_red))
                    }
                } finally {
                    isDownloading = false
                    runOnUiThread {
                        progressModelDownload.visibility = View.GONE
                        spinnerModel.isEnabled = true
                        refreshModelState()
                    }
                }
            }
        }

        btnDeleteModel.setOnClickListener {
            val modelId = ModelManager.getSelectedModelId(this)
            ModelManager.deleteModel(this, modelId)
            refreshModelState()
            Toast.makeText(this, "Model deleted", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupPillButton() {
        btnTogglePill.setOnClickListener {
            if (FloatingPillService.isRunning) {
                stopService(Intent(this, FloatingPillService::class.java))
                btnTogglePill.postDelayed({ refreshPillButton() }, 200L)
                return@setOnClickListener
            }

            if (!hasMicPermission()) {
                Toast.makeText(this, "Please grant Microphone permission first.", Toast.LENGTH_SHORT).show()
                requestMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                return@setOnClickListener
            }

            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Please allow Display over other apps first.", Toast.LENGTH_SHORT).show()
                btnGrantOverlay.performClick()
                return@setOnClickListener
            }

            if (!DhwaniLekhAccessibilityService.isEnabledInSettings(this)) {
                Toast.makeText(
                    this,
                    "Please enable DhwaniLekh in Accessibility for auto-show & direct paste.",
                    Toast.LENGTH_LONG,
                ).show()
                btnGrantAccessibility.performClick()
                return@setOnClickListener
            }

            val modelId = ModelManager.getSelectedModelId(this)
            if (!ModelManager.isModelDownloaded(this, modelId)) {
                Toast.makeText(this, "Please download an offline Whisper model first.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }

            val intent = Intent(this, FloatingPillService::class.java).apply {
                action = FloatingPillService.ACTION_START
            }
            ContextCompat.startForegroundService(this, intent)
            btnTogglePill.postDelayed({ refreshPillButton() }, 250L)
        }

        btnCopyLast.setOnClickListener {
            val text = ModelManager.getLastDictation(this)
            if (text.isNotBlank()) {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("DhwaniLekh Dictation", text))
                Toast.makeText(this, "Copied to clipboard", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun hasNotifPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun refreshUi() {
        val micOk = hasMicPermission()
        txtMicStatus.text = if (micOk) "Microphone: Granted" else "Microphone: Required"
        txtMicStatus.setTextColor(getColor(if (micOk) R.color.accent_green else R.color.accent_amber))
        btnGrantMic.isEnabled = !micOk
        btnGrantMic.text = if (micOk) "Granted" else "Grant"

        val overlayOk = Settings.canDrawOverlays(this)
        txtOverlayStatus.text = if (overlayOk) "Floating Overlay: Allowed" else "Floating Overlay: Required"
        txtOverlayStatus.setTextColor(getColor(if (overlayOk) R.color.accent_green else R.color.accent_amber))
        btnGrantOverlay.isEnabled = !overlayOk
        btnGrantOverlay.text = if (overlayOk) "Allowed" else "Allow"

        val a11yOk = DhwaniLekhAccessibilityService.isEnabledInSettings(this)
        txtAccessibilityStatus.text =
            if (a11yOk) "Auto-Show & Direct Paste: Enabled" else "Auto-Show & Direct Paste: Required"
        txtAccessibilityStatus.setTextColor(getColor(if (a11yOk) R.color.accent_green else R.color.accent_amber))
        btnGrantAccessibility.isEnabled = !a11yOk
        btnGrantAccessibility.text = if (a11yOk) "Enabled" else "Enable"

        boxRestrictedHint.visibility =
            if ((!overlayOk || !a11yOk) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                View.VISIBLE
            } else {
                View.GONE
            }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val notifOk = hasNotifPermission()
            txtNotifStatus.text = if (notifOk) "Notifications: Allowed" else "Notifications: Recommended"
            txtNotifStatus.setTextColor(getColor(if (notifOk) R.color.accent_green else R.color.text_secondary))
            btnGrantNotif.isEnabled = !notifOk
            btnGrantNotif.text = if (notifOk) "Allowed" else "Allow"
        }

        refreshModelState()
        refreshPillButton()

        val last = ModelManager.getLastDictation(this)
        if (last.isNotBlank()) {
            txtLastResult.text = last
        }
    }

    private fun refreshModelState() {
        if (isDownloading) return
        val modelId = ModelManager.getSelectedModelId(this)
        val ready = ModelManager.isModelDownloaded(this, modelId)
        if (ready) {
            txtModelStatus.text = "Status: Ready ($modelId • 100% offline)"
            txtModelStatus.setTextColor(getColor(R.color.accent_green))
            btnDownloadModel.text = "Model Installed"
            btnDownloadModel.isEnabled = false
            btnDeleteModel.visibility = View.VISIBLE
        } else {
            txtModelStatus.text = "Status: Not downloaded yet"
            txtModelStatus.setTextColor(getColor(R.color.accent_amber))
            btnDownloadModel.text = "Download Offline Model"
            btnDownloadModel.isEnabled = true
            btnDeleteModel.visibility = View.GONE
        }
    }

    private fun refreshPillButton() {
        if (FloatingPillService.isRunning) {
            btnTogglePill.text = "Stop Floating Pill"
            btnTogglePill.setBackgroundColor(getColor(R.color.accent_red))
        } else {
            btnTogglePill.text = "Start Floating Pill"
            btnTogglePill.setBackgroundColor(getColor(R.color.accent_green))
        }
    }
}
