@file:OptIn(ExperimentalSerializationApi::class)

package io.github.aliasgprime.minigolfclub.donnees

import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.EncodeDefault.Mode.NEVER
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json

/**
 * Les noms des champs sont ceux du fichier JSON : les renommer casserait les bases existantes.
 * Les champs `NEVER` ne sont écrits que s'ils servent, pour garder le fichier lisible.
 */
@Serializable
data class Base(
    val version: Int = VERSION_FORMAT,
    val joueurs: List<Joueur> = emptyList(),
    val parcours: List<Parcours> = emptyList(),
    val modes: List<Mode> = MODES_DE_BASE,
    val parties: List<Partie> = emptyList(),
)

/** Un joueur masqué garde ses parties, mais ne compte dans aucun classement. [couleur] : `#RRGGBB`. */
@Serializable
data class Joueur(
    val id: Int,
    val nom: String,
    @EncodeDefault(NEVER) val surnom: String = "",
    @EncodeDefault(NEVER) val couleur: String? = null,
    @EncodeDefault(NEVER) val frequent: Boolean = false,
    @EncodeDefault(NEVER) val masque: Boolean = false,
)

@Serializable
data class Parcours(val id: Int, val nom: String, val ville: String = "", val pars: List<Int>)

/** [cle] désigne un mode fourni avec l'application, dont la carte de pointage est adaptée. */
@Serializable
data class Mode(val id: Int, val nom: String, val regles: String = "", @EncodeDefault(NEVER) val cle: String? = null) {
    val pile get() = cle == CLE_PILE || cle == CLE_PREDICTION_PILE
    val prediction get() = cle == CLE_PREDICTION || cle == CLE_PREDICTION_PILE
    val fourni get() = id == ID_STANDARD || cle != null
}

/**
 * [pars] est une copie de ceux du parcours : une carte jouée ne change pas quand le parcours change.
 * [pieces] : 1 pour pile, -1 pour face, 0 si la pièce n'est pas encore lancée.
 */
@Serializable
data class Partie(
    val id: Int,
    val parcours: Int,
    val mode: Int,
    @Serializable(with = DateSerializer::class) val date: LocalDateTime,
    val terminee: Boolean = false,
    @EncodeDefault(NEVER) val note: String = "",
    @EncodeDefault(NEVER) val pile: Boolean = false,
    @EncodeDefault(NEVER) val prediction: Boolean = false,
    val pars: List<Int>,
    @EncodeDefault(NEVER) val pieces: List<Int> = emptyList(),
    val cartes: List<Carte>,
) {
    /** Le pointage se calcule à partir des coups réels. */
    val calculee get() = pile || prediction
    val enEquipe get() = cartes.any { it.equipe != null }
    fun piece(trou: Int) = if (pile) pieces.getOrElse(trou) { 0 } else 0
}

/**
 * Une carte par joueur, dans l'ordre de jeu. `null` : trou pas encore joué.
 * [coups] est le pointage inscrit ; [reels] les coups vraiment joués, dans un mode calculé.
 * [notes] : numéro du trou (à partir de 1) et texte libre, comme `+2`.
 */
@Serializable
data class Carte(
    val joueur: Int,
    @EncodeDefault(NEVER) val equipe: Int? = null,
    val coups: List<Int?>,
    @EncodeDefault(NEVER) val predictions: List<Int?>? = null,
    @EncodeDefault(NEVER) val reels: List<Int?>? = null,
    @EncodeDefault(NEVER) val notes: Map<Int, String> = emptyMap(),
)

const val VERSION_FORMAT = 2
const val ID_STANDARD = 1
const val CLE_PILE = "pile"
const val CLE_PREDICTION = "prediction"
const val CLE_PREDICTION_PILE = "prediction_pile"
const val PREDICTION_OUBLIEE = 4

private const val REGLE_PREDICTION =
    "Avant de jouer un trou, chaque joueur prédit son nombre de coups. S'il fait sa prédiction ou mieux, il marque sa prédiction. " +
        "S'il la dépasse, il ajoute l'écart à ses coups : 4 coups pour 2 prédits donnent 6. Un trou d'un coup prédit et réussi vaut 0. " +
        "Une prédiction oubliée compte comme 4. Pas de limite de 6."

