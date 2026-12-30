package io.github.aliasgprime.minigolfclub.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
        depot.modifier { it.ajouterJoueur(Joueur(0, propre)) }
        nom = ""
    }
    val joueurs = club.base.joueurs.sortedWith(compareBy({ it.masque }, { !it.frequent }, { it.nom.lowercase() }))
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
            val b = remember(club) { bilan(j.id, club.terminees, club.masques) }
            Cadre(null, Modifier.clickable { nav.aller("joueur/${j.id}") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        NomJoueur(j.id, j.nom + if (j.surnom.isBlank()) "" else " « ${j.surnom} »")
                        Discret("${accord(b.parties, "partie")} · moyenne ${b.moyenne().unDecimal()}")
                        val etats = listOfNotNull("Fréquent".takeIf { j.frequent }, "Masqué des classements".takeIf { j.masque })
                        if (etats.isNotEmpty()) Discret(etats.joinToString(" · "))
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                }
            }
        }
    }
}

/** Façons de regrouper les parties dans un bilan. */
enum class Categorie(val nom: String) {
    PARCOURS("Parcours"), MODES("Modes"), ANNEES("Années");

    data class Groupe(val nom: String, val parties: List<Partie>, val filtrer: (Filtre) -> Filtre)

    fun grouper(club: Club, parties: List<Partie>): List<Groupe> = when (this) {
        PARCOURS -> parties.groupBy { it.parcours }.map { (id, l) -> Groupe(club.parcours[id]?.nom.orEmpty(), l) { it.copy(parcours = id) } }.sortedBy { it.nom.lowercase() }
        MODES -> parties.groupBy(club::mode).map { (m, l) -> Groupe(m, l) { it.copy(mode = m) } }.sortedBy { it.nom.lowercase() }
        ANNEES -> parties.groupBy { it.date.year }.map { (a, l) -> Groupe("$a", l) { it.copy(annee = a) } }.sortedByDescending { it.nom }
    }
}

@Composable
fun ChoixCategorie(choisie: Categorie, choisir: (Categorie) -> Unit) = SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
    Categorie.entries.forEachIndexed { i, c ->
        SegmentedButton(c == choisie, { choisir(c) }, SegmentedButtonDefaults.itemShape(i, Categorie.entries.size), icon = {}) { Text(c.nom) }
    }
}

