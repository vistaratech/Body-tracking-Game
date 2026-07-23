package com.motioncontrol.overlay.model

data class BodyGestureEvent(
    val gesture: BodyGesture,
    val confidence: Float,
    val deltaX: Float = 0f,
    val deltaY: Float = 0f,
    val velocityX: Float = 0f,
    val velocityY: Float = 0f,
    val timestampMs: Long = System.currentTimeMillis()
)
