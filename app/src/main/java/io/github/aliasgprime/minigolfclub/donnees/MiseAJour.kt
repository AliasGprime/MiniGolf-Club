package io.github.aliasgprime.minigolfclub.donnees

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class Version(val numero: String, val notes: String, val url: String, val sha256: String)

sealed interface EtatMaj {
    data object Rien : EtatMaj
    data class Disponible(val version: Version) : EtatMaj
    data class Telechargement(val version: Version, val pourcent: Int) : EtatMaj
    data class Echec(val version: Version) : EtatMaj
    /** Réponse à une recherche demandée à la main. */
    data class Info(val message: String) : EtatMaj
}

/**
 * Cherche la dernière version publiée sur GitHub, la télécharge, vérifie son empreinte, puis ouvre
 * l'installateur d'Android. Android refuse de lui-même un APK signé avec une autre clé.
 */
class MiseAJour(private val context: Context, private val installee: String, private val scope: CoroutineScope) {
    private val dossier = File(context.cacheDir, "maj") // Aussi déclaré dans res/xml/fichiers.xml.
    private val _etat = MutableStateFlow<EtatMaj>(EtatMaj.Rien)
    val etat: StateFlow<EtatMaj> = _etat
    private var derniereRecherche = 0L
    private var recherche: Job? = null

    /** À l'ouverture : silencieux si rien de neuf ou hors ligne, et pas de rappel pour un aller-retour rapide. */
    fun chercherALOuverture() {
        val maintenant = System.currentTimeMillis()
        if (_etat.value != EtatMaj.Rien || maintenant - derniereRecherche < 10 * 60_000) return
        chercher(manuel = false)
    }

    fun chercher(manuel: Boolean) {
        if (_etat.value is EtatMaj.Telechargement) return
        derniereRecherche = System.currentTimeMillis()
        recherche?.cancel()
        recherche = scope.launch {
            // Le réseau n'est pas toujours prêt à l'ouverture : deux autres essais, sans rien afficher.
            for (attente in if (manuel) listOf(0L) else listOf(0L, 3_000L, 10_000L)) {
                delay(attente)
                val trouvee = withContext(Dispatchers.IO) { runCatching { derniereVersion() } }
                if (trouvee.isSuccess) {
                    val version = trouvee.getOrNull()
                    if (version != null) _etat.value = EtatMaj.Disponible(version)
                    else if (manuel) _etat.value = EtatMaj.Info("Tu as déjà la dernière version ($installee).")
                    return@launch
                }
            }
            derniereRecherche = 0
            if (manuel) _etat.value = EtatMaj.Info("Impossible de joindre GitHub. Vérifie ta connexion Internet.")
        }
    }

    private fun derniereVersion() =
        analyser(connexion(DERNIERE).inputStream.use { it.readBytes().decodeToString() }, installee)

    fun fermer() { _etat.value = EtatMaj.Rien }

    fun installer(version: Version) {
        _etat.value = EtatMaj.Telechargement(version, 0)
        scope.launch(Dispatchers.IO) {
            _etat.value = try {
                ouvrir(telecharger(version))
                EtatMaj.Rien
            } catch (_: Exception) {
                EtatMaj.Echec(version)
            }
        }
    }

    private fun connexion(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "MiniGolfClub")
    }

    private fun telecharger(version: Version): File {
        val cible = File(dossier, "MiniGolfClub-${version.numero}.apk")
        if (cible.exists() && empreinte(cible) == version.sha256) return cible
        dossier.deleteRecursively()
        if (!dossier.mkdirs()) throw IOException("Dossier")
        val partiel = File(dossier, "partiel")
        val connexion = connexion(version.url)
        val total = connexion.contentLengthLong
        connexion.inputStream.use { entree ->
            partiel.outputStream().use { sortie ->
                val tampon = ByteArray(64 * 1024)
                var fait = 0L
                while (true) {
                    val lu = entree.read(tampon)
                    if (lu < 0) break
                    sortie.write(tampon, 0, lu)
                    fait += lu
                    if (total > 0) _etat.value = EtatMaj.Telechargement(version, (fait * 100 / total).toInt())
                }
            }
        }
        if (empreinte(partiel) != version.sha256) throw IOException("Empreinte différente")
        if (!partiel.renameTo(cible)) throw IOException("Renommage")
        return cible
    }

    private fun ouvrir(apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fichiers", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }

    private fun empreinte(fichier: File): String {
        val sha = MessageDigest.getInstance("SHA-256")
        fichier.inputStream().use { entree ->
            val tampon = ByteArray(64 * 1024)
            while (true) {
                val lu = entree.read(tampon)
                if (lu < 0) break
                sha.update(tampon, 0, lu)
            }
        }
        return sha.digest().joinToString("") { "%02x".format(it) }
    }

    @Serializable
    private data class Fichier(val name: String, @SerialName("browser_download_url") val url: String, val digest: String? = null)

    @Serializable
    private data class Publication(@SerialName("tag_name") val tag: String, val body: String? = null, val assets: List<Fichier> = emptyList())

    companion object {
        private const val DEPOT = "AliasGprime/MiniGolf-Club"
        private const val DERNIERE = "https://api.github.com/repos/$DEPOT/releases/latest"
        private val json = Json { ignoreUnknownKeys = true }

        /** `null` si la version publiée n'est pas plus récente ou n'a pas d'APK vérifiable. */
        fun analyser(reponse: String, installee: String): Version? {
            val p = json.decodeFromString(Publication.serializer(), reponse)
            val numero = p.tag.removePrefix("v")
            if (comparer(numero, installee) <= 0) return null
            val apk = p.assets.firstOrNull { it.name.endsWith(".apk") && it.url.startsWith("https://github.com/$DEPOT/") } ?: return null
            val sha = apk.digest?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:") ?: return null
            return Version(numero, p.body.orEmpty().trim(), apk.url, sha)
        }

        fun comparer(a: String, b: String): Int {
            fun morceaux(v: String) = v.split('.').map { it.toIntOrNull() ?: 0 }
            val x = morceaux(a)
            val y = morceaux(b)
            for (i in 0 until maxOf(x.size, y.size)) {
                val ecart = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
                if (ecart != 0) return ecart
            }
            return 0
        }
    }
}
