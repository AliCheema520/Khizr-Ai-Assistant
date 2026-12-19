package com.example.live

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.example.R
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interactive floating KHIZR AI Presence Logo (using the official crowned K logo)
 * and expandable compact Live Control Panel displayed over other apps ONLY when the user
 * grants SYSTEM_ALERT_WINDOW and an authorized Live Interaction / Voice / Task session is active.
 */
object KhizrFloatingLogoController {

    private var windowManager: WindowManager? = null
    private var logoView: FloatingLogoEmblemView? = null
    private var logoParams: WindowManager.LayoutParams? = null
    private var panelView: LinearLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var logoBitmap: Bitmap? = null

    fun isShowing(): Boolean = logoView != null

    fun showOrUpdate(context: Context, snapshot: KhizrPresenceSnapshot) {
        if (!KhizrFloatingOverlayController.canDrawOverlays(context) ||
            !snapshot.isSessionActive ||
            snapshot.isOverlayHiddenByUser
        ) {
            hide()
            return
        }

        val appCtx = context.applicationContext
        val wm = windowManager ?: (appCtx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return).also {
            windowManager = it
        }
        val dm = appCtx.resources.displayMetrics
        val bubbleSizePx = dp(appCtx, 68)

        val existingLogo = logoView
        if (existingLogo == null) {
            val savedPos = KhizrFloatingPositionStore.load(
                context = appCtx,
                screenWidthPx = dm.widthPixels.coerceAtLeast(720),
                screenHeightPx = dm.heightPixels.coerceAtLeast(1280),
                viewWidthPx = bubbleSizePx,
                viewHeightPx = bubbleSizePx
            )
            val params = WindowManager.LayoutParams(
                bubbleSizePx,
                bubbleSizePx,
                overlayWindowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = savedPos.first
                y = savedPos.second
            }

            val view = FloatingLogoEmblemView(
                context = appCtx,
                logoBitmapProvider = { ensureLogoBitmap(appCtx) },
                onMoveBy = { nextX, nextY ->
                    val clamped = KhizrFloatingPositionStore.clamp(
                        x = nextX,
                        y = nextY,
                        screenWidthPx = dm.widthPixels.coerceAtLeast(720),
                        screenHeightPx = dm.heightPixels.coerceAtLeast(1280),
                        viewWidthPx = bubbleSizePx,
                        viewHeightPx = bubbleSizePx
                    )
                    params.x = clamped.first
                    params.y = clamped.second
                    runCatching { wm.updateViewLayout(logoView, params) }
                    KhizrFloatingPositionStore.save(appCtx, clamped.first, clamped.second)
                    if (panelView != null) {
                        repositionPanel(appCtx, wm, params.x, params.y, bubbleSizePx, dm.widthPixels, dm.heightPixels)
                    }
                },
                onTap = { KhizrPresenceStateManager.togglePanelExpanded() },
                onDoubleTap = { KhizrPresenceStateManager.togglePanelExpanded() }
            )
            view.updateSnapshot(snapshot)

            runCatching {
                wm.addView(view, params)
                logoView = view
                logoParams = params
            }
        } else {
            existingLogo.updateSnapshot(snapshot)
        }

        if (snapshot.isPanelExpanded) {
            showOrUpdatePanel(appCtx, wm, snapshot, bubbleSizePx, dm.widthPixels, dm.heightPixels)
        } else {
            hidePanel()
        }
    }

    private fun showOrUpdatePanel(
        context: Context,
        wm: WindowManager,
        snapshot: KhizrPresenceSnapshot,
        bubbleSizePx: Int,
        screenW: Int,
        screenH: Int
    ) {
        val currentPanel = panelView ?: buildControlPanelView(context).also { built ->
            val pWidth = dp(context, 286).coerceAtMost((screenW * 0.88f).toInt())
            val params = WindowManager.LayoutParams(
                pWidth,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayWindowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
            }
            panelParams = params
            runCatching {
                wm.addView(built, params)
                panelView = built
            }
        }

        bindPanelContent(context, currentPanel, snapshot)
        val lp = logoParams
        if (lp != null) {
            repositionPanel(context, wm, lp.x, lp.y, bubbleSizePx, screenW, screenH)
        }
    }

