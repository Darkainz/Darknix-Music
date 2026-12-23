# Darknix Music : analyse des logiciels existants

Relevé du 23 décembre 2026. Sources : fiches GitHub, README et fichiers de la dernière version publiée ; manifeste Android du code pour le support TV ; site de Spotify.

**Limites.** Aucune application n'a été installée ni testée. Un « – » veut dire « non annoncé dans ce qui a été lu », pas « absent à coup sûr ». Les recherches GitHub couvrent les projets les plus visibles, pas la totalité.

## 1. L'essentiel

1. **Votre idée existe déjà en grande partie.** Levyra, Metrolist et nori visent chacun Android, Android TV et Windows.
2. **Les trois dépôts de départ n'ont pas de mode TV** (aucune déclaration TV trouvée dans leur code Android). C'est la place la moins occupée.
3. **« N'importe quelle musique gratuitement » repose sur des services tiers** (surtout YouTube Music, parfois des plateformes chinoises), souvent utilisés hors de leurs conditions. Voir la section 7.
4. **La source audio est le point fragile.** Plusieurs projets signalent des coupures côté YouTube (jeton « PoToken », flux « SABR »).

## 2. Les trois dépôts de départ

| | LX Music | Spotube | SimpMusic |
|---|---|---|---|
| Étoiles | 56 700 (+ 20 400 mobile) | 51 500 | 15 100 |
| Licence | Apache-2.0 + conditions | AGPL-3.0 | GPL-3.0 + conditions |
| Technique | Electron/Vue ; React Native (mobile, dépôt séparé) | Kotlin Compose Multiplatform | Kotlin Compose Multiplatform |
| Android | Oui (autre dépôt) | Oui | Oui |
| Windows | Oui (dès Windows 7) | Oui | Oui |
| Android TV | Non trouvé | Non trouvé | Non trouvé |
| Autres | macOS, Linux | iOS, macOS, Linux | iOS, macOS, Linux |
| Source audio | « sources » importées par l'utilisateur ; métadonnées de plateformes chinoises | plugins | YouTube Music / YouTube |

**Ce que chacun a de particulier**

- **LX Music** : catalogues chinois (Kuwo, Kugou, Migu…), sources interchangeables, serveur de synchronisation à héberger soi-même, API locale, Windows 7. Interface pour utilisateurs avertis, surtout en chinois. L'auteur annonce reporter son effort sur [Any Listen](https://github.com/any-listen/any-listen).
- **Spotube** : tout passe par des plugins (métadonnées et audio), sans télémétrie. Il a retiré son intégration Spotify après une mise en demeure en 2025.
- **SimpMusic** : le plus riche des trois. Paroles mot à mot, égaliseur 10 bandes, fondu « DJ », écoute à plusieurs, synchronisation téléphone ↔ PC, Android Auto, reconnaissance de titres, bilan annuel, suggestions par IA.

## 3. Autres projets : plateformes

✔ = fichier publié ou déclaration dans le code. « n.v. » = licence non vérifiée.

