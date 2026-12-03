package org.umn.where2go.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** true saat dark mode aktif; diisi oleh Where2GoTheme. */
val LocalDarkTheme = staticCompositionLocalOf { false }

/** Pilih warna light atau dark sesuai tema aktif. Nilai light = warna asli, tidak diubah. */
@Composable
@ReadOnlyComposable
fun themed(light: Color, dark: Color): Color = if (LocalDarkTheme.current) dark else light

/* ---------------- Warna brand (sama di light & dark) ---------------- */
val Vermilion = Color(0xFFE8451D)
val VermilionDark = Color(0xFFB8300F)
val Peach = Color(0xFFFFE7DD)
val Coral = Color(0xFFF6AE99)
val Lavender = Color(0xFFC6C5FF)
val LavenderSoft = Color(0xFFE4E4FC)
val Violet = Color(0xFF7B6EF6)
val Gold = Color(0xFFFFD27A)

val LightColors = lightColorScheme(
    primary = Vermilion, onPrimary = Color.White,
    primaryContainer = Peach, onPrimaryContainer = Color(0xFF5A1708),
    secondary = Violet, onSecondary = Color.White,
    secondaryContainer = Lavender, onSecondaryContainer = Color(0xFF241E6B),
    tertiary = Color(0xFFB8860B), onTertiary = Color.White,
    tertiaryContainer = Gold, onTertiaryContainer = Color(0xFF3D2A00),
    background = Color.White, onBackground = Color(0xFF1C1B1B),
    surface = Color.White, onSurface = Color(0xFF1C1B1B),
    surfaceVariant = Color(0xFFFFF1EB), onSurfaceVariant = Color(0xFF6B5A55),
    outline = Color(0xFFD8C6BF),
    error = Color(0xFFBA1A1A)
)

/*
 * Dark mode: bukan hitam pekat, tapi coklat-arang hangat supaya serasi dengan oranye brand.
 * Lapisan: background (paling gelap) < surface/kartu < surfaceVariant/kolom isian.
 */
val DarkColors = darkColorScheme(
    primary = Color(0xFFFF7A52), onPrimary = Color(0xFF3A0E02),
    primaryContainer = Color(0xFF5C2414), onPrimaryContainer = Color(0xFFFFDBCF),
    secondary = Color(0xFFB9B2FF), onSecondary = Color(0xFF241E6B),
    secondaryContainer = Color(0xFF3F3896), onSecondaryContainer = Lavender,
    tertiary = Color(0xFFFFD27A), onTertiary = Color(0xFF3D2A00),
    tertiaryContainer = Color(0xFF5C4300), onTertiaryContainer = Gold,
    background = Color(0xFF17110F), onBackground = Color(0xFFF3E7E2),
    surface = Color(0xFF211916), onSurface = Color(0xFFF3E7E2),
    surfaceVariant = Color(0xFF2F2420), onSurfaceVariant = Color(0xFFCBB9B2),
    surfaceContainerLowest = Color(0xFF120D0B), surfaceContainerLow = Color(0xFF1D1613),
    surfaceContainer = Color(0xFF241C18), surfaceContainerHigh = Color(0xFF2C221E),
    surfaceContainerHighest = Color(0xFF362A25),
    inverseSurface = Color(0xFFF3E7E2), inverseOnSurface = Color(0xFF2A201C),
    outline = Color(0xFF7D6A63), outlineVariant = Color(0xFF4A3B35),
    error = Color(0xFFFFB4AB)
)

val VibeQuietColor = Color(0xFF0F9D8A)
val VibeStudyColor = Violet
val VibeLivelyColor = Color(0xFFE69B00)

/* ---------------- Warna netral & latar (ikut tema) ---------------- */
val TitleInk @Composable @ReadOnlyComposable get() = themed(Color(0xFF111827), Color(0xFFF3E7E2))
val InkDark @Composable @ReadOnlyComposable get() = themed(Color(0xFF1B1B1B), Color(0xFFF0E6E1))
val SubtleGray @Composable @ReadOnlyComposable get() = themed(Color(0xFFB8BCC3), Color(0xFF948781))
val StatCardBg @Composable @ReadOnlyComposable get() = themed(Color(0xFFF0F0F0), Color(0xFF2C231F))
val ChartBar @Composable @ReadOnlyComposable get() = themed(Color(0xFFEEEDFE), Color(0xFF3A3560))
val ChartAxisBg @Composable @ReadOnlyComposable get() = themed(Color(0xFFFFF5EE), Color(0xFF2A211D))
val DaypartIcon @Composable @ReadOnlyComposable get() = themed(Color(0xFF3A30A0), Color(0xFFB9B2FF))
val TrackGray @Composable @ReadOnlyComposable get() = themed(Color(0xFFD9D9D9), Color(0xFF41352F))
val BarNugas = Color(0xFF10B981)
val BarHangout = Color(0xFF7B6EF6)
val BarMeeting = Color(0xFFE59A12)
val LavenderButton @Composable @ReadOnlyComposable get() = themed(Color(0xFFCBC4FB), Color(0xFF4A4290))

