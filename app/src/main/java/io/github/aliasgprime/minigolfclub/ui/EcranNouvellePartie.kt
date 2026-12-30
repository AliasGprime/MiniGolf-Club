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
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import io.github.aliasgprime.minigolfclub.donnees.*
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

@Composable
fun EcranNouvellePartie(club: Club, depot: Depot, nav: NavHostController) {
    // Reprend l'endroit, les joueurs et leur ordre de la dernière partie créée. Le mode revient à Standard.
    val derniere = remember { club.base.parties.maxByOrNull { it.id } }
    var lieu by rememberSaveable { mutableStateOf(derniere?.parcours ?: club.base.parcours.singleOrNull()?.id) }
    var ordre by rememberSaveable { mutableStateOf(derniere?.cartes?.map { it.joueur }.orEmpty()) }
    var mode by rememberSaveable { mutableIntStateOf(ID_STANDARD) }
    var date by rememberSaveable { mutableStateOf(LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES)) }
    val parcours = club.parcours[lieu]

    Page("Nouvelle partie", { nav.popBackStack() }, bas = {
        BarreAction("Commencer", parcours != null && ordre.isNotEmpty()) {
            val id = club.base.prochainePartie()
            depot.modifier { it.creerPartie(id, parcours!!.id, mode, date, ordre) }
            nav.navigate("partie/$id") { popUpTo("accueil") }
        }
    }) { marges ->
        Column(
            Modifier.padding(marges).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Cadre("Endroit") {
                if (club.base.parcours.isEmpty()) {
                    Vide("Il faut d'abord un parcours.")
                    Button({ nav.aller("parcours-edition/0") }) { Text("Ajouter un parcours") }
                } else {
                    Choix("Parcours", club.base.parcours.sortedBy { it.nom.lowercase() }, parcours, { it?.nom ?: "Choisir" }, Modifier.fillMaxWidth()) { lieu = it?.id }
                    if (parcours != null) Discret("${parcours.pars.size} trous · par ${parcours.pars.sum()}", Modifier.padding(top = 4.dp))
                }
            }
            Cadre("Joueurs") {
                if (club.base.joueurs.isEmpty()) Vide("Ajoute d'abord tes joueurs dans la page Joueurs.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    club.base.joueurs.sortedBy { it.nom.lowercase() }.forEach { j ->
                        val choisi = j.id in ordre
                        FilterChip(choisi, { ordre = if (choisi) ordre - j.id else ordre + j.id }, { Text(j.nom) }, leadingIcon = { Balle(j.id, 12.dp) })
                    }
                }
                if (ordre.size > 1) {
                    Text("Ordre de jeu", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall)
                    fun echanger(i: Int, k: Int) { ordre = ordre.toMutableList().apply { add(k, removeAt(i)) } }
                    ordre.forEachIndexed { i, id ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${i + 1}", Modifier.width(28.dp), style = MaterialTheme.typography.titleMedium)
                            NomJoueur(id, club.nom(id), Modifier.weight(1f))
                            IconButton({ echanger(i, i - 1) }, enabled = i > 0) { Icon(Icons.Filled.KeyboardArrowUp, "Monter ${club.nom(id)}") }
                            IconButton({ echanger(i, i + 1) }, enabled = i < ordre.lastIndex) { Icon(Icons.Filled.KeyboardArrowDown, "Descendre ${club.nom(id)}") }
                        }
                    }
                }
            }
            Cadre("Mode de jeu") {
                Choix("Mode", club.base.modes, club.modes[mode], { it?.nom.orEmpty() }, Modifier.fillMaxWidth()) { mode = it!!.id }
                club.modes[mode]?.regles?.takeIf { it.isNotBlank() }?.let { Discret(it, Modifier.padding(top = 6.dp)) }
            }
            Cadre("Date et heure") { ChoixDate(date) { date = it } }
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
