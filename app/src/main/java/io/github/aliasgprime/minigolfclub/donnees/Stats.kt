package io.github.aliasgprime.minigolfclub.donnees

import kotlin.math.abs

// --- Pointage d'une partie ---

fun Partie.carteDe(joueurId: Int) = cartes.firstOrNull { it.joueur == joueurId }

fun Partie.trouComplet(trou: Int) = cartes.all { it.coups[trou] != null }

val Partie.complete get() = pars.indices.all(::trouComplet)

private val penalite = Regex("""\+\s*(\d+)""")

/** Trou d'un coup, même quand une règle spéciale a changé le pointage : pièce, prédiction ou pénalité notée. */
fun Partie.trouDUnCoup(c: Carte, trou: Int): Boolean {
    val coups = c.coups[trou]
    if ((c.reels?.get(trou) ?: 9) <= 1) return true
    if (coups == null) return false
    val piece = piece(trou).coerceAtLeast(0)
    val note = c.notes[trou + 1]?.let { penalite.find(it)?.groupValues?.get(1)?.toIntOrNull() } ?: 0
    return coups <= 1 || coups - piece <= 1 || coups - note <= 1 || coups - piece - note <= 1
}

/** Pointage qui compte pour le total : celui du joueur, ou le meilleur de son équipe (0 si tous font un trou d'un coup). */
fun Partie.points(c: Carte, trou: Int): Int? {
    if (c.equipe == null) return c.coups[trou]
    val membres = cartes.filter { it.equipe == c.equipe }
    if (membres.size > 1 && membres.all { it.coups[trou] != null && trouDUnCoup(it, trou) }) return 0
    return membres.mapNotNull { it.coups[trou] }.minOrNull()
}

fun Partie.points(c: Carte): List<Int?> = if (c.equipe == null) c.coups else pars.indices.map { points(c, it) }

fun Partie.total(c: Carte) = points(c).sumOf { it ?: 0 }

/** Total du joueur seul, sans l'aide de son équipe. */
val Carte.totalPersonnel get() = coups.sumOf { it ?: 0 }

fun Partie.trousJoues(c: Carte) = points(c).count { it != null }

fun Partie.ecartPar(c: Carte) = points(c).withIndex().sumOf { (t, v) -> if (v == null) 0 else v - pars[t] }

/** Meneurs sur les trous que tout le monde a joués, pour comparer à nombre de trous égal. */
data class Meneurs(val joueurs: List<Int>, val coups: Int, val trous: Int)

fun Partie.meneurs(): Meneurs? {
    val joues = pars.indices.filter(::trouComplet)
    if (joues.isEmpty()) return null
    val totaux = cartes.associate { c -> c.joueur to joues.sumOf { points(c, it)!! } }
    val min = totaux.values.min()
    return Meneurs(totaux.filterValues { it == min }.keys.toList(), min, joues.size)
}

/**
 * Une égalité donne la victoire à chacun, une équipe à tous ses membres ; jouer seul n'en donne pas.
 * Les joueurs [masques] ne prennent la victoire à personne. Une partie écourtée se gagne parmi ceux qui ont joué le plus de trous.
 */
fun Partie.gagnants(masques: Set<Int> = emptySet()): Set<Int> {
    if (cartes.size < 2) return emptySet()
    val enLice = cartes.filter { it.joueur !in masques && trousJoues(it) > 0 }
    val max = enLice.maxOfOrNull { trousJoues(it) } ?: return emptySet()
    val finalistes = enLice.filter { trousJoues(it) == max }
    val min = finalistes.minOf { total(it) }
    return finalistes.filter { total(it) == min }.map { it.joueur }.toSet()
}

// --- Bilans ---

enum class Resultat(val nom: String, val court: String) {
    BIRDIE("Birdie (1 coup)", "Birdie"),
    SOUS_PAR("Sous le par", "Sous par"),
    PAR("Par", "Par"),
    BOGEY("Bogey (+1)", "Bogey"),
    DOUBLE("Double bogey (+2)", "Double"),
    TRIPLE("Triple et plus (+3)", "Triple+");

    companion object {
        fun de(points: Int, par: Int, unCoup: Boolean = points <= 1) = when {
            unCoup || points <= 1 -> BIRDIE
            points < par -> SOUS_PAR
            points == par -> PAR
            points == par + 1 -> BOGEY
            points == par + 2 -> DOUBLE
            else -> TRIPLE
        }
    }
}

