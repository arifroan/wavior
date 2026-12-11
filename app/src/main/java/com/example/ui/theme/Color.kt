package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Flagship Wavior OLED Design Tokens
val WaviorBlack = Color(0xFF000000)            // Pure OLED Canvas Background (#000000)
val WaviorSurfaceBase = Color(0xFF000000)      // Seamless borderless OLED pane base
val WaviorFrostedSurface = Color(0xE60A0C12)   // Deep smoked OLED glass surface
val WaviorElevatedSolid = Color(0xFF0A0C12)    // Solid elevated sheet surface
val WaviorSurfaceHigh = Color(0xFF121520)      // Active pill / chip container
val WaviorHairline = Color(0x14FFFFFF)         // #FFFFFF at 8% alpha (0.5.dp divider)

val WaviorCyan = Color(0xFF38BDF8)             // Primary Waveform Accent (Electric Cyan)
val WaviorIndigo = Color(0xFF818CF8)           // Secondary Accent (Soft Indigo)
val WaviorCyanContainer = Color(0x2638BDF8)    // Translucent cyan highlight
val WaviorIndigoContainer = Color(0x26818CF8)  // Translucent indigo highlight

val WaviorTextPrimary = Color(0xFFF8FAFC)      // Primary Text
val WaviorTextSecondary = Color(0xFF94A3B8)    // Secondary Metadata
val WaviorTextMuted = Color(0xFF475569)        // Muted Captions / Inactive Icons
val WaviorError = Color(0xFFF87171)            // Soft Coral Error

// Light fallback palette for System Default light mode
val WaviorLightBg = Color(0xFFF8FAFC)
val WaviorLightSurface = Color(0xFFFFFFFF)
val WaviorLightElevated = Color(0xFFF1F5F9)
val WaviorLightPrimary = Color(0xFF0284C7)
val WaviorLightSecondary = Color(0xFF4F46E5)
val WaviorLightTextPrimary = Color(0xFF0F172A)
val WaviorLightTextSecondary = Color(0xFF475569)
val WaviorLightHairline = Color(0x140F172A)
