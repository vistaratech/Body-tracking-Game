package com.motioncontrol.overlay.tracking

import com.motioncontrol.overlay.model.BodyGesture
import com.motioncontrol.overlay.model.UserCalibrationProfile
import kotlin.math.abs
import kotlin.math.max

enum class TrainingStep {
    NOT_STARTED,
    JUMP_TRAINING,
    DUCK_TRAINING,
    LEAN_LEFT_TRAINING,
    LEAN_RIGHT_TRAINING,
    HAND_SLASH_TRAINING,
    COMPLETED
}

class GestureTrainingManager {

    var currentStep: TrainingStep = TrainingStep.NOT_STARTED
        private set

    var currentRepetition: Int = 0
        private set

    private val requiredReps = 3

    // Sample storage
    private val jumpDeltas = mutableListOf<Float>()
    private val duckDeltas = mutableListOf<Float>()
    private val leanLeftDeltas = mutableListOf<Float>()
    private val leanRightDeltas = mutableListOf<Float>()
    private val slashVelocities = mutableListOf<Float>()

    fun startTraining() {
        currentStep = TrainingStep.JUMP_TRAINING
        currentRepetition = 0
        jumpDeltas.clear()
        duckDeltas.clear()
        leanLeftDeltas.clear()
        leanRightDeltas.clear()
        slashVelocities.clear()
    }

    /**
     * Records a motion delta peak for the current step. Returns true when step is completed.
     */
    fun recordSample(value: Float): Boolean {
        when (currentStep) {
            TrainingStep.JUMP_TRAINING -> jumpDeltas.add(value)
            TrainingStep.DUCK_TRAINING -> duckDeltas.add(value)
            TrainingStep.LEAN_LEFT_TRAINING -> leanLeftDeltas.add(value)
            TrainingStep.LEAN_RIGHT_TRAINING -> leanRightDeltas.add(value)
            TrainingStep.HAND_SLASH_TRAINING -> slashVelocities.add(value)
            else -> return false
        }

        currentRepetition++
        if (currentRepetition >= requiredReps) {
            advanceNextStep()
            return true
        }
        return false
    }

    private fun advanceNextStep() {
        currentRepetition = 0
        currentStep = when (currentStep) {
            TrainingStep.JUMP_TRAINING -> TrainingStep.DUCK_TRAINING
            TrainingStep.DUCK_TRAINING -> TrainingStep.LEAN_LEFT_TRAINING
            TrainingStep.LEAN_LEFT_TRAINING -> TrainingStep.LEAN_RIGHT_TRAINING
            TrainingStep.LEAN_RIGHT_TRAINING -> TrainingStep.HAND_SLASH_TRAINING
            TrainingStep.HAND_SLASH_TRAINING -> TrainingStep.COMPLETED
            else -> TrainingStep.COMPLETED
        }
    }

    fun buildCalibratedProfile(): UserCalibrationProfile {
        val avgJump = if (jumpDeltas.isNotEmpty()) jumpDeltas.average().toFloat() * 0.70f else 0.15f
        val avgDuck = if (duckDeltas.isNotEmpty()) duckDeltas.average().toFloat() * 0.70f else 0.18f
        val avgLeanLeft = if (leanLeftDeltas.isNotEmpty()) abs(leanLeftDeltas.average().toFloat()) * 0.70f else 0.14f
        val avgLeanRight = if (leanRightDeltas.isNotEmpty()) abs(leanRightDeltas.average().toFloat()) * 0.70f else 0.14f
        val avgSlash = if (slashVelocities.isNotEmpty()) slashVelocities.average().toFloat() * 0.70f else 0.40f

        return UserCalibrationProfile(
            jumpThresholdDeltaY = max(0.08f, avgJump),
            duckThresholdDeltaY = max(0.09f, avgDuck),
            leanLeftThresholdDeltaX = max(0.08f, avgLeanLeft),
            leanRightThresholdDeltaX = max(0.08f, avgLeanRight),
            slashVelocityThreshold = max(0.20f, avgSlash),
            calibrationTimestamp = System.currentTimeMillis()
        )
    }
}
