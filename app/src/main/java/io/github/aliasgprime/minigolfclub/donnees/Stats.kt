package io.github.aliasgprime.minigolfclub.donnees

val Carte.total get() = coups.sumOf { it ?: 0 }

fun Partie.trouComplet(trou: Int) = cartes.all { it.coups[trou] != null }

val Partie.complete get() = pars.indices.all(::trouComplet)

/** Un trou d'un coup. Un pointage de 0 ou moins vient d'un birdie bonifié par une règle spéciale. */
fun estBirdie(coups: Int) = coups <= 1

/** Meneurs sur les trous que tout le monde a joués, pour comparer à nombre de trous égal. */
data class Meneurs(val joueurs: List<Int>, val coups: Int, val trous: Int)

fun Partie.meneurs(): Meneurs? {
    val joues = pars.indices.filter(::trouComplet)
    if (joues.isEmpty()) return null
    val totaux = cartes.associate { c -> c.joueur to joues.sumOf { c.coups[it]!! } }
    val min = totaux.values.min()
    return Meneurs(totaux.filterValues { it == min }.keys.toList(), min, joues.size)
}

/** Une égalité donne la victoire à chacun ; jouer seul n'en donne pas. */
val Partie.gagnants: Set<Int>
    get() {
        if (cartes.size < 2) return emptySet()
        val min = cartes.minOf { it.total }
        return cartes.filter { it.total == min }.map { it.joueur }.toSet()
    }

fun Partie.carteDe(joueurId: Int) = cartes.firstOrNull { it.joueur == joueurId }

enum class Resultat(val nom: String) {
    BIRDIE("Birdie (1 coup)"),
    SOUS_PAR("Sous le par"),
    PAR("Par"),
    BOGEY("Bogey (+1)"),
    DOUBLE("Double bogey (+2)"),
    TRIPLE("Triple et plus (+3)");

    companion object {
        fun de(coups: Int, par: Int) = when {
            estBirdie(coups) -> BIRDIE
            coups < par -> SOUS_PAR
            coups == par -> PAR
            coups == par + 1 -> BOGEY
            coups == par + 2 -> DOUBLE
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
    val meilleure18: Int?,
    val repartition: Map<Resultat, Int>,
) {
    val birdies get() = repartition[Resultat.BIRDIE] ?: 0

    /** Moyenne ramenée à [surTrous] trous, pour mêler les parcours de 9 et de 18. */
    fun moyenne(surTrous: Int = 18): Double? = if (trous == 0) null else coups.toDouble() / trous * surTrous
    val ecartPar: Double? get() = if (trous == 0) null else (coups - par).toDouble() / trous * 18
    val tauxVictoire: Double? get() = if (disputees == 0) null else victoires * 100.0 / disputees
}

fun bilan(joueurId: Int, parties: List<Partie>): Bilan {
    val siennes = parties.mapNotNull { p -> p.carteDe(joueurId)?.let { p to it } }
    val trous = siennes.flatMap { (p, c) -> c.coups.mapIndexedNotNull { i, v -> v?.let { it to p.pars[i] } } }
    return Bilan(
        parties = siennes.size,
        disputees = siennes.count { it.first.cartes.size > 1 },
        victoires = siennes.count { joueurId in it.first.gagnants },
        trous = trous.size,
        coups = trous.sumOf { it.first },
        par = trous.sumOf { it.second },
        meilleure18 = siennes.filter { it.first.pars.size == 18 }.minOfOrNull { it.second.total },
        repartition = trous.groupingBy { (c, par) -> Resultat.de(c, par) }.eachCount(),
    )
}

/** Défaites entre deux victoires : [entre] pour les séries bouclées, [enCours] depuis la dernière victoire. */
data class Disette(val entre: List<Int>, val enCours: Int, val victoires: Int)

fun disette(joueurId: Int, partiesEnOrdre: List<Partie>): Disette {
    val entre = mutableListOf<Int>()
    var defaites = 0
    var victoires = 0
    for (p in partiesEnOrdre) {
        if (p.cartes.size < 2 || p.carteDe(joueurId) == null) continue
        if (joueurId in p.gagnants) {
            if (victoires > 0) entre += defaites
            victoires++
            defaites = 0
        } else {
            defaites++
        }
    }
    return Disette(entre, defaites, victoires)
}

fun totalSur(carte: Carte, trous: Int) = carte.total.toDouble() / carte.coups.size * trous

/** Écart de la moyenne des dernières parties avec celles juste avant. Négatif : le joueur s'améliore. */
fun tendance(valeurs: List<Double>): Pair<Int, Double>? {
    val n = minOf(5, valeurs.size / 2)
    if (n < 2) return null
    return n to valeurs.takeLast(n).average() - valeurs.dropLast(n).takeLast(n).average()
}

class StatsParcours(parcours: Parcours, partiesEnOrdre: List<Partie>) {
    val parties = partiesEnOrdre.filter { it.parcours == parcours.id }
    private val completes = parties.filter { it.pars.size == parcours.pars.size }
    private val cartes = completes.flatMap { p -> p.cartes.map { p to it } }

    val moyenne: Double? = cartes.map { it.second.total }.takeIf { it.isNotEmpty() }?.average()
    val record: Int? = cartes.minOfOrNull { it.second.total }
    val detenteurs: List<Pair<Partie, Carte>> = cartes.filter { it.second.total == record }
    val birdies = cartes.sumOf { (_, c) -> c.coups.count { it != null && estBirdie(it) } }
    val moyenneParTrou: List<Double> =
        if (cartes.isEmpty()) emptyList() else parcours.pars.indices.map { t -> cartes.mapNotNull { it.second.coups[t] }.average() }
    val progression: List<Pair<Partie, Double>> = completes.map { p -> p to p.cartes.map { it.total }.average() }
}

/** Vue pratique de la base : recherche par id et parties terminées en ordre chronologique. */
class Club(val base: Base) {
    val joueurs = base.joueurs.associateBy { it.id }
    val parcours = base.parcours.associateBy { it.id }
    val modes = base.modes.associateBy { it.id }
    val parties = base.parties.associateBy { it.id }
    val terminees = base.parties.filter { it.terminee }.sortedWith(compareBy({ it.date }, { it.id }))

    fun nom(joueurId: Int) = joueurs[joueurId]?.nom ?: "?"
    fun noms(ids: Collection<Int>) = ids.joinToString(", ") { nom(it) }
}

enum class Tri(val nom: String) { MOYENNE("Moyenne de coups"), VICTOIRES("Victoires"), BIRDIES("Birdies") }

fun Club.classement(parcoursId: Int?, tri: Tri): List<Pair<Joueur, Bilan>> {
    val choisies = terminees.filter { parcoursId == null || it.parcours == parcoursId }
    val lignes = base.joueurs.map { it to bilan(it.id, choisies) }
    val parMoyenne = compareBy<Pair<Joueur, Bilan>, Double?>(nullsLast()) { it.second.moyenne() }
    val parNom = compareBy<Pair<Joueur, Bilan>> { it.first.nom.lowercase() }
    val ordre = when (tri) {
        Tri.MOYENNE -> parMoyenne
        Tri.VICTOIRES -> compareByDescending<Pair<Joueur, Bilan>> { it.second.victoires }.then(parMoyenne)
        Tri.BIRDIES -> compareByDescending<Pair<Joueur, Bilan>> { it.second.birdies }.then(parMoyenne)
    }
    return lignes.sortedWith(ordre.then(parNom))
}
