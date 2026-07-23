package com.motioncontrol.overlay.safety

import com.motioncontrol.overlay.model.TrackingQualityState
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark

class ConfidenceSafetyManager(
    private var minConfidenceThreshold: Float = 0.70f,
    private val requiredConsecutiveFrames: Int = 5
) {
    private var currentState: TrackingQualityState = TrackingQualityState.PAUSED
    private var consecutiveLowFrames = 0
    private var consecutiveOptimalFrames = 0

    fun updateThreshold(newThreshold: Float) {
        minConfidenceThreshold = newThreshold
    }

    fun getCurrentState(): TrackingQualityState = currentState

    /**
     * Evaluates landmark visibility and confidence for a detected pose frame.
     * Returns true if tracking is safe for gesture dispatch.
     */
    fun evaluateFrameConfidence(landmarks: List<NormalizedLandmark>?): Boolean {
        if (landmarks == null || landmarks.isEmpty()) {
            handleLowQuality(TrackingQualityState.OUT_OF_FRAME)
            return false
        }

        // Calculate average visibility/presence score across critical core body landmarks
        // Key landmarks: Nose (0), Shoulders (11, 12), Hips (23, 24)
        val keyIndices = listOf(0, 11, 12, 23, 24)
        var totalScore = 0f
        var counted = 0

        for (idx in keyIndices) {
            if (idx < landmarks.size) {
                val lm = landmarks[idx]
                val visibility = if (lm.visibility().isPresent) lm.visibility().get() else 1.0f
                val presence = if (lm.presence().isPresent) lm.presence().get() else 1.0f
                totalScore += (visibility * presence)
                counted++
            }
        }

        val frameConfidence = if (counted > 0) totalScore / counted else 0f

        return if (frameConfidence >= minConfidenceThreshold) {
            consecutiveLowFrames = 0
            consecutiveOptimalFrames++
            if (consecutiveOptimalFrames >= requiredConsecutiveFrames || currentState != TrackingQualityState.LOW_CONFIDENCE) {
                currentState = TrackingQualityState.OPTIMAL
            }
            true
        } else {
            handleLowQuality(TrackingQualityState.LOW_CONFIDENCE)
            false
        }
    }

    private fun handleLowQuality(newState: TrackingQualityState) {
        consecutiveOptimalFrames = 0
        consecutiveLowFrames++
        if (consecutiveLowFrames >= requiredConsecutiveFrames || currentState == TrackingQualityState.PAUSED) {
            currentState = newState
        }
    }
}
