package org.smartiscan.compass

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

internal fun wrap(value: Float): Float = ((value % 360f) + 360f) % 360f
internal fun arc(from: Float, to: Float): Float = wrap(to - from + 180f) - 180f
internal fun sector(degrees: Int): Int = ((degrees + 22) / 45) % 8

internal fun coordinate(value: Double, latitude: Boolean): String {
    val hemisphere = if (latitude) {
        if (value < 0) 'S' else 'N'
    } else {
        if (value < 0) 'W' else 'E'
    }
    val seconds = (abs(value) * 3600.0).toInt()
    return (seconds / 3600).toString() + "°" + seconds / 60 % 60 + "'" + seconds % 60 + "″ " + hemisphere
}

/** Filter on the circle. Sensor timestamps and display timestamps have independent origins. */
internal class Heading {
    var degrees = 0f
        private set
    val label: Int get() = degrees.roundToInt() % 360
    private var target = 0f
    private var previousSample = 0L
    private var previousFrame = 0L
    private var origin = 0f
    private var initialized = false

    // Light follows the turning body, reversing at each quarter turn.
    val reflection: Float get() {
        val delta = arc(degrees, origin)
        return .2f * when {
            delta > 90 -> 180 - delta
            delta < -90 -> -180 - delta
            else -> delta
        }
    }

    fun reset() {
        initialized = false
        previousFrame = 0L
    }

    fun sample(azimuth: Float, timestamp: Long): Boolean {
        if (!azimuth.isFinite()) return false
        if (!initialized) {
            target = wrap(azimuth)
            degrees = target
            origin = target
            initialized = true
        } else {
            if (timestamp <= previousSample) return false
            val dt = (timestamp - previousSample) * 1e-9f
            target = wrap(target + arc(target, azimuth) * (1f - exp(-dt / .055f)))
        }
        previousSample = timestamp
        return true
    }

    fun frame(now: Long): Boolean {
        // Keep the frame clock across settling so 120 Hz never inherits a 60 Hz step.
        val dt = if (previousFrame == 0L) 0f else ((now - previousFrame) * 1e-9f).coerceIn(0f, .05f)
        previousFrame = now
        val distance = arc(degrees, target)
        val limit = 300f * dt
        if (distance == 0f || (abs(distance) < .2f && abs(distance) <= limit)) {
            degrees = target
            return false
        }
        val step = distance * (1f - exp(-dt / .075f))
        degrees = wrap(degrees + step.coerceIn(-limit, limit))
        return true
    }
}
