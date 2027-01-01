# VeVak

**Privacy-first, local-first location sharing by SMS. Internet is optional and never required for the core SMS workflow.**

🇫🇷 Français ci-dessous  
🇬🇧 [English](#english)

> [!WARNING]
> VeVak ne contacte pas les services de secours et ne remplace pas le 112/911 ni les fonctions d'urgence natives du téléphone. Le projet est encore en bêta et doit être validé sur davantage d'appareils réels.

## Distribution F-Droid (en préparation)

La variante `foss` est prévue pour F-Droid, avec une compilation sans Google Play Services. Le dossier et les contrôles de publication sont décrits dans [`docs/FDROID.md`](docs/FDROID.md). **VeVak n'est pas encore publiée sur le dépôt officiel F-Droid.** Les tests physiques et la validation de la compilation de publication restent nécessaires.

## VeVak 0.3.16 — bêta de validation (code source actuel ; versionCode 19)

**[Télécharger la dernière APK bêta FOSS validée](https://github.com/jasmin-abernathy/vevak/releases/download/beta/VeVak-beta.apk)** · [Notes de version et empreinte SHA-256](https://github.com/jasmin-abernathy/vevak/releases/tag/beta). Le fichier reste celui de la dernière compilation validée jusqu'à la fin du workflow de publication. Les publications Google Play et F-Droid restent en préparation.

VeVak permet à des contacts explicitement autorisés de demander une information de localisation par SMS pendant une durée limitée. Jusqu'à cinq contacts peuvent être configurés localement, chacun avec son numéro, sa phrase-clé, son autorisation finie et sa révocation locale.

Aucun compte VeVak, publicité, télémétrie ou serveur applicatif obligatoire n'est nécessaire.

### Phrase-clé dans un SMS normal

La phrase-clé est insensible à la casse et peut apparaître **au milieu d'un message plus long**. La comparaison se fait par suite de mots plutôt que par sous-chaîne typographique exacte : les variations courantes de ponctuation, d'apostrophe, de tiret et d'espacement ne bloquent plus le déclenchement.

Exemple : la clé `position maintenant` reconnaît aussi `Salut, position maintenant s'il te plaît`.

Le numéro expéditeur doit toujours être celui d'un contact autorisé et les limites anti-suivi restent appliquées.

### Resolver canonique partagé

Pour une demande normale et autorisée, un partage manuel ou une urgence locale, VeVak utilise le même contrat de résolution :

1. une position Android récente/actuelle si Android peut en fournir une ;
2. un lieu de confiance reconnu comme `Maison` ;
3. une estimation cellulaire hors ligne si une base OpenCellID locale est disponible, que le repli est activé et qu'Android fournit une cellule active récente ;
4. une estimation réseau/IP fraîche uniquement si l'utilisateur l'a activée ;
5. la dernière coordonnée mémorisée issue d'une source légitime, quel que soit son âge ;
6. `position indisponible` seulement si aucune source exploitable n'a jamais fourni d'information.

Chaque coordonnée conserve son ancienneté. Une estimation réseau reste explicitement présentée comme approximative. Les coordonnées du lieu de repli de la protection ciblée restent séparées de ce resolver et ne sont utilisées que pour le contact concerné.

### Localisation approximative par antenne (expérimentale)

VeVak embarque directement trois index SQLite compressés, activés par défaut : France (MCC 208, 300 083 cellules), Royaume-Uni (MCC 234, 116 012 cellules) et États-Unis (MCC 310, 403 954 cellules). Ces 820 049 cellules ont été retenues des exports OpenCellID réels, filtrés au 1er janvier 2027, pour 13,9 Mo compressés. Les MCC 235 et les autres MCC américains ne sont pas inclus ; la couverture dépend de l'opérateur et des observations disponibles. Aucun jeu de données synthétique n'est livré.

Dans **Réglages → Réponse et carte**, vous pouvez désactiver le repli cellulaire, ajouter d'autres pays, ou actualiser un MCC déjà inclus sans réinstaller l'application. Choisissez un export pays complet CSV ou CSV.GZ sur OpenCellID (un compte/token OpenCellID peut être nécessaire au téléchargement des données). Une importation remplace seulement la base du pays concerné. Supprimer les importations restaure les bases embarquées si disponibles. Aucun compte OpenCellID ni téléchargement initial n'est nécessaire pour les trois bases intégrées. La recherche est locale et utilise la technologie radio, MCC, MNC, LAC/TAC et CID de la cellule enregistrée. Elle n'envoie aucun identifiant cellulaire à un service externe. Le bouton « Localiser l'antenne active » permet d'ouvrir son emplacement estimé dans OpenStreetMap ; l'ouverture de cette carte transmet les coordonnées estimées au service cartographique et peut nécessiter Internet, contrairement à la recherche locale et à l'envoi du SMS.

Le repli du resolver commun est placé avant IP et mémoire. Une ancienne coordonnée mémorisée reste étiquetée et datée. Les bases locales et les positions ne sont pas incluses dans les sauvegardes. Android peut refuser l'accès aux identifiants si la localisation est désactivée ; dans ce cas VeVak continue avec ses autres sources. Une cellule n'est pas une position GPS.

Données [OpenCellID](https://opencellid.org) sous [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/) ; filtrage des lignes et rayon indicatif ajusté.

### Mémoire périodique optionnelle, sans trajet

Lors d'une première configuration, l'option recommandée `Essayer de garder une dernière position récente` est **précochée** : elle prévoit un rafraîchissement best-effort de **la seule dernière position**, avec une fréquence cible de 30 minutes (15, 30 ou 60 minutes au choix). L'utilisateur peut la décocher pendant l'assistant ou la désactiver ensuite dans Sécurité.

Chaque nouveau point remplace le précédent. VeVak ne conserve aucun trajet, historique ou breadcrumb. Android/Doze peut retarder les tentatives.

La préférence précochée ne vaut pas autorisation Android : l'accès à la localisation en arrière-plan est demandé séparément et doit être explicitement accordé dans Android. Il n'est pas nécessaire au fonctionnement SMS normal ; l'utilisateur peut terminer l'assistant sans cet accès. Le rafraîchissement ne démarre qu'après configuration terminée, avec une autorisation de contact active et soit l'accès Android hors écran, soit l'estimation réseau/IP activée séparément (désactivée par défaut). Sans ces conditions, le planificateur reste suspendu. VeVak n'utilise ni service de localisation permanent, ni alarme répétitive exacte, ni boucle WorkManager périodique. La reprise après redémarrage est recommandée par défaut lorsque le rafraîchissement est activé et peut être désactivée dans Sécurité.

### Notifications : demandes silencieuses, retour d'urgence facultatif

Les demandes SMS automatiques restent silencieuses : aucune notification à chaque demande reçue et aucune notification permanente `VeVak actif`.

`POST_NOTIFICATIONS` est déclaré uniquement pour permettre le **retour d'urgence facultatif** choisi par le propriétaire. Le silence reste le défaut ; l'utilisateur peut aussi choisir une vibration courte ou une notification temporaire sans son. Refuser les notifications ne bloque jamais une réponse SMS ni l'urgence elle-même.

La notification d'urgence éventuelle ne contient ni position, ni destinataire, ni contenu SMS. Elle ne prouve jamais la livraison et ne déclenche aucun retry automatique.

### Paramètres supplémentaires protégés

Des options personnelles facultatives sont disponibles dans « Paramètres supplémentaires », derrière un mot de passe local. Leur état n'est pas affiché dans l'accueil ni dans le diagnostic standard.

Lors de la première création du mot de passe, VeVak demande une confirmation du verrouillage Android. Le mot de passe lui-même n'est jamais stocké : seul un vérificateur PBKDF2 salé reste dans le stockage privé de l'application et n'entre pas dans les sauvegardes.

Une fois défini, ce mot de passe est également demandé avant l'export, la restauration ou la réinitialisation de la configuration depuis VeVak.

L'historique local expurgé reste limité à vingt résultats génériques datés et ne contient ni coordonnées, ni numéro, ni phrase-clé, ni indication qu'un lieu de repli a été utilisé.

### Protection ciblée par contact

L'utilisateur peut sélectionner le contact dont il craint un usage abusif de la phrase-clé. Ce contact continue à envoyer **sa phrase habituelle**.

Pour ce contact seulement, VeVak utilise exclusivement un lieu de repli préenregistré et n'inspecte jamais la vraie position, le Wi-Fi Maison, les cellules radio ni l'estimation réseau. Les autres contacts continuent à utiliser le resolver canonique.

Cette fonction est désactivée par défaut, n'est jamais proposée automatiquement après un nombre de SMS et se configure uniquement à la demande dans les paramètres supplémentaires protégés.

Les anciennes sauvegardes contenant la seconde phrase de protection des premières bêtas restent compatibles pour migration.

### Urgence locale et raccourci SMS

L'urgence est désactivée par défaut. Pendant l'onboarding ou dans l'écran Sécurité, l'utilisateur choisit explicitement les destinataires ; aucun contact n'est précoché.

L'urgence utilise le resolver canonique partagé. Elle n'est pas soumise au quota anti-suivi des demandes distantes et ne peut pas être déclenchée par un SMS distant.

VeVak peut demander à Android d'épingler un raccourci **SMS urgence**, avec une bulle de message Streamline. Une tuile Réglages rapides facultative peut également être ajoutée. Retirez les anciennes icônes génériques du launcher et ajoutez le raccourci SMS pour actualiser leur apparence.

Un appui sur le raccourci **SMS urgence** déclenche immédiatement la demande d’envoi. Il n’existe **aucun délai garanti pour annuler** : une annulation n’est possible que si la demande n’a pas encore été prise en charge par le récepteur. Les appuis répétés sont ignorés. Une alarme système inexacte sert de repli. Armement, annulation et claim sont écrits durablement hors UI. Aucun retry automatique après claim : un crash peut empêcher certains envois et la remise à Android ne prouve pas la livraison.

Selon le choix local, cette action reste silencieuse, vibre brièvement ou affiche une notification temporaire sans son. Aucun de ces retours ne constitue une preuve de livraison du SMS.

### Paramètres restreints Android

Pour les APK installées manuellement, l'écran d'autorisations explique le parcours avant d'ouvrir les paramètres Android : menu `⋮` → `Autoriser les paramètres restreints` lorsque l'option existe, puis retour simple dans VeVak.

Au retour, l'application relit les autorisations et avance automatiquement lorsque les accès nécessaires sont accordés. Les notifications ne font partie des accès nécessaires que si l'utilisateur choisit explicitement le retour d'urgence par notification.

### Réponses et confidentialité

La réponse peut inclure, selon les choix du propriétaire :

- batterie ;
- précision/rayon ;
- lien cartographique ;
- ancienneté du point ;
- `Adresse approx.` pour certaines coordonnées réelles, via le géocodeur système Android.

L'estimation IP est désactivée par défaut. Le repli par antenne, distinct de l'estimation IP, est activé par défaut avec les bases intégrées et peut être désactivé dans les réglages. Si elle est activée, VeVak peut interroger beaconDB via l'adresse IP ; aucune phrase, numéro, SMS, SSID/BSSID ou coordonnée locale n'est envoyé dans cette requête.

### Quota anti-suivi

En production, les réponses automatiques sont limitées globalement à :

- au moins **15 minutes** entre deux réponses ;
- **4 réponses maximum sur 24 heures** pour l'ensemble des contacts.

L'urgence locale est volontairement séparée de ce quota.

### Sauvegarde chiffrée

La configuration peut être exportée dans un fichier `.vvk` chiffré/authentifié. Les positions mémorisées et l'historique des demandes ne sont jamais exportés. Après restauration, tous les contacts sont révoqués et doivent être réautorisés localement.

Si un mot de passe de paramètres supplémentaires a été défini, il doit aussi être confirmé avant un export, une restauration ou une réinitialisation. Ce mot de passe de contrôle local est distinct du mot de passe de chiffrement du fichier `.vvk`.

### Variantes et CI

Deux flavors Gradle partagent le même cœur :

- `foss` — variante canonique libre basée sur Android `LocationManager`, sans Google Play Services ;
- `play` — Google Fused Location Provider isolé dans le source set Play.

La CI vérifie les frontières de confidentialité/écoconception, les tests unitaires FOSS et Play, les builds debug et le lint. Seuls les déclenchements de publication explicites sur `main` (workflow manuel ou modification du fichier de déclenchement dédié) publient l'APK FOSS debug validée dans la bêta roulante.

Documentation détaillée : [`PRIVACY.md`](PRIVACY.md), [`ABUSE-PREVENTION.md`](ABUSE-PREVENTION.md), [`docs/final-hardening-0.3.11.md`](docs/final-hardening-0.3.11.md) et [`BUILDING.md`](BUILDING.md).

---

## English

VeVak is an open-source Android application for limited, explicitly authorised location requests by SMS. No VeVak account, advertising, telemetry or mandatory application server is required.

### 0.3.16 highlights

[Download the latest validated FOSS beta APK](https://github.com/jasmin-abernathy/vevak/releases/download/beta/VeVak-beta.apk) · [Release notes and SHA-256 checksum](https://github.com/jasmin-abernathy/vevak/releases/tag/beta). The previous validated APK remains available until the new release workflow succeeds.

- A configured phrase may appear inside a longer SMS; matching remains case-insensitive and typography-normalised.
- Normal requests, manual sharing and local emergency use the same canonical resolver: Android location → trusted place → offline serving-cell estimate (enabled by default, can be disabled) → opt-in network/IP estimate → latest remembered coordinate → unavailable.
- Three bundled compressed SQLite OpenCellID indexes contain 820,049 filtered records (France MCC 208: 300,083; UK MCC 234: 116,012; US MCC 310: 403,954), totaling approximately 13.9 MB. No account, API key or initial download is required for these indexes. Other MCCs, including UK 235 and other US MCCs, are not bundled; user-selected full country CSV/CSV.GZ imports independently update or add indexes. No radio identifier is sent to any external service. The estimated serving-cell position may be opened in OpenStreetMap on explicit request; Android may withhold cell identifiers when location is disabled, and the approximation is not a GPS fix. Data: [OpenCellID](https://opencellid.org), [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/) (filtered rows and adjusted indicative radius).
- Automatic SMS replies remain notification-free. `POST_NOTIFICATIONS` exists only for the owner's optional temporary emergency-feedback notification; refusing it never blocks SMS replies or emergency dispatch.
- Fresh setup preselects the recommended single-slot last-position refresh (30 minutes by default; 15/30/60-minute targets). The owner can uncheck it during setup or turn it off in Safety. This preference does not grant Android background-location access: that separate permission requires explicit approval and can be refused without blocking SMS replies. The scheduler runs only after setup is complete, while a contact authorisation is active and Android background access or the separately enabled network/IP estimate is available. Restart-after-boot is recommended by default when refresh is enabled and can be turned off. There is no route/history.
- Optional additional settings are protected by a local password. The password itself is never stored; only a salted PBKDF2 verifier remains in app-private storage. Once configured, it is also required before configuration export, restore or reset.
- Protection is targeted at a selected trusted contact while keeping that contact's existing phrase. The protected path only uses the pre-recorded fallback and never consults real location, trusted Wi-Fi, radio cell identities or network approximation. It is disabled by default and is never auto-suggested after SMS activity.
- Emergency recipients are selected locally in advance. A generic pinned home-screen shortcut and optional Quick Settings tile request emergency SMS immediately; cancellation is possible only before the receiver claims it. There is no guaranteed grace period, and Android may delay dispatch. Delivery is never claimed.
- Emergency feedback is optional: silence by default, or a short vibration / temporary silent notification if explicitly selected.
- Emergency is unconfigured by default and preselects no recipient during onboarding.
- The sideload/restricted-settings flow explains Android's `Allow restricted settings` step before opening app settings and rechecks permissions automatically on return.

Production automatic replies keep a device-wide minimum interval of 15 minutes and a maximum of four replies per 24 hours.

The canonical `foss` flavor contains no Google Play Services; the optional `play` flavor isolates Google Fused Location Provider in its own source set.

See [`PRIVACY.md`](PRIVACY.md), [`ABUSE-PREVENTION.md`](ABUSE-PREVENTION.md), [`docs/final-hardening-0.3.11.md`](docs/final-hardening-0.3.11.md) and [`BUILDING.md`](BUILDING.md).

**Status: beta / real-device validation still required before a stable public release.**
