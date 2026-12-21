package com.meowcenzo.ui.theme

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color

/** Picks the most vivid hue in the cover and tones it so cream text stays readable. */
fun accentFrom(art: Bitmap?): Color {
    if (art == null) return DefaultAccent
    val small = Bitmap.createScaledBitmap(art, 32, 32, true)
    val weight = FloatArray(24)
    val hue = FloatArray(24)
    val sat = FloatArray(24)
    val hsv = FloatArray(3)
    for (x in 0 until 32) for (y in 0 until 32) {
        AndroidColor.colorToHSV(small.getPixel(x, y), hsv)
        if (hsv[1] < 0.25f || hsv[2] < 0.2f) continue
        val bin = (hsv[0] / 15f).toInt().coerceIn(0, 23)
        val w = hsv[1] * hsv[2]
        weight[bin] += w
        hue[bin] += hsv[0] * w
        sat[bin] += hsv[1] * w
    }
    val best = weight.indices.maxByOrNull { weight[it] } ?: return DefaultAccent
    if (weight[best] < 4f) return DefaultAccent // grey or black covers
    val h = hue[best] / weight[best]
    // Yellows and greens look brighter, so darken them more.
    val value = if (h in 40f..200f) 0.60f else 0.82f
    return Color(AndroidColor.HSVToColor(floatArrayOf(h, (sat[best] / weight[best]).coerceIn(0.5f, 0.8f), value)))
}