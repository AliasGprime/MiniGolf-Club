package io.github.aliasgprime.minigolfclub.ui

import androidx.core.graphics.toColorInt
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Clair = lightColorScheme(
    primary = Color(0xFF0B6B3A), onPrimary = Color.White,
    primaryContainer = Color(0xFFCBEBD5), onPrimaryContainer = Color(0xFF05331B),
    secondary = Color(0xFF4A6353), onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9E8DD), onSecondaryContainer = Color(0xFF14261B),
    tertiary = Color(0xFFB34A00), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDCC7), onTertiaryContainer = Color(0xFF3A1700),
    background = Color(0xFFF3F6F1), onBackground = Color(0xFF16201A),
    surface = Color(0xFFF3F6F1), onSurface = Color(0xFF16201A),
    surfaceVariant = Color(0xFFE0E8E1), onSurfaceVariant = Color(0xFF4B584F),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFE9EFE8), surfaceContainerHigh = Color(0xFFF8FAF7), surfaceContainerHighest = Color(0xFFE0E8E1),
    outline = Color(0xFF76847A), outlineVariant = Color(0xFFD0DAD2),
)

private val Sombre = darkColorScheme(
    primary = Color(0xFF6CCB92), onPrimary = Color(0xFF00391C),
    primaryContainer = Color(0xFF14512F), onPrimaryContainer = Color(0xFFC9F2D7),
    secondary = Color(0xFFB2CCBA), onSecondary = Color(0xFF1E3527),
    secondaryContainer = Color(0xFF2C4034), onSecondaryContainer = Color(0xFFD3E8D9),
    tertiary = Color(0xFFFFB68A), onTertiary = Color(0xFF552100),
    tertiaryContainer = Color(0xFF763300), onTertiaryContainer = Color(0xFFFFDCC7),
    background = Color(0xFF0E1410), onBackground = Color(0xFFE2EAE3),
    surface = Color(0xFF0E1410), onSurface = Color(0xFFE2EAE3),
    surfaceVariant = Color(0xFF2B352E), onSurfaceVariant = Color(0xFFB4C1B7),
    surfaceContainerLowest = Color(0xFF0A0F0C), surfaceContainerLow = Color(0xFF18201B),
    surfaceContainer = Color(0xFF1A231D), surfaceContainerHigh = Color(0xFF222C25), surfaceContainerHighest = Color(0xFF2B352E),
    outline = Color(0xFF85938A), outlineVariant = Color(0xFF38433B),
)

private val base = Typography()

/** Chiffres de largeur égale, pour que les pointages s'alignent. */
private fun TextStyle.chiffres() = copy(fontFeatureSettings = "tnum")

private val Typo = Typography(
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold).chiffres(),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold).chiffres(),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp).chiffres(),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold).chiffres(),
    bodyLarge = base.bodyLarge.chiffres(),
    bodyMedium = base.bodyMedium.chiffres(),
    bodySmall = base.bodySmall.chiffres(),
    labelLarge = base.labelLarge.chiffres(),
    labelMedium = base.labelMedium.chiffres(),
    labelSmall = base.labelSmall.chiffres(),
)

@Composable
fun ThemeMiniGolf(contenu: @Composable () -> Unit) =
    MaterialTheme(if (isSystemInDarkTheme()) Sombre else Clair, typography = Typo, content = contenu)

private val Balles = listOf(
    0xFF257DE0, 0xFFF47230, 0xFF00B894, 0xFFF2A600, 0xFFEE7FAC, 0xFF6A4CE2, 0xFFEC4647, 0xFF7A8794,
).map { Color(it) }

/** Couleurs offertes pour un joueur, dans la forme écrite au fichier. */
val CouleursOffertes = Balles.map { "#%06X".format(it.toArgb() and 0xFFFFFF) }

/** Couleur de balle d'un joueur : un repère, toujours accompagné du nom. */
fun couleurBalle(joueurId: Int, choisie: String? = null): Color =
    choisie?.let { runCatching { Color(it.toColorInt()) }.getOrNull() } ?: Balles[Math.floorMod(joueurId - 1, Balles.size)]

/** Couleurs des joueurs de la base, pour que [Balle] n'ait besoin que du numéro. */
val LocalCouleurs = compositionLocalOf<Map<Int, Color>> { emptyMap() }
