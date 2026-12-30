package io.github.aliasgprime.minigolfclub.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.text.TextUtils
import android.text.TextPaint
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import io.github.aliasgprime.minigolfclub.donnees.*
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.format.DateTimeFormatter

/** Dessine le résultat complet d'une partie dans une image JPG, toujours en clair pour l'impression et le partage. */
object ImageResultat {
    private const val MARGE = 48f
    private const val VERT = 0xFF0B6B3A.toInt()
    private const val ENCRE = 0xFF16201A.toInt()
    private const val GRIS = 0xFF4B584F.toInt()
    private const val RAYURE = 0xFFEEF3EE.toInt()
    private const val ORANGE = 0xFFB34A00.toInt()

    fun enregistrer(contexte: Context, club: Club, p: Partie): Uri {
        val nom = "minigolf-${DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm").format(p.date)}-${p.id}.jpg"
        val image = dessiner(club, p)
        fun ecrire(sortie: OutputStream?) { if (sortie == null || !sortie.use { image.compress(Bitmap.CompressFormat.JPEG, 93, it) }) throw IOException("Image") }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            // Avant Android 10, écrire dans les photos demanderait une permission : l'image passe par le partage.
            val fichier = File(contexte.cacheDir, "images").apply { mkdirs() }.resolve(nom)
            ecrire(fichier.outputStream())
            return FileProvider.getUriForFile(contexte, "${contexte.packageName}.fichiers", fichier)
        }
        val valeurs = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, nom)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MiniGolf")
        }
        val uri = contexte.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, valeurs) ?: throw IOException("Galerie")
        try {
            ecrire(contexte.contentResolver.openOutputStream(uri))
        } catch (e: IOException) {
            contexte.contentResolver.delete(uri, null, null)
            throw e
        }
        return uri
    }

    private fun dessiner(club: Club, p: Partie): Bitmap {
        val gauche = 150f
        val colonne = maxOf(150f, 780f / p.cartes.size)
        val largeur = (2 * MARGE + gauche + colonne * p.cartes.size).toInt()
        // Une première passe à vide mesure la hauteur.
        val hauteur = Dessin(Canvas(createBitmap(1, 1)), largeur.toFloat()).tout(club, p, gauche, colonne)
        val image = createBitmap(largeur, hauteur.toInt())
        val toile = Canvas(image).apply { drawColor(android.graphics.Color.WHITE) }
        Dessin(toile, largeur.toFloat()).tout(club, p, gauche, colonne)
        return image
    }

    private class Dessin(val toile: Canvas, val largeur: Float) {
        private var y = MARGE
        private val pinceau = TextPaint(Paint.ANTI_ALIAS_FLAG)
        private val fond = Paint(Paint.ANTI_ALIAS_FLAG)

        private fun texte(s: String, x: Float, base: Float, taille: Float, couleur: Int = ENCRE, gras: Boolean = false, alignement: Paint.Align = Paint.Align.LEFT, max: Float = largeur - x - MARGE) {
            pinceau.textSize = taille
            pinceau.color = couleur
            pinceau.typeface = if (gras) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            pinceau.textAlign = alignement
            toile.drawText(TextUtils.ellipsize(s, pinceau, max, TextUtils.TruncateAt.END).toString(), x, base, pinceau)
        }

        private fun ligne(s: String, taille: Float, couleur: Int = ENCRE, gras: Boolean = false) {
            y += taille * 1.35f
            texte(s, MARGE, y, taille, couleur, gras)
        }

        private fun rayure(hauteur: Float, couleur: Int) {
            fond.color = couleur
            toile.drawRect(MARGE, y, largeur - MARGE, y + hauteur, fond)
        }

        fun tout(club: Club, p: Partie, gauche: Float, colonne: Float): Float {
            ligne(club.lieu(p), 46f, VERT, true)
            ligne("${p.date.jour()}, ${p.date.heure()} · ${club.mode(p)}", 26f, GRIS)
            if (p.note.isNotBlank()) ligne(p.note, 26f, GRIS)
            y += 12f
            ligne(club.annonce(p), 36f, gras = true)
            y += 28f

            fun x(j: Int) = MARGE + gauche + colonne * (j + 0.5f)
            rayure(84f, VERT)
            texte("Trou", MARGE + 14f, y + 53f, 26f, -1, true)
            texte("Par", MARGE + 92f, y + 53f, 26f, -1, true)
            p.cartes.forEachIndexed { j, c ->
                fond.color = couleurBalle(c.joueur, club.joueurs[c.joueur]?.couleur).toArgb()
                toile.drawCircle(x(j), y + 24f, 11f, fond)
                texte((c.equipe?.let { "É$it " } ?: "") + club.nom(c.joueur), x(j), y + 66f, 26f, -1, true, Paint.Align.CENTER, colonne - 10f)
            }
            y += 84f
            fun total(nom: String, par: Int, valeurs: List<Int>, gras: Boolean) {
                val h = if (gras) 66f else 48f
                rayure(h, 0xFFCBEBD5.toInt())
                val base = y + h / 2 + 11f
                texte(nom, MARGE + 14f, base, 24f, gras = true)
                texte("$par", MARGE + 104f, base, 24f, GRIS)
                valeurs.forEachIndexed { j, v -> texte("$v", x(j), base, if (gras) 38f else 26f, gras = true, alignement = Paint.Align.CENTER) }
                y += h
            }
            p.pars.forEachIndexed { t, par ->
                if (t % 2 == 1) rayure(58f, RAYURE)
                texte("${t + 1}", MARGE + 14f, y + 38f, 28f, gras = true)
                if (p.piece(t) != 0) texte(if (p.piece(t) > 0) "Pile" else "Face", MARGE + 50f, y + 37f, 19f, ORANGE)
                texte("$par", MARGE + 104f, y + 38f, 26f, GRIS)
                p.cartes.forEachIndexed { j, c ->
                    val dessous = listOfNotNull(if (p.prediction && (c.predictions?.get(t) ?: c.reels?.get(t)) != null) "${c.predictions?.get(t) ?: "–"} → ${c.reels?.get(t) ?: "–"}" else null, c.notes[t + 1]).joinToString(" ")
                    val birdie = p.trouDUnCoup(c, t)
                    val centre = if (dessous.isEmpty()) y + 29f else y + 21f
                    if (birdie) { fond.color = VERT; toile.drawCircle(x(j), centre, if (dessous.isEmpty()) 24f else 19f, fond) }
                    texte(c.coups[t]?.toString() ?: "–", x(j), centre + 10f, 28f, if (birdie) -1 else ENCRE, birdie, Paint.Align.CENTER)
                    if (dessous.isNotEmpty()) texte(dessous, x(j), y + 54f, 16f, GRIS, alignement = Paint.Align.CENTER, max = colonne - 8f)
                }
                y += 58f
                if (p.pars.size > 9 && (t % 9 == 8 || t == p.pars.lastIndex)) {
                    val tranche = t / 9 * 9..t
                    total("${tranche.first + 1}-${t + 1}", p.pars.slice(tranche).sum(), p.cartes.map { c -> tranche.sumOf { p.points(c, it) ?: 0 } }, false)
                }
            }
            total("Total", p.pars.sum(), p.cartes.map { p.total(it) }, true)
            ligne("Rond vert : birdie", 20f, GRIS)

            y += 24f
            ligne("Faits saillants", 32f, VERT, true)
            club.faitsSaillants(p).forEach { ligne("${it.titre} : ${it.valeur}" + if (it.detail.isEmpty()) "" else " · ${it.detail}", 23f) }
            y += 24f
            ligne("Joueurs", 32f, VERT, true)
            p.resultats().forEach { r ->
                y += 8f
                ligne("${r.rang}. ${club.nom(r.carte.joueur)} : ${r.total} (${r.ecart.ecart()})", 27f, gras = true)
                ligne(Resultat.entries.joinToString(" · ") { "${it.court} ${r.repartition[it] ?: 0}" }, 22f, GRIS)
                r.lignes(p).chunked(2).forEach { ligne(it.joinToString(" · "), 22f, GRIS) }
            }
            return y + MARGE
        }
    }
}