@Composable
fun EcranJoueur(club: Club, id: Int, depot: Depot, nav: NavHostController) {
    val joueur = club.joueurs[id] ?: return
    var filtre by rememberSaveable { mutableStateOf(Filtre()) }
    val toutes = remember(club) { club.terminees.filter { it.carteDe(id) != null } }
    val parties = remember(club, filtre) { club.filtrer(filtre).filter { it.carteDe(id) != null } }
    val b = remember(parties) { bilan(id, parties, club.masques) }
    val dansUnePartie = club.base.parties.any { it.carteDe(id) != null }
    var modifier by rememberSaveable { mutableStateOf(false) }
    var supprimer by rememberSaveable { mutableStateOf(false) }
    var categorie by rememberSaveable { mutableStateOf(Categorie.PARCOURS) }

    Page(joueur.nom, { nav.popBackStack() }, actions = {
        IconButton({ modifier = true }) { Icon(Icons.Filled.Edit, "Modifier le joueur") }
        if (!dansUnePartie) IconButton({ supprimer = true }) { Icon(Icons.Filled.Delete, "Supprimer") }
    }) { marges ->
        Column(
            Modifier.padding(marges).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (joueur.masque) Discret("Ce joueur est masqué : il ne compte dans aucun classement.")
            Filtres(club, filtre) { filtre = it }
            Cadre("Statistiques") {
                Tuiles(
                    "Moyenne sur 18 trous" to b.moyenne().unDecimal(),
                    "Moyenne par trou" to (b.moyenne(1)?.let { String.format(Francais, "%.2f", it) } ?: "–"),
                    "Meilleure partie" to (b.meilleure?.toString() ?: "–"),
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
                ChoixCategorie(categorie) { categorie = it }
                Spacer(Modifier.height(8.dp))
                val groupes = remember(club, categorie) { categorie.grouper(club, toutes) }
                if (groupes.isEmpty()) Vide("Aucune partie terminée.") else {
                    LigneBilan("", "Parties", "Moy.", "Record", "Vict.", "Birdies", true)
                    groupes.forEach { groupe ->
                        val g = bilan(id, groupe.parties, club.masques)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Box(Modifier.clickable(onClickLabel = "Voir seulement ces parties") { filtre = groupe.filtrer(Filtre()) }) {
                            LigneBilan(groupe.nom, "${g.parties}", g.moyenne().unDecimal(), "${g.meilleure ?: "–"}", "${g.victoires}", "${g.birdies}", false)
                        }
                    }
                    Discret("Moyennes ramenées sur 18 trous. Touche une ligne pour filtrer la page.", Modifier.padding(top = 6.dp))
                }
            }
            Cadre("Progression") {
                var dernieres by rememberSaveable { mutableStateOf<Int?>(null) }
                val tailles = listOf(15, 30, 50).filter { it < parties.size }
                if (tailles.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(dernieres == null, { dernieres = null }, { Text("Toutes les parties") })
                    tailles.forEach { n -> FilterChip(dernieres == n, { dernieres = n }, { Text("$n") }) }
                }
                val n = dernieres ?: parties.size
                val valeurs = remember(parties) { parties.map { it.sur18(it.carteDe(id)!!) } }
                val points = remember(parties, n) { parties.zip(valeurs) { p, v -> "${p.date.jourCourt()} · ${club.lieu(p)}" to v }.takeLast(n) }
                val mobile = remember(parties, n) { moyenneMobile(valeurs).takeLast(n).takeIf { valeurs.size > 10 } }
                Courbe(points, "coups", mobile)
                // Mesurée contre le par : les parcours n'ont pas tous la même difficulté.
                tendance(parties.zip(valeurs) { p, v -> v - p.pars.average() * 18 }.takeLast(n))?.let { (k, ecart) ->
                    Text(
                        when {
                            ecart <= -0.5 -> "En amélioration : ${(-ecart).unDecimal()} de mieux face au par sur les $k dernières parties que sur les $k d'avant."
                            ecart >= 0.5 -> "En baisse : ${ecart.unDecimal()} de plus face au par sur les $k dernières parties que sur les $k d'avant."
                            else -> "Stable sur les ${2 * k} dernières parties."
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

    if (modifier) EditionJoueur(club, joueur, { modifier = false }) { nouveau -> depot.modifier { it.modifierJoueur(nouveau) }; modifier = false }
    if (supprimer) Confirmation("Supprimer ${joueur.nom} ?", "Ce joueur n'a aucune partie.", "Supprimer", { supprimer = false }) {
        nav.popBackStack()
        depot.modifier { b -> b.copy(joueurs = b.joueurs.filter { it.id != id }) }
    }
}

@Composable
private fun EditionJoueur(club: Club, joueur: Joueur, fermer: () -> Unit, enregistrer: (Joueur) -> Unit) {
    var nom by rememberSaveable { mutableStateOf(joueur.nom) }
    var surnom by rememberSaveable { mutableStateOf(joueur.surnom) }
    var couleur by rememberSaveable { mutableStateOf(joueur.couleur) }
    var frequent by rememberSaveable { mutableStateOf(joueur.frequent) }
    var masque by rememberSaveable { mutableStateOf(joueur.masque) }
    val valide = nom.isNotBlank() && !club.nomPris(nom, joueur.id)
    fun valider() {
        if (valide) enregistrer(joueur.copy(nom = nom.trim(), surnom = surnom.trim(), couleur = couleur, frequent = frequent, masque = masque))
    }
    AlertDialog(
        fermer,
        { TextButton(::valider, enabled = valide) { Text("Enregistrer") } },
        dismissButton = { TextButton(fermer) { Text("Annuler") } },
        title = { Text("Modifier le joueur") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChampNom(club, nom, joueur.id, valider = ::valider) { nom = it }
                OutlinedTextField(surnom, { surnom = it.take(30) }, label = { Text("Surnom") }, singleLine = true)
                Discret("Couleur")
                FlowRow {
                    (CouleursOffertes + listOfNotNull(joueur.couleur)).distinct().forEach { hex ->
                        val choisie = couleurBalle(joueur.id, couleur) == couleurBalle(joueur.id, hex)
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.RadioButton) { couleur = hex }
                                .semantics { selected = choisie; contentDescription = "Couleur ${CouleursOffertes.indexOf(hex) + 1}" },
                            Alignment.Center,
                        ) {
                            Box(Modifier.size(34.dp).clip(CircleShape).background(couleurBalle(joueur.id, hex)), Alignment.Center) {
                                if (choisie) Icon(Icons.Filled.Check, null, tint = Color.White)
                            }
                        }
                    }
                }
                Interrupteur("Joueur fréquent", "Choisi d'avance s'il n'y a pas encore de partie, et placé en haut des listes.", frequent) { frequent = it }
                Interrupteur("Masquer des classements", "Ses parties restent, mais il ne compte ni dans les classements ni dans les statistiques du groupe.", masque) { masque = it }
            }
        },
    )
}

@Composable
fun Interrupteur(titre: String, detail: String, actif: Boolean, changer: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(actif, role = Role.Switch, onValueChange = changer).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(titre, style = MaterialTheme.typography.bodyLarge)
            Discret(detail)
        }
        Switch(actif, null)
    }
}

@Composable
private fun LigneBilan(nom: String, a: String, b: String, c: String, d: String, e: String, titre: Boolean) {
    val style = if (titre) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium
    Row(Modifier.fillMaxWidth().padding(vertical = if (titre) 2.dp else 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(nom, Modifier.weight(1f), style = style)
        listOf(a, b, c, d, e).forEach { Text(it, Modifier.width(44.dp), textAlign = TextAlign.End, style = style, maxLines = 1, softWrap = false) }
    }
}
