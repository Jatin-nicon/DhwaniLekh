package com.dhwanilekh.app

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Monitors active text input focus across apps so the floating pill only appears
 * when something to type is focused, and pastes dictated text directly into the field.
 */
class DhwaniLekhAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: DhwaniLekhAccessibilityService? = null
            private set

        @Volatile
        var isTextInputActive: Boolean = false
            private set

        /**
         * Pure helper to splice dictated text into existing field content at selection bounds.
         */
        fun buildSplicedText(
            existingText: String,
            selectionStart: Int,
            selectionEnd: Int,
            insertedText: String,
        ): Pair<String, Int> {
            val start = selectionStart.coerceIn(0, existingText.length)
            val end = selectionEnd.coerceIn(start, existingText.length)
            val prefix = existingText.substring(0, start)
            val suffix = existingText.substring(end)
            val needsLeadingSpace =
                prefix.isNotEmpty() && !prefix.last().isWhitespace() &&
                    insertedText.isNotEmpty() && !insertedText.first().isWhitespace()
            val mid = if (needsLeadingSpace) " $insertedText" else insertedText
            val updated = prefix + mid + suffix
            val newCursor = start + mid.length
            return updated to newCursor
        }

        fun isEnabledInSettings(context: Context): Boolean {
            if (instance != null) return true
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            val expected = ComponentName(context, DhwaniLekhAccessibilityService::class.java)
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabledServices)
            while (splitter.hasNext()) {
                val component = ComponentName.unflattenFromString(splitter.next())
                if (component == expected) return true
            }
            return false
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var lastEditableNode: AccessibilityNodeInfo? = null
    private var pendingHideRunnable: Runnable? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        evaluateInputFocus()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_FOCUSED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            -> evaluateInputFocus()
        }
    }

    override fun onInterrupt() {
        // Required override; no-op
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        lastEditableNode = null
        isTextInputActive = false
        instance = null
        super.onDestroy()
    }

    fun evaluateInputFocus() {
        val editableNode = findCurrentEditableNode()
        if (editableNode != null) {
            lastEditableNode = editableNode
        }

        val imeVisible = try {
            windows?.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } == true
        } catch (_: Exception) {
            false
        }

        val activeNow = editableNode != null || imeVisible
        if (activeNow) {
            pendingHideRunnable?.let { handler.removeCallbacks(it) }
            pendingHideRunnable = null
            if (!isTextInputActive) {
                isTextInputActive = true
                FloatingPillService.updateInputVisibility(true)
            }
        } else {
            // Small debounce avoids flickering during transient window/dialog transitions
            if (pendingHideRunnable == null && isTextInputActive) {
                val hideTask = Runnable {
                    pendingHideRunnable = null
                    val recheckNode = findCurrentEditableNode()
                    val recheckIme = try {
                        windows?.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } == true
                    } catch (_: Exception) {
                        false
                    }
                    if (recheckNode == null && !recheckIme) {
                        isTextInputActive = false
                        lastEditableNode = null
                        FloatingPillService.updateInputVisibility(false)
                    }
                }
                pendingHideRunnable = hideTask
                handler.postDelayed(hideTask, 280L)
            }
        }
    }

    private fun findCurrentEditableNode(): AccessibilityNodeInfo? {
        try {
            val activeFocus = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (activeFocus != null && activeFocus.isEditable) {
                return activeFocus
            }
        } catch (_: Exception) {
        }

        try {
            val allWindows = windows ?: return null
            for (win in allWindows) {
                if (win.type == AccessibilityWindowInfo.TYPE_APPLICATION) {
                    val focused = win.root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                    if (focused != null && focused.isEditable) {
                        return focused
                    }
                }
            }
        } catch (_: Exception) {
        }
        return null
    }

    /**
     * Inserts [text] directly into the currently focused editable field.
     * Copies to clipboard first and tries ACTION_PASTE, falling back to ACTION_SET_TEXT.
     */
    fun insertTextDirectly(text: String): Boolean {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("DhwaniLekh Dictation", text))

        val target = findCurrentEditableNode() ?: lastEditableNode?.takeIf {
            try {
                it.refresh() && it.isEditable
            } catch (_: Exception) {
                false
            }
        } ?: return false

        // 1. Prefer ACTION_PASTE so cursor position & rich editors (WhatsApp/Chrome/Compose) work natively
        try {
            val existing = if (Build.VERSION.SDK_INT >= 26 && target.isShowingHintText) {
                ""
            } else {
                target.text?.toString() ?: ""
            }
            val selStart = target.textSelectionStart
            val needsSpace =
                selStart > 0 && selStart <= existing.length &&
                    !existing[selStart - 1].isWhitespace() &&
                    text.isNotEmpty() && !text.first().isWhitespace()
            val textToPaste = if (needsSpace) " $text" else text
            if (textToPaste != text) {
                clipboard.setPrimaryClip(ClipData.newPlainText("DhwaniLekh Dictation", textToPaste))
            }
            if (target.performAction(AccessibilityNodeInfo.ACTION_PASTE)) {
                return true
            }
        } catch (_: Exception) {
        }

        // 2. Fallback: splice at current selection and invoke ACTION_SET_TEXT
        return try {
            val existing = if (Build.VERSION.SDK_INT >= 26 && target.isShowingHintText) {
                ""
            } else {
                target.text?.toString() ?: ""
            }
            val (updated, newCursor) = buildSplicedText(
                existingText = existing,
                selectionStart = target.textSelectionStart,
                selectionEnd = target.textSelectionEnd,
                insertedText = text,
            )
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, updated)
            }
            val setOk = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            if (setOk) {
                val selArgs = Bundle().apply {
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, newCursor)
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, newCursor)
                }
                target.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selArgs)
            }
            setOk
        } catch (_: Exception) {
            false
        }
    }
}
