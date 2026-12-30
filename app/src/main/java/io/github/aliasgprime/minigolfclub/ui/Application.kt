package io.github.aliasgprime.minigolfclub.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.aliasgprime.minigolfclub.BuildConfig
import io.github.aliasgprime.minigolfclub.donnees.*
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ACCUEIL = "accueil"

private enum class Onglet(val titre: String, val court: String, val icone: ImageVector) {
    CLASSEMENT("Classement", "Classement", Icons.Filled.EmojiEvents),
    JOUEURS("Joueurs et statistiques", "Joueurs", Icons.Filled.People),
    PARCOURS("Parcours", "Parcours", Icons.Filled.GolfCourse),
    MODES("Modes de jeu", "Modes", Icons.Filled.Casino),
    SPECIALES("Statistiques spéciales", "Spéciales", Icons.Filled.AutoAwesome),
}

fun NavHostController.aller(route: String) = navigate(route) { launchSingleTop = true }

@Composable
fun Application(depot: Depot, maj: MiseAJour) {
    val base by depot.base.collectAsStateWithLifecycle()
    val avis by depot.avis.collectAsStateWithLifecycle()
    val club = remember(base) { Club(base) }
    val nav = rememberNavController()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route

    LifecycleEventEffect(Lifecycle.Event.ON_START) { maj.chercherALOuverture() }

    val couleurs = remember(base) { base.joueurs.associate { it.id to couleurBalle(it.id, it.couleur) } }
    CompositionLocalProvider(LocalCouleurs provides couleurs) { NavHost(nav, ACCUEIL) {
        composable(ACCUEIL) { Accueil(club, depot, maj, nav) }
        composable("joueur/{id}") { e -> EcranJoueur(club, e.id(), depot, nav) }
        composable("parcours/{id}") { e -> EcranParcours(club, e.id(), depot, nav) }
        composable("parcours-edition/{id}") { e -> EcranEditionParcours(club, e.id(), depot, nav) }
        composable("nouvelle") { EcranNouvellePartie(club, null, depot, nav) }
        composable("reglages/{id}") { e -> EcranNouvellePartie(club, e.id(), depot, nav) }
        composable("partie/{id}?trou={trou}") { e -> EcranPartie(club, e.id(), e.arguments?.getString("trou")?.toIntOrNull(), depot, nav) }
        composable("carte/{id}") { e -> EcranCarte(club, e.id(), depot, nav) }
    } }

    // Jamais par-dessus une partie en cours.
    if (route == ACCUEIL) DialogueMiseAJour(maj)
    avis?.let { AlertDialog(depot::avisLu, { TextButton(depot::avisLu) { Text("Compris") } }, title = { Text("Base de données") }, text = { Text(it) }) }
}

