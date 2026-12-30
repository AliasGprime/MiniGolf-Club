package io.github.aliasgprime.minigolfclub.donnees

import java.time.format.DateTimeFormatter
import java.util.Locale

/** Toutes les cartes trou par trou, puis le classement et les parcours, pour un tableur. */
object Csv {
    private val date = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private fun champ(v: Any?): String {
        val s = v?.toString().orEmpty()
        return if (s.any { it in ",\"\n\r" }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }
    private fun StringBuilder.ligne(vararg v: Any?) = append(v.joinToString(",") { champ(it) }).append("\r\n")
    private fun Double?.un() = this?.let { String.format(Locale.US, "%.1f", it) }

    fun ecrire(club: Club): String = buildString {
        append('\uFEFF') // Pour les accents dans Excel.
        ligne("Partie", "Date", "Parcours", "Ville", "Mode", "Statut", "Trous", "Par", "Joueur", "Équipe", "Total", "Écart au par", "Birdies", "Détail", "Note")
        for (p in club.base.parties.sortedByDescending { it.date }) for (c in p.cartes) {
            val detail = p.pars.indices.joinToString(" | ") { t ->
                buildString {
                    append("T${t + 1}:${c.coups[t] ?: "-"}")
                    if (p.piece(t) != 0) append(if (p.piece(t) > 0) " P+1" else " F-1")
                    if (p.prediction) append(" (prédit ${c.predictions?.get(t) ?: "-"}, réel ${c.reels?.get(t) ?: "-"})")
                    c.notes[t + 1]?.let { append(" {$it}") }
                }
            }
            ligne(
                p.id, date.format(p.date), club.lieu(p), club.parcours[p.parcours]?.ville, club.mode(p), if (p.terminee) "Terminée" else "En cours",
                p.pars.size, p.pars.sum(), club.nom(c.joueur), c.equipe, p.total(c), p.ecartPar(c), p.pars.indices.count { p.trouDUnCoup(c, it) }, detail, p.note,
            )
        }
        ligne()
        ligne("Rang", "Joueur", "Parties", "Victoires", "Taux de victoire (%)", "Moyenne sur 18", "Écart au par sur 18", "Meilleure partie", "Birdies")
        club.classement(club.terminees, Tri.MOYENNE).filter { it.second.parties > 0 }.forEachIndexed { i, (j, b) ->
            ligne(i + 1, j.nom, b.parties, b.victoires, b.tauxVictoire.un(), b.moyenne().un(), b.ecartPar.un(), b.meilleure, b.birdies)
        }
        ligne()
        ligne("Parcours", "Ville", "Trous", "Par", "Parties", "Moyenne", "Record", "Détenteurs", "Trou le plus difficile", "Trou le plus facile")
        for (p in club.base.parcours) {
            val s = StatsParcours(p, club.terminees, club.masques)
            ligne(p.nom, p.ville, p.pars.size, p.pars.sum(), s.parties.size, s.moyenne.un(), s.record, club.noms(s.detenteurs.map { it.second.joueur }.distinct()), s.plusDifficile?.first, s.plusFacile?.first)
        }
    }
}
