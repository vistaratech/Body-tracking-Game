package com.motioncontrol.overlay.ui

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.motioncontrol.overlay.tracking.GestureTrainingManager
import com.motioncontrol.overlay.tracking.PoseAnalyzer
import com.motioncontrol.overlay.tracking.TrainingStep
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.hypot

class TrainingActivity : AppCompatActivity() {

    private val trainingManager = GestureTrainingManager()
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private var poseAnalyzer: PoseAnalyzer? = null

    private lateinit var tvInstruction: TextView
    private lateinit var tvRepetition: TextView
    private lateinit var tvLiveData: TextView
    private lateinit var btnRecordSample: Button
    private lateinit var btnFinish: Button
    private lateinit var previewView: PreviewView

    // Baseline tracking for training
    private var baselineHipY: Float? = null
    private var baselineTorsoX: Float? = null
    private var torsoHeightScale: Float = 0.30f
    private var isBaselineSet = false

    // Peak tracking per gesture sample
    private var currentPeakValue: Float = 0f
    private var isRecording = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
            setBackgroundColor(Color.parseColor("#1A1A2E"))
        }

        // Camera preview
        previewView = PreviewView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 480
            ).apply { gravity = Gravity.CENTER_HORIZONTAL }
        }

        tvInstruction = TextView(this).apply {
            textSize = 22f
            setTextColor(Color.WHITE)
            textAlignment = android.view.View.TEXT_ALIGNMENT_CENTER
            text = "Gesture Training Wizard"
            setPadding(0, 24, 0, 8)
        }

        tvRepetition = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.parseColor("#BBBBBB"))
            textAlignment = android.view.View.TEXT_ALIGNMENT_CENTER
            text = "Stand in front of the camera for 3 seconds to calibrate baseline..."
            setPadding(0, 0, 0, 16)
        }

        tvLiveData = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.CYAN)
            textAlignment = android.view.View.TEXT_ALIGNMENT_CENTER
            text = "Waiting for pose detection..."
            setPadding(0, 0, 0, 24)
        }

        btnRecordSample = Button(this).apply {
            text = "▶ Record Gesture Now"
            isEnabled = false
            setBackgroundColor(Color.parseColor("#6200EE"))
            setTextColor(Color.WHITE)
            setOnClickListener { startRecordingSample() }
        }

        btnFinish = Button(this).apply {
            text = "💾 Save Calibration Profile"
            isEnabled = false
            setBackgroundColor(Color.parseColor("#03DAC5"))
            setTextColor(Color.BLACK)
            setOnClickListener { finishTraining() }
        }

        rootLayout.addView(previewView)
        rootLayout.addView(tvInstruction)
        rootLayout.addView(tvRepetition)
        rootLayout.addView(tvLiveData)
        rootLayout.addView(btnRecordSample)
        rootLayout.addView(btnFinish)

        setContentView(rootLayout)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 100)
        }

        trainingManager.startTraining()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            Toast.makeText(this, "Camera permission required for gesture training", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()

                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

                val imageAnalysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                poseAnalyzer = PoseAnalyzer(this) { result, timestampMs ->
                    val landmarks = result.landmarks().firstOrNull()
                    if (landmarks != null && landmarks.size > 24) {
                        processPoseForTraining(landmarks, timestampMs)
                    }
                }
                imageAnalysis.setAnalyzer(cameraExecutor, poseAnalyzer!!)

                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, preview, imageAnalysis)
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(this, "Camera failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private var baselineFrameCount = 0
    private var baselineHipYSum = 0f
    private var baselineTorsoXSum = 0f
    private var baselineHeightSum = 0f

    private fun processPoseForTraining(landmarks: List<NormalizedLandmark>, timestampMs: Long) {
        val leftHip = landmarks[23]
        val rightHip = landmarks[24]
        val leftShoulder = landmarks[11]
        val rightShoulder = landmarks[12]
        val rightWrist = landmarks[16]

        val hipY = (leftHip.y() + rightHip.y()) / 2f
        val torsoX = (leftShoulder.x() + rightShoulder.x()) / 2f
        val shoulderY = (leftShoulder.y() + rightShoulder.y()) / 2f
        val height = (hipY - shoulderY).coerceAtLeast(0.15f)

        // Auto-calibrate baseline (first 30 frames ~ 1 second)
        if (!isBaselineSet) {
            baselineFrameCount++
            baselineHipYSum += hipY
            baselineTorsoXSum += torsoX
            baselineHeightSum += height

            if (baselineFrameCount >= 30) {
                baselineHipY = baselineHipYSum / baselineFrameCount
                baselineTorsoX = baselineTorsoXSum / baselineFrameCount
                torsoHeightScale = baselineHeightSum / baselineFrameCount
                isBaselineSet = true

                runOnUiThread {
                    tvRepetition.text = "Baseline calibrated! Tap 'Record' and perform the gesture."
                    btnRecordSample.isEnabled = true
                    updateUI()
                }
            } else {
                runOnUiThread {
                    tvRepetition.text = "Calibrating baseline... Stand still (${baselineFrameCount}/30)"
                }
            }
            return
        }

        val deltaY = (baselineHipY!! - hipY) / torsoHeightScale  // positive = jump up
        val deltaX = (torsoX - baselineTorsoX!!) / torsoHeightScale  // positive = lean right

        // Live data display
        runOnUiThread {
            tvLiveData.text = "ΔY: ${"%.3f".format(deltaY)}  |  ΔX: ${"%.3f".format(deltaX)}"
        }

        // If recording, track peak values
        if (isRecording) {
            when (trainingManager.currentStep) {
                TrainingStep.JUMP_TRAINING -> {
                    if (deltaY > currentPeakValue) currentPeakValue = deltaY
                    if (currentPeakValue > 0.08f && deltaY < currentPeakValue * 0.5f) {
                        // User jumped and came back down - sample captured
                        commitSample(currentPeakValue)
                    }
                }
                TrainingStep.DUCK_TRAINING -> {
                    val absDelta = abs(deltaY)
                    if (deltaY < 0 && absDelta > currentPeakValue) currentPeakValue = absDelta
                    if (currentPeakValue > 0.08f && absDelta < currentPeakValue * 0.5f) {
                        commitSample(currentPeakValue)
                    }
                }
                TrainingStep.LEAN_LEFT_TRAINING -> {
                    val absDelta = abs(deltaX)
                    if (deltaX < 0 && absDelta > currentPeakValue) currentPeakValue = absDelta
                    if (currentPeakValue > 0.06f && absDelta < currentPeakValue * 0.5f) {
                        commitSample(currentPeakValue)
                    }
                }
                TrainingStep.LEAN_RIGHT_TRAINING -> {
                    if (deltaX > currentPeakValue) currentPeakValue = deltaX
                    if (currentPeakValue > 0.06f && deltaX < currentPeakValue * 0.5f) {
                        commitSample(currentPeakValue)
                    }
                }
                TrainingStep.HAND_SLASH_TRAINING -> {
                    val wristSpeed = hypot(rightWrist.x() - torsoX, rightWrist.y() - hipY)
                    if (wristSpeed > currentPeakValue) currentPeakValue = wristSpeed
                    if (currentPeakValue > 0.15f && wristSpeed < currentPeakValue * 0.4f) {
                        commitSample(currentPeakValue)
                    }
                }
                else -> {}
            }
        }
    }

    private fun startRecordingSample() {
        isRecording = true
        currentPeakValue = 0f
        btnRecordSample.isEnabled = false
        btnRecordSample.text = "⏺ Recording... Perform the gesture!"

        // Auto-timeout after 5 seconds if no gesture detected
        btnRecordSample.postDelayed({
            if (isRecording) {
                isRecording = false
                btnRecordSample.isEnabled = true
                btnRecordSample.text = "▶ Record Gesture Now"
                Toast.makeText(this, "No gesture detected. Try again.", Toast.LENGTH_SHORT).show()
            }
        }, 5000)
    }

    private fun commitSample(peakValue: Float) {
        isRecording = false
        runOnUiThread {
            val stepCompleted = trainingManager.recordSample(peakValue)
            if (stepCompleted) {
                Toast.makeText(this, "✅ Step Completed! Peak: ${"%.3f".format(peakValue)}", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "✓ Sample recorded: ${"%.3f".format(peakValue)}", Toast.LENGTH_SHORT).show()
            }
            btnRecordSample.isEnabled = true
            btnRecordSample.text = "▶ Record Gesture Now"
            updateUI()
        }
    }

    private fun updateUI() {
        when (trainingManager.currentStep) {
            TrainingStep.JUMP_TRAINING -> {
                tvInstruction.text = "🦘 Perform a JUMP"
                tvRepetition.text = "Repetition ${trainingManager.currentRepetition + 1} of 3"
            }
            TrainingStep.DUCK_TRAINING -> {
                tvInstruction.text = "🦆 Perform a DUCK / SQUAT"
                tvRepetition.text = "Repetition ${trainingManager.currentRepetition + 1} of 3"
            }
            TrainingStep.LEAN_LEFT_TRAINING -> {
                tvInstruction.text = "⬅️ LEAN LEFT"
                tvRepetition.text = "Repetition ${trainingManager.currentRepetition + 1} of 3"
            }
            TrainingStep.LEAN_RIGHT_TRAINING -> {
                tvInstruction.text = "➡️ LEAN RIGHT"
                tvRepetition.text = "Repetition ${trainingManager.currentRepetition + 1} of 3"
            }
            TrainingStep.HAND_SLASH_TRAINING -> {
                tvInstruction.text = "🗡️ HAND SLASH (Fruit Ninja)"
                tvRepetition.text = "Repetition ${trainingManager.currentRepetition + 1} of 3"
            }
            TrainingStep.COMPLETED -> {
                tvInstruction.text = "🎉 Training Complete!"
                tvRepetition.text = "Personalized gesture thresholds calibrated."
                btnRecordSample.isEnabled = false
                btnFinish.isEnabled = true
            }
            else -> {}
        }
    }

    private fun finishTraining() {
        val profile = trainingManager.buildCalibratedProfile()

        // Save calibration to SharedPreferences
        val prefs: SharedPreferences = getSharedPreferences("motion_calibration", Context.MODE_PRIVATE)
        prefs.edit()
            .putFloat("jumpThresholdDeltaY", profile.jumpThresholdDeltaY)
            .putFloat("duckThresholdDeltaY", profile.duckThresholdDeltaY)
            .putFloat("leanLeftThresholdDeltaX", profile.leanLeftThresholdDeltaX)
            .putFloat("leanRightThresholdDeltaX", profile.leanRightThresholdDeltaX)
            .putFloat("slashVelocityThreshold", profile.slashVelocityThreshold)
            .putFloat("minConfidenceThreshold", profile.minConfidenceThreshold)
            .putLong("calibrationTimestamp", profile.calibrationTimestamp)
            .apply()

        Toast.makeText(this, "✅ Calibration Saved Successfully!", Toast.LENGTH_LONG).show()
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        poseAnalyzer?.close()
        cameraExecutor.shutdown()
    }
}
