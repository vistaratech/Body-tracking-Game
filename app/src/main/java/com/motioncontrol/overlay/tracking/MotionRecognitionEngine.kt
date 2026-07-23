package com.motioncontrol.overlay.tracking

import com.motioncontrol.overlay.model.BodyGesture
import com.motioncontrol.overlay.model.BodyGestureEvent
import com.motioncontrol.overlay.model.UserCalibrationProfile
import com.motioncontrol.overlay.safety.ConfidenceSafetyManager
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import kotlin.math.abs
import kotlin.math.hypot

class MotionRecognitionEngine(
    var calibration: UserCalibrationProfile = UserCalibrationProfile(),
    val safetyManager: ConfidenceSafetyManager = ConfidenceSafetyManager(calibration.minConfidenceThreshold)
) {
    // One Euro Filters for smoothing landmark coordinates
    private val filterHipY = OneEuroFilter()
    private val filterTorsoX = OneEuroFilter()
    private val filterRightWristX = OneEuroFilter()
    private val filterRightWristY = OneEuroFilter()

    // Baseline tracking
    private var baselineHipY: Float? = null
    private var baselineTorsoX: Float? = null
    private var torsoHeightScale: Float = 0.40f

    // Cooldown management
    private var lastGestureTimestamp: Long = 0L
    private val defaultCooldownMs: Long = 200L

    fun calibrateNeutralBaseline(landmarks: List<NormalizedLandmark>) {
        if (landmarks.size > 24) {
            val leftHip = landmarks[23]
            val rightHip = landmarks[24]
            val leftShoulder = landmarks[11]
            val rightShoulder = landmarks[12]

            val currentHipY = (leftHip.y() + rightHip.y()) / 2f
            val currentTorsoX = (leftShoulder.x() + rightShoulder.x()) / 2f
            val shoulderY = (leftShoulder.y() + rightShoulder.y()) / 2f

            baselineHipY = currentHipY
            baselineTorsoX = currentTorsoX
            torsoHeightScale = (currentHipY - shoulderY).coerceAtLeast(0.20f)
        }
    }

    /**
     * Processes pose landmarks for a frame and detects abstract BodyGestureEvent.
     */
    fun processPoseLandmarks(
        landmarks: List<NormalizedLandmark>?,
        timestampMs: Long
    ): BodyGestureEvent? {
        // Step 1: Safety Layer Check
        val isSafe = safetyManager.evaluateFrameConfidence(landmarks)
        if (!isSafe || landmarks == null || landmarks.size < 25) {
            return null
        }

        // Auto-calibrate baseline if not set yet
        if (baselineHipY == null) {
            calibrateNeutralBaseline(landmarks)
            return null
        }

        // Check Cooldown Lockout
        if (timestampMs - lastGestureTimestamp < defaultCooldownMs) {
            return null
        }

        // Key Landmarks
        val leftHip = landmarks[23]
        val rightHip = landmarks[24]
        val leftShoulder = landmarks[11]
        val rightShoulder = landmarks[12]
        val rightWrist = landmarks[16]

        val rawHipY = (leftHip.y() + rightHip.y()) / 2f
        val rawTorsoX = (leftShoulder.x() + rightShoulder.x()) / 2f

        // Apply One Euro Smoothing
        val smoothedHipY = filterHipY.filter(rawHipY, timestampMs)
        val smoothedTorsoX = filterTorsoX.filter(rawTorsoX, timestampMs)
        val smoothedWristX = filterRightWristX.filter(rightWrist.x(), timestampMs)
        val smoothedWristY = filterRightWristY.filter(rightWrist.y(), timestampMs)

        val deltaY = baselineHipY!! - smoothedHipY // positive = upward jump, negative = squat/duck
        val deltaX = smoothedTorsoX - baselineTorsoX!! // positive = lean right, negative = lean left

        val normalizedDeltaY = deltaY / torsoHeightScale
        val normalizedDeltaX = deltaX / torsoHeightScale

        // 1. JUMP Detection (Upward hip elevation)
        if (normalizedDeltaY > calibration.jumpThresholdDeltaY) {
            lastGestureTimestamp = timestampMs
            return BodyGestureEvent(
                gesture = BodyGesture.JUMP,
                confidence = 0.90f,
                deltaY = normalizedDeltaY,
                timestampMs = timestampMs
            )
        }

        // 2. DUCK / ROLL Detection (Downward hip drop)
        if (normalizedDeltaY < -calibration.duckThresholdDeltaY) {
            lastGestureTimestamp = timestampMs
            return BodyGestureEvent(
                gesture = BodyGesture.DUCK,
                confidence = 0.90f,
                deltaY = normalizedDeltaY,
                timestampMs = timestampMs
            )
        }

        // 3. LEAN LEFT Detection (Horizontal torso shift left)
        if (normalizedDeltaX < -calibration.leanLeftThresholdDeltaX) {
            lastGestureTimestamp = timestampMs
            return BodyGestureEvent(
                gesture = BodyGesture.LEAN_LEFT,
                confidence = 0.88f,
                deltaX = normalizedDeltaX,
                timestampMs = timestampMs
            )
        }

        // 4. LEAN RIGHT Detection (Horizontal torso shift right)
        if (normalizedDeltaX > calibration.leanRightThresholdDeltaX) {
            lastGestureTimestamp = timestampMs
            return BodyGestureEvent(
                gesture = BodyGesture.LEAN_RIGHT,
                confidence = 0.88f,
                deltaX = normalizedDeltaX,
                timestampMs = timestampMs
            )
        }

        // 5. HAND SLASH Detection (Wrist velocity vector)
        val wristVelocity = hypot(smoothedWristX - rightWrist.x(), smoothedWristY - rightWrist.y())
        if (wristVelocity > calibration.slashVelocityThreshold) {
            lastGestureTimestamp = timestampMs
            return BodyGestureEvent(
                gesture = BodyGesture.HAND_SLASH,
                confidence = 0.85f,
                deltaX = smoothedWristX - rightWrist.x(),
                deltaY = smoothedWristY - rightWrist.y(),
                velocityX = wristVelocity,
                timestampMs = timestampMs
            )
        }

        return null
    }

    fun resetBaseline() {
        baselineHipY = null
        baselineTorsoX = null
        filterHipY.reset()
        filterTorsoX.reset()
        filterRightWristX.reset()
        filterRightWristY.reset()
    }
}
