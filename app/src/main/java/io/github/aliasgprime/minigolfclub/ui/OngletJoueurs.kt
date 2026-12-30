package io.github.aliasgprime.minigolfclub.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import io.github.aliasgprime.minigolfclub.donnees.*

private fun Club.nomPris(nom: String, sauf: Int? = null) =
    base.joueurs.any { it.id != sauf && it.nom.equals(nom.trim(), ignoreCase = true) }

@Composable
private fun ChampNom(club: Club, nom: String, sauf: Int?, modifier: Modifier = Modifier, valider: () -> Unit, changer: (String) -> Unit) {
    val pris = club.nomPris(nom, sauf)
    OutlinedTextField(
        nom, changer, modifier, singleLine = true, isError = pris,
        label = { Text("Nom du joueur") },
        supportingText = if (pris) ({ Text("Ce nom existe déjà") }) else null,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions { valider() },
    )
}

@Composable
fun OngletJoueurs(club: Club, depot: Depot, nav: NavHostController) {
    var nom by rememberSaveable { mutableStateOf("") }
    fun ajouter() {
        if (nom.isBlank() || club.nomPris(nom)) return
        val propre = nom.trim()
        depot.modifier { it.ajouterJoueur(propre) }
        nom = ""
    }
    val joueurs = club.base.joueurs.sortedBy { it.nom.lowercase() }
    LazyColumn(contentPadding = MargesOnglet, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Cadre("Ajouter un joueur") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChampNom(club, nom, null, Modifier.weight(1f), ::ajouter) { nom = it }
                    Button(::ajouter, enabled = nom.isNotBlank() && !club.nomPris(nom)) { Text("Ajouter") }
                }
            }
        }
        if (joueurs.isEmpty()) item { Vide("Aucun joueur pour l'instant.") }
        items(joueurs, { it.id }) { j ->
            val b = remember(club) { bilan(j.id, club.terminees) }
            Cadre(null, Modifier.clickable { nav.aller("joueur/${j.id}") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        NomJoueur(j.id, j.nom)
                        Discret("${accord(b.parties, "partie")} · moyenne ${b.moyenne().unDecimal()}")
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                }
            }
        }
    }
}

private enum class Categorie(val nom: String) { PARCOURS("Parcours"), MODES("Modes"), ANNEES("Années") }

