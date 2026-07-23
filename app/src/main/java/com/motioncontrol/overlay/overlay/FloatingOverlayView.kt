package com.motioncontrol.overlay.overlay

import android.content.Context
import android.graphics.*
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import com.motioncontrol.overlay.R
import com.motioncontrol.overlay.model.TrackingQualityState
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult

class FloatingOverlayView(context: Context) : FrameLayout(context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val layoutParams = WindowManager.LayoutParams(
        360, 480,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = 50
        y = 150
    }

    private val statusTextView = TextView(context)
    private val skeletonCanvasView = SkeletonCanvasView(context)

    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f

    init {
        setBackgroundColor(Color.parseColor("#CC121212"))
        
        statusTextView.setTextColor(Color.GREEN)
        statusTextView.textSize = 12f
        statusTextView.text = "Tracking Active"
        statusTextView.setPadding(12, 12, 12, 12)
        statusTextView.gravity = Gravity.CENTER

        addView(skeletonCanvasView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(statusTextView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))

        setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    layoutParams.x = initialX + (event.rawX - initialTouchX).toInt()
                    layoutParams.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(this, layoutParams)
                    true
                }
                else -> false
            }
        }
    }

    fun attachToWindow() {
        if (parent == null) {
            windowManager.addView(this, layoutParams)
        }
    }

    fun detachFromWindow() {
        if (parent != null) {
            windowManager.removeView(this)
        }
    }

    fun updatePose(result: PoseLandmarkerResult?) {
        skeletonCanvasView.setPoseResult(result)
    }

    fun updateStatus(state: TrackingQualityState, activeGameName: String, lastGesture: String = "") {
        post {
            when (state) {
                TrackingQualityState.OPTIMAL -> {
                    statusTextView.setTextColor(Color.GREEN)
                    statusTextView.text = "$activeGameName\n" + if (lastGesture.isNotEmpty()) "[$lastGesture]" else "Ready"
                }
                TrackingQualityState.LOW_CONFIDENCE -> {
                    statusTextView.setTextColor(Color.YELLOW)
                    statusTextView.text = "$activeGameName\nLow Tracking Quality"
                }
                TrackingQualityState.OUT_OF_FRAME -> {
                    statusTextView.setTextColor(Color.RED)
                    statusTextView.text = "$activeGameName\nStep into Frame"
                }
                TrackingQualityState.PAUSED -> {
                    statusTextView.setTextColor(Color.GRAY)
                    statusTextView.text = "$activeGameName\nPaused"
                }
            }
        }
    }

    private class SkeletonCanvasView(context: Context) : View(context) {
        private var poseResult: PoseLandmarkerResult? = null
        private val paintNode = Paint().apply {
            color = Color.CYAN
            strokeWidth = 10f
            style = Paint.Style.FILL
        }
        private val paintBone = Paint().apply {
            color = Color.GREEN
            strokeWidth = 6f
        }

        fun setPoseResult(result: PoseLandmarkerResult?) {
            poseResult = result
            postInvalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val result = poseResult ?: return
            val landmarks = result.landmarks().firstOrNull() ?: return

            val w = width.toFloat()
            val h = height.toFloat()

            // Draw skeleton nodes
            for (lm in landmarks) {
                val cx = lm.x() * w
                val cy = lm.y() * h
                canvas.drawCircle(cx, cy, 6f, paintNode)
            }

            // Draw key skeleton connections (Torso)
            val connections = listOf(
                Pair(11, 12), Pair(11, 23), Pair(12, 24), Pair(23, 24), // Torso box
                Pair(11, 13), Pair(13, 15), // Left arm
                Pair(12, 14), Pair(14, 16)  // Right arm
            )

            for ((start, end) in connections) {
                if (start < landmarks.size && end < landmarks.size) {
                    val p1 = landmarks[start]
                    val p2 = landmarks[end]
                    canvas.drawLine(p1.x() * w, p1.y() * h, p2.x() * w, p2.y() * h, paintBone)
                }
            }
        }
    }
}