val MODE_STANDARD = Mode(
    ID_STANDARD,
    "Standard",
    "Les règles classiques du mini-golf. On joue les trous dans l'ordre et on compte tous les coups.",
)
val MODES_DE_BASE = listOf(
    MODE_STANDARD,
    Mode(2, "Pile ou Face", "Avant la partie, on lance une pièce pour chaque trou. Pile ajoute 1 au pointage du trou, face enlève 1.", CLE_PILE),
    Mode(3, "Prédiction", REGLE_PREDICTION, CLE_PREDICTION),
    Mode(4, "Prédiction / Pile ou Face", "On lance une pièce pour chaque trou : pile ajoute 1, face enlève 1. $REGLE_PREDICTION", CLE_PREDICTION_PILE),
)

object DateSerializer : KSerializer<LocalDateTime> {
    override val descriptor = PrimitiveSerialDescriptor("date", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDateTime) =
        encoder.encodeString(value.truncatedTo(ChronoUnit.MINUTES).toString())
    override fun deserialize(decoder: Decoder): LocalDateTime = LocalDateTime.parse(decoder.decodeString())
}

class BaseInvalide(message: String) : Exception(message)

object FormatJson {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
        allowTrailingComma = true
    }

    // Une chaîne JSON ne contient jamais de vrai saut de ligne : seules les listes de nombres correspondent.
    private val listeDeNombres = Regex("""\[\s*\n[\s\d,nul-]*]""")

    /** JSON indenté, avec chaque liste de pointages sur une seule ligne pour se modifier à la main. */
    fun ecrire(base: Base): String = listeDeNombres.replace(json.encodeToString(Base.serializer(), base)) {
        it.value.replace(Regex("\\s+"), "").replace(",", ", ")
    }

    /** @throws BaseInvalide avec un message à montrer tel quel. */
    fun lire(texte: String): Base {
        val lue = try {
            json.decodeFromString(Base.serializer(), texte.removePrefix("\uFEFF"))
        } catch (e: Exception) {
            throw BaseInvalide("Le fichier n'est pas une base MiniGolf Club lisible.\n${e.message?.lineSequence()?.firstOrNull().orEmpty()}")
        }
        probleme(lue)?.let { throw BaseInvalide(it) }
        return lue.copy(version = VERSION_FORMAT, modes = avecModesDeBase(lue.modes))
    }

    private fun avecModesDeBase(modes: List<Mode>): List<Mode> {
        // Le nom et les règles des modes fournis viennent toujours de l'application.
        val liste = modes.map { m -> MODES_DE_BASE.firstOrNull { if (it.cle == null) m.id == it.id else m.cle == it.cle }?.copy(id = m.id) ?: m }.toMutableList()
        if (liste.none { it.id == ID_STANDARD }) liste.add(0, MODE_STANDARD)
        for (m in MODES_DE_BASE) {
            if (m.cle == null || liste.any { it.cle == m.cle }) continue
            val memeNom = liste.indexOfFirst { it.cle == null && it.id != ID_STANDARD && it.nom.equals(m.nom, ignoreCase = true) }
            if (memeNom >= 0) liste[memeNom] = m.copy(id = liste[memeNom].id) else liste += m.copy(id = suivant(liste.map { it.id }))
        }
        return liste
    }

    private fun probleme(b: Base): String? {
        if (b.version > VERSION_FORMAT) return "Ce fichier vient d'une version plus récente de l'application. Mets l'application à jour."
        fun doublon(quoi: String, ids: List<Int>) =
            ids.groupBy { it }.entries.firstOrNull { it.value.size > 1 }?.let { "Deux $quoi ont le même id : ${it.key}." }
        doublon("joueurs", b.joueurs.map { it.id })?.let { return it }
        doublon("parcours", b.parcours.map { it.id })?.let { return it }
        doublon("modes", b.modes.map { it.id })?.let { return it }
        doublon("parties", b.parties.map { it.id })?.let { return it }
        b.parcours.firstOrNull { it.pars.isEmpty() }?.let { return "Le parcours « ${it.nom} » n'a aucun trou." }

        val joueurs = b.joueurs.map { it.id }.toSet()
        val parcours = b.parcours.map { it.id }.toSet()
        val modes = b.modes.map { it.id }.toSet() + ID_STANDARD
        for (p in b.parties) {
            val ou = "Partie ${p.id}"
            if (p.parcours !in parcours) return "$ou : le parcours ${p.parcours} n'existe pas."
            if (p.mode !in modes) return "$ou : le mode ${p.mode} n'existe pas."
            if (p.pars.isEmpty() || p.cartes.isEmpty()) return "$ou : il manque les pars ou les cartes."
            if (p.pieces.any { it !in -1..1 }) return "$ou : une pièce vaut 1 (pile), -1 (face) ou 0."
            if (p.cartes.distinctBy { it.joueur }.size != p.cartes.size) return "$ou : un joueur apparaît deux fois."
            for (c in p.cartes) {
                if (c.joueur !in joueurs) return "$ou : le joueur ${c.joueur} n'existe pas."
                if (c.coups.size != p.pars.size) return "$ou : le joueur ${c.joueur} a ${c.coups.size} pointages pour ${p.pars.size} trous."
                if (listOfNotNull(c.reels, c.predictions).any { it.size != p.pars.size }) return "$ou : le joueur ${c.joueur} n'a pas ${p.pars.size} coups réels ou prédictions."
            }
        }
        return null
    }
}

