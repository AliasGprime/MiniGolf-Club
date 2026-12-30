package io.github.aliasgprime.minigolfclub.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import io.github.aliasgprime.minigolfclub.donnees.*

@Composable
fun OngletParcours(club: Club, nav: NavHostController) {
    val liste = club.base.parcours.sortedBy { it.nom.lowercase() }
    LazyColumn(contentPadding = MargesOnglet, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Cadre("Ajouter un parcours") {
                Discret("Nom, ville, nombre de trous et par de chaque trou.")
                Spacer(Modifier.height(8.dp))
                Button({ nav.aller("parcours-edition/0") }) {
                    Icon(Icons.Filled.Add, null)
                    Text("Nouveau parcours", Modifier.padding(start = 8.dp))
                }
            }
        }
        if (liste.isEmpty()) item { Vide("Aucun parcours pour l'instant.") }
        items(liste, { it.id }) { p ->
            val s = remember(club) { StatsParcours(p, club.terminees, club.masques) }
            Cadre(null, Modifier.clickable { nav.aller("parcours/${p.id}") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.nom, style = MaterialTheme.typography.titleMedium)
                        Discret(listOf(p.ville, "${p.pars.size} trous", "par ${p.pars.sum()}").filter { it.isNotBlank() }.joinToString(" · "))
                        Discret("${accord(s.parties.size, "partie")} · moyenne ${s.moyenne.unDecimal()} · record ${s.record ?: "–"}")
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                }
            }
        }
    }
}

@Composable
fun EcranParcours(club: Club, id: Int, depot: Depot, nav: NavHostController) {
    val p = club.parcours[id] ?: return
    val s = remember(club) { StatsParcours(p, club.terminees, club.masques) }
    var supprimer by rememberSaveable { mutableStateOf(false) }
    Page(p.nom, { nav.popBackStack() }, actions = {
        IconButton({ nav.aller("parcours-edition/$id") }) { Icon(Icons.Filled.Edit, "Modifier") }
        if (club.base.parties.none { it.parcours == id }) IconButton({ supprimer = true }) { Icon(Icons.Filled.Delete, "Supprimer") }
    }) { marges ->
        Column(
            Modifier.padding(marges).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Cadre("Statistiques") {
                if (p.ville.isNotBlank()) Discret(p.ville, Modifier.padding(bottom = 8.dp))
                Tuiles(
                    "Parties jouées" to "${s.parties.size}",
                    "Moyenne des joueurs" to s.moyenne.unDecimal(),
                    "Record" to (s.record?.toString() ?: "–"),
                    "Birdies réussis" to "${s.birdies}",
                    "Écart moyen avec le par" to s.ecartPar.ecart(),
                    "Cartes jouées" to "${s.nombreCartes}",
                    "Trou le plus facile" to (s.plusFacile?.let { "Nº ${it.first} (${it.second.ecart()})" } ?: "–"),
                    "Trou le plus difficile" to (s.plusDifficile?.let { "Nº ${it.first} (${it.second.ecart()})" } ?: "–"),
                    "Trous" to "${p.pars.size}",
                    "Par total" to "${p.pars.sum()}",
                )
                if (s.detenteurs.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("Record de ${s.record} (${(s.record!! - p.pars.sum()).ecart()}) détenu par", style = MaterialTheme.typography.titleSmall)
                    s.detenteurs.forEach { (partie, carte) ->
                        Row(Modifier.fillMaxWidth().clickable { nav.aller("carte/${partie.id}") }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            NomJoueur(carte.joueur, club.nom(carte.joueur), Modifier.weight(1f))
                            Discret(partie.date.jourCourt())
                        }
                    }
                }
            }
            Cadre("Moyenne des coups par trou") { ColonnesParTrou(s.moyenneParTrou, p.pars) }
            Cadre("Progression globale des joueurs") {
                val points = remember(club) { s.progression.map { (partie, m) -> "${partie.date.jourCourt()} · meilleur : ${partie.cartes.minBy { partie.total(it) }.let { "${club.nom(it.joueur)}, ${partie.total(it)}" }}" to m } }
                Courbe(points, "coups", moyenneMobile(points.map { it.second }).takeIf { it.size > 10 })
                if (points.isNotEmpty()) Discret("Moyenne de tous les joueurs à chaque partie. Plus la courbe descend, mieux c'est.", Modifier.padding(top = 4.dp))
            }
        }
    }
    if (supprimer) Confirmation("Supprimer ${p.nom} ?", "Aucune partie n'a été jouée à ce parcours.", "Supprimer", { supprimer = false }) {
        nav.popBackStack()
        depot.modifier { b -> b.copy(parcours = b.parcours.filter { it.id != id }) }
    }
}

