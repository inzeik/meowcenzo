package com.meowcenzo.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

val BgTop = Color(0xFF141011)
val BgBottom = Color(0xFF0B090A)
val SurfaceCard = Color(0xFF151112)
val SurfaceElevated = Color(0xFF1F191A)
val SurfaceHighlight = Color(0xFF2E2426)
val BorderColor = Color(0x14FFFFFF)
val DefaultAccent = Color(0xFFDD383F)

/** State-backed, so every screen recolours when the album art changes. */
var Accent: Color by mutableStateOf(DefaultAccent)
val TextPrimary = Color(0xFFF7EFE0)
val TextSecondary = Color(0xFFBDB0A0)
val TextMuted = Color(0xFF807479)