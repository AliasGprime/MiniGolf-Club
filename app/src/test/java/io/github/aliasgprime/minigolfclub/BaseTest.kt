package io.github.aliasgprime.minigolfclub

import io.github.aliasgprime.minigolfclub.donnees.*
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class BaseTest {
    private val jour = LocalDateTime.of(2026, 7, 1, 19, 30)

    private fun partie(id: Int, vararg cartes: List<Int?>, pars: List<Int> = List(cartes[0].size) { 2 }, terminee: Boolean = true) =
        Partie(id, 1, 1, jour.plusDays(id.toLong()), terminee, pars = pars, cartes = cartes.mapIndexed { i, c -> Carte(i + 1, coups = c) })

    private val base = Base(
        joueurs = listOf(Joueur(1, "Ana \"la [1, 2]\""), Joueur(2, "Bob")),
        parcours = listOf(Parcours(1, "Dunes", "Ville", listOf(2, 3, 2))),
        parties = listOf(partie(1, listOf(1, 2, -1), listOf(2, null, 3), terminee = false)),
    )

    @Test fun `aller-retour JSON sur une ligne par carte`() {
        val texte = FormatJson.ecrire(base)
        assertEquals(base, FormatJson.lire(texte))
        assertTrue(texte, texte.contains("\"coups\": [2, null, 3]"))
        assertTrue(texte.contains("2026-07-02T19:30"))
        assertFalse("champs vides", texte.contains("pieces") || texte.contains("surnom"))
        assertEquals(Base(), FormatJson.lire(FormatJson.ecrire(Base())))
    }

    private fun refuse(b: Base) = assertThrows(BaseInvalide::class.java) { FormatJson.lire(FormatJson.ecrire(b)) }

    @Test fun `refuse une base incoherente`() {
        refuse(base.copy(joueurs = base.joueurs.take(1)))
        refuse(base.copy(parcours = emptyList()))
        refuse(base.copy(parties = base.parties + base.parties))
        refuse(base.modifierPartie(1) { it.copy(pieces = listOf(2, 0, 0)) })
        refuse(base.modifierPartie(1) { p -> p.copy(cartes = p.cartes.map { it.copy(reels = listOf(1)) }) })
        refuse(base.modifierPartie(1) { it.copy(pars = listOf(2)) })
        refuse(base.copy(version = 99))
        assertThrows(BaseInvalide::class.java) { FormatJson.lire("allo") }
    }

    @Test fun `ajoute les modes fournis a une base de la version 1`() {
        val lue = FormatJson.lire("""{"version": 1, "modes": [{"id": 1, "nom": "Standard"}, {"id": 2, "nom": "Taupe"}, {"id": 3, "nom": "prédiction"}]}""")
        assertEquals(listOf("Standard", "Taupe", "Prédiction", "Pile ou Face", "Prédiction / Pile ou Face"), lue.modes.map { it.nom })
        assertEquals(CLE_PREDICTION, lue.modes[2].cle)
        assertEquals(lue.modes.size, lue.modes.distinctBy { it.id }.size)
        assertEquals(MODES_DE_BASE, FormatJson.lire("""{"modes": []}""").modes)
    }

    @Test fun `pointage calcule`() {
        assertEquals(2, pointage(1, 2, 0, true))
        assertEquals(2, pointage(2, 2, 0, true))
        assertEquals(6, pointage(4, 2, 0, true))
        assertEquals(0, pointage(1, 1, 0, true))
        assertEquals(7, pointage(4, 2, 1, true))
        assertEquals(1, pointage(1, 1, 1, true))
        assertNull(pointage(3, null, 0, true))
        assertEquals(1, pointage(2, null, -1, false))
    }

    @Test fun `partie pile ou face`() {
        val r = Reglages(1, 2, jour, pieces = listOf(1, -1, 0))
        var b = base.creerPartie(5, r, listOf(1, 2))
        fun p() = b.parties.first { it.id == 5 }
        assertTrue(p().pile && !p().prediction)
        b = b.modifierPartie(5) { it.avecJeu(1, 0, 1, null).avecJeu(1, 1, 3, null).avecJeu(1, 2, 2, null) }
        assertEquals(listOf(2, 2, 2), p().cartes[0].coups)
        assertTrue(p().trouDUnCoup(p().cartes[0], 0))
        b = b.modifierPartie(5) { it.avecPiece(2, 1) }
        assertEquals(listOf(2, 2, 3), p().cartes[0].coups)
        assertEquals(p(), FormatJson.lire(FormatJson.ecrire(b)).parties.first { it.id == 5 })
        // Une correction à la main survit à un changement de note, pas à un changement de règle.
        b = b.modifierPartie(5) { it.avecCoups(1, 0, 9) }.modifierReglages(5, r.copy(pieces = listOf(1, -1, 1), note = "Allo"))
        assertEquals(listOf(9, 2, 3), p().cartes[0].coups)
        b = b.modifierReglages(5, r.copy(mode = 1))
        assertEquals(listOf(1, 3, 2), p().cartes[0].coups)
        assertNull(p().cartes[0].reels)
    }

    @Test fun `changer de mode puis revenir ne perd rien`() {
        val r = Reglages(1, 4, jour, pieces = listOf(1, -1, 0))
        val b = base.creerPartie(5, r, listOf(1, 2)).modifierPartie(5) { it.avecJeu(1, 0, 4, 2).avecJeu(1, 1, 1, 1) }
        assertEquals(listOf(7, -1, null), b.parties.last().cartes[0].coups)
        val standard = b.modifierReglages(5, r.copy(mode = 1))
        assertEquals(listOf(4, 1, null), standard.parties.last().cartes[0].coups)
        assertEquals(b, standard.modifierReglages(5, r))
        assertEquals(b, b.modifierReglages(5, r.copy(mode = 2)).modifierReglages(5, r))
    }

    @Test fun `equipes au meilleur pointage`() {
        val p = partie(1, listOf(1, 3), listOf(1, 2), listOf(2, 2), listOf(3, 1))
            .let { it.copy(cartes = it.cartes.mapIndexed { i, c -> c.copy(equipe = i / 2 + 1) }) }
        assertEquals(listOf(2, 2, 3, 3), p.cartes.map { p.total(it) })
        assertEquals(setOf(1, 2), p.gagnants())
        assertEquals(1, p.avance())
        assertEquals(4, p.cartes[0].totalPersonnel)
    }

    @Test fun `joueur masque et partie ecourtee`() {
        val p = partie(1, listOf(1, 1), listOf(2, 2), listOf(1, null))
        assertEquals(setOf(1), p.gagnants())
        assertEquals(setOf(2), p.gagnants(setOf(1)))
        assertEquals(1, bilan(1, listOf(p), setOf(1)).victoires)
    }

    @Test fun `deux coups avec face ne font pas un birdie`() {
        val b = base.creerPartie(5, Reglages(1, 2, jour, pieces = listOf(-1, -1, 1)), listOf(1, 2))
            .modifierPartie(5) { it.avecJeu(1, 0, 2, null).avecJeu(1, 1, 1, null).avecJeu(1, 2, 1, null) }
        val p = b.parties.last()
        assertEquals(listOf(1, 0, 2), p.cartes[0].coups)
        assertEquals(listOf(false, true, true), listOf(0, 1, 2).map { p.trouDUnCoup(p.cartes[0], it) })
        val bilan = bilan(1, listOf(p.copy(terminee = true)))
        assertEquals(2, bilan.birdies)
        assertEquals(2, bilan.repartition[Resultat.BIRDIE])
    }

    @Test fun `penalite notee ne cache pas un trou d'un coup`() {
        val p = partie(1, listOf(3, 3)).avecNote(1, 0, "+2")
        assertEquals(listOf(true, false), listOf(0, 1).map { p.trouDUnCoup(p.cartes[0], it) })
    }

    @Test fun `changer un par change la partie et le parcours, pas les autres cartes`() {
        val b = base.copy(parties = base.parties + partie(2, listOf(2, 2, 2))).modifierPar(2, 1, 5)
        assertEquals(listOf(2, 5, 2), b.parcours[0].pars)
        assertEquals(listOf(2, 5, 2), b.parties[1].pars)
        assertEquals(base.parties[0].pars, b.parties[0].pars)
    }

    @Test fun `tableau CSV`() {
        val csv = Csv.ecrire(Club(base))
        assertTrue(csv, csv.contains("\"Ana \"\"la [1, 2]\"\"\"") && csv.contains("T2:-"))
    }

    @Test fun `gagnants, egalite et partie seul`() {
        assertEquals(setOf(1), partie(1, listOf(1, 2), listOf(2, 2)).gagnants())
        assertEquals(setOf(1, 2), partie(1, listOf(2, 2), listOf(1, 3)).gagnants())
        assertEquals(emptySet<Int>(), partie(1, listOf(2, 2)).gagnants())
    }

    @Test fun `meneur compte seulement les trous joues par tous`() {
        val m = partie(1, listOf(3, 1, null), listOf(2, null, null), terminee = false).meneurs()!!
        assertEquals(Meneurs(listOf(2), 2, 1), m)
        assertNull(partie(1, listOf(null), listOf(2), terminee = false).meneurs())
    }

    @Test fun `bilan ramene neuf trous a dix-huit`() {
        val b = bilan(1, listOf(partie(1, List(18) { 2 }), partie(2, List(9) { 3 })))
        assertEquals(42.0, b.moyenne()!!, 0.001)
        assertEquals(36, b.meilleure)
        assertEquals(6.0, b.ecartPar!!, 0.001)
    }

    @Test fun `repartition des coups`() {
        assertEquals(
            listOf(Resultat.BIRDIE, Resultat.BIRDIE, Resultat.SOUS_PAR, Resultat.PAR, Resultat.BOGEY, Resultat.DOUBLE, Resultat.TRIPLE),
            listOf(0 to 2, 1 to 3, 2 to 3, 2 to 2, 3 to 2, 4 to 2, 9 to 2).map { Resultat.de(it.first, it.second) },
        )
    }

    @Test fun `defaites entre deux victoires`() {
        val g = listOf(1)
        val p = listOf(2)
        // Défaite, victoire, 2 défaites, victoire, victoire, défaite ; la partie seul ne compte pas.
        val parties = listOf(p, g, p, p, g, g, p).mapIndexed { i, c -> partie(i + 1, c, if (c == g) p else g) } + partie(9, g)
        assertEquals(Disette(2, 1), disette(1, parties))
    }

    @Test fun `classement et stats du parcours`() {
        val b = base.copy(
            joueurs = base.joueurs + Joueur(3, "Zoé"),
            parties = listOf(partie(1, listOf(1, 3, 3), listOf(2, 2, 2)), partie(2, listOf(4, 4, 4), listOf(2, 2, 3))),
        )
        val club = Club(b)
        assertEquals(listOf(2, 1, 3), club.classement(club.terminees, Tri.MOYENNE).map { it.first.id })
        assertEquals(listOf(1, 2, 3), club.classement(club.terminees, Tri.BIRDIES).map { it.first.id })
        val s = StatsParcours(b.parcours[0], club.terminees)
        assertEquals(6, s.record)
        assertEquals(2, s.detenteurs.single().second.joueur)
        assertEquals(listOf(2.25, 2.75, 3.0), s.moyenneParTrou)
        assertEquals(listOf(6.5, 9.5), s.progression.map { it.second })
    }

    @Test fun `mise a jour seulement si plus recente et verifiable`() {
        fun reponse(tag: String, digest: String = "\"sha256:ab\"") =
            """{"tag_name":"$tag","body":"Notes","assets":[{"name":"a.apk","browser_download_url":"https://github.com/AliasGprime/MiniGolf-Club/releases/download/$tag/a.apk","digest":$digest}]}"""
        assertEquals("1.10.0", MiseAJour.analyser(reponse("v1.10.0"), "1.9.0")?.numero)
        assertNull(MiseAJour.analyser(reponse("v1.9.0"), "1.9.0"))
        assertNull(MiseAJour.analyser(reponse("v2.0.0", "null"), "1.9.0"))
        assertNull(MiseAJour.analyser(reponse("v2.0.0").replace("AliasGprime", "autre"), "1.9.0"))
    }
}