private const val MAX_TROUS = 36

@Composable
fun EcranEditionParcours(club: Club, id: Int, depot: Depot, nav: NavHostController) {
    val existant = club.parcours[id]
    var nom by rememberSaveable { mutableStateOf(existant?.nom.orEmpty()) }
    var ville by rememberSaveable { mutableStateOf(existant?.ville.orEmpty()) }
    // Un caractère par trou ; une espace pour un champ vide.
    var pars by rememberSaveable { mutableStateOf(existant?.pars?.joinToString("") ?: "2".repeat(18)) }
    val valide = nom.isNotBlank() && ' ' !in pars
    fun taille(n: Int) { pars = pars.take(n).padEnd(n, '2') }

    Page(if (existant == null) "Nouveau parcours" else "Modifier le parcours", { nav.popBackStack() }, bas = {
        BarreAction(if (existant == null) "Ajouter le parcours" else "Enregistrer", valide) {
            val liste = pars.map { it.digitToInt() }
            val n = nom.trim()
            val v = ville.trim()
            depot.modifier { if (existant == null) it.ajouterParcours(n, v, liste) else it.modifierParcours(Parcours(id, n, v, liste)) }
            nav.popBackStack()
        }
    }) { marges ->
        Column(
            Modifier.padding(marges).consumeWindowInsets(marges).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val clavier = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)
            OutlinedTextField(nom, { nom = it }, Modifier.fillMaxWidth(), label = { Text("Nom du parcours") }, singleLine = true, keyboardOptions = clavier)
            OutlinedTextField(ville, { ville = it }, Modifier.fillMaxWidth(), label = { Text("Ville") }, singleLine = true, keyboardOptions = clavier)
            Cadre("Nombre de trous") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(9, 18).forEach { n -> FilterChip(pars.length == n, { taille(n) }, { Text("$n") }) }
                    Spacer(Modifier.weight(1f))
                    IconButton({ taille(pars.length - 1) }, enabled = pars.length > 1) { Icon(Icons.Filled.Remove, "Un trou de moins") }
                    Text("${pars.length}", style = MaterialTheme.typography.titleLarge)
                    IconButton({ taille(pars.length + 1) }, enabled = pars.length < MAX_TROUS) { Icon(Icons.Filled.Add, "Un trou de plus") }
                }
                if (existant != null) Discret("Les cartes déjà jouées ne changent pas.")
            }
            Cadre("Par de chaque trou") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip({ pars = "2".repeat(pars.length) }, { Text("Tous à 2") })
                    AssistChip({ pars = "3".repeat(pars.length) }, { Text("Tous à 3") })
                }
                pars.indices.chunked(3).forEach { rangee ->
                    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rangee.forEach { t ->
                            val actuel = pars[t].toString().trim()
                            OutlinedTextField(
                                actuel,
                                { saisi -> pars = pars.replaceRange(t, t + 1, chiffre(actuel, saisi)) },
                                Modifier.weight(1f),
                                label = { Text("Trou ${t + 1}") }, singleLine = true, isError = actuel.isEmpty(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = if (t == pars.lastIndex) ImeAction.Done else ImeAction.Next),
                            )
                        }
                        repeat(3 - rangee.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Discret("Par total : ${pars.sumOf { it.digitToIntOrNull() ?: 0 }}", Modifier.padding(top = 8.dp))
            }
        }
    }
}

/** Taper un chiffre remplace l'ancien, sans avoir à l'effacer. Une espace veut dire vide. */
private fun chiffre(ancien: String, saisi: String): String {
    val chiffres = saisi.filter { it in '1'..'9' }
    val nouveau = if (chiffres.length > 1 && ancien.isNotEmpty()) chiffres.replaceFirst(ancien, "") else chiffres
    return nouveau.takeLast(1).ifEmpty { " " }
}

@Composable
fun BarreAction(texte: String, actif: Boolean, action: () -> Unit) = Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
    Button(action, Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().height(52.dp), enabled = actif) {
        Text(texte, style = MaterialTheme.typography.titleMedium)
    }
}
