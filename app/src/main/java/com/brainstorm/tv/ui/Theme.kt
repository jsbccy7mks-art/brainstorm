package com.brainstorm.tv.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.brainstorm.engine.RoundType
import com.brainstorm.tv.R

val Display = FontFamily(Font(R.font.anton))
val Body = FontFamily(Font(R.font.poppins_medium, FontWeight.Medium), Font(R.font.poppins_bold, FontWeight.Bold))

val White = Color(0xFFFFFFFF)
val Soft = Color(0xFFC9C3EC)
val Gold = Color(0xFFFFD23F)
val Right = Color(0xFF2FD36F)
val Wrong = Color(0xFFFF6B6B)
val Ink = Color(0xFF120B30)

/** The look of one part of the game: a solid backdrop, its panels and one bright accent. */
data class Look(val top: Color, val bottom: Color, val panel: Color, val accent: Color, val second: Color)

val MenuLook = Look(Color(0xFF2A1470), Color(0xFF0C0826), Color(0xFF21155C), Color(0xFF38D6FF), Color(0xFFFF4FB0))

fun lookFor(type: RoundType): Look = when (type) {
    RoundType.BRAIN_POWER -> Look(Color(0xFF33147A), Color(0xFF0B0A30), Color(0xFF241466), Color(0xFFA879FF), Color(0xFF4D8BFF))
    RoundType.LIGHTNING -> Look(Color(0xFF553100), Color(0xFF140A02), Color(0xFF3A2400), Color(0xFFFFC21A), Color(0xFFFF8A1E))
    RoundType.PICTURE -> Look(Color(0xFF05505C), Color(0xFF03141E), Color(0xFF073A48), Color(0xFF2FE0F5), Color(0xFF2EE6B5))
    RoundType.CHOICE -> Look(Color(0xFF5C0F46), Color(0xFF170414), Color(0xFF430C35), Color(0xFFFF4FB0), Color(0xFFD05CFF))
    RoundType.FINAL -> Look(Color(0xFF52081C), Color(0xFF11031C), Color(0xFF3A0A22), Color(0xFFFF4D5E), Color(0xFF9B5CFF))
    RoundType.MYSTERY -> Look(Color(0xFF3B0A6B), Color(0xFF0E0526), Color(0xFF2E0F5C), Color(0xFFD98CFF), Color(0xFFFFD23F))
    RoundType.QUICKFIRE -> Look(Color(0xFF5E2405), Color(0xFF160802), Color(0xFF441C05), Color(0xFFFF9A3D), Color(0xFFFFC21A))
    RoundType.SURVIVAL -> Look(Color(0xFF0A4A3A), Color(0xFF031410), Color(0xFF0A3A30), Color(0xFF3EE6A8), Color(0xFFFF6B6B))
    RoundType.SUDDEN_DEATH -> Look(Color(0xFF5E0606), Color(0xFF100202), Color(0xFF3C0808), Color(0xFFFF6B6B), Color(0xFFFFC21A))
}

val PlayerColours = listOf(
    Color(0xFFFF4D8D), Color(0xFF22C7F0), Color(0xFFFFC42E), Color(0xFF3FD97F),
    Color(0xFFA96BFF), Color(0xFFFF8A3D), Color(0xFFFF5252), Color(0xFF5A86FF),
)

val Avatars = listOf(
    "fox", "cat", "panda", "lion", "owl", "penguin", "frog", "octopus", "robot", "alien", "astronaut", "unicorn", "dragon",
    // Earned by playing; see Unlocks.kt.
    "tiger", "wizard", "ghost", "knight",
)

/** Accessibility and motion choices, available to every screen. */
data class Comfort(val highContrast: Boolean = false, val reducedMotion: Boolean = false)

val LocalComfort = staticCompositionLocalOf { Comfort() }