data class Bilan(
    val parties: Int,
    val disputees: Int,
    val victoires: Int,
    val trous: Int,
    val coups: Int,
    val par: Int,
    val meilleure: Int?,
    val birdies: Int,
    val repartition: Map<Resultat, Int>,
) {
    /** Moyenne ramenée à [surTrous] trous, pour mêler les parcours de 9 et de 18. */
    fun moyenne(surTrous: Int = 18): Double? = if (trous == 0) null else coups.toDouble() / trous * surTrous
    val ecartPar: Double? get() = if (trous == 0) null else (coups - par).toDouble() / trous * 18
    val tauxVictoire: Double? get() = if (disputees == 0) null else victoires * 100.0 / disputees
    val defaites get() = disputees - victoires
}

fun bilan(joueurId: Int, parties: List<Partie>, masques: Set<Int> = emptySet()): Bilan {
    val siennes = parties.mapNotNull { p -> p.carteDe(joueurId)?.let { p to it } }
    var trous = 0
    var coups = 0
    var par = 0
    var birdies = 0
    val repartition = mutableMapOf<Resultat, Int>()
    for ((p, c) in siennes) p.points(c).forEachIndexed { t, v ->
        val unCoup = p.trouDUnCoup(c, t)
        if (unCoup) birdies++
        if (v != null) {
            trous++
            coups += v
            par += p.pars[t]
            repartition.merge(Resultat.de(v, p.pars[t], unCoup), 1, Int::plus)
        }
    }
    val completes = siennes.filter { (p, c) -> p.trousJoues(c) == p.pars.size }
    return Bilan(
        parties = siennes.size,
        disputees = siennes.count { it.first.cartes.size > 1 },
        victoires = siennes.count { joueurId in it.first.gagnants(masques - joueurId) },
        trous = trous, coups = coups, par = par, birdies = birdies, repartition = repartition,
        meilleure = completes.filter { it.first.pars.size == 18 }.ifEmpty { completes }.minOfOrNull { (p, c) -> p.total(c) },
    )
}

/** Défaites entre deux victoires : la plus longue série et celle en cours. */
data class Disette(val record: Int?, val enCours: Int)

fun disette(joueurId: Int, partiesEnOrdre: List<Partie>, masques: Set<Int> = emptySet()): Disette {
    val entre = mutableListOf<Int>()
    var defaites = 0
    var victoires = 0
    for (p in partiesEnOrdre) {
        if (p.cartes.size < 2 || p.carteDe(joueurId) == null) continue
        if (joueurId in p.gagnants(masques - joueurId)) {
            if (victoires++ > 0) entre += defaites
            defaites = 0
        } else {
            defaites++
        }
    }
    return Disette(entre.maxOrNull(), defaites)
}

/** Total ramené à 18 trous. */
fun Partie.sur18(c: Carte) = total(c).toDouble() / trousJoues(c).coerceAtLeast(1) * 18

/** Écart de la moyenne des dernières parties avec celles juste avant. Négatif : le joueur s'améliore. */
fun tendance(valeurs: List<Double>): Pair<Int, Double>? {
    val n = minOf(5, valeurs.size / 2)
    if (n < 2) return null
    return n to valeurs.takeLast(n).average() - valeurs.dropLast(n).takeLast(n).average()
}

/** Moyenne de chaque valeur avec les neuf d'avant. */
fun moyenneMobile(valeurs: List<Double>, n: Int = 10) = valeurs.indices.map { valeurs.subList(maxOf(0, it - n + 1), it + 1).average() }

class StatsParcours(parcours: Parcours, partiesEnOrdre: List<Partie>, private val masques: Set<Int> = emptySet()) {
    val parties = partiesEnOrdre.filter { it.parcours == parcours.id }
    private val memeTaille = parties.filter { it.pars.size == parcours.pars.size }
    private fun visibles(p: Partie) = p.cartes.filter { it.joueur !in masques }
    private val cartes = memeTaille.flatMap { p -> visibles(p).map { p to it } }
    private val completes = cartes.filter { (p, c) -> p.trousJoues(c) == p.pars.size }

