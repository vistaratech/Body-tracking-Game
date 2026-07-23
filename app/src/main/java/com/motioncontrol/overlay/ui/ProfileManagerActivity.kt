package com.motioncontrol.overlay.ui

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.motioncontrol.overlay.profile.GameProfilePluginManager

class ProfileManagerActivity : AppCompatActivity() {

    private lateinit var pluginManager: GameProfilePluginManager
    private lateinit var listViewProfiles: ListView
    private lateinit var btnImportJson: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pluginManager = GameProfilePluginManager(this)

        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
        }

        btnImportJson = Button(this).apply {
            text = "Import JSON Game Profile"
            setOnClickListener {
                Toast.makeText(this@ProfileManagerActivity, "Select a .json profile file to import", Toast.LENGTH_SHORT).show()
            }
        }

        listViewProfiles = ListView(this)

        layout.addView(btnImportJson)
        layout.addView(listViewProfiles)

        setContentView(layout)

        loadProfileList()
    }

    private fun loadProfileList() {
        val profiles = pluginManager.getAllProfiles()
        val displayStrings = profiles.map { "${it.name} (v${it.version})\nPackages: ${it.packageNames.joinToString(", ")}" }

        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, displayStrings)
        listViewProfiles.adapter = adapter
    }
}
