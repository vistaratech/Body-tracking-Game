package com.motioncontrol.overlay.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.IBinder
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.motioncontrol.overlay.R
import com.motioncontrol.overlay.mapper.GameActionMapper
import com.motioncontrol.overlay.model.UserCalibrationProfile
import com.motioncontrol.overlay.overlay.FloatingOverlayView
import com.motioncontrol.overlay.profile.GameProfilePluginManager
import com.motioncontrol.overlay.tracking.MotionRecognitionEngine
import com.motioncontrol.overlay.tracking.PoseAnalyzer
import java.util.concurrent.Executors

class PoseTrackerService : LifecycleService() {

    companion object {
        private var instance: PoseTrackerService? = null

        fun onForegroundPackageChanged(packageName: String) {
            instance?.let { service ->
                val profile = service.pluginManager.getProfileForPackage(packageName)
                if (profile != null) {
                    service.activeProfileName = profile.name
                }
            }
        }
    }

    private lateinit var pluginManager: GameProfilePluginManager
    private val motionEngine = MotionRecognitionEngine()
    private val actionMapper = GameActionMapper()
    private var floatingOverlayView: FloatingOverlayView? = null
    private var poseAnalyzer: PoseAnalyzer? = null

    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private var activeProfileName = "Subway Surfers"
    private var lastGestureName = ""

    override fun onCreate() {
        super.onCreate()
        instance = this
        pluginManager = GameProfilePluginManager(this)

        loadSavedCalibration()

        startForegroundServiceNotification()

        floatingOverlayView = FloatingOverlayView(this).apply {
            attachToWindow()
        }

        setupCameraX()
    }

    private fun loadSavedCalibration() {
        val prefs: SharedPreferences = getSharedPreferences("motion_calibration", Context.MODE_PRIVATE)
        if (prefs.contains("jumpThresholdDeltaY")) {
            val profile = UserCalibrationProfile(
                jumpThresholdDeltaY = prefs.getFloat("jumpThresholdDeltaY", 0.15f),
                duckThresholdDeltaY = prefs.getFloat("duckThresholdDeltaY", 0.18f),
                leanLeftThresholdDeltaX = prefs.getFloat("leanLeftThresholdDeltaX", 0.14f),
                leanRightThresholdDeltaX = prefs.getFloat("leanRightThresholdDeltaX", 0.14f),
                slashVelocityThreshold = prefs.getFloat("slashVelocityThreshold", 0.40f),
                minConfidenceThreshold = prefs.getFloat("minConfidenceThreshold", 0.70f),
                calibrationTimestamp = prefs.getLong("calibrationTimestamp", System.currentTimeMillis())
            )
            motionEngine.calibration = profile
            motionEngine.safetyManager.updateThreshold(profile.minConfidenceThreshold)
        }
    }

    private fun startForegroundServiceNotification() {
        val channelId = "motion_tracker_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Motion Tracker Service",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Motion Control Engine Active")
            .setContentText("Camera pose tracking overlay running")
            .setSmallIcon(R.mipmap.ic_launcher)
            .build()

        startForeground(1001, notification)
    }

    private fun setupCameraX() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                val imageAnalysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                poseAnalyzer = PoseAnalyzer(this) { poseResult, timestampMs ->
                    floatingOverlayView?.updatePose(poseResult)

                    val landmarks = poseResult.landmarks().firstOrNull()
                    val gestureEvent = motionEngine.processPoseLandmarks(landmarks, timestampMs)
                    val safetyState = motionEngine.safetyManager.getCurrentState()

                    if (gestureEvent != null) {
                        lastGestureName = gestureEvent.gesture.name
                        val activeProfile = pluginManager.getActiveProfile()
                        if (activeProfile != null) {
                            val touchAction = actionMapper.mapGestureToTouchAction(gestureEvent, activeProfile)
                            if (touchAction != null) {
                                GestureAccessibilityService.instance?.dispatchTouchAction(touchAction)
                            }
                        }
                    }

                    floatingOverlayView?.updateStatus(safetyState, activeProfileName, lastGestureName)
                }

                imageAnalysis.setAnalyzer(cameraExecutor, poseAnalyzer!!)

                val cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, cameraSelector, imageAnalysis)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        poseAnalyzer?.close()
        cameraExecutor.shutdown()
        floatingOverlayView?.detachFromWindow()
    }
}
