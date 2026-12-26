# Darknix Music : conception de la première version

Date : 23 décembre 2026. Statut : **à relire**. Comparaison des projets existants : [ANALYSE.md](../../../ANALYSE.md).

## 1. Intention

Un lecteur de musique **libre et public**, dans l'esprit de SimpMusic, pour **téléphone Android, Android TV et Windows**. Son point fort : une vraie expérience sur la télé, là où LX Music, Spotube et SimpMusic n'ont pas de mode TV.

La première version doit prouver qu'**un titre se cherche et se joue bien sur les trois écrans**.

## 2. Objectifs, non-objectifs, interdits

**Objectifs de la version 1**

1. Chercher un titre, un album ou un artiste, puis l'écouter.
2. Lecture en arrière-plan (Android) et file d'attente.
3. Favoris et playlists enregistrés sur l'appareil, sans compte.
4. Paroles synchronisées quand elles existent.
5. Interface TV entièrement pilotable à la télécommande, avec le téléphone comme clavier.
6. Un APK unique pour téléphone et TV, un installateur Windows.
7. Français et anglais.

**Non-objectifs (plus tard)** : écoute hors ligne, import Spotify, synchronisation entre appareils, égaliseur, écoute à plusieurs, Cast, Android Auto, iOS, macOS, Linux, compte Google.

