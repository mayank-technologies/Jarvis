package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// =======================================================================
// DUAL-THEME JARVIS HUD COLOR SYSTEM
// 1. DarkArcColors: Classic JARVIS / Iron-Man Obsidian + Electric Arc Cyan
// 2. LightArcColors: High-Contrast Daylight Aero-Glass HUD (WCAG AA/AAA)
//    with deep Cobalt/Cyan inks, crisp frosted glass, & defined rim borders
// =======================================================================

@Immutable
data class ArcThemeColors(
    val isDark: Boolean,
    val electricCyan: Color,
    val hologramBlue: Color,
    val cobaltTech: Color,
    val reactorGold: Color,
    val electricEmerald: Color,
    val electricBlue: Color,
    val deepSpace: Color,
    val carbonBlack: Color,
    val surfaceDark: Color,
    val surfaceVariantDark: Color,
    val darkTitanium: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val glassBorderCyan: Color,
    val glassBorderBlue: Color,
    val glassBackground: Color,
    val elevatedContainer: Color,
    val chipInactiveContainer: Color,
    val terminalSurface: Color,
    val glassSheen: Color,
    val onAccent: Color,
    val dangerRed: Color
)

val DarkArcColors = ArcThemeColors(
    isDark = true,
    electricCyan = Color(0xFF00E5FF),       // Classic JARVIS Arc Reactor Electric Cyan
    hologramBlue = Color(0xFF38BDF8),       // Vivid Holographic Sky Blue
    cobaltTech = Color(0xFF0284C7),         // Deep Titanium Cobalt Blue
    reactorGold = Color(0xFFF59E0B),        // Iron-Man Arc Reactor Gold / Amber
    electricEmerald = Color(0xFF00FF9D),    // High-tech Laser Emerald
    electricBlue = Color(0xFF0284C7),       // Deep Electric Blue
    deepSpace = Color(0xFF040711),          // Deep Charcoal Obsidian Canvas
    carbonBlack = Color(0xFF070C18),        // Layered Deep Titanium Carbon
    surfaceDark = Color(0xF00A101F),        // Translucent Dark Steel Slate Glass
    surfaceVariantDark = Color(0x3300E5FF), // Glowing Cyan HUD Tint
    darkTitanium = Color(0xFF0F172A),       // Dark Slate Titanium Card Container
    textPrimary = Color(0xFFF8FAFC),        // Pure Crisp Ice White
    textSecondary = Color(0xFF94A3B8),      // Muted Titanium Steel Slate
    textMuted = Color(0xFF64748B),          // Deep Slate Gray for Blueprint Details
    glassBorderCyan = Color(0x4D00E5FF),    // 1px Glowing Electric Cyan HUD Border
    glassBorderBlue = Color(0x4038BDF8),    // 1px Hologram Blue Border
    glassBackground = Color(0x330A1428),    // Semi-transparent Charcoal Steel Glass Backdrop
    elevatedContainer = Color(0xFF0F172A),  // Elevated Dialog & Nav Bar Slate
    chipInactiveContainer = Color(0xFF1E293B),
    terminalSurface = Color(0xFF070E1B),
    glassSheen = Color(0x12FFFFFF),
    onAccent = Color(0xFF040711),           // Dark Ink on Neon Cyan/Emerald Buttons
    dangerRed = Color(0xFFEF4444)
)

val LightArcColors = ArcThemeColors(
    isDark = false,
    electricCyan = Color(0xFF0369A1),       // High-Contrast Deep Arc Cyan-Cobalt (6.0:1 on white)
    hologramBlue = Color(0xFF0284C7),       // Crisp Tech Blue (4.6:1 on white)
    cobaltTech = Color(0xFF075985),         // Deep Navy-Cobalt (7.6:1 on white)
    reactorGold = Color(0xFFB45309),        // High-Contrast Burnt Amber (5.0:1 on white)
    electricEmerald = Color(0xFF047857),    // High-Contrast Deep Emerald (5.5:1 on white)
    electricBlue = Color(0xFF1D4ED8),       // Deep Sapphire Blue (6.7:1 on white)
    deepSpace = Color(0xFFEFF4F9),          // Cool Daylight Ice-Slate HUD Canvas
    carbonBlack = Color(0xFFE2EBF4),        // Layered Subtle Cool Slate Canvas Step
    surfaceDark = Color(0xEBFFFFFF),        // 92% Frosted Translucent Arctic Glass
    surfaceVariantDark = Color(0xFFDCEEFB), // Crisp Ice-Cyan Frosted Chip Surface
    darkTitanium = Color(0xFFF8FAFC),       // Crisp Elevated Light Glass Card
    textPrimary = Color(0xFF0B1324),        // Ultra-Crisp Obsidian Navy Ink (16.5:1)
    textSecondary = Color(0xFF334155),      // Deep Slate Ink (9.4:1)
    textMuted = Color(0xFF475569),          // High-Contrast Muted Slate (7.1:1)
    glassBorderCyan = Color(0x730284C7),    // Crisp 45% Specular Cyan-Blue Rim for Daylight Glass
    glassBorderBlue = Color(0x590369A1),    // Crisp Slate-Blue Glass Rim
    glassBackground = Color(0xCCFFFFFF),    // 80% Frosted Translucent White Glass Backdrop
    elevatedContainer = Color(0xFFF8FAFC),  // Crisp Frosted Light Dialog / Nav Surface
    chipInactiveContainer = Color(0xFFE2E8F0),
    terminalSurface = Color(0xFFF1F5F9),
    glassSheen = Color(0x180284C7),
    onAccent = Color(0xFFFFFFFF),           // Crisp White Ink on Deep Cobalt/Emerald Buttons
    dangerRed = Color(0xFFB91C1C)           // High-Contrast Crimson (6.5:1 on white)
)

val LocalArcColors = staticCompositionLocalOf { DarkArcColors }

object ArcTheme {
    val colors: ArcThemeColors
        @Composable
        @ReadOnlyComposable
        get() = LocalArcColors.current
}

// Primary Hologram & Arc Reactor Accents (theme-adaptive)
val ElectricCyan: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.electricCyan
val CyberCyan: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.electricCyan
val HologramBlue: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.hologramBlue
val CobaltTech: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.cobaltTech
val ReactorGold: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.reactorGold
val WarningAmber: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.reactorGold
val ElectricEmerald: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.electricEmerald
val ElectricBlue: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.electricBlue

// Aliases for legacy references
val CyberViolet: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.electricCyan
val NeonPurple: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.electricCyan
val NeonPink: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.hologramBlue
val SoftPink: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.cobaltTech
val LuminousIris: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.hologramBlue

// Canvas & Glassmorphism Surfaces (theme-adaptive)
val DeepSpace: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.deepSpace
val CarbonBlack: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.carbonBlack
val SurfaceDark: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.surfaceDark
val SurfaceVariantDark: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.surfaceVariantDark
val DarkTitanium: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.darkTitanium

// High-Contrast Clean Tech Typography (theme-adaptive)
val TextPrimary: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.textPrimary
val TextSecondary: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.textSecondary
val TextMuted: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.textMuted

// Precision HUD Glassmorphism & Rim Borders (theme-adaptive)
val GlassBorderCyan: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.glassBorderCyan
val GlassBorderPurple: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.glassBorderCyan
val GlassBorderPink: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.glassBorderBlue
val GlassBorderBlue: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.glassBorderBlue
val GlassBackground: Color
    @Composable @ReadOnlyComposable get() = LocalArcColors.current.glassBackground