| Projet | Étoiles | Android | TV | Windows | Source principale | Licence |
|---|---|---|---|---|---|---|
| [Metrolist](https://github.com/MetrolistGroup/Metrolist) | 16 500 | ✔ | ✔ | ✔ | YouTube Music | GPL-3.0 |
| [Levyra](https://github.com/LUC4N3X/Levyra-deepsound) | 4 200 | ✔ | ✔ | ✔ | YouTube Music, JioSaavn, fichiers | GPL-3.0 |
| [nori](https://github.com/norifm/nori) | 160 | ✔ | ✔ | ✔ | fichiers, serveur perso, plugins | AGPL-3.0 |
| [MusicFree](https://github.com/maotoumao/MusicFree) + [Desktop](https://github.com/maotoumao/MusicFreeDesktop) | 30 300 + 9 600 | ✔ | – | ✔ | plugins uniquement | AGPL-3.0 |
| [Musify](https://github.com/gokadzev/Musify) | 4 600 | ✔ | – | ✔ | YouTube | GPL-3.0 |
| [namida](https://github.com/namidaco/namida) | 7 200 | ✔ | – | ✔ | fichiers, YouTube | spécifique |
| [Nuclear](https://github.com/nukeop/nuclear) | 19 200 | – | – | ✔ | plugins | AGPL-3.0 |
| [muffon](https://github.com/staniel359/muffon) | 2 300 | – | – | – (Linux, macOS en v2.5.0) | nombreux services | AGPL-3.0 |
| [sonora](https://github.com/sonorahq/sonora) | 4 100 | – | – | ✔ | services avec compte, fichiers | GPL-3.0 |
| [BitChord](https://github.com/kushagrasinghx/BitChord) | 9 100 | ✔ | – | – | YouTube Music, modules | GPL-3.0 |
| [ArchiveTune](https://github.com/rukamori/ArchiveTune) | 9 700 | ✔ | – | – | YouTube Music | GPL-3.0 |
| [Flow](https://github.com/Flow-Tube/Flow) | 4 300 | ✔ | ✔ | – | YouTube + YouTube Music | GPL-3.0 |
| [vivi-music](https://github.com/vivizzz007/vivi-music) | 4 400 | ✔ | ✔ | – | YouTube Music | n.v. |
| [Echo Music](https://github.com/EchoMusicApp/Echo-Music) | 3 400 | ✔ | ✔ | – | YouTube Music | n.v. |
| [Kreate](https://github.com/knighthat/Kreate) | 1 200 | ✔ | ✔ | – | YouTube Music, serveur perso, fichiers | GPL-3.0 |
| [Stash](https://github.com/rawnaldclark/Stash) | 2 000 | ✔ | – | – | comptes Spotify / YouTube | GPL-3.0 |
| [LastWave Desktop](https://github.com/Clash-Projects/LastWave-Desktop) | 4 100 | version séparée | – | ✔ | YouTube Music | n.v. |
| [limusic](https://github.com/SimoHypers/limusic), [ytm-rs](https://github.com/grapedjuice/ytm-rs), [ytmdesktop](https://github.com/ytmdesktop/ytmdesktop) | 2 600 à 6 900 | – | – | ✔ | YouTube Music | n.v. |

**Spécialistes de la TV** (à étudier pour la navigation à la télécommande)

| Projet | Point fort |
|---|---|
| [ZL-Music TV](https://github.com/kaosZL/ZL_Musicos) (Apache-2.0) | dérivé de LX ; le téléphone sert de clavier et de télécommande par QR code |
| [walkman-tv](https://github.com/SincereXing/walkman-tv) (Apache-2.0) | natif Compose for TV, saisie par QR code, import de playlists |
| [myMusic](https://github.com/mytv-android/myMusic) (AGPL-3.0) | téléphone, pliable et TV ; regroupe plusieurs plateformes et change de source seul |
| [FireTube](https://github.com/PalmerinTek/firetube) (GPL-3.0) | Android TV et Fire TV, petit projet complet |

**À ne pas prendre comme base** : ViMusic (archivé), Harmony Music (plus maintenu), InnerTune (inactif depuis fin 2025).

## 4. Fonctions : qui a quoi

| Fonction | LX | Spotube | SimpMusic | Metrolist | Levyra | nori | MusicFree | Musify | Spotify gratuit | Spotify Premium |
|---|---|---|---|---|---|---|---|---|---|---|
| Sans publicité | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | – | ✔ |
| Choisir n'importe quel titre | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | limité | ✔ |
| Hors ligne / téléchargement | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | – | ✔ |
| Sans perte (FLAC) | selon source | – | – | – | ✔ optionnel | – | selon plugin | – | – | ✔ 24 bit/44,1 kHz |
| Fichiers locaux | ✔ | – | – | – | ✔ | ✔ | ✔ | – | envoi de fichiers* | envoi de fichiers* |
| Paroles synchronisées | ✔ | ✔ | ✔ mot à mot | ✔ | ✔ mot à mot | ✔ | ✔ | ✔ | ✔ | ✔ |
| Égaliseur | – | – | ✔ | – | ✔ | ✔ | ✔ | ✔ | à vérifier | ✔ |
| Fondu / AutoMix | – | – | ✔ | – | ✔ | ✔ | – | – | – | ✔ |
| Import de playlists | ✔ (plateformes chinoises) | ✔ | ✔ Spotify, Apple | ✔ | ✔ | – | ✔ | ✔ Spotify | – | – |
| Synchro entre appareils | ✔ serveur perso | selon plugin | ✔ | via compte | via YouTube | – | sauvegarde WebDAV | réseau local | ✔ | ✔ |
| Écoute à plusieurs | – | – | ✔ | ✔ | ✔ réseau local | ✔ | – | – | – | ✔ Jam |
| Diffusion (Cast…) | – | – | ✔ | ✔ + DLNA, Sonos | ✔ | – | – | – | ✔ | ✔ |
| Android Auto | – | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ |
| Plugins / sources ajoutables | ✔ | ✔ | – | – | – | ✔ | ✔ | – | – | – |
| Reconnaissance de titres | – | – | ✔ | ✔ | ✔ | – | – | – | – | – |
| Bilan / statistiques | – | – | ✔ | – | ✔ | – | – | ✔ | ✔ Wrapped | ✔ |
| Recommandations personnelles | – | selon plugin | ✔ | ✔ | ✔ | – | selon plugin | – | ✔ | ✔ + DJ, playlists IA |
| Podcasts | – | – | ✔ | – | ✔ | – | – | – | ✔ | ✔ + livres audio |

\* [Fonction annoncée en décembre 2026](https://techcrunch.com/2026/12/17/spotify-now-lets-users-upload-and-stream-their-own-audio-across-devices/) ; ses conditions par formule n'ont pas été vérifiées.

## 5. Face à Spotify

**Prix en France** ([spotify.com/fr/premium](https://www.spotify.com/fr/premium/)) : Personnel 12,14 € par mois, Étudiant 7,07 €, Duo 17,20 €, Famille 21,24 €.

**Gratuit.** Depuis septembre 2025, on peut [choisir et lancer un titre](https://newsroom.spotify.com/2025-09-15/free-experience-updates-features-tips/) sur mobile, avec un [quota quotidien non communiqué](https://techcrunch.com/2025/09/15/spotify-will-now-let-free-users-pick-and-play-tracks/). Le sans-perte, les playlists IA et Mix restent payants.

**Ce que Spotify fait et qu'aucun projet étudié n'annonce au même niveau**

- Des recommandations nourries par une très large base d'auditeurs (Discover Weekly, daylist, DJ).
- Un catalogue sous licence, qui rémunère les artistes et ne dépend pas d'un contournement.
- La reprise d'un appareil à l'autre sur plus de 2 000 appareils (TV, consoles, montres…).
- L'installation depuis les magasins d'applications officiels.

**Ce que les projets libres font et que Spotify ne fait pas**

- Aucune publicité ni abonnement.
- Des titres de YouTube absents de Spotify : reprises, remix, concerts.
- Des sources au choix et une personnalisation poussée.
- Peu ou pas de suivi, selon les projets.

## 6. Ce qui manque au marché

C'est une lecture des tableaux ci-dessus, pas une étude des utilisateurs.

1. Une **application TV agréable**, avec le téléphone comme clavier et télécommande.
2. La **même bibliothèque** sur téléphone, PC et TV, sans compte Google obligatoire.
3. Une **bascule automatique de source** quand l'une tombe (myMusic et Levyra le font en partie).
4. Une interface **simple et en français**.

## 7. Risques à connaître avant de construire

- **Conditions d'utilisation et droit d'auteur.** Metrolist prévient que son usage peut enfreindre les conditions de YouTube. Diffuser ou télécharger sans droits expose les utilisateurs, et vous davantage si vous distribuez l'application. Spotube a reçu une [mise en demeure](https://github.com/ChrisTitusTech/winutil/pull/3372).
- **Google Play.** FireTube indique que Play refuse la lecture de YouTube en arrière-plan. Il faut prévoir une distribution par APK.
- **APK aussi encadrés.** La [vérification des développeurs Android](https://developer.android.com/developer-verification) s'applique depuis septembre 2026 dans quelques pays, avec une extension mondiale annoncée pour 2027. Sans identification auprès de Google, l'installation deviendra plus difficile.
- **Pannes.** YouTube change souvent ; il faut pouvoir corriger en quelques jours ([exemple chez Metrolist](https://github.com/MetrolistGroup/Metrolist/issues/6226)).
- **Licences.** Distribuer un dérivé de code GPL ou AGPL oblige à publier le vôtre. SimpMusic ajoute l'attribution, un autre nom et l'interdiction d'entraîner une IA avec son code. LX a ses propres conditions.

## 8. Trois façons de construire

| Voie | Principe | Pour | Contre |
|---|---|---|---|
| **A. Partir de Levyra** (recommandé) | dériver le projet qui couvre Android, TV et Windows avec le plus de fonctions | résultat rapide, mode TV existant, code Kotlin partagé | code à publier sous GPL, projet à mainteneur principal unique |
| **B. Partir de Metrolist** | même principe, communauté plus grande | très actif, TV déclarée, Cast et DLNA | centré sur YouTube ; maturité TV à tester |
| **C. Écrire de zéro** avec sources en plugins | notre propre application, TV d'abord | liberté de design et de licence, aucune source intégrée | beaucoup plus long pour égaler l'existant |

Avant de choisir, **installez Levyra et Metrolist sur votre TV et votre PC** : une déclaration TV dans le code ne dit rien sur le confort à la télécommande.
