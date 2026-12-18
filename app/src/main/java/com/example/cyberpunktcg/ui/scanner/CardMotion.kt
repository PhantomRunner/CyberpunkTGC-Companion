package com.example.cyberpunktcg.ui.scanner

import kotlin.math.abs

/**
 * Only a visible transition followed by a steady card can produce a new exposure.
 * No timer or OCR result can re-arm this gate on its own. Samples are unsigned Y.
 */
internal class CardMotion {
    private var last: IntArray? = null
    private var accepted: IntArray? = null
    private var candidate: IntArray? = null
    private var since = 0L
    private var changed = false
    private var movingFrames = 0
    private var previousTime = 0L

    fun frame(pixels: IntArray, now: Long): Boolean {
        require(pixels.size == WIDTH * HEIGHT)
        val prev = last
        last = pixels
        if (prev == null || now - previousTime > 800) {
            candidate = null
            movingFrames = 0
        }
        previousTime = now
        val base = accepted
        val moving = prev != null && changedArea(prev, pixels) > 0.13
        if (base != null && !changed) {
            val area = changedArea(base, pixels)
            // Focus hunting reduces contrast while preserving the spatial pattern.
            if (area > 0.39 && samePattern(base, pixels)) {
                movingFrames = 0
                return false
            }
            // Several frames of displacement, or a decisive occlusion, including a hand.
            movingFrames = if (area > 0.39) movingFrames + 1 else 0
            if (area > 0.68 || movingFrames >= 2) changed = true
            if (!changed) return false
        }
        if (moving || !hasDetail(pixels)) {
            candidate = null
            return false
        }
        val anchor = candidate
        if (anchor == null || changedArea(anchor, pixels) > 0.19) {
            candidate = pixels
            since = now
            return false
        }
        if (now - since < 220L) return false
        accepted = pixels
        candidate = null
        changed = false
        movingFrames = 0
        return true
    }

    private fun samePattern(a: IntArray, b: IntArray): Boolean {
        val xMean = a.average()
        val yMean = b.average()
        var xx = 0.0
        var yy = 0.0
        var xy = 0.0
        for (i in a.indices) {
            val x = a[i] - xMean
            val y = b[i] - yMean
            xx += x * x
            yy += y * y
            xy += x * y
        }
        return xy > 0 && xy * xy > 0.64 * xx * yy
    }

    private fun hasDetail(a: IntArray): Boolean {
        var edges = 0
        for (i in WIDTH until a.size) {
            if (abs(a[i] - a[i - WIDTH]) > 25 || (i % WIDTH != 0 && abs(a[i] - a[i - 1]) > 25)) edges++
        }
        return edges > a.size / 12
    }

    private fun changedArea(a: IntArray, b: IntArray): Double {
        val exposure = (a.sum() - b.sum()) / a.size
        var changed = 0
        for (i in a.indices) if (abs(a[i] - b[i] - exposure) > 29) changed++
        return changed.toDouble() / a.size
    }

    companion object {
        const val WIDTH = 24
        const val HEIGHT = 32
    }
}
