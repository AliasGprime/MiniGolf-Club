# MiniGolf Club

Application Android, en français, pour noter ses parties de mini-golf entre amis et suivre les statistiques de chacun.

- **Classement** : joueurs classés par moyenne, victoires ou birdies, par endroit, et toutes les cartes de pointage par année.
- **Joueurs** : statistiques, bilan par parcours, mode et année, progression et répartition des coups.
- **Parcours** : nombre de trous et par de chaque trou, record, moyenne par trou, progression.
- **Modes de jeu** : règles maison décrites et suivies à part.
- **Statistiques spéciales** : birdies par trou, défaites entre deux victoires.
- **Partie en cours** : pointage d'une touche, enregistré au fur et à mesure.

## Installer

Télécharger l'APK de la [dernière version](https://github.com/AliasGprime/MiniGolf-Club/releases/latest) sur un téléphone Android 8 ou plus récent. L'application propose ensuite elle-même les nouvelles versions.

## Données

Tout reste sur le téléphone, dans un fichier JSON. L'application n'envoie rien : elle consulte seulement GitHub pour savoir s'il existe une nouvelle version. Le menu ⋮ permet d'exporter et d'importer la base.

```json
{
  "version": 1,
  "joueurs": [{ "id": 1, "nom": "Alex" }, { "id": 2, "nom": "Dany" }],
  "parcours": [{ "id": 1, "nom": "Les Dunes", "ville": "Granby", "pars": [2, 3, 2] }],
  "modes": [{ "id": 1, "nom": "Standard", "regles": "" }],
  "parties": [{
    "id": 1, "parcours": 1, "mode": 1, "date": "2026-07-01T19:30", "terminee": true,
    "pars": [2, 3, 2],
    "cartes": [{ "joueur": 1, "coups": [1, 3, 2] }, { "joueur": 2, "coups": [2, 2, 4] }]
  }]
}
```

Les `cartes` sont dans l'ordre de jeu. Un trou pas encore joué vaut `null`. Une base incohérente est refusée à l'importation, avec l'explication.
