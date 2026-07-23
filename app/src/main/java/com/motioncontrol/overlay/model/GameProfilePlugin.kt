package com.motioncontrol.overlay.model

import kotlinx.serialization.Serializable

@Serializable
data class NormalizedPoint(
    val x: Float,
    val y: Float
)

@Serializable
data class GestureRule(
    val actionType: String, // "SWIPE" or "PATH_SLASH"
    val startPoint: NormalizedPoint,
    val endPoint: NormalizedPoint,
    val durationMs: Long = 80,
    val sensitivityMultiplier: Float = 1.0f,
    val cooldownMs: Long = 200
)

@Serializable
data class GameProfilePlugin(
    val id: String,
    val name: String,
    val version: String = "1.0",
    val packageNames: List<String>,
    val gestures: Map<String, GestureRule> // Key: "JUMP", "DUCK", "LEAN_LEFT", etc.
)
