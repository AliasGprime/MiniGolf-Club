package io.github.aliasgprime.minigolfclub.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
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
import io.github.aliasgprime.minigolfclub.donnees.Filtre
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
fun Int.ecart() = if (this > 0) "+$this" else if (this < 0) "−${-this}" else "0"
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
fun Balle(joueurId: Int, taille: Dp = 14.dp) =
    Box(Modifier.size(taille).clip(CircleShape).background(LocalCouleurs.current[joueurId] ?: couleurBalle(joueurId)))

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

/** Endroit, année et mode. [suite] ajoute un choix à la deuxième rangée. */
@Composable
fun Filtres(club: Club, filtre: Filtre, avecParcours: Boolean = true, suite: (@Composable (Modifier) -> Unit)? = null, changer: (Filtre) -> Unit) {
    val annees = remember(club) { club.terminees.map { it.date.year }.distinct().sortedDescending() }
    val modes = remember(club) { club.terminees.map(club::mode).distinct().sortedBy { it.lowercase() } }
    val annee = @Composable { m: Modifier ->
        Choix("Année", listOf(null) + annees, filtre.annee, { it?.toString() ?: "Toutes" }, m) { changer(filtre.copy(annee = it)) }
    }
    val mode = @Composable { m: Modifier ->
        Choix("Mode", listOf(null) + modes, filtre.mode, { it ?: "Tous" }, m) { changer(filtre.copy(mode = it)) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (avecParcours) {
                val lieux = club.base.parcours.sortedBy { it.nom.lowercase() }
                Choix("Endroit", listOf(null) + lieux, club.parcours[filtre.parcours], { it?.nom ?: "Tous" }, Modifier.weight(1.4f)) { changer(filtre.copy(parcours = it?.id)) }
            } else {
                mode(Modifier.weight(1.4f))
            }
            annee(Modifier.weight(1f))
        }
        if (avecParcours) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            mode(Modifier.weight(1f))
            suite?.invoke(Modifier.weight(1f))
        }
        if (filtre.actif) TextButton({ changer(Filtre()) }) { Text("Tout afficher") }
    }
}

/** [fort] : rond plein. [cercle] : contour. [dessous] : petit texte sous le chiffre. */
data class Cellule(val texte: String, val fort: Boolean = false, val cercle: Boolean = false, val dessous: String = "")

/**
 * Trous à la verticale, joueurs à l'horizontale. La colonne des trous reste visible quand on glisse.
 * Avec [sousTotal], un total s'ajoute après chaque tranche de 9 trous. [marque] : petit texte sous le numéro du trou.
 */
@Composable
fun TableauTrous(
    club: Club,
    joueurs: List<Int>,
    trous: Int,
    par: List<Int>?,
    totaux: List<String>,
    sousTotal: ((trous: IntRange, joueur: Int) -> String)? = null,
    marque: (trou: Int) -> String = { "" },
    haute: Boolean = false,
    toucher: ((trou: Int) -> Unit)? = null,
    cellule: (trou: Int, joueur: Int) -> Cellule,
) {
    val couleurs = MaterialTheme.colorScheme
    val rayure = couleurs.surfaceVariant.copy(alpha = 0.45f)
    val hauteur = if (haute) 46.dp else 34.dp
    fun rangee(trou: Int) = Modifier.fillMaxWidth().height(hauteur).background(if (trou % 2 == 0) rayure else couleurs.surfaceContainerLow)
        .let { m -> if (toucher == null) m else m.clickable(onClickLabel = "Ouvrir le trou ${trou + 1}") { toucher(trou) } }
    val tranches = if (sousTotal != null && trous > 9) (0 until trous).chunked(9).map { it.first()..it.last() } else emptyList()
    val petit = MaterialTheme.typography.labelSmall
    BoxWithConstraints {
        val gauche = if (par != null) 84.dp else 52.dp
        val largeur = maxOf(68.dp, (maxWidth - gauche) / joueurs.size.coerceAtLeast(1))
        Row {
            Column(Modifier.width(gauche)) {
                Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Discret("Trou", Modifier.width(44.dp))
                    if (par != null) Discret("Par", Modifier.width(36.dp))
                }
                repeat(trous) { t ->
                    Row(rangee(t), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.width(44.dp).padding(start = 8.dp)) {
                            Text("${t + 1}", fontWeight = FontWeight.SemiBold)
                            marque(t).takeIf { it.isNotEmpty() }?.let { Text(it, style = petit, color = couleurs.tertiary, maxLines = 1, softWrap = false) }
                        }
                        if (par != null) Text("${par[t]}", Modifier.width(36.dp).padding(start = 6.dp), color = couleurs.onSurfaceVariant)
                    }
                    tranches.firstOrNull { it.last == t }?.let { tranche ->
                        Row(Modifier.height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                            Discret("${tranche.first + 1} à ${tranche.last + 1}", Modifier.width(48.dp))
                            if (par != null) Discret("${par.slice(tranche).sum()}")
                        }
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
                            val c = cellule(t, id)
                            Column(rangee(t), Arrangement.Center, Alignment.CenterHorizontally) {
                                Box(
                                    Modifier.size(28.dp).clip(CircleShape).background(if (c.fort) couleurs.primary else Color.Transparent)
                                        .let { if (c.cercle) it.border(2.dp, couleurs.tertiary, CircleShape) else it },
                                    Alignment.Center,
                                ) {
                                    Text(c.texte, color = if (c.fort) couleurs.onPrimary else couleurs.onSurface, fontWeight = if (c.fort) FontWeight.Bold else null, maxLines = 1)
                                }
                                if (c.dessous.isNotEmpty()) Text(c.dessous, style = petit, color = couleurs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            tranches.firstOrNull { it.last == t }?.let { tranche ->
                                Box(Modifier.height(32.dp), Alignment.Center) { Discret(sousTotal!!(tranche, id)) }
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