private fun suivant(ids: List<Int>) = (ids.maxOrNull() ?: 0) + 1

fun Base.ajouterJoueur(joueur: Joueur) = copy(joueurs = joueurs + joueur.copy(id = suivant(joueurs.map { it.id })))

fun Base.modifierJoueur(joueur: Joueur) = copy(joueurs = joueurs.map { if (it.id == joueur.id) joueur else it })

fun Base.ajouterMode(nom: String, regles: String) = copy(modes = modes + Mode(suivant(modes.map { it.id }), nom, regles))

fun Base.modifierMode(mode: Mode) = copy(modes = modes.map { if (it.id == mode.id) mode else it })

fun Base.ajouterParcours(nom: String, ville: String, pars: List<Int>) =
    copy(parcours = parcours + Parcours(suivant(parcours.map { it.id }), nom, ville, pars))

/** Vaut pour les prochaines parties : les cartes déjà jouées gardent leurs pars. */
fun Base.modifierParcours(nouveau: Parcours) = copy(parcours = parcours.map { if (it.id == nouveau.id) nouveau else it })

fun Base.prochainePartie() = suivant(parties.map { it.id })

fun Base.modifierPartie(id: Int, f: (Partie) -> Partie) = copy(parties = parties.map { if (it.id == id) f(it) else it })

/** Ce qui se choisit à la création d'une partie et se corrige ensuite. [equipes] : joueur vers numéro d'équipe. */
data class Reglages(
    val parcours: Int,
    val mode: Int,
    val date: LocalDateTime,
    val note: String = "",
    val optionPile: Boolean = false,
    val pieces: List<Int> = emptyList(),
    val equipes: Map<Int, Int> = emptyMap(),
)

fun Base.creerPartie(id: Int, r: Reglages, joueursEnOrdre: List<Int>): Base {
    val pars = parcours.first { it.id == r.parcours }.pars
    val vide = Partie(id, r.parcours, r.mode, r.date, pars = pars, cartes = joueursEnOrdre.map { Carte(it, coups = List(pars.size) { null }) })
    return copy(parties = parties + vide).modifierReglages(id, r)
}

