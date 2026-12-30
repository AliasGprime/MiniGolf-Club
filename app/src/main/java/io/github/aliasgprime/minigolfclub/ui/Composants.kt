package io.github.aliasgprime.minigolfclub.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.aliasgprime.minigolfclub.donnees.Club
import io.github.aliasgprime.minigolfclub.donnees.estBirdie
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

val Francais: Locale = Locale.CANADA_FRENCH
private val formatDate = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Francais)
private val formatCourt = DateTimeFormatter.ofPattern("d MMM yyyy", Francais)
private val formatHeure = DateTimeFormatter.ofPattern("H 'h' mm", Francais)

fun LocalDateTime.jour(): String = format(formatDate)
fun LocalDateTime.jourCourt(): String = format(formatCourt)
fun LocalDateTime.heure(): String = format(formatHeure)

fun Double?.unDecimal(): String = this?.let { String.format(Francais, "%.1f", it) } ?: "–"
fun Double?.ecart(): String = this?.let { (if (it >= 0.05) "+" else if (it <= -0.05) "−" else "") + abs(it).unDecimal() } ?: "–"
fun accord(n: Int, mot: String, pluriel: String = mot + "s") = "$n ${if (abs(n) < 2) mot else pluriel}"

/** Encadrement avec un titre. */
@Composable
fun Cadre(titre: String?, modifier: Modifier = Modifier, contenu: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (titre != null) {
                Text(titre, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
            }
            contenu()
        }
    }
}

@Composable
fun Discret(texte: String, modifier: Modifier = Modifier) =
    Text(texte, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun Vide(texte: String) =
    Text(texte, Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun Balle(joueurId: Int, taille: Dp = 14.dp) = Box(Modifier.size(taille).clip(CircleShape).background(couleurBalle(joueurId)))

@Composable
fun NomJoueur(id: Int, nom: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Balle(id)
        Spacer(Modifier.width(10.dp))
        Text(nom, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Statistiques côte à côte, deux par rangée. */
@Composable
fun Tuiles(vararg stats: Pair<String, String>) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        stats.toList().chunked(2).forEach { rangee ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rangee.forEach { (nom, valeur) ->
                    Column(Modifier.weight(1f)) {
                        Text(valeur, style = MaterialTheme.typography.headlineSmall)
                        Discret(nom)
                    }
                }
                if (rangee.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun <T> Choix(etiquette: String, options: List<T>, choisi: T, nom: (T) -> String, modifier: Modifier = Modifier, choisir: (T) -> Unit) {
    var ouvert by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(
            { ouvert = true },
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            contentPadding = PaddingValues(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(etiquette, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(nom(choisi), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Filled.ArrowDropDown, null)
        }
        DropdownMenu(ouvert, { ouvert = false }) {
            options.forEach { o -> DropdownMenuItem({ Text(nom(o)) }, { ouvert = false; choisir(o) }) }
        }
    }
}

@Composable
fun Confirmation(titre: String, texte: String, action: String, annuler: () -> Unit, confirmer: () -> Unit) = AlertDialog(
    onDismissRequest = annuler,
    title = { Text(titre) },
    text = { Text(texte) },
    confirmButton = {
        TextButton(confirmer, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text(action) }
    },
    dismissButton = { TextButton(annuler) { Text("Annuler") } },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(
    titre: String,
    retour: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    bas: @Composable () -> Unit = {},
    contenu: @Composable (PaddingValues) -> Unit,
) = Scaffold(
    topBar = {
        TopAppBar(
            title = { Text(titre, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { IconButton(retour) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
            actions = actions,
        )
    },
    bottomBar = bas,
    content = contenu,
)

/**
 * Trous à la verticale, joueurs à l'horizontale. La colonne des trous reste visible quand on glisse.
 * [cellule] donne le texte et s'il faut le mettre en évidence.
 */
@Composable
fun TableauTrous(
    club: Club,
    joueurs: List<Int>,
    trous: Int,
    par: List<Int>?,
    totaux: List<String>,
    cellule: (trou: Int, joueur: Int) -> Pair<String, Boolean>,
) {
    val couleurs = MaterialTheme.colorScheme
    val rayure = couleurs.surfaceVariant.copy(alpha = 0.45f)
    fun fond(trou: Int) = if (trou % 2 == 0) rayure else couleurs.surfaceContainerLow
    BoxWithConstraints {
        val gauche = if (par != null) 84.dp else 52.dp
        val largeur = maxOf(68.dp, (maxWidth - gauche) / joueurs.size.coerceAtLeast(1))
        Row {
            Column(Modifier.width(gauche)) {
                Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Discret("Trou", Modifier.width(44.dp))
                    if (par != null) Discret("Par", Modifier.width(36.dp), )
                }
                repeat(trous) { t ->
                    Row(Modifier.fillMaxWidth().height(34.dp).background(fond(t)), verticalAlignment = Alignment.CenterVertically) {
                        Text("${t + 1}", Modifier.width(44.dp).padding(start = 8.dp), fontWeight = FontWeight.SemiBold)
                        if (par != null) Text("${par[t]}", Modifier.width(36.dp).padding(start = 6.dp), color = couleurs.onSurfaceVariant)
                    }
                }
                Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Total", Modifier.width(48.dp), style = MaterialTheme.typography.titleSmall)
                    if (par != null) Text("${par.sum()}", color = couleurs.onSurfaceVariant)
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                joueurs.forEachIndexed { j, id ->
                    Column(Modifier.width(largeur), horizontalAlignment = Alignment.CenterHorizontally) {
                        Column(Modifier.height(44.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                            Balle(id, 10.dp)
                            Text(club.nom(id), Modifier.padding(horizontal = 2.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                        }
                        repeat(trous) { t ->
                            val (texte, fort) = cellule(t, id)
                            Box(Modifier.fillMaxWidth().height(34.dp).background(fond(t)), Alignment.Center) {
                                Box(
                                    Modifier.size(28.dp).clip(CircleShape).background(if (fort) couleurs.primary else androidx.compose.ui.graphics.Color.Transparent),
                                    Alignment.Center,
                                ) {
                                    Text(texte, color = if (fort) couleurs.onPrimary else couleurs.onSurface, fontWeight = if (fort) FontWeight.Bold else null, maxLines = 1)
                                }
                            }
                        }
                        Box(Modifier.height(44.dp), Alignment.Center) {
                            Text(totaux[j], style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

fun birdie(coups: Int?) = coups != null && estBirdie(coups)
