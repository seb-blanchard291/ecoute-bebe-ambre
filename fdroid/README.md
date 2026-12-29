# Soumission aux dépôts officiels F-Droid

Ce dossier contient tout le nécessaire :

- `fr.ambre.babyphone.yml` : fichier de métadonnées prêt à soumettre au dépôt de recettes F-Droid.

Les textes du magasin (titres, descriptions, notes de version) sont fournis
dans `fastlane/metadata/android/` à la racine du dépôt : F-Droid les lit
directement depuis les sources de l'app.

## Étapes de soumission

1. Créer un compte sur https://gitlab.com (et y connecter GitHub pour
   l'authentification).
2. Forcher https://gitlab.com/fdroid/fdroiddata.
3. Copier `fr.ambre.babyphone.yml` dans `metadata/` du fork.
4. Créer une branche et ouvrir une Merge Request vers `fdroid/fdroiddata`
   (master) avec pour titre `Add fr.ambre.babyphone`.
5. Répondre aux remarques de la revue bénévole ; la construction et la
   publication sont ensuite automatisées par F-Droid.

## Notes

- F-Droid recompile l'app depuis les sources et la signe avec sa propre clé :
  les utilisateurs venant d'un APK signé différemment devront réinstaller.
- Les versions suivantes sont détectées automatiquement grâce aux tags
  `vX.Y.Z` (`AutoUpdateMode: Version v%v`, `UpdateCheckMode: Tags`).
