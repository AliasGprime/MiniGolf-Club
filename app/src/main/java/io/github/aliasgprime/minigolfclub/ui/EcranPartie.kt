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
import androidx.compose.material.icons.filled.Tune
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
import kotlin.math.abs

private enum class Fenetre { QUITTER, SUPPRIMER, TERMINER, PAR }

/** Ce qu'on inscrit pour un joueur à un trou. FINAL corrige à la main le pointage calculé. */
private enum class Champ { COUPS, PREDICTION, FINAL, NOTE }

/** Prêt à terminer : pointages inscrits et pièce lancée. */
private fun Partie.trouFini(t: Int) = trouComplet(t) && (!pile || piece(t) != 0)

/** [trouVoulu] : trou à ouvrir ; sinon, le premier qui n'est pas fini. */
@Composable
fun EcranPartie(club: Club, id: Int, trouVoulu: Int?, depot: Depot, nav: NavHostController) {
    val p = club.parties[id] ?: return
    var trou by rememberSaveable { mutableIntStateOf(trouVoulu?.takeIf { it in p.pars.indices } ?: p.pars.indices.firstOrNull { !p.trouFini(it) } ?: 0) }
    var fenetre by rememberSaveable { mutableStateOf<Fenetre?>(null) }
    var saisie by rememberSaveable { mutableStateOf<Pair<Int, Champ>?>(null) }
    val quitter = { if (p.terminee) { nav.popBackStack(); Unit } else fenetre = Fenetre.QUITTER }
    fun changer(f: (Partie) -> Partie) = depot.modifier { it.modifierPartie(id, f) }
    fun inscrire(joueur: Int, champ: Champ, v: Int?) = changer { q ->
        val c = q.carteDe(joueur)!!
        when {
            champ == Champ.PREDICTION -> q.avecJeu(joueur, trou, c.reels?.get(trou), v)
            champ == Champ.COUPS && q.calculee -> q.avecJeu(joueur, trou, v, c.predictions?.get(trou))
            else -> q.avecCoups(joueur, trou, v)
        }
    }

    fun terminer() {
        changer { it.copy(terminee = true) }
        nav.navigate("carte/$id") { popUpTo("accueil") }
    }

    BackHandler(onBack = quitter)
    Page(club.parcours[p.parcours]?.nom.orEmpty(), quitter, actions = {
        IconButton({ nav.aller("reglages/$id") }) { Icon(Icons.Filled.Tune, "Modifier la partie") }
        if (!p.terminee) IconButton({ nav.aller("carte/$id") }) { Icon(Icons.Filled.TableChart, "Voir la carte") }
    }, bas = {
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Row(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton({ trou-- }, Modifier.weight(1f).height(52.dp), enabled = trou > 0) { Text("Précédent") }
                val large = Modifier.weight(1.6f).height(52.dp)
                when {
                    p.terminee && trou == p.pars.lastIndex -> Button({ nav.popBackStack() }, large) { Text("Voir la carte") }
                    !p.terminee && p.pars.indices.all(p::trouFini) -> Button(::terminer, large) { Text("Terminer la partie") }
                    trou < p.pars.lastIndex -> Button({ trou++ }, large) { Text("Trou suivant") }
                    else -> Button({ fenetre = Fenetre.TERMINER }, large) { Text("Terminer la partie") }
                }
            }
        }
    }) { marges ->
        Column(Modifier.padding(marges).fillMaxSize()) {
            Discret(resume(club, p), Modifier.padding(horizontal = 16.dp))
            ListeTrous(p, trou) { trou = it }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                TextButton({ fenetre = Fenetre.PAR }, contentPadding = PaddingValues(0.dp)) { Text("Trou ${trou + 1} · par ${p.pars[trou]}", style = MaterialTheme.typography.titleSmall) }
                if (p.pile) ChoixPiece(trou, p.piece(trou), Modifier.width(210.dp), longs = true) { v -> changer { it.avecPiece(trou, v) } }
            }
            if (p.enEquipe) Discret(
                p.cartes.groupBy { it.equipe }.toSortedMap(compareBy { it }).map { (e, membres) ->
                    "Équipe $e (${membres.joinToString(" et ") { club.nom(it.joueur) }}) : ${p.points(membres[0], trou) ?: "–"}"
                }.joinToString("\n"),
                Modifier.padding(horizontal = 16.dp),
            )
            BoxWithConstraints(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                val n = p.cartes.size
                val largeur = maxOf(if (p.prediction) 96.dp else 76.dp, (maxWidth - 16.dp) / n).coerceAtMost(if (p.prediction) 200.dp else 160.dp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp), Arrangement.Center) {
                    p.cartes.forEach { c ->
                        ColonneJoueur(club.nom(c.joueur), p, c, trou, Modifier.width(largeur), { saisie = c.joueur to it }) { champ, v ->
                            val actuel = if (champ == Champ.PREDICTION) c.predictions?.get(trou) else if (p.calculee) c.reels?.get(trou) else c.coups[trou]
                            // Retoucher le même chiffre l'efface, sauf dans une partie terminée.
                            if (actuel != v) inscrire(c.joueur, champ, v) else if (!p.terminee) inscrire(c.joueur, champ, null)
                        }
                    }
                }
            }
        }
    }

    saisie?.let { (j, champ) ->
        val c = p.carteDe(j) ?: return@let
        val titre = "${club.nom(j)}, trou ${trou + 1}"
        val fermer = { saisie = null }
        when (champ) {
            Champ.NOTE -> NoteDuTrou(titre, c.notes[trou + 1].orEmpty(), fermer) { texte -> changer { it.avecNote(j, trou, texte) }; fermer() }
            Champ.PREDICTION -> AutreNombre(titre, "Prédiction", c.predictions?.get(trou) ?: p.pars[trou], 1..99, fermer) { inscrire(j, champ, it); fermer() }
            Champ.COUPS -> AutreNombre(
                titre, if (p.calculee) "Coups réels" else "Pointage", (if (p.calculee) c.reels?.get(trou) else c.coups[trou]) ?: p.pars[trou],
                if (p.calculee) 0..99 else -99..99, fermer,
            ) { inscrire(j, champ, it); fermer() }
            Champ.FINAL -> AutreNombre(titre, "Pointage final", c.coups[trou] ?: p.pars[trou], -99..99, fermer) { inscrire(j, champ, it); fermer() }
        }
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
        Fenetre.TERMINER -> {
            val manquants = p.pars.indices.filter { !p.trouFini(it) }.map { it + 1 }
            AlertDialog(
                { fenetre = null },
                { TextButton({ fenetre = null; trou = manquants.first() - 1 }) { Text("Compléter") } },
                dismissButton = { TextButton({ fenetre = null; terminer() }) { Text("Terminer quand même") } },
                title = { Text("Il manque des informations") },
                text = { Text((if (manquants.size == 1) "Le trou ${manquants[0]} n'est pas complet." else "Ces trous ne sont pas complets : ${manquants.joinToString(", ")}.") + " Une partie incomplète ne peut pas donner de record.") },
            )
        }
        Fenetre.PAR -> AlertDialog(
            { fenetre = null },
            { TextButton({ fenetre = null }) { Text("OK") } },
            title = { Text("Par du trou ${trou + 1}") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    fun par(v: Int) = depot.modifier { it.modifierPar(id, trou, v) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        FilledTonalIconButton({ par(p.pars[trou] - 1) }, Modifier.size(52.dp), enabled = p.pars[trou] > 1) { Icon(Icons.Filled.Remove, "Un de moins") }
                        Text("${p.pars[trou]}", style = MaterialTheme.typography.headlineSmall)
                        FilledTonalIconButton({ par(p.pars[trou] + 1) }, Modifier.size(52.dp), enabled = p.pars[trou] < 9) { Icon(Icons.Filled.Add, "Un de plus") }
                    }
                    Discret("Change aussi le parcours, pour les prochaines parties.", Modifier.padding(top = 12.dp))
                }
            },
        )
        null -> Unit
    }
}