**Interdits** (le projet serait raté même s'il fonctionne)

- Publicité, télémétrie ou serveur à nous qui collecte des données.
- Une action sur TV qui exige une souris ou un écran tactile.
- Du code repris sans respecter sa licence ou sans citer son auteur.

## 3. Contraintes

- **Licence GPL-3.0.** Les briques d'accès à YouTube l'imposent. Le code Apache-2.0 peut être intégré. Le code AGPL n'est pas copié : on reprend seulement les idées.
- **Source : YouTube Music**, utilisé hors de ses conditions. Risque de panne et de demande de retrait, à dire clairement dans le README.
- **Distribution par GitHub** (APK, installateur). Pas de Google Play. L'identification auprès de Google (vérification des développeurs Android) est à prévoir avant son extension mondiale de 2027.
- Aucun jeton ni donnée personnelle dans le dépôt.

## 4. Approches envisagées

| Approche | Pour | Contre |
|---|---|---|
| **Notre application** (retenue) | identité propre, TV pensée dès le départ | plus long |
| Reprendre Metrolist | trois plateformes déjà là, équipe active | copie, mises à jour à suivre |
| Reprendre Levyra | le plus de fonctions | copie, travail concentré sur deux comptes |

**Choix : notre application**, en étudiant les autres pour réutiliser ce qui est utile.

## 5. Choix techniques (mes propositions)

| Sujet | Choix | Raison |
|---|---|---|
| Langage et interface | Kotlin, Compose Multiplatform | un seul code pour Android, TV et Windows ; même base que les projets étudiés |
| Accès à YouTube Music | [innertubex](https://github.com/MetrolistGroup/innertubex) | cible Android et le bureau (JVM) ; recherche, pages et flux audio |
| Lecture Android et TV | Media3 (ExoPlayer) | standard, gère l'arrière-plan et les touches de la télécommande |
| Lecture Windows | libVLC (via vlcj) | licence compatible, moteur aussi utilisé par Levyra |
| Données locales | SQLite, via SQLDelight | fonctionne sur les deux plateformes |
| Paroles | LRCLIB, puis les paroles synchronisées de YouTube | gratuit, sans compte |

## 6. Les parties

```
app-android ──┐                      ┌── source (YouTube, via innertubex)
              ├── ui ── domaine ─────┼── paroles
app-windows ──┘                      ├── bibliotheque (SQLDelight)
                                     └── lecteur (Media3 / libVLC)
```

| Partie | Rôle | Dépend de |
|---|---|---|
| `domaine` | modèles (titre, album, artiste, playlist) et file d'attente ; aucune dépendance à une plateforme | rien |
| `source` | interface « chercher, ouvrir une page, obtenir le flux » ; une implémentation YouTube | domaine |
| `lecteur` | interface de lecture ; une implémentation par plateforme | domaine |
| `bibliotheque` | favoris, playlists, historique | domaine |
| `paroles` | trouve et synchronise les paroles | domaine |
| `ui` | écrans partagés, mise en page téléphone et bureau, mise en page TV | les interfaces ci-dessus |
| `saisie-tv` | QR code et petite page web locale pour taper depuis le téléphone | rien (`app-android` le relie à `ui`) |

L'interface `source` isole YouTube : quand il change, ou si l'on ajoute une autre source, le reste ne bouge pas.

**Parcours d'une écoute :** recherche → `source` renvoie des résultats → choix d'un titre → file d'attente → `source` fournit le flux → `lecteur` joue → `paroles` affiche.

## 7. Écrans

- **Accueil** : recherche, écoutés récemment, favoris, playlists.
- **Recherche** : résultats par titres, albums, artistes, playlists.
- **Album, artiste, playlist** : liste et « tout lire ».
- **Lecture en cours** : pochette, commandes, file d'attente, paroles.
- **Réglages** : langue, qualité audio, à propos et licences.

**Sur TV** : navigation latérale, élément sélectionné toujours visible, retour cohérent, touches média actives. La recherche propose le clavier à l'écran **et** un QR code.

**Saisie depuis le téléphone** : le serveur local n'est ouvert que pendant l'écran de recherche, exige le code temporaire contenu dans le QR, n'accepte que du texte, et ne fonctionne que sur le réseau local.

## 8. Pannes et erreurs

| Cas | Comportement |
|---|---|
| Pas de réseau | message et bouton « Réessayer » ; la bibliothèque reste consultable |
| Flux refusé par YouTube | autre méthode d'accès ; si tout échoue, message clair et titre suivant |
| Trois titres en échec de suite | arrêt, et message invitant à vérifier les mises à jour |
| Pas de paroles | zone masquée, sans erreur |
| Nouvelle version | avis dans l'application avec le lien GitHub, sans installation automatique |

## 9. Ordre de construction et risque principal

**Étape 0, avant tout le reste : un essai jetable** qui joue un titre en entier sur un téléphone, une TV et Windows.

C'est le risque principal, pour deux raisons :

- YouTube exige parfois un jeton de preuve (« PoToken ») que l'application doit fournir. Un [ticket de Metrolist](https://github.com/MetrolistGroup/Metrolist/issues/6226) montre une coupure vers une minute sur ordinateur quand il manque.
- Certains titres ne sont servis qu'en flux découpé (« SABR »), qu'il faut brancher nous-mêmes sur les deux lecteurs.

Si Windows bloque, on en reparle avant de continuer.

Ensuite : lecteur et file d'attente → recherche et pages → bibliothèque → paroles → interface TV et saisie par QR → paquets d'installation.

### Résultat de l'étape 0 (23 décembre 2026)

- Un titre joué en entier (213 s) : Windows (libVLC, son coupé), émulateur Android TV, émulateur tablette (ExoPlayer).
- Flux obtenu par le client « VISIONOS » d'innertubex, **sans PoToken ni SABR**. C'est un seul chemin d'accès : il faut un repli si YouTube le ferme.
- Sur Windows, six titres sur sept ont été téléchargés ; le septième est déclaré indisponible. Des échecs passagers ont disparu au second essai : l'application doit réessayer.
- Non testé : lecture pendant le téléchargement, appareils réels, son entendu.
- Les messages d'erreur réseau contiennent l'URL signée et l'adresse IP : à masquer dans les journaux.
- Java 25 (celui d'Android Studio) et Gradle 9.9.4 conviennent, Java 21 n'a pas été nécessaire.

### Ajustements de l'étape 1

- `lecteur` est séparé en deux contrats : `AudioEngine` (un par plateforme, joue un flux) et `PlaybackController` (partagé, gère la file, les réessais et l'arrêt après 3 échecs).
- `source` dépend aussi de `paroles`, pour fournir les paroles synchronisées de YouTube en repli.
- Compose Multiplatform 1.12.2 et non 1.13.0, qui exigerait compileSdk 37.1.
- À l'étape 2, `lecteur` devra devenir multiplateforme pour accueillir Media3 et libVLC.

### Résultat de l'étape 2

- La lecture progressive fonctionne sur l'émulateur Android TV (arrière-plan et touches média compris) et avec libVLC sous Windows (sortie coupée).
- **Non livré : la continuation par titres proches (section 12).** La requête radio anonyme n'a renvoyé que le titre de départ. À étudier à l'étape 3.
- Connu : si l'on met en pause pendant l'attente des titres proches puis qu'ils arrivent, la lecture reprend. Inatteignable tant que la continuation n'existe pas.
- Sous Windows, une lecture réseau bloquée peut retarder le titre suivant jusqu'à 15 s.

### Étape 3 : plan validé le 23 décembre 2026

YouTube Music répond « indisponible dans votre région » sur la connexion de développement. La recherche de titres et la suite automatique passent donc par le YouTube classique. Un VPN sur l'appareil pourra redonner YouTube Music ; l'application n'en contient pas.

- **Écrans :** accueil avec recherche et accès à « En cours » ; résultats (titres = vidéos YouTube, artistes, playlists) ; page playlist avec « Tout lire » (500 titres au plus) ; page artiste (playlists seulement) ; lecture en cours (pochette, commandes, file).
- **Recherche :** titres par `InnerTube.search(WEB)` et sa continuation ; artistes et playlists par `searchPage` ; pages par `artistPage` et `playlistPage` avec `moreItems`.
- **Suite automatique :** `next(WEB, videoId, "RD<id>")` ; si vide, les vidéos liées de `next(WEB, videoId)`.
- **Dépendance ajoutée :** `kotlinx-serialization-json`. Les pochettes sont chargées sans bibliothèque d'images.
- **Reportés :** albums, favoris, récents, playlists personnelles, paroles, navigation latérale TV (étape 6), QR code, réglages et avis de version (après l'étape 4).
- **Terminé quand :** un titre cherché s'écoute en entier sur émulateur téléphone, émulateur TV et Windows ; tout se pilote à la télécommande avec sélection visible et retour cohérent ; « Réessayer » sans réseau, distinct de « Aucun résultat » ; FR et EN ; aucune adresse de flux dans les journaux.

### Résultat de l'étape 3 (24 décembre 2026)

- Recherche, lecture, suite automatique et pages vérifiées sur les émulateurs TV et tablette. Disposition téléphone étroite et fenêtre Windows non essayées.
- Avec un VPN gratuit actif, la plupart des flux sont refusés ; sans VPN, YouTube Music n'offre qu'un catalogue restreint.
- **Limite :** les titres des chaînes « Artiste - Topic » (catalogue YouTube Music) sont refusés ici, donc « Tout lire » échoue sur les playlists qui en sont faites. La cause régionale est probable, non prouvée. Piste : les remplacer par une vidéo ordinaire équivalente.
- YouTube Music en source principale : approuvé, à faire ensuite ; utile seulement là où il est disponible.

### Résultat de l'étape 4 (25 décembre 2026)

- Livré : favoris, récents (100, effaçables), playlists locales, paroles synchronisées de LRCLIB à la place de la file.
- Écarts avec la conception : « Pas de paroles » est écrit au lieu de masquer la zone ; les paroles YouTube, le renommage et l'ordre des playlists sont reportés ; la sauvegarde Android est gardée (dite dans le README).
- Essayé sur l'émulateur Android TV à la télécommande (paroles suivies avec sauts avant et arrière, panne réseau puis « Réessayer ») et avec sa fenêtre réduite à la taille d'un téléphone.
- Non essayé : paroles et bibliothèque à l'usage sous Windows, appareils réels, paquet Windows (il demandera sans doute le module `java.sql`).

## 10. Vérification

- Tests automatiques : file d'attente, bibliothèque, choix et calage des paroles, `source` avec des réponses enregistrées.
- Essais réels à chaque étape sur téléphone, TV (ou émulateur TV) et Windows.
- Critère de réussite : sur les trois, chercher un titre, l'écouter en entier, l'ajouter à une playlist et le retrouver après redémarrage. Sur TV, avec la télécommande seule.

## 11. Laissé au développeur

Nom des paquets, découpage fin des modules, apparence détaillée (thème, couleurs, icône), bibliothèques mineures (images, QR code, serveur local, injection de dépendances).

## 12. Points que j'ai décidés seul

- Android 8 minimum, Windows 10 minimum.
- Pas de compte Google en version 1.
- Quand la file d'attente est finie, la lecture continue avec des titres proches.
- Qualité audio haute par défaut.
- Dépôt public sur GitHub sous le nom « Darknix Music », README en anglais et en français.
