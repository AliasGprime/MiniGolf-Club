package io.github.aliasgprime.minigolfclub.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.aliasgprime.minigolfclub.donnees.*

@Composable
fun OngletModes(club: Club, depot: Depot) {
    var edition by rememberSaveable { mutableStateOf<Int?>(null) } // 0 : nouveau mode
    var aSupprimer by rememberSaveable { mutableStateOf<Int?>(null) }
    LazyColumn(contentPadding = MargesOnglet, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Cadre("Ajouter un mode de jeu") {
                Discret("Un mode ajouté ici garde le pointage normal : tu décris ses règles, et les statistiques le suivent à part.")
                Spacer(Modifier.height(8.dp))
                Button({ edition = 0 }) {
                    Icon(Icons.Filled.Add, null)
                    Text("Nouveau mode", Modifier.padding(start = 8.dp))
                }
            }
        }
        item {
            Cadre("Options de partie") {
                Text("Elles s'ajoutent à n'importe quel mode, à la création d'une partie.", style = MaterialTheme.typography.bodyMedium)
                Text("Pile ou Face : pile ajoute 1 au pointage du trou, face enlève 1.", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
                Text(
                    "En équipe : seul le meilleur pointage de l'équipe compte à chaque trou. Si tous les coéquipiers font un trou d'un coup, l'équipe marque 0. " +
                        "Une victoire va à chacun des coéquipiers.",
                    Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        items(club.base.modes, { it.id }) { m ->
            val n = club.base.parties.count { it.mode == m.id }
            Cadre(null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.nom, style = MaterialTheme.typography.titleMedium)
                        Discret(accord(n, "partie") + if (m.cle != null) " · pointage automatique" else "")
                    }
                    if (!m.fourni) {
                        IconButton({ edition = m.id }) { Icon(Icons.Filled.Edit, "Modifier ${m.nom}") }
                        if (n == 0) IconButton({ aSupprimer = m.id }) { Icon(Icons.Filled.Delete, "Supprimer ${m.nom}") }
                    }
                }
                if (m.regles.isNotBlank()) Text(m.regles, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }

    edition?.let { id ->
        val existant = club.modes[id]
        var nom by rememberSaveable { mutableStateOf(existant?.nom.orEmpty()) }
        var regles by rememberSaveable { mutableStateOf(existant?.regles.orEmpty()) }
        val pris = club.base.modes.any { it.id != id && it.nom.equals(nom.trim(), ignoreCase = true) }
        AlertDialog(
            { edition = null },
            {
                TextButton({
                    val n = nom.trim()
                    val r = regles.trim()
                    depot.modifier { if (existant == null) it.ajouterMode(n, r) else it.modifierMode(existant.copy(nom = n, regles = r)) }
                    edition = null
                }, enabled = nom.isNotBlank() && !pris) { Text("Enregistrer") }
            },
            dismissButton = { TextButton({ edition = null }) { Text("Annuler") } },
            title = { Text(if (existant == null) "Nouveau mode" else "Modifier le mode") },
            text = {
                val clavier = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        nom, { nom = it }, label = { Text("Nom") }, singleLine = true, isError = pris,
                        supportingText = if (pris) ({ Text("Ce mode existe déjà") }) else null, keyboardOptions = clavier,
                    )
                    OutlinedTextField(regles, { regles = it }, label = { Text("Règles") }, minLines = 3, maxLines = 7, keyboardOptions = clavier)
                }
            },
        )
    }
    aSupprimer?.let { id ->
        Confirmation("Supprimer ${club.modes[id]?.nom} ?", "Aucune partie n'a été jouée dans ce mode.", "Supprimer", { aSupprimer = null }) {
            aSupprimer = null
            depot.modifier { b -> b.copy(modes = b.modes.filter { it.id != id }) }
        }
    }
}
