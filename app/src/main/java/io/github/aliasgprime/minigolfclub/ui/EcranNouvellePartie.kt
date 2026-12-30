package io.github.aliasgprime.minigolfclub.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import io.github.aliasgprime.minigolfclub.donnees.*
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/** Création d'une partie ou, avec [id], correction des réglages d'une partie existante. */
@Composable
fun EcranNouvellePartie(club: Club, id: Int?, depot: Depot, nav: NavHostController) {
    val existante = id?.let { club.parties[it] ?: return }
    // Reprend l'endroit, les joueurs, leur ordre et leurs équipes de la dernière partie créée. Le mode revient à Standard.
    val modele = remember { existante ?: club.base.parties.maxByOrNull { it.id } }
    var lieu by rememberSaveable { mutableStateOf(modele?.parcours ?: club.base.parcours.singleOrNull()?.id) }
    var ordre by rememberSaveable { mutableStateOf(modele?.cartes?.map { it.joueur } ?: club.base.joueurs.filter { it.frequent }.map { it.id }) }
    var mode by rememberSaveable { mutableIntStateOf(existante?.mode ?: ID_STANDARD) }
    var date by rememberSaveable { mutableStateOf(existante?.date ?: LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES)) }
    var note by rememberSaveable { mutableStateOf(existante?.note.orEmpty()) }
    var optionPile by rememberSaveable { mutableStateOf(existante != null && existante.pile && club.modes[existante.mode]?.pile != true) }
    var pieces by rememberSaveable { mutableStateOf(existante?.pieces.orEmpty()) }
    var enEquipe by rememberSaveable { mutableStateOf(existante?.enEquipe == true) }
    var choixEquipes by rememberSaveable { mutableStateOf(modele?.cartes.orEmpty().mapNotNull { c -> c.equipe?.let { c.joueur to it } }.toMap()) }
    val parcours = club.parcours[lieu]
    val pile = club.modes[mode]?.pile == true || optionPile
    val equipes = ordre.mapIndexed { i, j -> j to (choixEquipes[j] ?: (i / 2 + 1)) }.toMap()
    // Une partie déjà jouée garde son nombre de trous, même si le parcours a changé depuis.
    val trous = if (existante != null && lieu == existante.parcours) existante.pars.size else parcours?.pars?.size ?: 0

    fun valider() {
        val r = Reglages(parcours!!.id, mode, date, note.trim(), optionPile, pieces, if (enEquipe) equipes else emptyMap())
        if (existante != null) {
            depot.modifier { it.modifierReglages(existante.id, r) }
            nav.popBackStack()
        } else {
            val nouvelle = club.base.prochainePartie()
            depot.modifier { it.creerPartie(nouvelle, r, ordre) }
            nav.navigate("partie/$nouvelle") { popUpTo("accueil") }
        }
    }

    Page(if (existante == null) "Nouvelle partie" else "Modifier la partie", { nav.popBackStack() }, bas = {
        BarreAction(if (existante == null) "Commencer" else "Enregistrer", parcours != null && ordre.isNotEmpty(), ::valider)
    }) { marges ->
        Column(
            Modifier.padding(marges).consumeWindowInsets(marges).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Cadre("Endroit") {
                if (club.base.parcours.isEmpty()) {
                    Vide("Il faut d'abord un parcours.")
                    Button({ nav.aller("parcours-edition/0") }) { Text("Ajouter un parcours") }
                } else {
                    Choix("Parcours", club.base.parcours.sortedBy { it.nom.lowercase() }, parcours, { it?.nom ?: "Choisir" }, Modifier.fillMaxWidth()) { lieu = it?.id }
                    if (parcours != null) Discret("${parcours.pars.size} trous · par ${parcours.pars.sum()}", Modifier.padding(top = 4.dp))
                    if (existante != null && trous < existante.pars.size) {
                        Text("Ce parcours a moins de trous : les pointages en trop seront effacés.", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            if (existante == null) Cadre("Joueurs") { ChoixJoueurs(club, ordre) { ordre = it } }
            Cadre("Mode de jeu") {
                Choix("Mode", club.base.modes, club.modes[mode], { it?.nom.orEmpty() }, Modifier.fillMaxWidth()) { mode = it!!.id }
                club.modes[mode]?.regles?.takeIf { it.isNotBlank() }?.let { Discret(it, Modifier.padding(top = 6.dp, bottom = 6.dp)) }
                if (club.modes[mode]?.pile != true) {
                    Interrupteur("Ajouter Pile ou Face", "Pile ajoute 1 au pointage du trou, face enlève 1.", optionPile) { optionPile = it }
                }
                if (ordre.size > 1) {
                    Interrupteur("Jouer en équipe", "Seul le meilleur pointage de l'équipe compte à chaque trou. Tous les coéquipiers en un coup : 0.", enEquipe) { enEquipe = it }
                }
            }
            if (enEquipe && ordre.size > 1) Cadre("Équipes") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    fun parPaires(l: List<Int>) { choixEquipes = l.mapIndexed { i, j -> j to i / 2 + 1 }.toMap() }
                    AssistChip({ parPaires(ordre) }, { Text("Par paires") })
                    AssistChip({ parPaires(ordre.shuffled()) }, { Text("Au hasard") })
                }
                val nombre = maxOf(2, (ordre.size + 1) / 2, equipes.values.max())
                ordre.forEach { j ->
                    NomJoueur(j, club.nom(j), Modifier.padding(top = 8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (e in 1..nombre) FilterChip(equipes[j] == e, { choixEquipes = equipes + (j to e) }, { Text("Équipe $e") })
                    }
                }
            }
            if (pile && trous > 0) Cadre("Résultats des pièces") {
                Discret("Inscris le résultat du lancer pour chaque trou. Tu peux aussi le faire pendant la partie.")
                val moitie = (trous + 1) / 2
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    listOf(0 until moitie, moitie until trous).forEach { colonne ->
                        Column(Modifier.weight(1f)) {
                            colonne.forEach { t ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("${t + 1}", Modifier.width(26.dp), style = MaterialTheme.typography.titleMedium)
                                    ChoixPiece(t, pieces.getOrElse(t) { 0 }, Modifier.weight(1f)) { v -> pieces = List(trous) { if (it == t) v else pieces.getOrElse(it) { 0 } } }
                                }
                            }
                        }
                    }
                }
                val faites = (0 until trous).count { pieces.getOrElse(it) { 0 } != 0 }
                Discret("$faites sur $trous inscrites", Modifier.padding(top = 4.dp))
            }
            Cadre("Date et heure") { ChoixDate(date) { date = it } }
            OutlinedTextField(
                note, { note = it.take(200) }, Modifier.fillMaxWidth(), label = { Text("Note (facultatif)") },
                placeholder = { Text("Soirée d'été, revanche…") }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
        }
    }
}

@Composable
private fun ChoixJoueurs(club: Club, ordre: List<Int>, changer: (List<Int>) -> Unit) {
    if (club.base.joueurs.isEmpty()) Vide("Ajoute d'abord tes joueurs dans la page Joueurs.")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        club.base.joueurs.sortedWith(compareBy({ it.masque }, { !it.frequent }, { it.nom.lowercase() })).forEach { j ->
            val choisi = j.id in ordre
            FilterChip(choisi, { changer(if (choisi) ordre - j.id else ordre + j.id) }, { Text(j.nom) }, leadingIcon = { Balle(j.id, 12.dp) })
        }
    }
    if (ordre.size > 1) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Ordre de jeu", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            TextButton({ changer(ordre.shuffled()) }) { Text("Mélanger") }
        }
        fun deplacer(i: Int, k: Int) = changer(ordre.toMutableList().apply { add(k, removeAt(i)) })
        ordre.forEachIndexed { i, id ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", Modifier.width(28.dp), style = MaterialTheme.typography.titleMedium)
                NomJoueur(id, club.nom(id), Modifier.weight(1f))
                IconButton({ deplacer(i, i - 1) }, enabled = i > 0) { Icon(Icons.Filled.KeyboardArrowUp, "Monter ${club.nom(id)}") }
                IconButton({ deplacer(i, i + 1) }, enabled = i < ordre.lastIndex) { Icon(Icons.Filled.KeyboardArrowDown, "Descendre ${club.nom(id)}") }
            }
        }
    }
}

