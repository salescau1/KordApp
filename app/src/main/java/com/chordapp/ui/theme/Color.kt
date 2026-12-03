package com.chordapp.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class ThemeTextureType {
    NONE,
    PARCHMENT,
    CHALKBOARD,
    GREENBOARD
}

// Brand signature colors - NEVER change across themes
val BrandGold = Color(0xFFE5A93C)
val UnifiedChordGold = Color(0xFFFDE047) // Universal bright chord color across all themes

data class ChordAppColors(
    val background: Color,
    val cardSurface: Color,
    val raisedSurface: Color,
    val border: Color,
    val accentGold: Color,
    val mutedGold: Color,
    val primaryText: Color,
    val mutedText: Color,
    val activeHeart: Color,
    val chordText: Color,
    val isDark: Boolean,
    val textureType: ThemeTextureType = ThemeTextureType.NONE
)

val DarkColors = ChordAppColors(
    background = Color(0xFF0E1117),
    cardSurface = Color(0xFF161B22),
    raisedSurface = Color(0xFF1A202C),
    border = Color(0xFF242C3D),
    accentGold = Color(0xFFE5A93C),
    mutedGold = Color(0xFF2A210C),
    primaryText = Color(0xFFF5F8FF),
    mutedText = Color(0xFF8E9AA8),
    activeHeart = Color(0xFFFF4D6D),
    chordText = UnifiedChordGold,
    isDark = true,
    textureType = ThemeTextureType.NONE
)

val PaperColors = ChordAppColors(
    background = Color(0xFFF6F0E4),
    cardSurface = Color(0xFFFFFDF8),
    raisedSurface = Color(0xFFEBE2D0),
    border = Color(0xFFD5C6AE),
    accentGold = Color(0xFF964204),
    mutedGold = Color(0xFFF0E3C7),
    primaryText = Color(0xFF1E1812),
    mutedText = Color(0xFF5E5142),
    activeHeart = Color(0xFFC83228),
    chordText = Color(0xFF961F17),
    isDark = false,
    textureType = ThemeTextureType.PARCHMENT
)

val BlackboardColors = ChordAppColors(
    background = Color(0xFF111417),
    cardSurface = Color(0xFF1A1F24),
    raisedSurface = Color(0xFF222930),
    border = Color(0xFF2C353F),
    accentGold = Color(0xFFFBBF24),
    mutedGold = Color(0xFF242216),
    primaryText = Color(0xFFF1F5F9),
    mutedText = Color(0xFF94A3B8),
    activeHeart = Color(0xFFFB7185),
    chordText = UnifiedChordGold,
    isDark = true,
    textureType = ThemeTextureType.CHALKBOARD
)

val GreenboardColors = ChordAppColors(
    background = Color(0xFF121C16),       // Deep dark vintage chalkboard slate (doff & matte)
    cardSurface = Color(0xFF18261E),      // Darker slate surface (solid 100%)
    raisedSurface = Color(0xFF203228),    // Elevated slate
    border = Color(0xFF23362B),           // Subtle chalk tray / slate seam
    accentGold = Color(0xFFE5A93C),       // Brand Gold KordApp (NO NEON GREEN)
    mutedGold = Color(0xFF1E2D24),
    primaryText = Color(0xFFEAE6DF),      // Kapur Tulis Putih (Soft Chalk White)
    mutedText = Color(0xFF8A998F),        // Debu Bekas Hapus Kapur (Chalk Dust Muted)
    activeHeart = Color(0xFFE05A47),      // Kapur Tulis Merah Pudar
    chordText = UnifiedChordGold,
    isDark = true,
    textureType = ThemeTextureType.GREENBOARD
)

val LocalChordAppColors = staticCompositionLocalOf { DarkColors }

val Background: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalChordAppColors.current.background

val CardSurface: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalChordAppColors.current.cardSurface

val RaisedSurface: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalChordAppColors.current.raisedSurface

val Border: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalChordAppColors.current.border

val AccentGold: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalChordAppColors.current.accentGold

val MutedGold: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalChordAppColors.current.mutedGold

val PrimaryText: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalChordAppColors.current.primaryText

val MutedText: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalChordAppColors.current.mutedText

val ActiveHeart: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalChordAppColors.current.activeHeart

val ChordText: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalChordAppColors.current.chordText

val TextureType: ThemeTextureType
    @Composable
    @ReadOnlyComposable
    get() = LocalChordAppColors.current.textureType

val OnAccent: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalChordAppColors.current.isDark) Color(0xFF0C0E12) else Color.White

// Badges
val UgText = Color(0xFFF59E0B)
val UgBg = Color(0xFF2A210C)
val GtText = Color(0xFF22C55E)
val GtBg = Color(0xFF0D281E)
val CtText = Color(0xFF38BDF8)
val CtBg = Color(0xFF0C2340)
val CiText = Color(0xFFA855F7) // Purple / Violet
val CiBg = Color(0xFF2E1065)

// Region Badges
val RegionIdText = Color(0xFF22C55E) // Hijau Emerald
val RegionIdBg = Color(0xFF0D281E)
val RegionEnText = Color(0xFFA78BFA) // Lavender / Slate Purple
val RegionEnBg = Color(0xFF231F3D)
val RegionKrText = Color(0xFF38BDF8) // Sky Blue / Cyan
val RegionKrBg = Color(0xFF0C2340)
val RegionJpText = Color(0xFFFB7185) // Rose / Coral
val RegionJpBg = Color(0xFF37121E)
