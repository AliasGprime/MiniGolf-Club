package io.github.aliasgprime.minigolfclub.donnees

import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json

/** Les noms des champs sont ceux du fichier JSON : les renommer casserait les bases existantes. */
@Serializable
data class Base(
    val version: Int = VERSION_FORMAT,
    val joueurs: List<Joueur> = emptyList(),
    val parcours: List<Parcours> = emptyList(),
    val modes: List<Mode> = listOf(MODE_STANDARD),
    val parties: List<Partie> = emptyList(),
)

@Serializable
data class Joueur(val id: Int, val nom: String)

@Serializable
data class Parcours(val id: Int, val nom: String, val ville: String = "", val pars: List<Int>)

@Serializable
data class Mode(val id: Int, val nom: String, val regles: String = "")

/** [pars] est une copie de ceux du parcours : une carte reste juste si le parcours change de forme. */
@Serializable
data class Partie(
    val id: Int,
    val parcours: Int,
    val mode: Int,
    @Serializable(with = DateSerializer::class) val date: LocalDateTime,
    val terminee: Boolean = false,
    val pars: List<Int>,
    val cartes: List<Carte>,
)

/** Une carte par joueur, dans l'ordre de jeu. `null` : trou pas encore joué. */
@Serializable
data class Carte(val joueur: Int, val coups: List<Int?>)

const val VERSION_FORMAT = 1
const val ID_STANDARD = 1
val MODE_STANDARD = Mode(
    ID_STANDARD,
    "Standard",
    "Les règles classiques du mini-golf. On joue les trous dans l'ordre et on compte tous les coups.",
)

object DateSerializer : KSerializer<LocalDateTime> {
    override val descriptor = PrimitiveSerialDescriptor("date", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDateTime) =
        encoder.encodeString(value.truncatedTo(ChronoUnit.MINUTES).toString())
    override fun deserialize(decoder: Decoder): LocalDateTime = LocalDateTime.parse(decoder.decodeString())
}

class BaseInvalide(message: String) : Exception(message)

object FormatJson {
    @OptIn(ExperimentalSerializationApi::class)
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
        val base = if (lue.modes.any { it.id == ID_STANDARD }) lue else lue.copy(modes = listOf(MODE_STANDARD) + lue.modes)
        probleme(base)?.let { throw BaseInvalide(it) }
        return base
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
        val modes = b.modes.map { it.id }.toSet()
        for (p in b.parties) {
            val ou = "Partie ${p.id}"
            if (p.parcours !in parcours) return "$ou : le parcours ${p.parcours} n'existe pas."
            if (p.mode !in modes) return "$ou : le mode ${p.mode} n'existe pas."
            if (p.pars.isEmpty() || p.cartes.isEmpty()) return "$ou : il manque les pars ou les cartes."
            if (p.cartes.distinctBy { it.joueur }.size != p.cartes.size) return "$ou : un joueur apparaît deux fois."
            for (c in p.cartes) {
                if (c.joueur !in joueurs) return "$ou : le joueur ${c.joueur} n'existe pas."
                if (c.coups.size != p.pars.size) return "$ou : le joueur ${c.joueur} a ${c.coups.size} pointages pour ${p.pars.size} trous."
                if (p.terminee && null in c.coups) return "$ou : elle est terminée, mais il manque un pointage au joueur ${c.joueur}."
            }
        }
        return null
    }
}

private fun suivant(ids: List<Int>) = (ids.maxOrNull() ?: 0) + 1

fun Base.ajouterJoueur(nom: String) = copy(joueurs = joueurs + Joueur(suivant(joueurs.map { it.id }), nom))

fun Base.renommerJoueur(id: Int, nom: String) = copy(joueurs = joueurs.map { if (it.id == id) it.copy(nom = nom) else it })

fun Base.ajouterMode(nom: String, regles: String) = copy(modes = modes + Mode(suivant(modes.map { it.id }), nom, regles))

fun Base.modifierMode(mode: Mode) = copy(modes = modes.map { if (it.id == mode.id) mode else it })

fun Base.ajouterParcours(nom: String, ville: String, pars: List<Int>) =
    copy(parcours = parcours + Parcours(suivant(parcours.map { it.id }), nom, ville, pars))

/** Corriger un par corrige aussi les cartes déjà jouées, sauf si le nombre de trous a changé. */
fun Base.modifierParcours(nouveau: Parcours) = copy(
    parcours = parcours.map { if (it.id == nouveau.id) nouveau else it },
    parties = parties.map {
        if (it.parcours == nouveau.id && it.pars.size == nouveau.pars.size) it.copy(pars = nouveau.pars) else it
    },
)

fun Base.prochainePartie() = suivant(parties.map { it.id })

fun Base.creerPartie(id: Int, parcoursId: Int, modeId: Int, date: LocalDateTime, joueursEnOrdre: List<Int>): Base {
    val pars = parcours.first { it.id == parcoursId }.pars
    return copy(
        parties = parties + Partie(
            id, parcoursId, modeId, date, false, pars, joueursEnOrdre.map { Carte(it, List(pars.size) { null }) },
        ),
    )
}

fun Base.modifierPartie(id: Int, f: (Partie) -> Partie) = copy(parties = parties.map { if (it.id == id) f(it) else it })

fun Partie.avecCoups(joueurId: Int, trou: Int, coups: Int?) = copy(
    cartes = cartes.map { c ->
        if (c.joueur == joueurId) c.copy(coups = c.coups.mapIndexed { i, v -> if (i == trou) coups else v }) else c
    },
)
