package io.github.aliasgprime.minigolfclub.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import io.github.aliasgprime.minigolfclub.donnees.*

@Composable
fun EcranCarte(club: Club, id: Int, depot: Depot, nav: NavHostController) {
    val p = club.parties[id] ?: return
    var supprimer by rememberSaveable { mutableStateOf(false) }
    Page(club.parcours[p.parcours]?.nom.orEmpty(), { nav.popBackStack() }, actions = {
        if (p.terminee) {
            IconButton({ nav.aller("partie/$id") }) { Icon(Icons.Filled.Edit, "Corriger les pointages") }
            IconButton({ supprimer = true }) { Icon(Icons.Filled.Delete, "Supprimer la partie") }
        }
    }) { marges ->
        Column(
            Modifier.padding(marges).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Cadre(null) {
                Discret("${p.date.jour()}, ${p.date.heure()} · ${club.modes[p.mode]?.nom}")
                val g = p.gagnants
                val mene = p.meneurs()
                Text(
                    when {
                        !p.terminee -> if (mene == null) "Partie en cours" else "En tête : ${club.noms(mene.joueurs)}"
                        g.isEmpty() -> "Partie en solo : ${accord(p.cartes[0].total, "coup")}"
                        g.size == 1 -> "🏆 ${club.noms(g)} gagne avec ${accord(p.cartes.minOf { it.total }, "coup")}"
                        else -> "🏆 Égalité entre ${club.noms(g)}"
                    },
                    Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleLarge,
                )
            }
            Cadre("Carte de pointage") {
                TableauTrous(club, p.cartes.map { it.joueur }, p.pars.size, p.pars, p.cartes.map { "${it.total}" }) { t, j ->
                    val v = p.carteDe(j)!!.coups[t]
                    (v?.toString() ?: "") to birdie(v)
                }
                Discret("Rond vert : birdie", Modifier.padding(top = 4.dp))
            }
        }
    }
    if (supprimer) Confirmation("Supprimer cette partie ?", "Tous ses pointages seront effacés pour de bon.", "Supprimer", { supprimer = false }) {
        nav.popBackStack()
        depot.modifier { b -> b.copy(parties = b.parties.filter { it.id != id }) }
    }
}