    private fun repositionPanel(
        context: Context,
        wm: WindowManager,
        bubbleX: Int,
        bubbleY: Int,
        bubbleSizePx: Int,
        screenW: Int,
        screenH: Int
    ) {
        val pView = panelView ?: return
        val pParams = panelParams ?: return
        val pW = pParams.width.coerceAtLeast(dp(context, 240))
        val estimatedH = dp(context, 310)
        val preferredX = if (bubbleX > screenW / 2) bubbleX - pW - dp(context, 8) else bubbleX + bubbleSizePx + dp(context, 8)
        val clamped = KhizrFloatingPositionStore.clamp(
            x = if (preferredX in 8..(screenW - pW - 8)) preferredX else (screenW - pW) / 2,
            y = bubbleY.coerceAtLeast(dp(context, 48)),
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            viewWidthPx = pW,
            viewHeightPx = estimatedH,
            topMarginPx = dp(context, 48)
        )
        pParams.x = clamped.first
        pParams.y = clamped.second
        runCatching { wm.updateViewLayout(pView, pParams) }
    }

    private fun hidePanel() {
        val view = panelView ?: return
        runCatching { windowManager?.removeView(view) }
        panelView = null
        panelParams = null
    }

    fun hide() {
        hidePanel()
        val view = logoView ?: return
        view.stopAnimation()
        runCatching { windowManager?.removeView(view) }
        logoView = null
        logoParams = null
    }

    private fun overlayWindowType(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
    }

    private fun ensureLogoBitmap(context: Context): Bitmap? {
        val cached = logoBitmap
        if (cached != null && !cached.isRecycled) return cached
        return runCatching {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            BitmapFactory.decodeResource(context.resources, R.drawable.img_khizr_official_logo, opts)
        }.getOrNull()?.also { logoBitmap = it }
    }

    private fun buildControlPanelView(context: Context): LinearLayout {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(context, 14)
            setPadding(pad, pad, pad, pad)
        }