    val nombreCartes = cartes.size
    val moyenne: Double? = completes.map { (p, c) -> p.total(c) }.moyenneOuNull()
    val ecartPar: Double? = completes.map { (p, c) -> p.ecartPar(c) }.moyenneOuNull()
    val record: Int? = completes.minOfOrNull { (p, c) -> p.total(c) }
    val detenteurs: List<Pair<Partie, Carte>> = completes.filter { (p, c) -> p.total(c) == record }
    val birdies = cartes.sumOf { (p, c) -> p.pars.indices.count { p.trouDUnCoup(c, it) } }
    val moyenneParTrou: List<Double> =
        if (completes.isEmpty()) emptyList() else parcours.pars.indices.map { t -> cartes.mapNotNull { (p, c) -> p.points(c, t) }.average() }
    private val ecarts = moyenneParTrou.mapIndexed { t, m -> m - parcours.pars[t] }

    /** Numéro du trou et écart moyen avec le par. */
    val plusFacile = ecarts.withIndex().minByOrNull { it.value }?.let { it.index + 1 to it.value }
    val plusDifficile = ecarts.withIndex().maxByOrNull { it.value }?.let { it.index + 1 to it.value }
    val progression: List<Pair<Partie, Double>> = memeTaille.mapNotNull { p ->
        visibles(p).filter { p.trousJoues(it) == p.pars.size }.map { p.total(it) }.moyenneOuNull()?.let { p to it }
    }
}

private fun List<Int>.moyenneOuNull() = if (isEmpty()) null else average()

/** Vue pratique de la base : recherche par id et parties terminées en ordre chronologique. */
class Club(val base: Base) {
    val joueurs = base.joueurs.associateBy { it.id }
    val parcours = base.parcours.associateBy { it.id }
    val modes = base.modes.associateBy { it.id }
    val parties = base.parties.associateBy { it.id }
    val terminees = base.parties.filter { it.terminee }.sortedWith(compareBy({ it.date }, { it.id }))
    val masques = base.joueurs.filter { it.masque }.map { it.id }.toSet()
    val visibles = base.joueurs.filter { !it.masque }

    fun nom(joueurId: Int) = joueurs[joueurId]?.nom ?: "?"
    fun noms(ids: Collection<Int>) = ids.joinToString(", ") { nom(it) }
    fun lieu(p: Partie) = parcours[p.parcours]?.nom.orEmpty()

    /** Nom du mode avec ses options ; chaque combinaison a ses propres statistiques. */
    fun mode(p: Partie): String {
        val m = modes[p.mode] ?: return "?"
        return m.nom + (if (p.enEquipe) " + En équipe" else "") + (if (p.pile && !m.pile) " + Pile ou Face" else "")
    }
}

data class Filtre(val parcours: Int? = null, val mode: String? = null, val annee: Int? = null) : java.io.Serializable {
    val actif get() = parcours != null || mode != null || annee != null
}

fun Club.filtrer(f: Filtre) = terminees.filter {
    (f.parcours == null || it.parcours == f.parcours) && (f.annee == null || it.date.year == f.annee) && (f.mode == null || mode(it) == f.mode)
}

enum class Tri(val nom: String) {
    MOYENNE("Moyenne de coups"), ECART("Écart avec le par"), VICTOIRES("Victoires"), TAUX("Taux de victoire"), BIRDIES("Birdies")
}

fun Club.classement(parties: List<Partie>, tri: Tri): List<Pair<Joueur, Bilan>> {
    val lignes = visibles.map { it to bilan(it.id, parties, masques) }
    val parMoyenne = compareBy<Pair<Joueur, Bilan>, Double?>(nullsLast()) { it.second.moyenne() }
    val ordre = when (tri) {
        Tri.MOYENNE -> parMoyenne
        Tri.ECART -> compareBy<Pair<Joueur, Bilan>, Double?>(nullsLast()) { it.second.ecartPar }
        Tri.VICTOIRES -> compareByDescending { it.second.victoires }
        Tri.TAUX -> compareByDescending { it.second.tauxVictoire ?: -1.0 }
        Tri.BIRDIES -> compareByDescending { it.second.birdies }
    }
    return lignes.sortedWith(ordre.then(parMoyenne).then(compareBy { it.first.nom.lowercase() }))
}

// --- Compte rendu d'une partie ---

data class FaitSaillant(val titre: String, val valeur: String, val detail: String)

data class ResultatJoueur(
    val carte: Carte, val rang: Int, val total: Int, val ecart: Int, val trous: Int,
    val birdies: List<Int>, val repartition: Map<Resultat, Int>, val moities: List<Int>, val serie: Int, val predictionsExactes: Int,
) {
    val parOuMieux get() = listOf(Resultat.BIRDIE, Resultat.SOUS_PAR, Resultat.PAR).sumOf { repartition[it] ?: 0 }
}