private fun resume(club: Club, p: Partie): String {
    val mode = club.mode(p).let { if (it == MODE_STANDARD.nom) "" else "$it · " }
    val m = p.meneurs() ?: return mode + "Aucun trou complété"
    val camps = m.joueurs.map { p.carteDe(it)!!.equipe ?: -it }.distinct().size
    val qui = if (camps == 1) "En tête : " else "Égalité : "
    return "$mode$qui${club.noms(m.joueurs)}, ${accord(m.coups, "coup")} après ${accord(m.trous, "trou")}"
}

@Composable
private fun ListeTrous(p: Partie, trou: Int, choisir: (Int) -> Unit) {
    val etat = rememberLazyListState((trou - 2).coerceAtLeast(0))
    LaunchedEffect(trou) { etat.animateScrollToItem((trou - 2).coerceAtLeast(0)) }
    val c = MaterialTheme.colorScheme
    LazyRow(state = etat, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(p.pars) { t, par ->
            val complet = p.trouFini(t)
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
                    Text(if (p.piece(t) > 0) "Pile" else if (p.piece(t) < 0) "Face" else "par $par", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun ColonneJoueur(nom: String, p: Partie, carte: Carte, trou: Int, modifier: Modifier, autre: (Champ) -> Unit, noter: (Champ, Int) -> Unit) {
    val final = carte.coups[trou]
    Column(modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Balle(carte.joueur)
            Text(nom, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (carte.equipe != null) {
                Discret("Équipe ${carte.equipe} : ${p.total(carte)}")
                Discret("Seul : ${carte.totalPersonnel}")
            } else {
                Discret("Total ${p.total(carte)}")
            }
        }
        val reel = if (p.calculee) carte.reels?.get(trou) else final
        if (p.calculee) {
            val prediction = carte.predictions?.get(trou)
            val auto = pointage(reel, prediction, p.piece(trou), p.prediction)
            Surface(
                { autre(Champ.FINAL) }, Modifier.fillMaxWidth().semantics { contentDescription = "$nom, corriger le pointage ${final ?: ""}" },
                shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            ) {
                Column(Modifier.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Pointage", style = MaterialTheme.typography.labelSmall)
                    Text(final?.toString() ?: "–", style = MaterialTheme.typography.titleLarge)
                    Text(
                        when {
                            final != null && auto != null && final != auto -> "corrigé ($auto)"
                            reel != null && p.prediction && prediction == null -> "prédiction ?"
                            else -> detail(reel, prediction, p.piece(trou))
                        },
                        style = MaterialTheme.typography.labelSmall, maxLines = 1,
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (p.prediction) Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                Discret("Prédit")
                Touches(1..6, carte.predictions?.get(trou), 0, "$nom, prédiction", { autre(Champ.PREDICTION) }) { noter(Champ.PREDICTION, it) }
                TextButton({ noter(Champ.PREDICTION, PREDICTION_OUBLIEE) }, contentPadding = PaddingValues(0.dp)) { Text("Oubli : $PREDICTION_OUBLIEE", maxLines = 1, softWrap = false) }
            }
            Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                if (p.calculee) Discret("Coups")
                Touches(if (p.prediction) 1..6 else 0..6, reel, p.pars[trou], nom, { autre(Champ.COUPS) }) { noter(Champ.COUPS, it) }
            }
        }
        TextButton({ autre(Champ.NOTE) }, contentPadding = PaddingValues(horizontal = 4.dp)) {
            Text(carte.notes[trou + 1] ?: "Note", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** D'où vient le pointage : `4 + 2 + 1`. */
private fun detail(reel: Int?, prediction: Int?, piece: Int): String {
    if (reel == null) return "à venir"
    val base = if (prediction == null) "$reel" else if (reel == 1 && prediction == 1) "0" else "$reel + ${abs(reel - prediction)}"
    return base + if (piece > 0) " + 1" else if (piece < 0) " − 1" else ""
}

@Composable
private fun Touches(valeurs: IntRange, choisi: Int?, par: Int, description: String, autre: () -> Unit, noter: (Int) -> Unit) {
    for (v in valeurs) Pointage("$v", choisi == v, v == par, "$description, $v") { noter(v) }
    val special = choisi != null && choisi !in valeurs
    Pointage(if (special) "$choisi" else "Autre", special, false, "$description, autre", autre)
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
private fun AutreNombre(titre: String, etiquette: String, depart: Int, plage: IntRange, annuler: () -> Unit, valider: (Int) -> Unit) {
    var texte by rememberSaveable { mutableStateOf("$depart") }
    val valeur = texte.replace('−', '-').toIntOrNull()?.takeIf { it in plage }
    AlertDialog(
        annuler,
        { TextButton({ valider(valeur!!) }, enabled = valeur != null) { Text("OK") } },
        dismissButton = { TextButton(annuler) { Text("Annuler") } },
        title = { Text(titre) },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton({ texte = "${(valeur ?: 0) - 1}" }, Modifier.size(52.dp)) { Icon(Icons.Filled.Remove, "Un de moins") }
                OutlinedTextField(
                    texte, { texte = it.take(3) }, Modifier.weight(1f), label = { Text(etiquette) }, singleLine = true, isError = valeur == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                FilledTonalIconButton({ texte = "${(valeur ?: 0) + 1}" }, Modifier.size(52.dp)) { Icon(Icons.Filled.Add, "Un de plus") }
            }
        },
    )
}

@Composable
private fun NoteDuTrou(titre: String, actuelle: String, annuler: () -> Unit, valider: (String) -> Unit) {
    var texte by rememberSaveable { mutableStateOf(actuelle) }
    AlertDialog(
        annuler,
        { TextButton({ valider(texte) }) { Text("OK") } },
        dismissButton = { TextButton(annuler) { Text("Annuler") } },
        title = { Text(titre) },
        text = {
            Column {
                OutlinedTextField(texte, { texte = it.take(20) }, label = { Text("Note") }, placeholder = { Text("+2, balle perdue…") }, singleLine = true)
                Discret("Pour mémoire seulement : elle ne change pas le pointage.", Modifier.padding(top = 6.dp))
            }
        },
    )
}
