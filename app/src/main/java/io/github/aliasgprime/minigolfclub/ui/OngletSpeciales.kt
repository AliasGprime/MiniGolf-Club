package io.github.aliasgprime.minigolfclub.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.aliasgprime.minigolfclub.donnees.*

/** Chaque statistique spéciale est un cadre autonome : en ajouter une, c'est ajouter un `item`. */
@Composable
fun OngletSpeciales(club: Club) {
    LazyColumn(contentPadding = MargesOnglet, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { BirdiesParTrou(club) }
        item { BirdiesParCategorie(club) }
        item { DefaitesEntreVictoires(club) }
    }
}

/** Joueurs visibles présents dans ces parties, les plus assidus d'abord. */
private fun Club.presents(parties: List<Partie>) =
    visibles.map { j -> j to parties.count { it.carteDe(j.id) != null } }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }

@Composable
private fun BirdiesParTrou(club: Club) = Cadre("Birdies par trou") {
    var lieu by rememberSaveable { mutableStateOf<Int?>(null) }
    var filtre by rememberSaveable { mutableStateOf(Filtre()) }
    val parcours = club.parcours[lieu] ?: club.terminees.lastOrNull()?.let { club.parcours[it.parcours] }
    if (parcours == null) return@Cadre Vide("Termine une première partie pour voir ce tableau.")
    Choix("Parcours", club.base.parcours.sortedBy { it.nom.lowercase() }, parcours, { it.nom }, Modifier.fillMaxWidth()) { lieu = it.id }
    Spacer(Modifier.height(8.dp))
    Filtres(club, filtre, avecParcours = false) { filtre = it }
    Spacer(Modifier.height(8.dp))
    val parties = remember(club, parcours, filtre) { club.filtrer(filtre.copy(parcours = parcours.id)) }
    val joueurs = club.presents(parties).map { it.id }
    if (joueurs.isEmpty()) return@Cadre Vide("Aucune partie terminée avec ce choix.")
    val compte = remember(parties) {
        joueurs.associateWith { id ->
            List(parcours.pars.size) { t -> parties.count { p -> p.carteDe(id)?.let { t < p.pars.size && p.trouDUnCoup(it, t) } == true } }
        }
    }
    Discret("${accord(parties.size, "partie")} · ${accord(compte.values.sumOf { it.sum() }, "birdie")}")
    TableauTrous(
        club, joueurs, parcours.pars.size, null, joueurs.map { "${compte.getValue(it).sum()}" },
        marque = { t -> compte.values.sumOf { it[t] }.let { if (it == 0) "" else "$it" } }, haute = true,
    ) { t, j ->
        val n = compte.getValue(j)[t]
        Cellule(if (n == 0) "·" else "$n", fort = n > 0 && n == compte.values.maxOf { it[t] })
    }
    Discret("Rond vert : le plus de birdies à ce trou. Sous le numéro du trou : le total du groupe.", Modifier.padding(top = 4.dp))
}

@Composable
private fun BirdiesParCategorie(club: Club) = Cadre("Birdies par catégorie") {
    var categorie by rememberSaveable { mutableStateOf(Categorie.PARCOURS) }
    ChoixCategorie(categorie) { categorie = it }
    if (club.terminees.isEmpty()) return@Cadre Vide("Aucune partie terminée.")
    categorie.grouper(club, club.terminees).forEach { (nom, parties, _) ->
        val birdies = club.presents(parties).map { it to bilan(it.id, parties).birdies }.sortedByDescending { it.second }
        HorizontalDivider(Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(nom, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Discret("${accord(parties.size, "partie")} · ${accord(birdies.sumOf { it.second }, "birdie")}")
        }
        FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            birdies.forEach { (j, n) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Balle(j.id, 10.dp)
                    Text(j.nom, style = MaterialTheme.typography.bodyMedium)
                    val premier = n > 0 && n == birdies[0].second
                    Text("$n", style = MaterialTheme.typography.titleSmall, color = if (premier) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun DefaitesEntreVictoires(club: Club) = Cadre("Défaites entre deux victoires") {
    var mode by rememberSaveable { mutableStateOf<String?>(null) }
    val modes = remember(club) { club.terminees.map(club::mode).distinct().sortedBy { it.lowercase() } }
    Choix("Mode", listOf(null) + modes, mode, { it ?: "Tous" }, Modifier.fillMaxWidth()) { mode = it }
    val parties = remember(club, mode) { club.filtrer(Filtre(mode = mode)) }
    val lignes = remember(parties) {
        club.presents(parties).map { Triple(it, bilan(it.id, parties, club.masques), disette(it.id, parties, club.masques)) }
            .filter { it.second.disputees > 0 }
            .sortedBy { (_, b, _) -> if (b.victoires == 0) Double.MAX_VALUE else b.defaites.toDouble() / b.victoires }
    }
    if (lignes.isEmpty()) return@Cadre Vide("Il faut au moins une partie terminée à deux joueurs.")
    Spacer(Modifier.height(8.dp))
    Ligne({ Text("") }, "Moyenne", "Record", "En cours", MaterialTheme.typography.labelSmall)
    lignes.forEach { (j, b, d) ->
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Ligne(
            {
                Column {
                    NomJoueur(j.id, j.nom)
                    Discret("${b.victoires} gagnées, ${b.defaites} perdues")
                }
            },
            if (b.victoires == 0) "–" else (b.defaites.toDouble() / b.victoires).unDecimal(),
            d.record?.toString() ?: "–",
            "${d.enCours}",
            MaterialTheme.typography.titleSmall,
        )
    }
    Discret("Moyenne : parties perdues pour chaque partie gagnée. En cours : défaites depuis la dernière victoire. Une égalité en tête compte comme une victoire.", Modifier.padding(top = 8.dp))
}

@Composable
private fun Ligne(nom: @Composable () -> Unit, a: String, b: String, c: String, style: TextStyle) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { nom() }
        listOf(a, b, c).forEach { Text(it, Modifier.width(62.dp), textAlign = TextAlign.End, style = style) }
    }
}
