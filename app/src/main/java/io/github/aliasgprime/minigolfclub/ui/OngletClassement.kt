package io.github.aliasgprime.minigolfclub.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import io.github.aliasgprime.minigolfclub.donnees.*

@Composable
fun OngletClassement(club: Club, nav: NavHostController) {
    var filtre by rememberSaveable { mutableStateOf(Filtre()) }
    var tri by rememberSaveable { mutableStateOf(Tri.MOYENNE) }
    val parcours = club.parcours[filtre.parcours]
    val choisies = remember(club, filtre) { club.filtrer(filtre) }
    val classement = remember(choisies, tri) { club.classement(choisies, tri) }
    val enCours = club.base.parties.filter { !it.terminee }.sortedByDescending { it.date }

    LazyColumn(contentPadding = MargesOnglet, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (enCours.isNotEmpty()) item {
            Cadre(if (enCours.size == 1) "Partie en cours" else "Parties en cours") {
                enCours.forEach { p ->
                    Row(
                        Modifier.fillMaxWidth().clickable { nav.aller("partie/${p.id}") }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(club.parcours[p.parcours]?.nom.orEmpty(), style = MaterialTheme.typography.titleSmall)
                            Discret("${p.date.jour()} · ${club.noms(p.cartes.map { it.joueur })}")
                            Discret("${p.pars.indices.count(p::trouComplet)} sur ${p.pars.size} trous joués")
                        }
                        Icon(Icons.Filled.PlayArrow, "Reprendre", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        item {
            Cadre("Classement des joueurs") {
                Filtres(club, filtre, suite = { m -> Choix("Trier par", Tri.entries, tri, { it.nom }, m) { tri = it } }) { filtre = it }
                Spacer(Modifier.height(8.dp))
                val trous = parcours?.pars?.size ?: 18
                if (classement.isEmpty()) Vide("Ajoute tes joueurs dans la page Joueurs.")
                else Discret("${accord(choisies.size, "partie terminée", "parties terminées")}, moyenne sur $trous trous")
                var rang = 0
                classement.forEach { (j, b) ->
                    if (b.parties > 0) rang++
                    HorizontalDivider(Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        Modifier.fillMaxWidth().clickable { nav.aller("joueur/${j.id}") }.padding(top = 8.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (b.parties > 0) "$rang" else "–", Modifier.width(30.dp), style = MaterialTheme.typography.titleMedium)
                        Column(Modifier.weight(1f)) {
                            NomJoueur(j.id, j.nom)
                            Discret("${accord(b.parties, "partie")} · ${accord(b.victoires, "victoire")}" + (b.tauxVictoire?.let { " (${Math.round(it)} %)" } ?: ""))
                            Discret("${accord(b.birdies, "birdie")} · ${b.ecartPar.ecart()} face au par")
                        }
                        Text(
                            when (tri) {
                                Tri.MOYENNE -> b.moyenne(trous).unDecimal()
                                Tri.ECART -> b.ecartPar.ecart()
                                Tri.TAUX -> b.tauxVictoire?.let { "${Math.round(it)} %" } ?: "–"
                                Tri.VICTOIRES -> "${b.victoires}"
                                Tri.BIRDIES -> "${b.birdies}"
                            },
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                }
            }
        }
        item { CartesDePointage(club, choisies, filtre.actif, nav) }
    }
}

/** Nombre de cartes qu'on montre sans demander. */
private const val PEU = 10

@Composable
private fun CartesDePointage(club: Club, terminees: List<Partie>, filtrees: Boolean, nav: NavHostController) {
    // Une entrée absente suit la règle par défaut : l'année la plus récente est ouverte, et les endroits de peu de parties.
    var bascules by rememberSaveable { mutableStateOf(emptyList<String>()) }
    fun basculer(cle: String) { bascules = if (cle in bascules) bascules - cle else bascules + cle }

    Cadre("Cartes de pointage") {
        if (terminees.isEmpty()) Vide(if (filtrees) "Aucune partie avec ce choix." else "Les parties terminées apparaîtront ici, par année et par endroit.")
        else if (filtrees) Discret("Selon les choix faits plus haut")
        val annees = terminees.asReversed().groupBy { it.date.year }
        annees.entries.forEachIndexed { i, (annee, parties) ->
            val cle = "$annee"
            val ouverte = (i == 0 || terminees.size <= PEU) != (cle in bascules)
            Entete("$annee", parties.size, ouverte, true) { basculer(cle) }
            if (!ouverte) return@forEachIndexed
            parties.groupBy { it.parcours }.toList().sortedBy { club.parcours[it.first]?.nom?.lowercase() }.forEach { (lieu, duLieu) ->
                val cleLieu = "$annee/$lieu"
                val lieuOuvert = (duLieu.size <= PEU) != (cleLieu in bascules)
                Entete(club.parcours[lieu]?.nom.orEmpty(), duLieu.size, lieuOuvert, false) { basculer(cleLieu) }
                if (lieuOuvert) duLieu.forEach { LigneCarte(club, it) { nav.aller("carte/${it.id}") } }
            }
        }
    }
}

@Composable
private fun Entete(titre: String, n: Int, ouvert: Boolean, principal: Boolean, basculer: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = if (ouvert) "Fermer" else "Ouvrir", onClick = basculer).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(titre, Modifier.weight(1f), style = if (principal) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall)
        Discret(accord(n, "partie"))
        Icon(if (ouvert) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LigneCarte(club: Club, p: Partie, ouvrir: () -> Unit) {
    val gagnants = p.gagnants(club.masques)
    Column(Modifier.fillMaxWidth().clickable(onClick = ouvrir).padding(start = 12.dp, top = 6.dp, bottom = 10.dp)) {
        Discret("${p.date.jour()}, ${p.date.heure()}" + club.mode(p).let { if (it == MODE_STANDARD.nom) "" else " · $it" })
        p.cartes.sortedBy { p.total(it) }.forEach { c ->
            Row(Modifier.fillMaxWidth().padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Balle(c.joueur, 10.dp)
                Spacer(Modifier.width(8.dp))
                val poids = if (c.joueur in gagnants) FontWeight.Bold else null
                Text((c.equipe?.let { "Éq. $it · " } ?: "") + club.nom(c.joueur) + if (c.joueur in gagnants) " 🏆" else "", Modifier.weight(1f), fontWeight = poids, maxLines = 1)
                Text("${p.total(c)}", fontWeight = poids)
            }
        }
    }
}
