package io.github.aliasgprime.minigolfclub.donnees

import android.util.Log
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Garde la base en mémoire et réécrit `base.json` après chaque changement. */
class Depot(private val dossier: File, scope: CoroutineScope) {
    private val fichier = File(dossier, "base.json")
    private val precedent = File(dossier, "base-precedente.json")

    private val _avis = MutableStateFlow<String?>(null)
    /** Message à montrer une fois à l'utilisateur. */
    val avis: StateFlow<String?> = _avis

    private val _base = MutableStateFlow(charger())
    val base: StateFlow<Base> = _base

    init {
        val initiale = _base.value
        scope.launch(Dispatchers.IO) {
            var ecrite = initiale
            base.collect {
                if (it === ecrite) return@collect
                try {
                    ecrire(it)
                    ecrite = it
                } catch (e: IOException) {
                    Log.e("Depot", "Écriture", e)
                    _avis.value = "La base n'a pas pu être enregistrée. Vérifie l'espace libre du téléphone."
                }
            }
        }
    }

    fun modifier(f: (Base) -> Base) = _base.update(f)

    fun avisLu() { _avis.value = null }

    /** Remplace toute la base, après avoir mis l'ancienne de côté. */
    fun remplacer(nouvelle: Base) {
        File(dossier, "base-avant-import.json").writeText(FormatJson.ecrire(_base.value))
        _base.value = nouvelle
    }

    private fun charger(): Base {
        if (!fichier.exists()) return Base()
        try {
            return FormatJson.lire(fichier.readText()).also { fichier.copyTo(precedent, overwrite = true) }
        } catch (e: Exception) {
            Log.e("Depot", "Lecture", e)
        }
        // Ne jamais écraser une base illisible : elle est peut-être récupérable.
        fichier.renameTo(File(dossier, "base-illisible-${System.currentTimeMillis()}.json"))
        val secours = runCatching { FormatJson.lire(precedent.readText()) }.getOrNull()
        _avis.value = if (secours != null) {
            "La base était illisible. La copie de la dernière ouverture a été reprise."
        } else {
            "La base était illisible et a été mise de côté. Importe ta dernière copie."
        }
        return secours?.also { ecrire(it) } ?: Base()
    }

    /** Fichier temporaire puis renommage : une coupure ne laisse jamais une base à moitié écrite. */
    private fun ecrire(base: Base) {
        val temporaire = File(dossier, "base.json.tmp")
        temporaire.outputStream().use {
            it.write(FormatJson.ecrire(base).toByteArray())
            it.fd.sync()
        }
        if (!temporaire.renameTo(fichier)) throw IOException("Renommage")
    }
}
