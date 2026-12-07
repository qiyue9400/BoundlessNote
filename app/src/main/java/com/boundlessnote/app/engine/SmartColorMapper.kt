package com.boundlessnote.app.engine

import com.boundlessnote.app.model.BrushType
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure ARGB smart dark-mode ink mapper.
 * Maps dark ink onto legible soft light tones when viewing on dark paper without
 * mutating the stored ARGB color, so white-paper PDF/PNG exports retain original colors.
 */
object SmartColorMapper {

    fun mapStrokeColorForDisplay(
        argb: Int,
        isDarkPaper: Boolean,
        enabled: Boolean,
        brushType: BrushType
    ): Int {
        if (!isDarkPaper || !enabled) return argb
        if (brushType == BrushType.LASER) return argb

        val a = (argb ushr 24) and 0xFF
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f

        val (h, s, l) = rgbToHsl(r, g, b)

        return if (brushType == BrushType.HIGHLIGHTER) {
            // Soften neon highlighters so light text remains crisp on dark backgrounds
            val newL = l.coerceIn(0.34f, 0.50f)
            val newS = (s * 0.85f).coerceIn(0f, 1f)
            hslToArgb(a, h, newS, newL)
        } else {
            val newL = when {
                // Dark neutrals (black / charcoal / dark gray) -> soft warm white
                s < 0.14f && l < 0.35f -> (0.91f - l * 0.45f).coerceIn(0.75f, 0.93f)
                // Medium neutrals
                s < 0.14f && l < 0.60f -> (0.78f - (l - 0.35f) * 0.3f).coerceIn(0.65f, 0.82f)
                // Colored dark inks -> lift lightness for clean contrast on dark canvas
                l < 0.52f -> (0.62f + (0.52f - l) * 0.28f).coerceIn(0.60f, 0.78f)
                else -> l
            }
            val newS = if (s >= 0.14f) (s * 0.92f).coerceIn(0f, 1f) else s
            hslToArgb(a, h, newS, newL)
        }
    }

    fun mapTextColorForDisplay(argb: Int, isDarkPaper: Boolean, enabled: Boolean): Int {
        return mapStrokeColorForDisplay(argb, isDarkPaper, enabled, BrushType.FOUNTAIN_PEN)
    }

    internal fun rgbToHsl(r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val l = (maxC + minC) * 0.5f

        if (delta < 1e-6f) {
            return Triple(0f, 0f, l)
        }

        val s = delta / (1f - abs(2f * l - 1f)).coerceAtLeast(1e-6f)
        val rawH = when (maxC) {
            r -> ((g - b) / delta) % 6f
            g -> (b - r) / delta + 2f
            else -> (r - g) / delta + 4f
        }
        val h = ((rawH * 60f) + 360f) % 360f
        return Triple(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    internal fun hslToArgb(alpha: Int, h: Float, s: Float, l: Float): Int {
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - c * 0.5f

        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }

        val r = ((r1 + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (alpha shl 24) or (r shl 16) or (g shl 8) or b
    }
}
