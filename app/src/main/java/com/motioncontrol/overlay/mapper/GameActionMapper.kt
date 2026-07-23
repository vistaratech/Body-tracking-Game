package com.motioncontrol.overlay.mapper

import com.motioncontrol.overlay.model.BodyGestureEvent
import com.motioncontrol.overlay.model.GameProfilePlugin
import com.motioncontrol.overlay.model.TouchAction

class GameActionMapper {

    /**
     * Translates an abstract BodyGestureEvent into a TouchAction based on the active JSON Game Profile.
     */
    fun mapGestureToTouchAction(
        event: BodyGestureEvent,
        profile: GameProfilePlugin
    ): TouchAction? {
        val gestureKey = event.gesture.name
        val rule = profile.gestures[gestureKey] ?: return null

        return when (rule.actionType) {
            "SWIPE" -> {
                TouchAction(
                    actionType = "SWIPE",
                    startXRatio = rule.startPoint.x,
                    startYRatio = rule.startPoint.y,
                    endXRatio = rule.endPoint.x,
                    endYRatio = rule.endPoint.y,
                    durationMs = rule.durationMs
                )
            }
            "PATH_SLASH" -> {
                // Dynamically calculate slash path based on wrist delta vectors
                val startX = rule.startPoint.x
                val startY = rule.startPoint.y
                val endX = (startX + event.deltaX * 2.0f).coerceIn(0.1f, 0.9f)
                val endY = (startY + event.deltaY * 2.0f).coerceIn(0.1f, 0.9f)

                TouchAction(
                    actionType = "PATH_SLASH",
                    startXRatio = startX,
                    startYRatio = startY,
                    endXRatio = endX,
                    endYRatio = endY,
                    durationMs = rule.durationMs,
                    pathPoints = listOf(
                        Pair(startX, startY),
                        Pair((startX + endX) / 2f, (startY + endY) / 2f),
                        Pair(endX, endY)
                    )
                )
            }
            else -> null
        }
    }
}
