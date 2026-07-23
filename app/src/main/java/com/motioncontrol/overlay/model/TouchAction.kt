package com.motioncontrol.overlay.model

data class TouchAction(
    val actionType: String, // "SWIPE" or "PATH_SLASH"
    val startXRatio: Float,
    val startYRatio: Float,
    val endXRatio: Float,
    val endYRatio: Float,
    val durationMs: Long,
    val pathPoints: List<Pair<Float, Float>> = emptyList()
)