private fun androidx.navigation.NavBackStackEntry.id() = arguments?.getString("id")?.toIntOrNull() ?: 0

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Accueil(club: Club, depot: Depot, maj: MiseAJour, nav: NavHostController) {
    var onglet by rememberSaveable { mutableStateOf(Onglet.CLASSEMENT) }
    val memoire = rememberSaveableStateHolder()
    BackHandler(onglet != Onglet.CLASSEMENT) { onglet = Onglet.CLASSEMENT }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(onglet.titre, maxLines = 1, overflow = TextOverflow.Ellipsis) }, actions = { MenuBase(club.base, depot, maj) })
        },
        bottomBar = {
            NavigationBar {
                Onglet.entries.forEach { o ->
                    NavigationBarItem(
                        o == onglet, { onglet = o }, { Icon(o.icone, null) },
                        label = { Text(o.court, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                { Text("Nouvelle partie") }, { Icon(Icons.Filled.Add, "Nouvelle partie") }, { nav.aller("nouvelle") },
                containerColor = MaterialTheme.colorScheme.tertiary, contentColor = MaterialTheme.colorScheme.onTertiary,
            )
        },
    ) { marges ->
        Box(Modifier.padding(marges)) {
            memoire.SaveableStateProvider(onglet.name) {
                when (onglet) {
                    Onglet.CLASSEMENT -> OngletClassement(club, nav)
                    Onglet.JOUEURS -> OngletJoueurs(club, depot, nav)
                    Onglet.PARCOURS -> OngletParcours(club, nav)
                    Onglet.MODES -> OngletModes(club, depot)
                    Onglet.SPECIALES -> OngletSpeciales(club)
                }
            }
        }
    }
}

/** Marges communes des onglets ; le bas laisse la place au bouton flottant. */
val MargesOnglet = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp)

@Composable
private fun MenuBase(base: Base, depot: Depot, maj: MiseAJour) {
    val contexte = LocalContext.current
    val portee = rememberCoroutineScope()
    var ouvert by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var aImporter by remember { mutableStateOf<Base?>(null) }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) portee.launch {
            message = try {
                contexte.ecrire(uri, FormatJson.ecrire(depot.base.value))
                "La base est exportée."
            } catch (_: Exception) {
                "L'exportation a échoué."
            }
        }
    }
    val exporterCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) portee.launch {
            message = try {
                contexte.ecrire(uri, withContext(Dispatchers.Default) { Csv.ecrire(Club(depot.base.value)) })
                "Le tableau est exporté."
            } catch (_: Exception) {
                "L'exportation a échoué."
            }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) portee.launch {
            try {
                aImporter = withContext(Dispatchers.Default) { FormatJson.lire(contexte.lire(uri)) }
            } catch (e: BaseInvalide) {
                message = e.message
            } catch (_: Exception) {
                message = "Impossible de lire ce fichier."
            }
        }
    }

    Box {
        IconButton({ ouvert = true }) { Icon(Icons.Filled.MoreVert, "Menu") }
        DropdownMenu(ouvert, { ouvert = false }) {
            DropdownMenuItem(
                { Text("Exporter la base (JSON)") },
                { ouvert = false; exporter.launch("minigolf-club-${LocalDate.now()}.json") },
                leadingIcon = { Icon(Icons.Filled.Upload, null) },
            )
            DropdownMenuItem(
                { Text("Importer une base (JSON)") },
                // Certains gestionnaires de fichiers ne reconnaissent pas le type JSON.
                { ouvert = false; importer.launch(arrayOf("*/*")) },
                leadingIcon = { Icon(Icons.Filled.Download, null) },
            )
            DropdownMenuItem(
                { Text("Exporter pour Excel (CSV)") },
                { ouvert = false; exporterCsv.launch("minigolf-club-${LocalDate.now()}.csv") },
                leadingIcon = { Icon(Icons.Filled.TableChart, null) },
            )
            DropdownMenuItem(
                { Text("Chercher une mise à jour") },
                { ouvert = false; maj.chercher(manuel = true) },
                leadingIcon = { Icon(Icons.Filled.SystemUpdate, null) },
            )
            Discret("Version ${BuildConfig.VERSION_NAME}", Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
        }
    }
    message?.let { AlertDialog({ message = null }, { TextButton({ message = null }) { Text("OK") } }, text = { Text(it) }) }
    aImporter?.let { nouvelle ->
        Confirmation(
            "Remplacer la base ?",
            "Le fichier contient ${accord(nouvelle.joueurs.size, "joueur")}, ${nouvelle.parcours.size} parcours et " +
                "${accord(nouvelle.parties.size, "partie")}.\n\nIl remplacera ta base actuelle : ${accord(base.joueurs.size, "joueur")}, " +
                "${base.parcours.size} parcours et ${accord(base.parties.size, "partie")}. Exporte-la d'abord si tu veux la garder.",
            "Remplacer", { aImporter = null },
        ) {
            aImporter = null
            portee.launch {
                message = try {
                    withContext(Dispatchers.IO) { depot.remplacer(nouvelle) }
                    "La base est importée."
                } catch (_: Exception) {
                    "L'importation a échoué. Ta base n'a pas changé."
                }
            }
        }
    }
}

private suspend fun Context.lire(uri: Uri) = withContext(Dispatchers.IO) {
    contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
}

private suspend fun Context.ecrire(uri: Uri, texte: String) = withContext(Dispatchers.IO) {
    contentResolver.openOutputStream(uri, "wt")!!.use { it.write(texte.toByteArray()) }
}

@Composable
private fun DialogueMiseAJour(maj: MiseAJour) {
    val etat by maj.etat.collectAsStateWithLifecycle()
    when (val e = etat) {
        EtatMaj.Rien -> Unit
        is EtatMaj.Info -> AlertDialog(maj::fermer, { TextButton(maj::fermer) { Text("OK") } }, title = { Text("Mise à jour") }, text = { Text(e.message) })
        is EtatMaj.Disponible -> AlertDialog(
            maj::fermer,
            { Button({ maj.installer(e.version) }) { Text("Mettre à jour") } },
            dismissButton = { TextButton(maj::fermer) { Text("Plus tard") } },
            title = { Text("Version ${e.version.numero} disponible") },
            text = {
                Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                    Text("Tu as la version ${BuildConfig.VERSION_NAME}. Tes parties seront conservées.")
                    if (e.version.notes.isNotEmpty()) Text(e.version.notes, Modifier.padding(top = 12.dp))
                }
            },
        )
        is EtatMaj.Telechargement -> AlertDialog(
            {}, {},
            title = { Text("Téléchargement…") },
            text = { LinearProgressIndicator({ e.pourcent / 100f }, Modifier.fillMaxWidth()) },
        )
        is EtatMaj.Echec -> AlertDialog(
            maj::fermer,
            { Button({ maj.installer(e.version) }) { Text("Réessayer") } },
            dismissButton = { TextButton(maj::fermer) { Text("Plus tard") } },
            title = { Text("La mise à jour a échoué") },
            text = { Text("Vérifie ta connexion Internet, puis réessaie.") },
        )
    }
}