        // Header row: Logo + Title + State Pill + Close
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            tag = "header"
        }
        val logo = ImageView(context).apply {
            val s = dp(context, 34)
            layoutParams = LinearLayout.LayoutParams(s, s)
            setImageResource(R.drawable.img_khizr_official_logo)
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "KHIZR official logo"
        }
        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(context, 10)
            }
        }
        titleCol.addView(TextView(context).apply {
            tag = "title"
            text = "KHIZR LIVE"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
        })
        titleCol.addView(TextView(context).apply {
            tag = "mode"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        })
        val badge = TextView(context).apply {
            tag = "state_badge"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(context, 8), dp(context, 4), dp(context, 8), dp(context, 4))
        }
        header.addView(logo)
        header.addView(titleCol)
        header.addView(badge)
        root.addView(header)

        // Status chips line (Mic | Screen)
        val statusLine = TextView(context).apply {
            tag = "status_line"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, dp(context, 8), 0, dp(context, 4))
        }
        root.addView(statusLine)

        // Task & Action detail
        root.addView(TextView(context).apply {
            tag = "task_title"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        root.addView(TextView(context).apply {
            tag = "action_detail"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(context, 2), 0, dp(context, 6))
        })

        // Progress Bar (hidden when totalSteps == 0)
        root.addView(ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            tag = "task_progress"
            max = 100
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(context, 6)
            ).apply { bottomMargin = dp(context, 8) }
        })

        // Error Retry row (shown only on ERROR)
        val retryBtn = Button(context).apply {
            tag = "btn_retry"
            text = "Retry"
            minHeight = dp(context, 44)
            isAllCaps = false
            setOnClickListener { KhizrPresenceStateManager.dispatchRetry() }
            visibility = View.GONE
        }
        root.addView(retryBtn)

        // Primary Controls Row 1: Pause/Resume & Mute
        val row1 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(context, 4) }
        }
        row1.addView(compactBtn(context, "btn_pause_resume", "Pause") {
            KhizrPresenceStateManager.dispatchPauseOrResume()
        })
        row1.addView(compactBtn(context, "btn_mute", "Mute") {
            KhizrPresenceStateManager.dispatchToggleMute()
        })
        root.addView(row1)

        // Primary Controls Row 2: Manual Control & Stop Session
        val row2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(context, 6) }
        }
        row2.addView(compactBtn(context, "btn_manual", "Manual") {
            KhizrPresenceStateManager.dispatchManualControl()
        })
        row2.addView(compactBtn(context, "btn_stop", "Stop") {
            KhizrPresenceStateManager.dispatchStopSession()
        })
        root.addView(row2)

        // Footer row: Open App & Hide Panel
        val row3 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(context, 6) }
        }
        row3.addView(compactBtn(context, "btn_open", "Open KHIZR") {
            KhizrPresenceStateManager.dispatchOpenApp()
        })
        row3.addView(compactBtn(context, "btn_close", "Close") {
            KhizrPresenceStateManager.setPanelExpanded(false)
        })
        root.addView(row3)

        return root
    }

    private fun compactBtn(context: Context, tagName: String, label: String, onClick: () -> Unit): Button {
        return Button(context).apply {
            tag = tagName
            text = label
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            minHeight = dp(context, 48)
            minimumHeight = dp(context, 48)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(context, 3)
                marginEnd = dp(context, 3)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun bindPanelContent(context: Context, root: LinearLayout, snapshot: KhizrPresenceSnapshot) {
        val p = snapshot.palette
        val accent = indicatorAccent(snapshot.indicatorState, p)

        root.background = GradientDrawable().apply {
            setColor(Color.argb(242, Color.red(p.backgroundArgb), Color.green(p.backgroundArgb), Color.blue(p.backgroundArgb)))
            cornerRadius = dp(context, 20).toFloat()
            setStroke(dp(context, 1), accent)
        }

        root.findViewWithTag<TextView>("title")?.setTextColor(p.textPrimaryArgb)
        root.findViewWithTag<TextView>("mode")?.apply {
            text = "${snapshot.interactionModeLabel} • ${p.themeName}"
            setTextColor(p.textSecondaryArgb)
        }
        root.findViewWithTag<TextView>("state_badge")?.apply {
            text = snapshot.indicatorState.shortLabel.uppercase()
            setTextColor(accent)
            background = GradientDrawable().apply {
                setColor(withAlpha(accent, 42))
                cornerRadius = dp(context, 50).toFloat()
                setStroke(1, accent)
            }
        }
        root.findViewWithTag<TextView>("status_line")?.apply {
            val micTxt = when {
                snapshot.isMuted -> "Mic: Muted"
                snapshot.isMicActive -> "Mic: Active"
                else -> "Mic: Off"
            }
            val scrTxt = if (snapshot.isScreenSharingActive) "Screen: Live" else "Screen: Off"
            text = "$micTxt  •  $scrTxt"
            setTextColor(p.textSecondaryArgb)
        }
        root.findViewWithTag<TextView>("task_title")?.apply {
            val hasTask = snapshot.currentTaskTitle.isNotBlank()
            visibility = if (hasTask) View.VISIBLE else View.GONE
            text = "Task: ${snapshot.currentTaskTitle}"
            setTextColor(p.secondaryAccentArgb)
        }
        root.findViewWithTag<TextView>("action_detail")?.apply {
            text = snapshot.currentActionLabel
            setTextColor(if (snapshot.indicatorState == KhizrIndicatorState.ERROR) p.errorArgb else p.textPrimaryArgb)
        }
        root.findViewWithTag<ProgressBar>("task_progress")?.apply {
            val pct = snapshot.taskProgressPercent
            if (pct != null) {
                visibility = View.VISIBLE
                progress = pct
            } else {
                visibility = View.GONE
            }
        }
        root.findViewWithTag<Button>("btn_retry")?.apply {
            visibility = if (snapshot.indicatorState == KhizrIndicatorState.ERROR) View.VISIBLE else View.GONE
            background = pillDrawable(withAlpha(p.primaryAccentArgb, 55), p.primaryAccentArgb, dp(context, 12))
            setTextColor(p.textPrimaryArgb)
        }

        root.findViewWithTag<Button>("btn_pause_resume")?.apply {
            text = if (snapshot.isPaused || snapshot.isManualControl) "Resume" else "Pause"
            background = pillDrawable(withAlpha(p.primaryAccentArgb, 40), p.primaryAccentArgb, dp(context, 12))
            setTextColor(p.textPrimaryArgb)
        }
        root.findViewWithTag<Button>("btn_mute")?.apply {
            text = if (snapshot.isMuted) "Unmute" else "Mute"
            background = pillDrawable(withAlpha(p.secondaryAccentArgb, 36), p.secondaryAccentArgb, dp(context, 12))
            setTextColor(p.textPrimaryArgb)
        }
        root.findViewWithTag<Button>("btn_manual")?.apply {
            background = pillDrawable(withAlpha(p.warningArgb, 36), p.warningArgb, dp(context, 12))
            setTextColor(p.textPrimaryArgb)
        }
        root.findViewWithTag<Button>("btn_stop")?.apply {
            background = pillDrawable(withAlpha(p.errorArgb, 60), p.errorArgb, dp(context, 12))
            setTextColor(Color.WHITE)
        }
        root.findViewWithTag<Button>("btn_open")?.apply {
            background = pillDrawable(withAlpha(p.elevatedArgb, 230), p.borderArgb, dp(context, 12))
            setTextColor(p.textPrimaryArgb)
        }
        root.findViewWithTag<Button>("btn_close")?.apply {
            background = pillDrawable(withAlpha(p.elevatedArgb, 180), withAlpha(p.textSecondaryArgb, 110), dp(context, 12))
            setTextColor(p.textSecondaryArgb)
        }
    }

    private fun pillDrawable(fill: Int, stroke: Int, radiusPx: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = radiusPx.toFloat()
            setStroke(1, stroke)
        }

    internal fun indicatorAccent(state: KhizrIndicatorState, p: KhizrPresencePalette): Int = when (state) {
        KhizrIndicatorState.IDLE_READY -> p.primaryAccentArgb
        KhizrIndicatorState.LISTENING -> p.successArgb
        KhizrIndicatorState.THINKING -> p.secondaryAccentArgb
        KhizrIndicatorState.ANALYZING_SCREEN -> p.primaryAccentArgb
        KhizrIndicatorState.PERFORMING_ACTION -> p.secondaryAccentArgb
        KhizrIndicatorState.SPEAKING -> p.primaryAccentArgb
        KhizrIndicatorState.PAUSED -> p.textSecondaryArgb
        KhizrIndicatorState.ERROR -> p.errorArgb
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)

    @SuppressLint("ViewConstructor")
    private class FloatingLogoEmblemView(
        context: Context,
        private val logoBitmapProvider: () -> Bitmap?,
        private val onMoveBy: (Int, Int) -> Unit,
        private val onTap: () -> Unit,
        private val onDoubleTap: () -> Unit
    ) : View(context) {

        private var snapshot: KhizrPresenceSnapshot = KhizrPresenceSnapshot()
        private val gestureTracker = KhizrFloatingGestureTracker(
            touchSlopPx = ViewConfiguration.get(context).scaledTouchSlop.toFloat().coerceAtLeast(16f)
        )
        private var startRawX = 0f
        private var startRawY = 0f
        private var viewStartX = 0
        private var viewStartY = 0
        private var phase = 0f
        private var animating = false

        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        private val arcRect = RectF()
        private val shaderMatrix = Matrix()
        private var cachedShaderBitmap: Bitmap? = null
        private var logoShader: BitmapShader? = null

        private val ticker = object : Runnable {
            override fun run() {
                if (!animating) return
                val speed = when (snapshot.indicatorState) {
                    KhizrIndicatorState.LISTENING -> 0.14f
                    KhizrIndicatorState.ANALYZING_SCREEN -> 0.12f
                    KhizrIndicatorState.THINKING -> 0.10f
                    KhizrIndicatorState.SPEAKING -> 0.13f
                    KhizrIndicatorState.PERFORMING_ACTION -> 0.09f
                    KhizrIndicatorState.ERROR -> 0.08f
                    KhizrIndicatorState.IDLE_READY -> 0.03f
                    KhizrIndicatorState.PAUSED -> 0f
                }
                phase = (phase + speed) % (Math.PI.toFloat() * 200f)
                invalidate()
                if (snapshot.indicatorState != KhizrIndicatorState.PAUSED) {
                    val delayMs = if (snapshot.indicatorState == KhizrIndicatorState.IDLE_READY) 64L else 32L
                    postDelayed(this, delayMs)
                } else {
                    animating = false
                }
            }
        }

        fun updateSnapshot(next: KhizrPresenceSnapshot) {
            val prevState = snapshot.indicatorState
            snapshot = next
            contentDescription = "KHIZR Presence: ${next.indicatorState.shortLabel}"
            if (next.indicatorState == KhizrIndicatorState.PAUSED) {
                stopAnimation()
                invalidate()
            } else if (!animating || prevState != next.indicatorState) {
                startAnimation()
            }
        }

        private fun startAnimation() {
            removeCallbacks(ticker)
            animating = true
            post(ticker)
        }

        fun stopAnimation() {
            animating = false
            removeCallbacks(ticker)
        }

        override fun onDetachedFromWindow() {
            stopAnimation()
            super.onDetachedFromWindow()
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val lp = logoParams ?: return false
            val now = SystemClock.uptimeMillis()
            return when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startRawX = event.rawX
                    startRawY = event.rawY
                    viewStartX = lp.x
                    viewStartY = lp.y
                    gestureTracker.onDown(event.rawX, event.rawY, now)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val outcome = gestureTracker.onMove(event.rawX, event.rawY, now)
                    if (outcome == FloatingGestureOutcome.LONG_PRESS_DRAG_ARMED) {
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    }
                    if (outcome == FloatingGestureOutcome.DRAG_MOVED) {
                        val dx = (event.rawX - startRawX).toInt()
                        val dy = (event.rawY - startRawY).toInt()
                        onMoveBy(viewStartX + dx, viewStartY + dy)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    when (gestureTracker.onUp(now)) {
                        FloatingGestureOutcome.TAP_TOGGLE_PANEL -> {
                            performClick()
                            onTap()
                        }
                        FloatingGestureOutcome.DOUBLE_TAP_TOGGLE_VISIBILITY -> onDoubleTap()
                        FloatingGestureOutcome.LONG_PRESS_DRAG_ARMED -> performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        else -> Unit
                    }
                    true
                }
                else -> false
            }
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val outerR = (minOf(width, height) / 2f) - 4f
            val coreR = outerR * 0.72f
            val p = snapshot.palette
            val accent = indicatorAccent(snapshot.indicatorState, p)

            // Outer ambient halo
            fillPaint.color = withAlpha(accent, if (snapshot.indicatorState == KhizrIndicatorState.PAUSED) 28 else 56)
            canvas.drawCircle(cx, cy, outerR * (0.94f + 0.04f * sin(phase)), fillPaint)

            // Dark/theme backing disc
            fillPaint.color = withAlpha(p.backgroundArgb, 235)
            canvas.drawCircle(cx, cy, coreR, fillPaint)

            // Official KHIZR Crowned K logo rendered inside circular clip via BitmapShader
            val bmp = logoBitmapProvider()
            if (bmp != null && !bmp.isRecycled) {
                if (cachedShaderBitmap !== bmp || logoShader == null) {
                    cachedShaderBitmap = bmp
                    logoShader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                }
                val diameter = coreR * 2f
                val scale = maxOf(diameter / bmp.width, diameter / bmp.height)
                shaderMatrix.reset()
                shaderMatrix.setScale(scale, scale)
                shaderMatrix.postTranslate(cx - (bmp.width * scale) / 2f, cy - (bmp.height * scale) / 2f)
                logoShader?.setLocalMatrix(shaderMatrix)
                logoPaint.shader = logoShader
                logoPaint.alpha = if (snapshot.indicatorState == KhizrIndicatorState.PAUSED) 115 else 255
                canvas.drawCircle(cx, cy, coreR - 2f, logoPaint)
            }

            // State-specific outer ring animation
            ringPaint.strokeCap = Paint.Cap.ROUND
            arcRect.set(cx - outerR + 6f, cy - outerR + 6f, cx + outerR - 6f, cy + outerR - 6f)

            when (snapshot.indicatorState) {
                KhizrIndicatorState.IDLE_READY -> {
                    ringPaint.strokeWidth = 3.5f
                    ringPaint.color = withAlpha(accent, (150 + 50 * sin(phase)).toInt())
                    canvas.drawCircle(cx, cy, coreR + 3f, ringPaint)
                }
                KhizrIndicatorState.LISTENING -> {
                    val wave = (0.35f + snapshot.rmsLevel * 0.65f)
                    ringPaint.strokeWidth = 4.5f
                    ringPaint.color = withAlpha(accent, 235)
                    canvas.drawCircle(cx, cy, coreR + 4f + wave * 8f, ringPaint)
                    ringPaint.strokeWidth = 2.5f
                    ringPaint.color = withAlpha(accent, 140)
                    canvas.drawCircle(cx, cy, coreR + 10f + sin(phase * 1.4f) * 4f, ringPaint)
                }
                KhizrIndicatorState.THINKING -> {
                    val deg = (phase * 60f) % 360f
                    ringPaint.strokeWidth = 5f
                    ringPaint.color = accent
                    canvas.drawArc(arcRect, deg, 100f, false, ringPaint)
                    canvas.drawArc(arcRect, deg + 180f, 100f, false, ringPaint)
                }
                KhizrIndicatorState.ANALYZING_SCREEN -> {
                    val deg = (phase * 85f) % 360f
                    ringPaint.strokeWidth = 5.5f
                    ringPaint.color = accent
                    canvas.drawArc(arcRect, deg, 72f, false, ringPaint)
                    val dotX = cx + (outerR - 6f) * cos(Math.toRadians(deg.toDouble())).toFloat()
                    val dotY = cy + (outerR - 6f) * sin(Math.toRadians(deg.toDouble())).toFloat()
                    fillPaint.color = p.secondaryAccentArgb
                    canvas.drawCircle(dotX, dotY, 6f, fillPaint)
                }
                KhizrIndicatorState.PERFORMING_ACTION -> {
                    val pct = snapshot.taskProgressPercent ?: 35
                    val sweep = (pct / 100f) * 360f
                    ringPaint.strokeWidth = 5.5f
                    ringPaint.color = withAlpha(accent, 75)
                    canvas.drawCircle(cx, cy, outerR - 6f, ringPaint)
                    ringPaint.color = accent
                    canvas.drawArc(arcRect, -90f, sweep.coerceAtLeast(36f), false, ringPaint)
                }
                KhizrIndicatorState.SPEAKING -> {
                    ringPaint.strokeWidth = 4.5f
                    ringPaint.color = accent
                    val pulse = 4f + 5f * ((sin(phase * 1.8f) + 1f) * 0.5f)
                    canvas.drawCircle(cx, cy, coreR + pulse, ringPaint)
                    ringPaint.color = withAlpha(p.secondaryAccentArgb, 185)
                    ringPaint.strokeWidth = 2.5f
                    canvas.drawCircle(cx, cy, coreR + pulse + 6f, ringPaint)
                }
                KhizrIndicatorState.PAUSED -> {
                    ringPaint.strokeWidth = 3.5f
                    ringPaint.color = withAlpha(p.textSecondaryArgb, 160)
                    canvas.drawCircle(cx, cy, coreR + 2f, ringPaint)
                    fillPaint.color = Color.argb(210, 12, 18, 28)
                    canvas.drawCircle(cx + coreR * 0.58f, cy + coreR * 0.58f, 16f, fillPaint)
                    badgeTextPaint.textSize = 18f
                    canvas.drawText("❚❚", cx + coreR * 0.58f, cy + coreR * 0.58f + 6f, badgeTextPaint)
                }
                KhizrIndicatorState.ERROR -> {
                    ringPaint.strokeWidth = 5f
                    ringPaint.color = withAlpha(accent, (170 + 80 * sin(phase * 2f)).toInt())
                    canvas.drawCircle(cx, cy, coreR + 4f, ringPaint)
                    fillPaint.color = accent
                    canvas.drawCircle(cx + coreR * 0.58f, cy + coreR * 0.58f, 16f, fillPaint)
                    badgeTextPaint.textSize = 20f
                    canvas.drawText("!", cx + coreR * 0.58f, cy + coreR * 0.58f + 7f, badgeTextPaint)
                }
            }
        }
    }
}
