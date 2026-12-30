package io.github.aliasgprime.minigolfclub.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.navigation.NavHostController
import io.github.aliasgprime.minigolfclub.donnees.*

private enum class Fenetre { QUITTER, SUPPRIMER }

@Composable
fun EcranPartie(club: Club, id: Int, depot: Depot, nav: NavHostController) {
    val p = club.parties[id] ?: return
    var trou by rememberSaveable { mutableIntStateOf(p.pars.indices.firstOrNull { !p.trouComplet(it) } ?: 0) }
    var fenetre by rememberSaveable { mutableStateOf<Fenetre?>(null) }
    var saisie by rememberSaveable { mutableStateOf<Int?>(null) } // joueur dont on tape le pointage
    val quitter = { if (p.terminee) { nav.popBackStack(); Unit } else fenetre = Fenetre.QUITTER }
    fun noter(joueur: Int, coups: Int?) = depot.modifier { b -> b.modifierPartie(id) { it.avecCoups(joueur, trou, coups) } }

    BackHandler(onBack = quitter)
    Page(club.parcours[p.parcours]?.nom.orEmpty(), quitter, actions = {
        if (!p.terminee) IconButton({ nav.aller("carte/$id") }) { Icon(Icons.Filled.TableChart, "Voir la carte") }
    }, bas = {
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Row(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton({ trou-- }, Modifier.weight(1f).height(52.dp), enabled = trou > 0) { Text("Précédent") }
                val terminer = {
                    depot.modifier { b -> b.modifierPartie(id) { it.copy(terminee = true) } }
                    nav.navigate("carte/$id") { popUpTo("accueil") }
                }
                when {
                    p.terminee && trou == p.pars.lastIndex -> Button({ nav.popBackStack() }, Modifier.weight(1.6f).height(52.dp)) { Text("Voir la carte") }
                    !p.terminee && p.complete -> Button(terminer, Modifier.weight(1.6f).height(52.dp)) { Text("Terminer la partie") }
                    trou < p.pars.lastIndex -> Button({ trou++ }, Modifier.weight(1.6f).height(52.dp)) { Text("Trou suivant") }
                    else -> {
                        val manquant = p.pars.indices.first { !p.trouComplet(it) }
                        Button({ trou = manquant }, Modifier.weight(1.6f).height(52.dp), enabled = manquant != trou) {
                            Text(if (manquant == trou) "Terminer la partie" else "Compléter le trou ${manquant + 1}")
                        }
                    }
                }
            }
        }
    }) { marges ->
        Column(Modifier.padding(marges).fillMaxSize()) {
            Discret(resume(club, p), Modifier.padding(horizontal = 16.dp))
            ListeTrous(p, trou) { trou = it }
            BoxWithConstraints(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                val n = p.cartes.size
                val largeur = maxOf(76.dp, (maxWidth - 16.dp) / n).coerceAtMost(160.dp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), Arrangement.Center) {
                    p.cartes.forEach { c ->
                        ColonneJoueur(club.nom(c.joueur), c, trou, p.pars[trou], Modifier.width(largeur), { saisie = c.joueur }) { v ->
                            // Retoucher le même chiffre l'efface, sauf dans une partie terminée.
                            if (c.coups[trou] != v) noter(c.joueur, v) else if (!p.terminee) noter(c.joueur, null)
                        }
                    }
                }
            }
        }
    }

    saisie?.let { j ->
        AutrePointage(club.nom(j), trou, p.carteDe(j)?.coups?.get(trou), p.pars[trou], { saisie = null }) { noter(j, it); saisie = null }
    }
    when (fenetre) {
        Fenetre.QUITTER -> Dialog({ fenetre = null }) {
            Card(shape = MaterialTheme.shapes.extraLarge) {
                Column(Modifier.padding(24.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Quitter la partie ?", style = MaterialTheme.typography.titleLarge)
                    Text("Tes pointages sont déjà enregistrés.", Modifier.padding(bottom = 8.dp))
                    Button({ fenetre = null }, Modifier.fillMaxWidth().height(52.dp)) { Text("Continuer la partie") }
                    FilledTonalButton({ fenetre = null; nav.popBackStack("accueil", false) }, Modifier.fillMaxWidth().height(52.dp)) { Text("Reprendre plus tard") }
                    TextButton(
                        { fenetre = Fenetre.SUPPRIMER }, Modifier.fillMaxWidth().height(52.dp),
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("Supprimer la partie") }
                }
            }
        }
        Fenetre.SUPPRIMER -> Confirmation("Supprimer cette partie ?", "Tous ses pointages seront effacés pour de bon.", "Supprimer", { fenetre = Fenetre.QUITTER }) {
            nav.popBackStack("accueil", false)
            depot.modifier { b -> b.copy(parties = b.parties.filter { it.id != id }) }
        }
        null -> Unit
    }
}

