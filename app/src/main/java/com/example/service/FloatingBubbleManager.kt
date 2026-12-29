package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R
import com.example.data.prefs.BubbleSize
import com.example.engine.DictationSnapshot
import com.example.engine.DictationStatus
import com.example.util.PermissionHelper
import kotlin.math.abs

/**
 * Manages the draggable floating microphone bubble overlay (`TYPE_APPLICATION_OVERLAY`).
 *
 * Key anti-flicker design:
 * - Adds the overlay View to WindowManager ONCE and toggles `View.VISIBLE` / `View.GONE`
 *   exclusively on the main thread (never removes/re-adds on focus changes).
 * - Clamps Y position above the active soft keyboard so it never sits on top of the keys.
 * - Remembers the user's last dragged position.
 */
class FloatingBubbleManager(
    private val context: Context,
    private val onTapBubble: () -> Unit,
    private val onPositionSaved: (x: Int, y: Int) -> Unit,
    private val onTutorialDismissed: () -> Unit,
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var bubbleView: BubbleCanvasView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var tutorialView: View? = null

    private var currentSizeDp: Int = BubbleSize.MEDIUM.dp
    private var savedX: Int = -1
    private var savedY: Int = 360
    private var keyboardTopY: Int? = null

    val isShowing: Boolean
        get() = bubbleView?.visibility == View.VISIBLE

    fun applyConfig(size: BubbleSize, posX: Int, posY: Int) {
        mainHandler.post {
            currentSizeDp = size.dp
            savedX = posX
            savedY = posY
            val view = bubbleView ?: return@post
            val params = bubbleParams ?: return@post
            val outerPx = dpToPx(currentSizeDp + 18)
            params.width = outerPx
            params.height = outerPx
            view.bubbleDiameterPx = dpToPx(currentSizeDp).toFloat()
            clampPosition(params, outerPx)
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    /**
     * Updates the detected soft keyboard top Y coordinate (in screen pixels), or `null`
     * when closed. Smoothly nudges the bubble above the keyboard without recreating it.
     */
    fun updateKeyboardTop(topY: Int?) {
        mainHandler.post {
            if (keyboardTopY == topY) return@post
            keyboardTopY = topY
            val view = bubbleView ?: return@post
            val params = bubbleParams ?: return@post
            val outerPx = params.height
            val targetY = if (topY != null) {
                val maxAboveKeyboard = (topY - outerPx - dpToPx(12)).coerceAtLeast(dpToPx(40))
                minOf(savedY, maxAboveKeyboard)
            } else {
                savedY
            }
            params.y = targetY
            clampPosition(params, outerPx)
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    fun show(showTutorialIfFirstTime: Boolean) {
        mainHandler.post {
            if (!PermissionHelper.canDrawOverlays(context)) return@post
            val existing = ensureOverlayAdded() ?: return@post
            val params = bubbleParams ?: return@post
            clampPosition(params, params.height)
            runCatching { windowManager.updateViewLayout(existing, params) }
            if (existing.visibility != View.VISIBLE) {
                existing.visibility = View.VISIBLE
            }
            if (showTutorialIfFirstTime) {
                showTutorialNearBubble(params)
            }
        }
    }

    fun hide() {
        mainHandler.post {
            hideTutorial()
            val view = bubbleView ?: return@post
            if (view.visibility != View.GONE) {
                view.visibility = View.GONE
            }
        }
    }

    /**
     * Permanently removes the overlay view from WindowManager (call only when the service
     * is destroyed or the user disables the bubble feature).
     */
    fun destroy() {
        mainHandler.post {
            hideTutorial()
            val view = bubbleView ?: return@post
            runCatching { windowManager.removeView(view) }
            bubbleView = null
            bubbleParams = null
        }
    }

    fun updateDictationState(snapshot: DictationSnapshot) {
        mainHandler.post {
            bubbleView?.updateState(snapshot)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun ensureOverlayAdded(): BubbleCanvasView? {
        bubbleView?.let { return it }

        val screenWidth = context.resources.displayMetrics.widthPixels
        val outerSizePx = dpToPx(currentSizeDp + 18)
        val initialX = if (savedX >= 0) savedX else (screenWidth - outerSizePx - dpToPx(12))

        val params = WindowManager.LayoutParams(
            outerSizePx,
            outerSizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = savedY.coerceAtLeast(dpToPx(64))
        }
        clampPosition(params, outerSizePx)

        val view = BubbleCanvasView(context).apply {
            bubbleDiameterPx = dpToPx(currentSizeDp).toFloat()
            contentDescription = context.getString(R.string.bubble_cd)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            visibility = View.GONE
        }

        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var isDragging = false
        val touchSlop = dpToPx(8)

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        isDragging = true
                        hideTutorial()
                    }
                    if (isDragging) {
                        params.x = (startX + dx).toInt()
                        params.y = (startY + dy).toInt()
                        clampPosition(params, params.height)
                        runCatching { windowManager.updateViewLayout(view, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        hideTutorial()
                        onTapBubble()
                    } else {
                        val width = context.resources.displayMetrics.widthPixels
                        val mid = width / 2
                        val snappedX = if (params.x + params.width / 2 < mid) {
                            dpToPx(8)
                        } else {
                            width - params.width - dpToPx(8)
                        }
                        params.x = snappedX
                        clampPosition(params, params.height)
                        savedX = params.x
                        savedY = params.y
                        runCatching { windowManager.updateViewLayout(view, params) }
                        onPositionSaved(savedX, savedY)
                    }
                    true
                }
                else -> false
            }
        }

        val added = runCatching {
            windowManager.addView(view, params)
            true
        }.getOrDefault(false)

        if (!added) return null
        bubbleView = view
        bubbleParams = params
        return view
    }

    private fun clampPosition(params: WindowManager.LayoutParams, outerPx: Int) {
        val dm = context.resources.displayMetrics
        val minX = dpToPx(4)
        val maxX = (dm.widthPixels - outerPx - dpToPx(4)).coerceAtLeast(minX)
        val minY = dpToPx(40)
        val kbTop = keyboardTopY
        val screenBottomLimit = (dm.heightPixels - outerPx - dpToPx(24)).coerceAtLeast(minY)
        val maxY = if (kbTop != null) {
            (kbTop - outerPx - dpToPx(12)).coerceIn(minY, screenBottomLimit)
        } else {
            screenBottomLimit
        }
        params.x = params.x.coerceIn(minX, maxX)
        params.y = params.y.coerceIn(minY, maxY)
    }

    private fun showTutorialNearBubble(anchor: WindowManager.LayoutParams) {
        if (tutorialView != null) return
        val cardWidth = dpToPx(248)
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dpToPx(16)
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpToPx(18).toFloat()
                setColor(Color.parseColor("#FF0F2D33"))
                setStroke(dpToPx(1), Color.parseColor("#FF2FA8B4"))
            }
            elevation = dpToPx(8).toFloat()
        }

        val title = TextView(context).apply {
            text = context.getString(R.string.bubble_tutorial_title)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val body = TextView(context).apply {
            text = context.getString(R.string.bubble_tutorial_body)
            setTextColor(Color.parseColor("#FFD2ECEF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dpToPx(6), 0, dpToPx(10))
        }
        val button = Button(context).apply {
            text = context.getString(R.string.bubble_tutorial_dismiss)
            setTextColor(Color.parseColor("#FF082024"))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpToPx(12).toFloat()
                setColor(Color.parseColor("#FF4AD2DF"))
            }
            minHeight = dpToPx(48)
            setOnClickListener {
                hideTutorial()
                onTutorialDismissed()
            }
        }

        container.addView(title)
        container.addView(body)
        container.addView(button)

        val screenWidth = context.resources.displayMetrics.widthPixels
        val cardX = (anchor.x - cardWidth + dpToPx(24)).coerceIn(dpToPx(12), screenWidth - cardWidth - dpToPx(12))
        val cardY = (anchor.y - dpToPx(165)).coerceAtLeast(dpToPx(48))

        val tParams = WindowManager.LayoutParams(
            cardWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = cardX
            y = cardY
        }

        val added = runCatching {
            windowManager.addView(container, tParams)
            true
        }.getOrDefault(false)
        if (added) {
            tutorialView = container
        }
    }

    private fun hideTutorial() {
        val view = tutorialView ?: return
        runCatching { windowManager.removeView(view) }
        tutorialView = null
    }

    private fun dpToPx(dp: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            context.resources.displayMetrics,
        ).toInt()

    private class BubbleCanvasView(context: Context) : View(context) {
        var bubbleDiameterPx: Float = 150f
        private var isListening = false
        private var isProcessing = false
        private var amplitude = 0f

        private val pulsePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5526B7C6")
            style = Paint.Style.FILL
        }
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF0A6C78")
            style = Paint.Style.FILL
            setShadowLayer(12f, 0f, 4f, Color.parseColor("#55000000"))
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#AAFFFFFF")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        private val micPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        private val micStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 5f
            strokeCap = Paint.Cap.ROUND
        }

        init {
            setLayerType(LAYER_TYPE_SOFTWARE, null)
        }

        fun updateState(snapshot: DictationSnapshot) {
            isListening = snapshot.status is DictationStatus.Listening
            isProcessing = snapshot.status is DictationStatus.Processing
            amplitude = snapshot.amplitude
            bgPaint.color = when {
                isListening -> Color.parseColor("#FFD94B43")
                isProcessing -> Color.parseColor("#FF2A7D9B")
                else -> Color.parseColor("#FF0A6C78")
            }
            pulsePaint.color = if (isListening) {
                Color.parseColor("#55F06259")
            } else {
                Color.parseColor("#3326B7C6")
            }
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val baseRadius = bubbleDiameterPx / 2f

            if (isListening || isProcessing) {
                val extra = if (isListening) amplitude * (width / 2f - baseRadius) else 8f
                canvas.drawCircle(cx, cy, baseRadius + extra.coerceAtLeast(6f), pulsePaint)
            }

            canvas.drawCircle(cx, cy, baseRadius, bgPaint)
            canvas.drawCircle(cx, cy, baseRadius - 1.5f, borderPaint)

            if (isListening) {
                val half = baseRadius * 0.28f
                canvas.drawRoundRect(cx - half, cy - half, cx + half, cy + half, 8f, 8f, micPaint)
            } else {
                val capW = baseRadius * 0.22f
                val capTop = cy - baseRadius * 0.42f
                val capBottom = cy + baseRadius * 0.08f
                canvas.drawRoundRect(cx - capW, capTop, cx + capW, capBottom, capW, capW, micPaint)

                val arcR = baseRadius * 0.36f
                canvas.drawArc(
                    cx - arcR,
                    cy - baseRadius * 0.22f,
                    cx + arcR,
                    cy + baseRadius * 0.28f,
                    15f,
                    150f,
                    false,
                    micStrokePaint,
                )
                canvas.drawLine(cx, cy + baseRadius * 0.28f, cx, cy + baseRadius * 0.46f, micStrokePaint)
                canvas.drawLine(
                    cx - baseRadius * 0.20f,
                    cy + baseRadius * 0.46f,
                    cx + baseRadius * 0.20f,
                    cy + baseRadius * 0.46f,
                    micStrokePaint,
                )
            }
        }
    }
}
