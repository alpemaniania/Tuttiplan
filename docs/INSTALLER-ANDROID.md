# Installer Tuttiplan sur un téléphone Android

Tuttiplan n'est pas encore sur le Play Store. Pour l'essayer, on installe à la main le fichier de l'app (un **APK**) fabriqué par l'intégration continue (CI) à chaque modification du projet.

Il faut :

- un téléphone sous **Android 8.0 ou plus récent** ;
- un compte GitHub (gratuit), car GitHub ne laisse télécharger les fichiers de la CI qu'aux personnes connectées ;
- un ordinateur et un câble USB, ou seulement le téléphone (voir l'étape 2).

> Les noms des menus changent un peu d'une marque à l'autre (Samsung, Xiaomi, Pixel…). Si un nom ne correspond pas, cherche-le avec la loupe des Paramètres.

## 1. Télécharger l'APK

1. Connecte-toi à GitHub.
2. Ouvre la [liste des exécutions réussies de la CI sur `main`](https://github.com/alpemaniania/Tuttiplan/actions/workflows/ci.yml?query=branch%3Amain+is%3Asuccess).
3. Clique sur la première ligne : c'est la version la plus récente.
4. Descends jusqu'à la section **Artifacts**, puis clique sur **apk-debug** pour télécharger le fichier `apk-debug.zip`.
5. Décompresse le zip. Le fichier à installer est **`foss/debug/android-foss-debug.apk`**.
   - L'autre APK, `play`, est la future version du Play Store. Pour l'instant, les deux font la même chose : prends `foss`.

**« Artifacts » est vide ou indique « expired » ?** GitHub efface ces fichiers au bout de 14 jours. Pour en fabriquer un nouveau, ouvre la [page de la CI](https://github.com/alpemaniania/Tuttiplan/actions/workflows/ci.yml), clique sur **Run workflow**, choisis la branche `main`, valide, puis attends environ 5 minutes que la ligne passe au vert.

## 2. Copier l'APK sur le téléphone

Choisis l'une de ces méthodes :

- **Avec un câble USB** : branche le téléphone et, dans la notification « USB » du téléphone, choisis **Transfert de fichiers**. Le téléphone apparaît dans l'Explorateur de fichiers de Windows. Copie l'APK dans son dossier **Download**.
- **Sans câble** : fais l'étape 1 directement dans le navigateur du téléphone. L'app **Fichiers** du téléphone sait ouvrir le zip (bouton **Extraire**).

## 3. Installer

1. Sur le téléphone, ouvre l'app **Fichiers** (ou **Mes fichiers**), puis le dossier **Téléchargements**.
2. Touche **`android-foss-debug.apk`**.
3. La première fois, Android bloque l'installation : *« Pour votre sécurité, votre téléphone n'est pas autorisé à installer des applis inconnues de cette source »*.
   - Touche **Paramètres**.
   - Active **Autoriser cette source**.
   - Reviens en arrière.

   Cette autorisation ne concerne que l'app Fichiers. Tu peux la désactiver après l'installation.
4. Touche **Installer**.
5. **Google Play Protect** peut afficher *« Appli non analysée »* ou *« Appli inconnue »*. C'est normal : l'app ne vient pas du Play Store.
   - Touche **Plus de détails**, puis **Installer quand même**.
   - S'il propose d'envoyer l'app pour analyse, tu peux refuser.
6. Touche **Ouvrir**. Tuttiplan s'ouvre sur la semaine en cours.

## 4. Premiers pas

- **Les rappels** : la première fois que tu enregistres un événement avec un rappel, l'app demande l'autorisation d'afficher des notifications. Accepte-la, sinon les rappels n'apparaîtront pas.
  - Si tu as refusé, un bandeau **Activer** s'affiche en haut de l'agenda : il ouvre directement le bon réglage.
- **Tes données** restent sur le téléphone : il n'y a ni compte ni sauvegarde en ligne pour l'instant. **Désinstaller l'app efface tous tes événements.**

## 5. Mettre à jour

Télécharge le nouvel APK comme à l'étape 1, puis installe-le par-dessus l'ancien (étape 3) : **tes événements sont conservés**.

Android n'accepte une mise à jour que si elle est « signée » avec la même clé que la version installée. La CI signe donc tous ses APK avec la même clé de test, gardée dans les GitHub Secrets.

**Le message « Application non installée : le package est en conflit avec un package existant »** veut dire que la version installée a été signée avec une autre clé. C'est le cas des APK fabriqués avant le 14/12/2026, ou de ceux compilés sur un autre ordinateur. Il faut alors désinstaller l'ancienne version, ce qui **efface ses événements**, puis installer la nouvelle.

Pour désinstaller : appui long sur l'icône Tuttiplan, puis **Désinstaller** (ou **Infos sur l'appli**, puis **Désinstaller**).

## 6. Quoi essayer

- Créer un événement qui se répète « tous les mardis », puis en modifier une seule occurrence.
- Changer de vue : jour, semaine, mois ou liste (bouton calendrier en haut).
- Mettre un rappel 2 minutes plus tard, verrouiller le téléphone et attendre la notification.
- Passer en **mode avion** : tout fonctionne, rien ne passe par Internet.
- Mettre le téléphone en anglais (ou seulement l'app, sous Android 13 et plus : *Paramètres › Applis › Tuttiplan › Langue*) : l'app suit.
- Agrandir le texte au maximum (*Paramètres › Affichage › Taille de police*) : rien ne doit être coupé ni se chevaucher.
- Activer **TalkBack** (*Paramètres › Accessibilité › TalkBack*) : chaque bouton et chaque événement doit être annoncé.
  - Avec TalkBack, on touche une fois pour entendre, deux fois pour activer, et on fait défiler avec deux doigts.

Un problème ? Ouvre une [issue sur GitHub](https://github.com/alpemaniania/Tuttiplan/issues) en précisant le modèle du téléphone, la version d'Android et ce que tu as fait juste avant.
