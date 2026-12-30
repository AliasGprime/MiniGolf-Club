package io.github.aliasgprime.minigolfclub.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import io.github.aliasgprime.minigolfclub.donnees.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Résultat d'une partie. On glisse vers les parties terminées juste avant ou après. */
@Composable
fun EcranCarte(club: Club, id: Int, depot: Depot, nav: NavHostController) {
    val depart = club.parties[id] ?: return
    val liste = remember(club) { if (depart.terminee) club.terminees.asReversed() else listOf(depart) }
    val pages = rememberPagerState(liste.indexOfFirst { it.id == id }.coerceAtLeast(0)) { liste.size }
    val p = liste.getOrNull(pages.currentPage) ?: return
    val portee = rememberCoroutineScope()
    val contexte = LocalContext.current
    var supprimer by rememberSaveable { mutableStateOf(false) }
    var image by remember { mutableStateOf<Result<Uri>?>(null) }

    Page(club.lieu(p), { nav.popBackStack() }, actions = {
        if (p.terminee) {
            IconButton({ portee.launch { image = runCatching { withContext(Dispatchers.IO) { ImageResultat.enregistrer(contexte, club, p) } } } }) {
                Icon(Icons.Filled.Image, "Enregistrer en image")
            }
            IconButton({ nav.aller("reglages/${p.id}") }) { Icon(Icons.Filled.Tune, "Modifier la partie") }
            IconButton({ nav.aller("partie/${p.id}") }) { Icon(Icons.Filled.Edit, "Corriger les pointages") }
            IconButton({ supprimer = true }) { Icon(Icons.Filled.Delete, "Supprimer la partie") }
        }
    }, bas = {
        if (liste.size > 1) Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Row(Modifier.navigationBarsPadding().fillMaxWidth().padding(horizontal = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                fun aller(i: Int) = portee.launch { pages.animateScrollToPage(i) }
                TextButton({ aller(pages.currentPage - 1) }, enabled = pages.currentPage > 0) { Text("Plus récente") }
                Discret("${pages.currentPage + 1} sur ${liste.size}")
                TextButton({ aller(pages.currentPage + 1) }, enabled = pages.currentPage < liste.lastIndex) { Text("Plus ancienne") }
            }
        }
    }) { marges ->
        HorizontalPager(pages, Modifier.padding(marges), key = { liste.getOrNull(it)?.id ?: -it }, verticalAlignment = Alignment.Top) { i ->
            liste.getOrNull(i)?.let { q -> Resultat(club, q) { trou -> nav.aller("partie/${q.id}?trou=$trou") } }
        }
    }

    image?.let { r ->
        AlertDialog(
            { image = null },
            { TextButton({ image = null }) { Text("OK") } },
            dismissButton = r.getOrNull()?.let { uri ->
                {
                    TextButton({
                        image = null
                        val envoi = Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        contexte.startActivity(Intent.createChooser(envoi, null))
                    }) { Text("Partager") }
                }
            },
            text = { Text(if (r.isSuccess) "L'image est prête." + (if (Build.VERSION.SDK_INT >= 29) " Tu la trouveras dans tes photos, album MiniGolf." else "") else "L'image n'a pas pu être enregistrée.") },
        )
    }
    if (supprimer) Confirmation("Supprimer cette partie ?", "Tous ses pointages seront effacés pour de bon.", "Supprimer", { supprimer = false }) {
        nav.popBackStack()
        depot.modifier { b -> b.copy(parties = b.parties.filter { it.id != p.id }) }
    }
}

/** Phrase qui annonce le gagnant ou le meneur. */
fun Club.annonce(p: Partie): String {
    val g = p.gagnants(masques)
    val r = p.resultats()
    if (!p.terminee) return p.meneurs()?.let { "En tête : ${noms(it.joueurs)}" } ?: "Partie en cours"
    if (r.all { it.trous == 0 }) return "Aucun pointage"
    if (g.isEmpty()) return "Partie en solo : ${accord(r[0].total, "coup")}"
    val camps = g.map { p.carteDe(it)!!.equipe ?: -it }.distinct().size
    val total = accord(p.total(p.carteDe(g.first())!!), "coup")
    return when {
        camps > 1 -> "🏆 Égalité entre ${noms(g)}, $total"
        g.size > 1 -> "🏆 ${noms(g)} gagnent avec $total"
        else -> "🏆 ${noms(g)} gagne avec $total"
    }
}

