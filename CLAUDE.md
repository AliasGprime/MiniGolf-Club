# MiniGolf Club

Application Android native (Kotlin, Compose), en français du Québec. La personne propriétaire décrit des résultats et installe l'APK : lui répondre en français simple.

## Commandes

```bash
export JAVA_HOME="C:/Program Files/Eclipse Adoptium/jdk-21.0.7.6-hotspot"
./gradlew testDebugUnitTest lintDebug
./gradlew assembleRelease   # signé avec ~/MiniGolfClub-signature/signing.properties
```

## Publier une version

1. Augmenter `versionName` et `versionCode` dans `version.properties`.
2. Écrire `docs/versions/<version>.md` : ce texte s'affiche dans la fenêtre de mise à jour, donc sans Markdown.
3. Vérifier sur émulateur, valider dans Git, puis `./publier.sh`.

## Architecture (`app/src/main/java/io/github/aliasgprime/minigolfclub/`)

- `donnees/Base.kt` : modèle, format JSON, validation et modifications de la base.
- `donnees/Stats.kt` : calculs purs, testés.
- `donnees/Csv.kt` : exportation pour un tableur.
- `donnees/Depot.kt` : base en mémoire, réécrite dans `base.json` à chaque changement.
- `donnees/MiseAJour.kt` : dernière version GitHub, téléchargement vérifié, installateur Android.
- `ui/` : un fichier par page ou écran.

## Règles

- La base de données ne quitte jamais le téléphone : pas de copie infonuagique, aucun nom réel ni pointage dans le dépôt. Les essais vont dans `essais/`, ignoré par Git.
- Une base existante doit toujours rester lisible : nouveau champ = valeur par défaut. Augmenter `VERSION_FORMAT` seulement si l'ancienne application ne peut plus lire le fichier.
- Un birdie est un trou d'un coup, pas un coup sous le par. `Partie.trouDUnCoup` regarde les coups joués, pas le pointage : 2 coups avec face (pointage 1) n'est pas un birdie, contrairement à l'ancienne application.
- `Carte.coups` est le pointage inscrit, `Carte.reels` les coups joués. Tout total ou gagnant passe par `Partie.points` (équipes), jamais par `coups` directement.
- Les noms de modes personnels restent du texte libre ; seuls les modes avec une `cle` changent le calcul.
- Ne jamais mettre la clé de signature dans le dépôt.
