package com.example.live

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * Optional floating visual pointer & annotation overlay rendered via SYSTEM_ALERT_WINDOW.
 * Strictly FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCHABLE so it NEVER blocks underlying app touches.
 * Only shown when the user explicitly grants "Display over other apps" and has overlay enabled.
 */
object KhizrFloatingOverlayController {

    private var windowManager: WindowManager? = null
    private var overlayView: AnnotationOverlayView? = null

    fun canDrawOverlays(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
    }

    fun openOverlayPermissionSettings(context: Context): Result<Unit> = runCatching {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun showOrUpdate(
        context: Context,
        annotations: List<VisualAnnotation>,
        cursor: LiveCursorState,
        visible: Boolean
    ) {
        if (!visible || !canDrawOverlays(context) || (annotations.isEmpty() && !cursor.visible)) {
            hide()
            return
        }
        val appCtx = context.applicationContext
        val wm = windowManager ?: (appCtx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return).also {
            windowManager = it
        }
        val existing = overlayView
        if (existing != null) {
            existing.update(annotations, cursor)
            return
        }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        val view = AnnotationOverlayView(appCtx).apply {
            update(annotations, cursor)
        }
        runCatching {
            wm.addView(view, params)
            overlayView = view
        }
    }

    fun hide() {
        val view = overlayView ?: return
        runCatching { windowManager?.removeView(view) }
        overlayView = null
    }

    private class AnnotationOverlayView(context: Context) : View(context) {
        private var annotations: List<VisualAnnotation> = emptyList()
        private var cursor: LiveCursorState = LiveCursorState()

        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 32f
            isFakeBoldText = true
        }

        fun update(nextAnnotations: List<VisualAnnotation>, nextCursor: LiveCursorState) {
            annotations = nextAnnotations
            cursor = nextCursor
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat().coerceAtLeast(1f)
            val h = height.toFloat().coerceAtLeast(1f)

            for (ann in annotations) {
                val color = when (ann.type) {
                    VisualAnnotationType.ERROR_HIGHLIGHT -> Color.parseColor("#FF4D5E")
                    VisualAnnotationType.ARROW -> Color.parseColor("#FFD166")
                    VisualAnnotationType.STEP_BADGE -> Color.parseColor("#25E2A4")
                    else -> Color.parseColor("#00E5FF")
                }
                strokePaint.color = color
                fillPaint.color = color
                val rect: RectF = ann.bounds.toRectF(w, h)

                when (ann.type) {
                    VisualAnnotationType.CIRCLE -> {
                        canvas.drawOval(rect, strokePaint)
                    }
                    VisualAnnotationType.POINTER -> {
                        val cx = ann.targetX * w
                        val cy = ann.targetY * h
                        canvas.drawCircle(cx, cy, 24f, strokePaint)
                        canvas.drawCircle(cx, cy, 9f, fillPaint)
                    }
                    VisualAnnotationType.ARROW -> {
                        val cx = ann.targetX * w
                        val cy = ann.targetY * h
                        canvas.drawLine(cx, (cy - 90f).coerceAtLeast(24f), cx, cy - 12f, strokePaint)
                        canvas.drawCircle(cx, cy, 10f, fillPaint)
                    }
                    VisualAnnotationType.ERROR_HIGHLIGHT,
                    VisualAnnotationType.TEXT_LABEL -> {
                        canvas.drawRoundRect(rect, 18f, 18f, strokePaint)
                    }
                    VisualAnnotationType.STEP_BADGE -> {
                        val cx = rect.left.coerceIn(28f, w - 28f)
                        val cy = rect.top.coerceIn(28f, h - 28f)
                        canvas.drawCircle(cx, cy, 26f, fillPaint)
                        val badge = ann.stepNumber?.toString() ?: "•"
                        textPaint.color = Color.BLACK
                        canvas.drawText(badge, cx - 9f, cy + 11f, textPaint)
                        textPaint.color = Color.WHITE
                    }
                }

                if (ann.label.isNotBlank()) {
                    val labelX = rect.left.coerceIn(20f, (w - 320f).coerceAtLeast(20f))
                    val labelY = (rect.top - 16f).coerceIn(48f, h - 24f)
                    val textW = textPaint.measureText(ann.label.take(36))
                    fillPaint.color = Color.argb(215, 10, 18, 32)
                    canvas.drawRoundRect(labelX - 10f, labelY - 34f, labelX + textW + 14f, labelY + 10f, 12f, 12f, fillPaint)
                    canvas.drawText(ann.label.take(36), labelX, labelY, textPaint)
                }
            }

            if (cursor.visible) {
                val cx = cursor.normX * w
                val cy = cursor.normY * h
                strokePaint.color = if (cursor.isPendingConfirmation) Color.parseColor("#FFD166") else Color.parseColor("#00E5FF")
                fillPaint.color = strokePaint.color
                canvas.drawCircle(cx, cy, 30f, strokePaint)
                canvas.drawCircle(cx, cy, 10f, fillPaint)
            }
        }
    }
}