/** Change les réglages d'une partie sans perdre les pointages, recalculés si la règle change. */
fun Base.modifierReglages(id: Int, r: Reglages): Base = modifierPartie(id) { p ->
    val m = modes.first { it.id == r.mode }
    val pars = if (r.parcours == p.parcours) p.pars else parcours.first { it.id == r.parcours }.pars
    val n = pars.size
    fun <T> List<T?>.ajuster() = List(n) { getOrNull(it) }
    val nouvelle = p.copy(
        parcours = r.parcours, mode = r.mode, date = r.date, note = r.note, pars = pars,
        pile = m.pile || r.optionPile,
        prediction = m.prediction,
        // Pièces et prédictions restent même quand le mode ne s'en sert plus : on peut revenir en arrière.
        pieces = if (r.pieces.any { it != 0 }) List(n) { r.pieces.getOrElse(it) { 0 } } else emptyList(),
    )
    val memeRegle = nouvelle.pile == p.pile && nouvelle.prediction == p.prediction
    nouvelle.copy(
        cartes = p.cartes.map { c ->
            // Les coups joués ne changent pas ; seul le pointage qu'on en tire dépend de la règle.
            val joues = (if (p.calculee) c.reels ?: c.coups else c.coups).ajuster()
            val predictions = c.predictions?.ajuster()
            c.copy(
                equipe = r.equipes[c.joueur],
                reels = joues.takeIf { nouvelle.calculee },
                predictions = predictions ?: if (nouvelle.prediction) List(n) { null } else null,
                notes = c.notes.filterKeys { it <= n },
                coups = List(n) { t ->
                    if (memeRegle && nouvelle.piece(t) == p.piece(t)) c.coups.getOrNull(t)
                    else if (nouvelle.calculee) pointage(joues[t], predictions?.get(t), nouvelle.piece(t), nouvelle.prediction)
                    else joues[t]
                },
            )
        },
    )
}

/** Change le par d'un trou pour cette partie et pour les prochaines à ce parcours. */
fun Base.modifierPar(partieId: Int, trou: Int, par: Int): Base {
    fun List<Int>.avec() = mapIndexed { i, v -> if (i == trou) par else v }
    val partie = parties.first { it.id == partieId }
    return modifierPartie(partieId) { it.copy(pars = it.pars.avec()) }
        .copy(parcours = parcours.map { if (it.id == partie.parcours && it.pars.size == partie.pars.size) it.copy(pars = it.pars.avec()) else it })
}

/** Pointage d'un trou à partir des coups joués. `null` tant qu'il manque les coups ou la prédiction. */
fun pointage(reel: Int?, prediction: Int?, piece: Int, avecPrediction: Boolean): Int? {
    if (reel == null) return null
    if (!avecPrediction) return reel + piece
    if (prediction == null) return null
    return (if (reel == 1 && prediction == 1) 0 else reel + abs(reel - prediction)) + piece
}

private fun Partie.surCarte(joueur: Int, f: (Carte) -> Carte) = copy(cartes = cartes.map { if (it.joueur == joueur) f(it) else it })

private fun List<Int?>?.avec(trou: Int, valeur: Int?, taille: Int) = List(taille) { if (it == trou) valeur else this?.getOrNull(it) }

/** Inscrit un pointage tel quel, même dans un mode calculé. */
fun Partie.avecCoups(joueur: Int, trou: Int, coups: Int?) = surCarte(joueur) { it.copy(coups = it.coups.avec(trou, coups, pars.size)) }

/** Inscrit ce qui a été joué et en tire le pointage. */
fun Partie.avecJeu(joueur: Int, trou: Int, reel: Int?, prediction: Int?) = surCarte(joueur) {
    it.copy(
        reels = it.reels.avec(trou, reel, pars.size),
        predictions = if (this.prediction) it.predictions.avec(trou, prediction, pars.size) else it.predictions,
        coups = it.coups.avec(trou, pointage(reel, prediction, piece(trou), this.prediction), pars.size),
    )
}

fun Partie.avecPiece(trou: Int, piece: Int): Partie {
    val nouvelle = copy(pieces = List(pars.size) { if (it == trou) piece else pieces.getOrElse(it) { 0 } })
    return cartes.fold(nouvelle) { p, c -> if (c.reels?.get(trou) == null) p else p.avecJeu(c.joueur, trou, c.reels[trou], c.predictions?.get(trou)) }
}

fun Partie.avecNote(joueur: Int, trou: Int, note: String) = surCarte(joueur) {
    it.copy(notes = if (note.isBlank()) it.notes - (trou + 1) else it.notes + (trou + 1 to note.trim()))
}