@Composable
private fun Resultat(club: Club, p: Partie, ouvrirTrou: (Int) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Cadre(null) {
            Discret("${p.date.jour()}, ${p.date.heure()} · ${club.mode(p)}")
            Text(club.annonce(p), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleLarge)
            if (p.terminee) p.avance()?.let { Discret("${accord(it, "coup")} d'avance") }
            if (p.note.isNotBlank()) Text(p.note, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
        }
        Cadre("Carte de pointage") {
            val notes = p.cartes.any { it.notes.isNotEmpty() }
            TableauTrous(
                club, p.cartes.map { it.joueur }, p.pars.size, p.pars, p.cartes.map { "${p.total(it)}" },
                sousTotal = { trous, j -> "${trous.sumOf { p.points(p.carteDe(j)!!, it) ?: 0 }}" },
                marque = { if (p.piece(it) > 0) "Pile" else if (p.piece(it) < 0) "Face" else "" },
                haute = p.calculee || notes,
                toucher = ouvrirTrou,
            ) { t, j ->
                val c = p.carteDe(j)!!
                val v = c.coups[t]
                Cellule(
                    v?.toString() ?: "",
                    fort = p.trouDUnCoup(c, t),
                    cercle = c.equipe != null && v != null && v == p.cartes.filter { it.equipe == c.equipe }.mapNotNull { it.coups[t] }.minOrNull(),
                    dessous = listOfNotNull(
                        if (p.prediction && (c.predictions?.get(t) ?: c.reels?.get(t)) != null) "${c.predictions?.get(t) ?: "–"} → ${c.reels?.get(t) ?: "–"}" else null,
                        c.notes[t + 1],
                    ).joinToString(" "),
                )
            }
            Discret("Rond vert : birdie." + (if (p.prediction) " Sous le pointage : prédiction → coups réels." else "") + (if (p.enEquipe) " Cercle : pointage retenu pour l'équipe." else ""), Modifier.padding(top = 4.dp))
        }
        val faits = remember(p) { club.faitsSaillants(p) }
        if (faits.isNotEmpty()) Cadre("Faits saillants") {
            faits.forEach { f ->
                Column(Modifier.padding(vertical = 6.dp)) {
                    Discret(f.titre)
                    Text(f.valeur, style = MaterialTheme.typography.titleSmall)
                    if (f.detail.isNotEmpty()) Discret(f.detail)
                }
            }
        }
        val resultats = remember(p) { p.resultats() }
        resultats.forEach { r ->
            Cadre(null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${r.rang}", Modifier.width(28.dp), style = MaterialTheme.typography.titleLarge)
                    NomJoueur(r.carte.joueur, (r.carte.equipe?.let { "Éq. $it · " } ?: "") + club.nom(r.carte.joueur), Modifier.weight(1f))
                    Text("${r.total}", style = MaterialTheme.typography.titleLarge)
                    Discret("(${r.ecart.ecart()})", Modifier.padding(start = 6.dp))
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.SpaceBetween) {
                    Resultat.entries.forEach { type ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${r.repartition[type] ?: 0}", style = MaterialTheme.typography.titleMedium)
                            Text(type.court, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                r.lignes(p).forEach { Discret(it) }
            }
        }
    }
}

/** Détails d'un joueur, partagés entre l'écran et l'image. */
fun ResultatJoueur.lignes(p: Partie) = buildList {
    if (trous > 0) add("Moyenne ${String.format(Francais, "%.2f", total.toDouble() / trous)} par trou")
    if (carte.equipe != null) add("Pointage seul : ${carte.totalPersonnel}")
    if (birdies.isNotEmpty()) add("Birdies aux trous ${birdies.joinToString(", ")}")
    if (moities.size > 1) add(moities.withIndex().joinToString(" · ") { (i, v) -> "Trous ${i * 9 + 1} à ${minOf(i * 9 + 9, p.pars.size)} : $v" })
    if (p.prediction) add("Prédictions exactes : $predictionsExactes")
}
