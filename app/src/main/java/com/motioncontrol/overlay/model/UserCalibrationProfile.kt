package com.motioncontrol.overlay.model

import kotlinx.serialization.Serializable

@Serializable
data class UserCalibrationProfile(
    val jumpThresholdDeltaY: Float = 0.15f,
    val duckThresholdDeltaY: Float = 0.18f,
    val leanLeftThresholdDeltaX: Float = 0.14f,
    val leanRightThresholdDeltaX: Float = 0.14f,
    val slashVelocityThreshold: Float = 0.40f,
    val minConfidenceThreshold: Float = 0.70f,
    val calibrationTimestamp: Long = System.currentTimeMillis()
)