private fun resume(club: Club, p: Partie): String {
    val mode = if (p.mode == ID_STANDARD) "" else club.modes[p.mode]?.nom + " · "
    val m = p.meneurs() ?: return mode + "Aucun trou complété"
    val qui = if (m.joueurs.size == 1) "En tête : " else "Égalité : "
    return "$mode$qui${club.noms(m.joueurs)}, ${accord(m.coups, "coup")} après ${accord(m.trous, "trou")}"
}

@Composable
private fun ListeTrous(p: Partie, trou: Int, choisir: (Int) -> Unit) {
    val etat = rememberLazyListState((trou - 2).coerceAtLeast(0))
    LaunchedEffect(trou) { etat.animateScrollToItem((trou - 2).coerceAtLeast(0)) }
    val c = MaterialTheme.colorScheme
    LazyRow(state = etat, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(p.pars) { t, par ->
            val complet = p.trouComplet(t)
            Surface(
                { choisir(t) },
                Modifier.size(52.dp, 56.dp).semantics {
                    selected = t == trou
                    contentDescription = "Trou ${t + 1}, par $par" + if (complet) ", complété" else ""
                },
                shape = MaterialTheme.shapes.medium,
                color = if (t == trou) c.primary else if (complet) c.primaryContainer else c.surfaceContainerLow,
                contentColor = if (t == trou) c.onPrimary else if (complet) c.onPrimaryContainer else c.onSurface,
                border = if (t == trou || complet) null else BorderStroke(1.dp, c.outlineVariant),
            ) {
                Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                    Text("${t + 1}", style = MaterialTheme.typography.titleMedium)
                    Text("par $par", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun ColonneJoueur(nom: String, carte: Carte, trou: Int, par: Int, modifier: Modifier, autre: () -> Unit, noter: (Int) -> Unit) {
    val valeur = carte.coups[trou]
    Column(modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Balle(carte.joueur)
            Text(nom, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Discret("Total ${carte.total}")
        }
        for (v in 0..6) Pointage("$v", valeur == v, v == par, "$nom, $v") { noter(v) }
        val special = valeur != null && valeur !in 0..6
        Pointage(if (special) "$valeur" else "Autre", special, false, "$nom, autre pointage", autre)
    }
}

@Composable
private fun Pointage(texte: String, choisi: Boolean, par: Boolean, description: String, action: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(
        action,
        Modifier.fillMaxWidth().height(48.dp).semantics { selected = choisi; contentDescription = description },
        shape = MaterialTheme.shapes.medium,
        color = if (choisi) c.primary else c.surfaceContainerLow,
        contentColor = if (choisi) c.onPrimary else c.onSurface,
        border = if (choisi) null else BorderStroke(if (par) 2.dp else 1.dp, if (par) c.primary else c.outlineVariant),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(texte, style = if (texte == "Autre") MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleLarge, fontWeight = if (choisi) FontWeight.Bold else FontWeight.Medium)
        }
    }
}

/** Champ libre avec − et +, car plusieurs claviers numériques n'ont pas de signe moins. */
@Composable
private fun AutrePointage(nom: String, trou: Int, actuel: Int?, par: Int, annuler: () -> Unit, valider: (Int) -> Unit) {
    var texte by rememberSaveable { mutableStateOf((actuel ?: par).toString()) }
    val valeur = texte.replace('−', '-').toIntOrNull()?.takeIf { it in -99..99 }
    AlertDialog(
        annuler,
        { TextButton({ valider(valeur!!) }, enabled = valeur != null) { Text("OK") } },
        dismissButton = { TextButton(annuler) { Text("Annuler") } },
        title = { Text("$nom, trou ${trou + 1}") },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton({ texte = "${(valeur ?: 0) - 1}" }, Modifier.size(52.dp)) { Icon(Icons.Filled.Remove, "Un de moins") }
                OutlinedTextField(
                    texte, { texte = it.take(3) }, Modifier.weight(1f), label = { Text("Pointage") }, singleLine = true, isError = valeur == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                FilledTonalIconButton({ texte = "${(valeur ?: 0) + 1}" }, Modifier.size(52.dp)) { Icon(Icons.Filled.Add, "Un de plus") }
            }
        },
    )
}
