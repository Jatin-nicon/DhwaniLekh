package com.dhwanilekh.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class PillState {
    IDLE,
    LISTENING,
    LOADING,
    TRANSCRIBING,
    DONE,
    WARNING,
    ERROR,
}

/**
 * Wispr Flow-style floating status capsule with smooth expand/collapse animation,
 * live microphone waveform bars, and a visible close button when idle-expanded.
 */
class FloatingPillView(
    context: Context,
    private val onToggleDictation: () -> Unit,
    private val onCloseClicked: () -> Unit,
    private val onDragDelta: (dx: Int, dy: Int) -> Unit,
    private val onMeasuredSizeChange: (widthPx: Int, heightPx: Int) -> Unit,
    private val onStateChanged: (PillState) -> Unit = {},
) : View(context) {

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

    val compactWidthPx: Int = dp(72f).toInt()
    val compactHeightPx: Int = dp(20f).toInt()
    val expandedWidthPx: Int = dp(228f).toInt()
    val expandedHeightPx: Int = dp(40f).toInt()

    private var state: PillState = PillState.IDLE
    private var statusMessage: String = ""
    private var idleExpandedByUser: Boolean = false
    private var animProgress: Float = 0f

    private var currentWidthPx: Int = compactWidthPx
    private var currentHeightPx: Int = compactHeightPx

    private val barLevels = FloatArray(7) { 0.14f }
    @Volatile
    private var latestRmsLevel: Float = 0f
    private var tick: Int = 0

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val closeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val closeIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
    }
    private val capsuleRect = RectF()

    private val uiHandler = Handler(Looper.getMainLooper())
    private var sizeAnimator: ValueAnimator? = null
    private var autoResetRunnable: Runnable? = null
    private var idleCollapseRunnable: Runnable? = null

    private var downRawX = 0f
    private var downRawY = 0f
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var downLocalX = 0f
    private var downLocalY = 0f
    private var isDragging = false
    private var longPressed = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val longPressRunnable = Runnable {
        longPressed = true
        if (state == PillState.IDLE) {
            idleExpandedByUser = !idleExpandedByUser
            updateExpansionAnimation()
            scheduleIdleCollapseIfNeeded()
        }
    }

    private val animTickRunnable = object : Runnable {
        override fun run() {
            if (state == PillState.LISTENING || state == PillState.TRANSCRIBING || state == PillState.LOADING) {
                tick++
                if (state == PillState.LISTENING && tick % 2 == 0) {
                    for (i in 0 until barLevels.size - 1) {
                        barLevels[i] = barLevels[i + 1]
                    }
                    val ambient = 0.14f + 0.08f * sin(tick * 0.25f)
                    barLevels[barLevels.lastIndex] = min(1.0f, max(ambient, latestRmsLevel))
                }
                invalidate()
                uiHandler.postDelayed(this, 33L)
            }
        }
    }

    fun setState(newState: PillState, message: String = "") {
        uiHandler.post {
            autoResetRunnable?.let { uiHandler.removeCallbacks(it) }
            autoResetRunnable = null

            state = newState
            statusMessage = message
            if (newState != PillState.IDLE) {
                idleExpandedByUser = false
                idleCollapseRunnable?.let { uiHandler.removeCallbacks(it) }
            }

            updateExpansionAnimation()
            uiHandler.removeCallbacks(animTickRunnable)
            if (newState == PillState.LISTENING || newState == PillState.TRANSCRIBING || newState == PillState.LOADING) {
                uiHandler.post(animTickRunnable)
            }

            if (newState == PillState.DONE || newState == PillState.WARNING || newState == PillState.ERROR) {
                val delay = if (newState == PillState.DONE) 1400L else 2000L
                val r = Runnable {
                    state = PillState.IDLE
                    statusMessage = ""
                    updateExpansionAnimation()
                    invalidate()
                    onStateChanged(PillState.IDLE)
                }
                autoResetRunnable = r
                uiHandler.postDelayed(r, delay)
            }
            onStateChanged(newState)
            invalidate()
        }
    }

    fun pushAudioLevel(level: Float) {
        latestRmsLevel = min(1.0f, max(0.0f, level))
    }

    fun destroy() {
        sizeAnimator?.cancel()
        uiHandler.removeCallbacksAndMessages(null)
    }

    private fun shouldExpand(): Boolean = idleExpandedByUser || state != PillState.IDLE

    private fun scheduleIdleCollapseIfNeeded() {
        idleCollapseRunnable?.let { uiHandler.removeCallbacks(it) }
        if (idleExpandedByUser && state == PillState.IDLE) {
            val r = Runnable {
                idleExpandedByUser = false
                updateExpansionAnimation()
            }
            idleCollapseRunnable = r
            uiHandler.postDelayed(r, 4000L)
        }
    }

    private fun updateExpansionAnimation() {
        val target = if (shouldExpand()) 1f else 0f
        if (animProgress == target && sizeAnimator == null) return

        sizeAnimator?.cancel()
        val anim = ValueAnimator.ofFloat(animProgress, target).apply {
            duration = 240L
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { va ->
                animProgress = va.animatedValue as Float
                val newW = (compactWidthPx + (expandedWidthPx - compactWidthPx) * animProgress).toInt()
                val newH = (compactHeightPx + (expandedHeightPx - compactHeightPx) * animProgress).toInt()
                if (newW != currentWidthPx || newH != currentHeightPx) {
                    currentWidthPx = newW
                    currentHeightPx = newH
                    requestLayout()
                    onMeasuredSizeChange(newW, newH)
                }
                invalidate()
            }
        }
        sizeAnimator = anim
        anim.start()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(currentWidthPx, currentHeightPx)
    }

    private fun isCloseButtonVisible(): Boolean {
        return state == PillState.IDLE && animProgress >= 0.72f
    }

    private fun isPointInCloseButton(x: Float, y: Float): Boolean {
        if (!isCloseButtonVisible()) return false
        val cx = currentWidthPx - dp(20f)
        val cy = currentHeightPx / 2f
        val r = dp(14f)
        val dx = x - cx
        val dy = y - cy
        return dx * dx + dy * dy <= r * r
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                lastRawX = event.rawX
                lastRawY = event.rawY
                downLocalX = event.x
                downLocalY = event.y
                isDragging = false
                longPressed = false
                uiHandler.postDelayed(longPressRunnable, 420L)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val totalDx = event.rawX - downRawX
                val totalDy = event.rawY - downRawY
                if (!isDragging && (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop)) {
                    isDragging = true
                    uiHandler.removeCallbacks(longPressRunnable)
                }
                if (isDragging) {
                    val stepDx = (event.rawX - lastRawX).toInt()
                    val stepDy = (event.rawY - lastRawY).toInt()
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    onDragDelta(stepDx, stepDy)
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                uiHandler.removeCallbacks(longPressRunnable)
                if (!isDragging && !longPressed) {
                    if (isPointInCloseButton(downLocalX, downLocalY)) {
                        onCloseClicked()
                    } else {
                        onToggleDictation()
                    }
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                uiHandler.removeCallbacks(longPressRunnable)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val (bgHex, borderHex, accentHex, textHex) = when (state) {
            PillState.IDLE -> Quad("#141824", "#3F3F46", "#64748B", "#CBD5E1")
            PillState.LISTENING -> Quad("#111827", "#EF4444", "#EF4444", "#FFFFFF")
            PillState.LOADING -> Quad("#111827", "#3B82F6", "#60A5FA", "#E2E8F0")
            PillState.TRANSCRIBING -> Quad("#111827", "#3B82F6", "#38BDF8", "#FFFFFF")
            PillState.DONE -> Quad("#0F1F18", "#22C55E", "#4ADE80", "#DCFCE7")
            PillState.WARNING -> Quad("#1F1A10", "#F59E0B", "#FBBF24", "#FEF3C7")
            PillState.ERROR -> Quad("#241114", "#EF4444", "#F87171", "#FEE2E2")
        }

        val pad = dp(1.5f)
        val w = currentWidthPx.toFloat()
        val h = currentHeightPx.toFloat()
        val cy = h / 2f
        val radius = (h - 2f * pad) / 2f

        capsuleRect.set(pad, pad, w - pad, h - pad)
        bgPaint.color = Color.parseColor(bgHex)
        canvas.drawRoundRect(capsuleRect, radius, radius, bgPaint)

        borderPaint.color = Color.parseColor(borderHex)
        borderPaint.strokeWidth = dp(1.5f)
        canvas.drawRoundRect(capsuleRect, radius, radius, borderPaint)

        if (animProgress < 0.72f) {
            if (animProgress <= 0.35f) {
                accentPaint.color = Color.parseColor(accentHex)
                val cx = w / 2f
                canvas.drawCircle(cx - dp(12f), cy, dp(2.6f), accentPaint)
                barPaint.color = Color.parseColor("#475569")
                val barRect = RectF(cx - dp(4f), cy - dp(1.5f), cx + dp(15f), cy + dp(1.5f))
                canvas.drawRoundRect(barRect, dp(1.5f), dp(1.5f), barPaint)
            }
            return
        }

        accentPaint.color = Color.parseColor(accentHex)
        textPaint.color = Color.parseColor(textHex)
        textPaint.textSize = dp(13f)
        val textBaseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f

        when (state) {
            PillState.LISTENING -> {
                val pulse = 1.0f + 0.25f * sin(tick * 0.25f)
                canvas.drawCircle(dp(20f), cy, dp(4.5f) * pulse, accentPaint)
                textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                canvas.drawText("Listening", dp(33f), textBaseline, textPaint)

                barPaint.color = Color.parseColor("#38BDF8")
                val barsX0 = dp(122f)
                val barW = dp(3.5f)
                val gap = dp(6.5f)
                val minHalfH = dp(2.5f)
                val maxHalfH = dp(10.5f)
                for (i in barLevels.indices) {
                    val bx = barsX0 + i * (barW + gap)
                    val halfH = minHalfH + barLevels[i] * (maxHalfH - minHalfH)
                    val rect = RectF(bx, cy - halfH, bx + barW, cy + halfH)
                    canvas.drawRoundRect(rect, barW / 2f, barW / 2f, barPaint)
                }
            }

            PillState.LOADING, PillState.TRANSCRIBING -> {
                val phase = (tick / 6) % 3
                for (i in 0 until 3) {
                    val r = if (i == phase) dp(3.5f) else dp(2.2f)
                    accentPaint.color = Color.parseColor(if (i == phase) accentHex else "#475569")
                    canvas.drawCircle(dp(18f + i * 9f), cy, r, accentPaint)
                }
                textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                val label = statusMessage.ifBlank {
                    if (state == PillState.LOADING) "Loading model..." else "Transcribing..."
                }
                canvas.drawText(label, dp(48f), textBaseline, textPaint)
            }

            PillState.DONE, PillState.WARNING, PillState.ERROR -> {
                canvas.drawCircle(dp(20f), cy, dp(4.5f), accentPaint)
                textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                val fallback = when (state) {
                    PillState.DONE -> "Copied!"
                    PillState.WARNING -> "No speech detected"
                    else -> "Error"
                }
                val label = statusMessage.ifBlank { fallback }.take(24)
                canvas.drawText(label, dp(33f), textBaseline, textPaint)
            }

            PillState.IDLE -> {
                canvas.drawCircle(dp(20f), cy, dp(4f), accentPaint)
                textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                canvas.drawText("Tap to speak • Hold hide", dp(31f), textBaseline, textPaint)

                // Visible close (×) button on right side
                val btnCx = w - dp(20f)
                closeBgPaint.color = Color.parseColor("#DC2626")
                canvas.drawCircle(btnCx, cy, dp(9.5f), closeBgPaint)

                closeIconPaint.color = Color.WHITE
                closeIconPaint.strokeWidth = dp(1.7f)
                val cross = dp(3.4f)
                canvas.drawLine(btnCx - cross, cy - cross, btnCx + cross, cy + cross, closeIconPaint)
                canvas.drawLine(btnCx - cross, cy + cross, btnCx + cross, cy - cross, closeIconPaint)
            }
        }
    }

    private data class Quad(val bg: String, val border: String, val accent: String, val text: String)
}