@Composable
fun EcranJoueur(club: Club, id: Int, depot: Depot, nav: NavHostController) {
    val joueur = club.joueurs[id] ?: return
    val parties = remember(club) { club.terminees.filter { it.carteDe(id) != null } }
    val b = remember(club) { bilan(id, parties) }
    val dansUnePartie = club.base.parties.any { it.carteDe(id) != null }
    var renommer by rememberSaveable { mutableStateOf(false) }
    var supprimer by rememberSaveable { mutableStateOf(false) }
    var categorie by rememberSaveable { mutableStateOf(Categorie.PARCOURS) }

    Page(joueur.nom, { nav.popBackStack() }, actions = {
        IconButton({ renommer = true }) { Icon(Icons.Filled.Edit, "Renommer") }
        if (!dansUnePartie) IconButton({ supprimer = true }) { Icon(Icons.Filled.Delete, "Supprimer") }
    }) { marges ->
        Column(
            Modifier.padding(marges).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Cadre("Statistiques") {
                Tuiles(
                    "Moyenne sur 18 trous" to b.moyenne().unDecimal(),
                    "Moyenne par trou" to (b.moyenne(1)?.let { String.format(Francais, "%.2f", it) } ?: "–"),
                    "Meilleure partie (18 trous)" to (b.meilleure18?.toString() ?: "–"),
                    "Écart avec le par (18 trous)" to b.ecartPar.ecart(),
                    "Parties jouées" to "${b.parties}",
                    "Victoires" to "${b.victoires}",
                    "Taux de victoire" to (b.tauxVictoire?.let { "${Math.round(it)} %" } ?: "–"),
                    "Birdies" to "${b.birdies}",
                    "Birdies par partie" to (if (b.parties == 0) "–" else (b.birdies.toDouble() / b.parties).unDecimal()),
                    "Trous joués" to "${b.trous}",
                )
            }
            Cadre("Bilan par catégorie") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    Categorie.entries.forEachIndexed { i, c ->
                        SegmentedButton(c == categorie, { categorie = c }, SegmentedButtonDefaults.itemShape(i, Categorie.entries.size), icon = {}) { Text(c.nom) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                val groupes = when (categorie) {
                    Categorie.PARCOURS -> parties.groupBy { club.parcours[it.parcours]?.nom.orEmpty() }.toSortedMap(String.CASE_INSENSITIVE_ORDER).toList()
                    Categorie.MODES -> parties.groupBy { club.modes[it.mode]?.nom.orEmpty() }.toSortedMap(String.CASE_INSENSITIVE_ORDER).toList()
                    Categorie.ANNEES -> parties.groupBy { "${it.date.year}" }.toList().sortedByDescending { it.first }
                }
                if (groupes.isEmpty()) Vide("Aucune partie terminée.") else {
                    LigneBilan("", "Parties", "Moy.", "Vict.", "Birdies", true)
                    groupes.forEach { (nom, liste) ->
                        val g = bilan(id, liste)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        LigneBilan(nom, "${g.parties}", g.moyenne().unDecimal(), "${g.victoires}", "${g.birdies}", false)
                    }
                    Discret("Moyennes ramenées sur 18 trous", Modifier.padding(top = 6.dp))
                }
            }
            Cadre("Progression") {
                var lieu by rememberSaveable { mutableStateOf<Int?>(null) }
                val lieux = parties.map { it.parcours }.distinct().mapNotNull { club.parcours[it] }.sortedBy { it.nom.lowercase() }
                if (lieux.size > 1) {
                    Choix("Endroit", listOf(null) + lieux, lieux.firstOrNull { it.id == lieu }, { it?.nom ?: "Tous" }, Modifier.fillMaxWidth()) { lieu = it?.id }
                    Spacer(Modifier.height(8.dp))
                }
                val choisies = remember(club, lieu) { parties.filter { lieu == null || it.parcours == lieu } }
                val points = remember(choisies) { choisies.map { p -> "${p.date.jourCourt()} · ${club.parcours[p.parcours]?.nom}" to totalSur(p.carteDe(id)!!, 18) } }
                Courbe(points, "coups")
                // Mesurée contre le par : les parcours n'ont pas tous la même difficulté.
                tendance(choisies.map { totalSur(it.carteDe(id)!!, 18) - it.pars.average() * 18 })?.let { (n, ecart) ->
                    Text(
                        when {
                            ecart <= -0.5 -> "En amélioration : ${(-ecart).unDecimal()} de mieux face au par sur les $n dernières parties que sur les $n d'avant."
                            ecart >= 0.5 -> "En baisse : ${ecart.unDecimal()} de plus face au par sur les $n dernières parties que sur les $n d'avant."
                            else -> "Stable sur les ${2 * n} dernières parties."
                        },
                        Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (points.isNotEmpty()) Discret("Pointage ramené sur 18 trous. Plus la courbe descend, mieux c'est.", Modifier.padding(top = 4.dp))
            }
            Cadre("Répartition des coups") {
                if (b.trous == 0) Vide("Aucune partie terminée.")
                else Barres(Resultat.entries.map { it.nom to (b.repartition[it] ?: 0) })
            }
        }
    }

    if (renommer) {
        var nom by rememberSaveable { mutableStateOf(joueur.nom) }
        fun valider() {
            if (nom.isBlank() || club.nomPris(nom, id)) return
            val propre = nom.trim()
            depot.modifier { it.renommerJoueur(id, propre) }
            renommer = false
        }
        AlertDialog(
            { renommer = false },
            { TextButton(::valider, enabled = nom.isNotBlank() && !club.nomPris(nom, id)) { Text("Enregistrer") } },
            dismissButton = { TextButton({ renommer = false }) { Text("Annuler") } },
            title = { Text("Renommer") },
            text = { ChampNom(club, nom, id, valider = ::valider) { nom = it } },
        )
    }
    if (supprimer) Confirmation("Supprimer ${joueur.nom} ?", "Ce joueur n'a aucune partie.", "Supprimer", { supprimer = false }) {
        nav.popBackStack()
        depot.modifier { b -> b.copy(joueurs = b.joueurs.filter { it.id != id }) }
    }
}

@Composable
private fun LigneBilan(nom: String, a: String, b: String, c: String, d: String, titre: Boolean) {
    val style = if (titre) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium
    Row(Modifier.fillMaxWidth().padding(vertical = if (titre) 2.dp else 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(nom, Modifier.weight(1f), style = style)
        listOf(a, b, c, d).forEach { Text(it, Modifier.width(48.dp), textAlign = TextAlign.End, style = style, maxLines = 1) }
    }
}
