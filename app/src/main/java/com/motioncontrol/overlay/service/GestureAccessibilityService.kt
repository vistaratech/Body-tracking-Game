package com.motioncontrol.overlay.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.util.DisplayMetrics
import android.view.accessibility.AccessibilityEvent
import com.motioncontrol.overlay.model.TouchAction

class GestureAccessibilityService : AccessibilityService() {

    companion object {
        var instance: GestureAccessibilityService? = null
            private set

        var activeForegroundPackage: String = ""
            private set
    }

    private var screenWidth = 1080
    private var screenHeight = 2400

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        val metrics: DisplayMetrics = resources.displayMetrics
        screenWidth = metrics.widthPixels
        screenHeight = metrics.heightPixels
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString() ?: ""
            if (pkg.isNotEmpty() && pkg != activeForegroundPackage) {
                activeForegroundPackage = pkg
                // Notify overlay tracker service of package change for auto-profile detection
                PoseTrackerService.onForegroundPackageChanged(pkg)
            }
        }
    }

    override fun onInterrupt() {
        // Service interrupted
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
    }

    /**
     * Executes a TouchAction gesture onto the screen using AccessibilityService dispatchGesture().
     */
    fun dispatchTouchAction(action: TouchAction) {
        val startX = action.startXRatio * screenWidth
        val startY = action.startYRatio * screenHeight
        val endX = action.endXRatio * screenWidth
        val endY = action.endYRatio * screenHeight

        val path = Path()
        if (action.actionType == "PATH_SLASH" && action.pathPoints.isNotEmpty()) {
            path.moveTo(action.pathPoints[0].first * screenWidth, action.pathPoints[0].second * screenHeight)
            for (i in 1 until action.pathPoints.size) {
                path.lineTo(action.pathPoints[i].first * screenWidth, action.pathPoints[i].second * screenHeight)
            }
        } else {
            path.moveTo(startX, startY)
            path.lineTo(endX, endY)
        }

        val stroke = GestureDescription.StrokeDescription(path, 0, action.durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()

        dispatchGesture(gesture, null, null)
    }
}