/** Retoucher le côté choisi l'efface. */
@Composable
fun ChoixPiece(trou: Int, piece: Int, modifier: Modifier = Modifier, longs: Boolean = false, choisir: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier) {
        listOf(1 to "Pile", -1 to "Face").forEachIndexed { i, (v, nom) ->
            SegmentedButton(
                piece == v, { choisir(if (piece == v) 0 else v) }, SegmentedButtonDefaults.itemShape(i, 2),
                Modifier.semantics { contentDescription = "Trou ${trou + 1}, $nom" }, icon = {},
            ) { Text(if (longs) "$nom ${if (v > 0) "+1" else "−1"}" else nom, maxLines = 1, softWrap = false) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoixDate(date: LocalDateTime, changer: (LocalDateTime) -> Unit) {
    var jour by rememberSaveable { mutableStateOf(false) }
    var heure by rememberSaveable { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ jour = true }, Modifier.weight(1.5f)) { Text(date.jour(), maxLines = 1) }
        OutlinedButton({ heure = true }, Modifier.weight(1f)) { Text(date.heure(), maxLines = 1) }
    }
    if (jour) {
        // Le calendrier de Material travaille en UTC.
        val etat = rememberDatePickerState(date.toLocalDate().atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog({ jour = false }, {
            TextButton({
                etat.selectedDateMillis?.let {
                    val choisi: LocalDate = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    changer(choisi.atTime(date.toLocalTime()))
                }
                jour = false
            }) { Text("OK") }
        }, dismissButton = { TextButton({ jour = false }) { Text("Annuler") } }) { DatePicker(etat) }
    }
    if (heure) {
        val etat = rememberTimePickerState(date.hour, date.minute, true)
        AlertDialog(
            { heure = false },
            { TextButton({ changer(date.withHour(etat.hour).withMinute(etat.minute)); heure = false }) { Text("OK") } },
            dismissButton = { TextButton({ heure = false }) { Text("Annuler") } },
            title = { Text("Heure de la partie") },
            text = { TimePicker(etat) },
        )
    }
}
