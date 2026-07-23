package com.motioncontrol.overlay.profile

import android.content.Context
import com.motioncontrol.overlay.model.GameProfilePlugin
import kotlinx.serialization.json.Json
import java.io.File

class GameProfilePluginManager(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    private val loadedProfiles = mutableMapOf<String, GameProfilePlugin>()
    private val packageToProfileMap = mutableMapOf<String, GameProfilePlugin>()

    private var activeProfile: GameProfilePlugin? = null

    init {
        loadBundledProfiles()
        loadExternalProfiles()
    }

    private fun loadBundledProfiles() {
        try {
            val assetManager = context.assets
            val files = assetManager.list("profiles") ?: emptyArray()
            for (filename in files) {
                if (filename.endsWith(".json")) {
                    val content = assetManager.open("profiles/$filename").bufferedReader().use { it.readText() }
                    registerProfile(content)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun loadExternalProfiles() {
        val profileDir = File(context.filesDir, "profiles")
        if (profileDir.exists()) {
            profileDir.listFiles()?.forEach { file ->
                if (file.name.endsWith(".json")) {
                    try {
                        val content = file.readText()
                        registerProfile(content)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    fun registerProfile(jsonString: String): GameProfilePlugin? {
        return try {
            val profile = json.decodeFromString<GameProfilePlugin>(jsonString)
            loadedProfiles[profile.id] = profile
            for (pkg in profile.packageNames) {
                packageToProfileMap[pkg.lowercase()] = profile
            }
            if (activeProfile == null) {
                activeProfile = profile
            }
            profile
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun getProfileForPackage(packageName: String): GameProfilePlugin? {
        val found = packageToProfileMap[packageName.lowercase()]
        if (found != null) {
            activeProfile = found
        }
        return found
    }

    fun setActiveProfile(profileId: String) {
        loadedProfiles[profileId]?.let { activeProfile = it }
    }

    fun getActiveProfile(): GameProfilePlugin? = activeProfile ?: loadedProfiles.values.firstOrNull()

    fun getAllProfiles(): List<GameProfilePlugin> = loadedProfiles.values.toList()

    fun saveCustomProfile(profile: GameProfilePlugin): Boolean {
        return try {
            val profileDir = File(context.filesDir, "profiles").apply { if (!exists()) mkdirs() }
            val file = File(profileDir, "${profile.id}.json")
            val content = json.encodeToString(GameProfilePlugin.serializer(), profile)
            file.writeText(content)
            registerProfile(content)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
}
