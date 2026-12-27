package com.meowcenzo.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

enum class ThemeMode { DARK, AMOLED, LIGHT }

val DefaultAccent = Color(0xFFDD383F)

/** Text and icons that sit on an accent-coloured fill. The same in every theme. */
val OnAccent = Color(0xFFF7EFE0)

// All colours are state-backed, so every screen recolours when the theme or album art changes.
var Accent: Color by mutableStateOf(DefaultAccent)
var BgTop: Color by mutableStateOf(Color(0xFF141011))
var BgBottom: Color by mutableStateOf(Color(0xFF0B090A))
var SurfaceCard: Color by mutableStateOf(Color(0xFF151112))
var SurfaceElevated: Color by mutableStateOf(Color(0xFF1F191A))
var SurfaceHighlight: Color by mutableStateOf(Color(0xFF2E2426))
var BorderColor: Color by mutableStateOf(Color(0x14FFFFFF))
var TextPrimary: Color by mutableStateOf(Color(0xFFF7EFE0))
var TextSecondary: Color by mutableStateOf(Color(0xFFBDB0A0))
var TextMuted: Color by mutableStateOf(Color(0xFF807479))
var IsLightTheme: Boolean by mutableStateOf(false)

fun applyTheme(mode: ThemeMode) {
    IsLightTheme = mode == ThemeMode.LIGHT
    when (mode) {
        ThemeMode.DARK -> {
            BgTop = Color(0xFF141011); BgBottom = Color(0xFF0B090A)
            SurfaceCard = Color(0xFF151112); SurfaceElevated = Color(0xFF1F191A); SurfaceHighlight = Color(0xFF2E2426)
            BorderColor = Color(0x14FFFFFF)
            TextPrimary = Color(0xFFF7EFE0); TextSecondary = Color(0xFFBDB0A0); TextMuted = Color(0xFF807479)
        }
        ThemeMode.AMOLED -> {
            BgTop = Color(0xFF000000); BgBottom = Color(0xFF000000)
            SurfaceCard = Color(0xFF090707); SurfaceElevated = Color(0xFF130F0F); SurfaceHighlight = Color(0xFF241C1E)
            BorderColor = Color(0x14FFFFFF)
            TextPrimary = Color(0xFFF7EFE0); TextSecondary = Color(0xFFBDB0A0); TextMuted = Color(0xFF807479)
        }
        ThemeMode.LIGHT -> {
            BgTop = Color(0xFFF4EEE2); BgBottom = Color(0xFFFAF6EE)
            SurfaceCard = Color(0xFFFFFDF9); SurfaceElevated = Color(0xFFF0E8DA); SurfaceHighlight = Color(0xFFDDD2C0)
            BorderColor = Color(0x14000000)
            TextPrimary = Color(0xFF1C1517); TextSecondary = Color(0xFF5E5249); TextMuted = Color(0xFF8A7E75)
        }
    }
}