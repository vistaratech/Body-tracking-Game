package com.motioncontrol.overlay.tracking

import kotlin.math.PI
import kotlin.math.abs

/**
 * One Euro Filter implementation for 1D signal smoothing (filters out jitter without introducing delay).
 */
class OneEuroFilter(
    private var minCutoff: Float = 1.0f,
    private var beta: Float = 0.007f,
    private var dCutoff: Float = 1.0f
) {
    private var xPrev: Float? = null
    private var dxPrev: Float = 0.0f
    private var tPrev: Long? = null

    fun filter(x: Float, timestampMs: Long): Float {
        if (xPrev == null || tPrev == null) {
            xPrev = x
            tPrev = timestampMs
            return x
        }

        val dt = (timestampMs - tPrev!!).toFloat() / 1000.0f
        if (dt <= 0f) return xPrev!!

        val dx = (x - xPrev!!) / dt
        val edx = alpha(dt, dCutoff) * dx + (1.0f - alpha(dt, dCutoff)) * dxPrev
        dxPrev = edx

        val cutoff = minCutoff + beta * abs(edx)
        val filteredX = alpha(dt, cutoff) * x + (1.0f - alpha(dt, cutoff)) * xPrev!!

        xPrev = filteredX
        tPrev = timestampMs

        return filteredX
    }

    private fun alpha(dt: Float, cutoff: Float): Float {
        val tau = 1.0f / (2.0f * PI.toFloat() * cutoff)
        return 1.0f / (1.0f + tau / dt)
    }

    fun reset() {
        xPrev = null
        dxPrev = 0.0f
        tPrev = null
    }
}