val TagTenangBg @Composable @ReadOnlyComposable get() = themed(Color(0xFFEEF2FF), Color(0xFF2B2D55))
val TagTenangFg @Composable @ReadOnlyComposable get() = themed(Color(0xFF6366F1), Color(0xFFA9ACFF))
val TagWifiBg @Composable @ReadOnlyComposable get() = themed(Color(0xFFDCFCE7), Color(0xFF173A2A))
val TagWifiFg @Composable @ReadOnlyComposable get() = themed(Color(0xFF16A34A), Color(0xFF5FDB8F))
val TagVibesBg @Composable @ReadOnlyComposable get() = themed(Color(0xFFFEF9C3), Color(0xFF3D3512))
val TagVibesFg @Composable @ReadOnlyComposable get() = themed(Color(0xFFCA8A04), Color(0xFFF2C94C))
val TagFocusBg @Composable @ReadOnlyComposable get() = themed(Color(0xFFFAC0AC), Color(0xFF4A2418))
val TagFocusFg @Composable @ReadOnlyComposable get() = themed(Color(0xFFE8431A), Color(0xFFFF8F6B))
val TagPriceBg @Composable @ReadOnlyComposable get() = themed(Color(0xFFFFE9C2), Color(0xFF40301A))
val TagPriceFg @Composable @ReadOnlyComposable get() = themed(Color(0xFFE59A12), Color(0xFFF2B654))

val SearchBg @Composable @ReadOnlyComposable get() = themed(Color(0xFFFAF9F7), Color(0xFF2A211D))
val SearchBorder @Composable @ReadOnlyComposable get() = themed(Color(0xFFD1CDCC), Color(0xFF4A3E39))
val StripTop @Composable @ReadOnlyComposable get() = themed(Color(0xFFD8D3FC), Color(0xFF3B3566))
val StripBottom @Composable @ReadOnlyComposable get() = themed(Color(0xFFAEA3F8), Color(0xFF554C99))
val PeachTint @Composable @ReadOnlyComposable get() = themed(Peach, Color(0xFF3D241A))

val ChipTealBg @Composable @ReadOnlyComposable get() = themed(Color(0xFFE7F5F3), Color(0xFF173430))
val ChipTeal = VibeQuietColor
val ChipSkyBg @Composable @ReadOnlyComposable get() = themed(Color(0xFFE7F4F8), Color(0xFF16323B))
val ChipSky = Color(0xFF0891B2)
val ChipAmberBg @Composable @ReadOnlyComposable get() = themed(Color(0xFFFDF5E8), Color(0xFF3A2F17))
val ChipAmber = Color(0xFFE5B112)
val ChipPriceSelBg @Composable @ReadOnlyComposable get() = themed(Color(0xFFFCECD8), Color(0xFF40301A))
val ChipIdleBg @Composable @ReadOnlyComposable get() = themed(Color(0xFFFFF5EE), Color(0xFF2A211D))
val ChipIdleBorder @Composable @ReadOnlyComposable get() = themed(Color(0xFFEFD4C9), Color(0xFF4A3A33))

val RankCardBg @Composable @ReadOnlyComposable get() = themed(Color(0xFFFFF4EE), Color(0xFF2E221D))
val RankCardBorder @Composable @ReadOnlyComposable get() = ChipIdleBorder
val SegmentTrack @Composable @ReadOnlyComposable get() = themed(Color(0xFFD9D9D9), Color(0xFF3A2F2B))
val PodiumGold = Color(0xFFFFD27A)
val PodiumSilver = Color(0xFFC9C9C9)
val PodiumBronze = Color(0xFFC67B55)
val NavInactive @Composable @ReadOnlyComposable get() = themed(Color(0xFFB8B3AE), Color(0xFF8A7F7A))