fun Partie.resultats(): List<ResultatJoueur> {
    val lignes = cartes.map { c ->
        val points = points(c)
        val types = points.mapIndexed { t, v -> v?.let { Resultat.de(it, pars[t], trouDUnCoup(c, t)) } }
        var serie = 0
        var record = 0
        for (r in types) {
            serie = if (r != null && r <= Resultat.PAR) serie + 1 else 0
            record = maxOf(record, serie)
        }
        ResultatJoueur(
            c, 0, total(c), ecartPar(c), trousJoues(c),
            birdies = pars.indices.filter { trouDUnCoup(c, it) }.map { it + 1 },
            repartition = types.filterNotNull().groupingBy { it }.eachCount(),
            moities = points.chunked(9).map { m -> m.sumOf { it ?: 0 } },
            serie = record,
            predictionsExactes = pars.indices.count { t -> c.predictions?.get(t) != null && c.predictions[t] == c.reels?.get(t) },
        )
    }
    return lignes.map { l -> l.copy(rang = 1 + lignes.count { it.trous > l.trous || (it.trous == l.trous && it.total < l.total) }) }.sortedBy { it.rang }
}

fun Club.faitsSaillants(p: Partie): List<FaitSaillant> {
    val r = p.resultats().filter { it.trous > 0 }
    if (r.isEmpty()) return emptyList()
    fun meilleurs(valeur: (ResultatJoueur) -> Int): Pair<Int, List<ResultatJoueur>> = r.maxOf(valeur).let { m -> m to r.filter { valeur(it) == m } }
    fun List<ResultatJoueur>.noms() = noms(map { it.carte.joueur })
    fun pluriel(n: Int, mot: String) = "$n $mot" + if (n > 1) "s" else ""
    return buildList {
        val (birdies, champions) = meilleurs { it.birdies.size }
        add(
            if (birdies == 0) FaitSaillant("Plus de birdies", "Aucun birdie", "")
            else FaitSaillant("Plus de birdies", champions.noms(), champions.joinToString(" · ") { c -> "${pluriel(c.birdies.size, "birdie")} (trou ${c.birdies.joinToString(", ")})" }),
        )
        val (parOuMieux, reguliers) = meilleurs { it.parOuMieux }
        if (parOuMieux > 0) add(FaitSaillant("Plus régulier", reguliers.noms(), "$parOuMieux trous sur ${reguliers[0].trous} au par ou mieux"))
        val (serie, series) = meilleurs { it.serie }
        if (serie > 1) add(FaitSaillant("Meilleure série sans bogey", series.noms(), "$serie trous de suite"))
        if (p.pars.size > 9 && p.complete) {
            val (debut, fin) = listOf(0, 1).map { i -> r.minOf { it.moities[i] }.let { m -> "${r.filter { it.moities[i] == m }.noms()} ($m)" } }
            add(FaitSaillant("Meilleur par moitié", "Trous 1 à 9 : $debut", "Trous 10 à ${p.pars.size} : $fin"))
        }
        if (p.prediction) {
            val (exactes, devins) = meilleurs { it.predictionsExactes }
            if (exactes > 0) add(FaitSaillant("Meilleur prédicteur", devins.noms(), pluriel(exactes, "prédiction") + if (exactes > 1) " exactes" else " exacte"))
        }
        val ecarts = p.pars.indices.mapNotNull { t -> p.cartes.mapNotNull { p.points(it, t) }.moyenneOuNull()?.let { t + 1 to it - p.pars[t] } }
        if (ecarts.size > 1) add(FaitSaillant("Trous facile et difficile", "Trou ${ecarts.minBy { it.second }.first} et trou ${ecarts.maxBy { it.second }.first}", "Selon la moyenne du groupe face au par"))
    }
}

/** Avance du gagnant sur le suivant. `null` en cas d'égalité ou de partie en solo. */
fun Partie.avance(): Int? {
    val r = resultats()
    val premiers = r.filter { it.rang == 1 }
    if (premiers.map { it.carte.equipe ?: -it.carte.joueur }.distinct().size != 1) return null
    return r.filter { it.rang > 1 && it.trous == premiers[0].trous }.minOfOrNull { it.total }?.let { abs(it - premiers[0].total) }
}
