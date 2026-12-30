package io.github.aliasgprime.minigolfclub

import io.github.aliasgprime.minigolfclub.donnees.*
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class BaseTest {
    private val jour = LocalDateTime.of(2026, 7, 1, 19, 30)

    private fun partie(id: Int, vararg cartes: List<Int?>, pars: List<Int> = List(cartes[0].size) { 2 }, terminee: Boolean = true) =
        Partie(id, 1, 1, jour.plusDays(id.toLong()), terminee, pars, cartes.mapIndexed { i, c -> Carte(i + 1, c) })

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
        assertEquals(Base(), FormatJson.lire(FormatJson.ecrire(Base())))
    }

    private fun refuse(b: Base) = assertThrows(BaseInvalide::class.java) { FormatJson.lire(FormatJson.ecrire(b)) }

    @Test fun `refuse une base incoherente`() {
        refuse(base.copy(joueurs = base.joueurs.take(1)))
        refuse(base.copy(parcours = emptyList()))
        refuse(base.copy(parties = base.parties + base.parties))
        refuse(base.modifierPartie(1) { it.copy(terminee = true) })
        refuse(base.modifierPartie(1) { it.copy(pars = listOf(2)) })
        refuse(base.copy(version = 99))
        assertThrows(BaseInvalide::class.java) { FormatJson.lire("allo") }
    }

    @Test fun `remet le mode standard s'il manque`() =
        assertEquals(listOf(MODE_STANDARD), FormatJson.lire("""{"modes": []}""").modes)

    @Test fun `gagnants, egalite et partie seul`() {
        assertEquals(setOf(1), partie(1, listOf(1, 2), listOf(2, 2)).gagnants)
        assertEquals(setOf(1, 2), partie(1, listOf(2, 2), listOf(1, 3)).gagnants)
        assertEquals(emptySet<Int>(), partie(1, listOf(2, 2)).gagnants)
    }

    @Test fun `meneur compte seulement les trous joues par tous`() {
        val m = partie(1, listOf(3, 1, null), listOf(2, null, null), terminee = false).meneurs()!!
        assertEquals(Meneurs(listOf(2), 2, 1), m)
        assertNull(partie(1, listOf(null), listOf(2), terminee = false).meneurs())
    }

    @Test fun `bilan ramene neuf trous a dix-huit`() {
        val b = bilan(1, listOf(partie(1, List(18) { 2 }), partie(2, List(9) { 3 })))
        assertEquals(42.0, b.moyenne()!!, 0.001)
        assertEquals(36, b.meilleure18)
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
        assertEquals(Disette(listOf(2, 0), 1, 3), disette(1, parties))
    }

    @Test fun `classement et stats du parcours`() {
        val b = base.copy(
            joueurs = base.joueurs + Joueur(3, "Zoé"),
            parties = listOf(partie(1, listOf(1, 3, 3), listOf(2, 2, 2)), partie(2, listOf(4, 4, 4), listOf(2, 2, 3))),
        )
        val club = Club(b)
        assertEquals(listOf(2, 1, 3), club.classement(null, Tri.MOYENNE).map { it.first.id })
        assertEquals(listOf(1, 2, 3), club.classement(null, Tri.BIRDIES).map { it.first.id })
        val s = StatsParcours(b.parcours[0], club.terminees)
        assertEquals(6, s.record)
        assertEquals(2, s.detenteurs.single().second.joueur)
        assertEquals(listOf(2.25, 2.75, 3.0), s.moyenneParTrou)
        assertEquals(listOf(6.5, 9.5), s.progression.map { it.second })
    }

    @Test fun `corriger un par corrige les cartes, pas changer le nombre de trous`() {
        assertEquals(listOf(4, 4, 4), base.modifierParcours(base.parcours[0].copy(pars = listOf(4, 4, 4))).parties[0].pars)
        assertEquals(3, base.modifierParcours(base.parcours[0].copy(pars = listOf(4))).parties[0].pars.size)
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
