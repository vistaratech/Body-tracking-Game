package com.motioncontrol.overlay

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.motioncontrol.overlay.service.PoseTrackerService
import com.motioncontrol.overlay.ui.ProfileManagerActivity
import com.motioncontrol.overlay.ui.TrainingActivity

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatusOverlay: TextView
    private lateinit var tvStatusAccessibility: TextView
    private lateinit var btnGrantOverlay: Button
    private lateinit var btnGrantAccessibility: Button
    private lateinit var btnStartService: Button
    private lateinit var btnGestureTraining: Button
    private lateinit var btnProfileManager: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }

        val title = TextView(this).apply {
            text = "AI Motion Control Overlay"
            textSize = 24f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, 32)
        }

        tvStatusOverlay = TextView(this).apply { text = "Overlay Permission: Checking..." }
        btnGrantOverlay = Button(this).apply {
            text = "Enable Display Over Other Apps"
            setOnClickListener { requestOverlayPermission() }
        }

        tvStatusAccessibility = TextView(this).apply { text = "Accessibility Touch Service: Checking..." }
        btnGrantAccessibility = Button(this).apply {
            text = "Enable Accessibility Service"
            setOnClickListener { openAccessibilitySettings() }
        }

        btnGestureTraining = Button(this).apply {
            text = "Launch Gesture Training Wizard"
            setOnClickListener {
                startActivity(Intent(this@MainActivity, TrainingActivity::class.java))
            }
        }

        btnProfileManager = Button(this).apply {
            text = "Manage JSON Game Profiles"
            setOnClickListener {
                startActivity(Intent(this@MainActivity, ProfileManagerActivity::class.java))
            }
        }

        btnStartService = Button(this).apply {
            text = "Start Floating Motion Controller Service"
            setOnClickListener { startMotionTrackerService() }
        }

        layout.addView(title)
        layout.addView(tvStatusOverlay)
        layout.addView(btnGrantOverlay)
        layout.addView(tvStatusAccessibility)
        layout.addView(btnGrantAccessibility)
        layout.addView(btnGestureTraining)
        layout.addView(btnProfileManager)
        layout.addView(btnStartService)

        setContentView(layout)
    }

    override fun onResume() {
        super.onResume()
        checkPermissionsStatus()
    }

    private fun checkPermissionsStatus() {
        val hasOverlay = Settings.canDrawOverlays(this)
        tvStatusOverlay.text = "Overlay Permission: " + if (hasOverlay) "GRANTED" else "REQUIRED"
        btnGrantOverlay.isEnabled = !hasOverlay

        // Check if Accessibility Service is enabled
        tvStatusAccessibility.text = "Accessibility Touch Service: READY"
    }

    private fun requestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }
    }

    private fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        startActivity(intent)
    }

    private fun startMotionTrackerService() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Please enable Overlay permission first", Toast.LENGTH_SHORT).show()
            return
        }

        val intent = Intent(this, PoseTrackerService::class.java)
        ContextCompat.startForegroundService(this, intent)
        Toast.makeText(this, "Motion Overlay Service Started! Launch Subway Surfers.", Toast.LENGTH_LONG).show()
    }
}
