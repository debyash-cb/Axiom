package com.yashraj.axiom.ui.theme

import androidx.compose.ui.graphics.Color

// Dark Obsidian Palette
val ObsidianBg = Color(0xFF0A0D14)
val ObsidianSurface = Color(0xFF121722)
val ObsidianSurfaceHigh = Color(0xFF1A2233)
val ObsidianOutline = Color(0xFF28334A)
val ObsidianText = Color(0xFFF1F5F9)
val ObsidianTextMuted = Color(0xFF94A3B8)

// Light Crisp Palette
val IvoryBg = Color(0xFFF6F8FC)
val IvorySurface = Color(0xFFFFFFFF)
val IvorySurfaceHigh = Color(0xFFEEF2FA)
val IvoryOutline = Color(0xFFD6DFEE)
val IvoryText = Color(0xFF0F172A)
val IvoryTextMuted = Color(0xFF475569)

// Brand & Subject Accents
val AxiomIndigo = Color(0xFF6366F1)
val AxiomCyan = Color(0xFF38BDF8)
val AxiomEmerald = Color(0xFF34D399)
val AxiomViolet = Color(0xFFA78BFA)
val AxiomAmber = Color(0xFFFBBF24)
val AxiomRose = Color(0xFFFB7185)

fun subjectAccentColor(subject: String): Color {
    val s = subject.lowercase()
    return when {
        "phys" in s -> AxiomCyan
        "chem" in s -> AxiomEmerald
        "math" in s -> AxiomViolet
        else -> AxiomAmber
    }
}
