package io.github.aliasgprime.minigolfclub.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.aliasgprime.minigolfclub.donnees.*

/** Chaque statistique spéciale est un cadre autonome : en ajouter une, c'est ajouter un `item`. */
@Composable
fun OngletSpeciales(club: Club) {
    LazyColumn(contentPadding = MargesOnglet, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { BirdiesParTrou(club) }
        item { DefaitesEntreVictoires(club) }
    }
}

@Composable
private fun BirdiesParTrou(club: Club) = Cadre("Birdies par trou") {
    var lieu by rememberSaveable { mutableStateOf<Int?>(null) }
    val parcours = club.parcours[lieu] ?: club.terminees.lastOrNull()?.let { club.parcours[it.parcours] }
    if (parcours == null) return@Cadre Vide("Termine une première partie pour voir ce tableau.")
    Choix("Parcours", club.base.parcours, parcours, { it.nom }, Modifier.fillMaxWidth()) { lieu = it.id }
    Spacer(Modifier.height(8.dp))
    val parties = club.terminees.filter { it.parcours == parcours.id }
    val joueurs = club.base.joueurs.map { it.id }.filter { id -> parties.any { it.carteDe(id) != null } }
    if (joueurs.isEmpty()) return@Cadre Vide("Aucune partie terminée à ce parcours.")
    val compte = remember(club, parcours) {
        joueurs.associateWith { id ->
            val cartes = parties.mapNotNull { it.carteDe(id) }
            List(parcours.pars.size) { t -> cartes.count { birdie(it.coups.getOrNull(t)) } }
        }
    }
    TableauTrous(club, joueurs, parcours.pars.size, null, joueurs.map { "${compte.getValue(it).sum()}" }) { t, j ->
        val n = compte.getValue(j)[t]
        (if (n == 0) "·" else "$n") to (n > 0 && n == joueurs.maxOf { compte.getValue(it)[t] })
    }
    Discret("Rond vert : le plus de birdies à ce trou", Modifier.padding(top = 4.dp))
}

@Composable
private fun DefaitesEntreVictoires(club: Club) = Cadre("Défaites entre deux victoires") {
    val lignes = club.base.joueurs.map { it to disette(it.id, club.terminees) }.filter { it.second.victoires > 0 || it.second.enCours > 0 }
    if (lignes.isEmpty()) return@Cadre Vide("Il faut au moins une partie terminée à deux joueurs.")
    Ligne({ Text("") }, "Moyenne", "Record", "En cours", MaterialTheme.typography.labelSmall)
    lignes.forEach { (j, d) ->
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Ligne(
            { NomJoueur(j.id, j.nom) },
            if (d.entre.isEmpty()) "–" else d.entre.average().unDecimal(),
            d.entre.maxOrNull()?.toString() ?: "–",
            "${d.enCours}",
            MaterialTheme.typography.titleSmall,
        )
    }
    Discret("« En cours » compte les défaites depuis la dernière victoire. Une égalité en tête compte comme une victoire.", Modifier.padding(top = 8.dp))
}

@Composable
private fun Ligne(nom: @Composable () -> Unit, a: String, b: String, c: String, style: androidx.compose.ui.text.TextStyle) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { nom() }
        listOf(a, b, c).forEach { Text(it, Modifier.width(62.dp), textAlign = TextAlign.End, style = style) }
    }
}
