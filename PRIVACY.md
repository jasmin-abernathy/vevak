# Vie privée

VeVak n'utilise aucun compte VeVak, aucune publicité, aucun pisteur et aucun serveur applicatif obligatoire. Les réglages et mémoires de position restent dans le stockage privé Android de l'application. Les sauvegardes Android automatiques de l'application restent désactivées.

## Contacts et SMS

Chaque contact de confiance possède localement son numéro, sa phrase-clé et une autorisation limitée dans le temps. Un accès peut être révoqué immédiatement depuis le téléphone.

La phrase-clé est comparée sans tenir compte de la casse et après normalisation de la typographie SMS. La comparaison se fait par suite de mots : les espaces et la ponctuation autour d'une apostrophe, d'un tiret ou d'un point d'interrogation ne font plus échouer un SMS naturel. La phrase-clé peut apparaître au milieu d'un message plus long. Le numéro expéditeur, l'autorisation active et les limites anti-suivi restent obligatoires.

## Notifications

Les demandes automatiques ne dépendent pas des notifications Android. VeVak n'affiche pas de notification à chaque demande et n'utilise pas de notification permanente `VeVak actif`.

`POST_NOTIFICATIONS` est déclaré uniquement pour le **retour d'urgence facultatif**. Le silence reste le défaut ; l'utilisateur peut choisir à la place une vibration courte ou une notification temporaire sans son. Refuser cette permission ne bloque ni les réponses SMS automatiques ni l'urgence locale.

VeVak ne compte plus les SMS pour proposer une protection renforcée. Cette fonction est désactivée par défaut et se configure uniquement à la demande dans des paramètres supplémentaires protégés par un mot de passe local. VeVak conserve seulement un vérificateur cryptographique salé de ce mot de passe, jamais le mot de passe lui-même ; ce vérificateur reste dans le stockage privé de l'application et n'entre pas dans les sauvegardes.

## Mémoire de position

VeVak conserve uniquement des mémoires bornées utiles à la résilience, jamais un historique de déplacement. Chaque nouveau point remplace le précédent.

Le resolver canonique utilisé par les demandes normales, le partage manuel et l'urgence locale peut consulter :

1. une position Android récente ou actuelle ;
2. un lieu de confiance reconnu comme `Maison` ;
3. une estimation réseau/IP si l'utilisateur l'a activée ;
4. la dernière coordonnée mémorisée, quelle que soit son ancienneté ;
5. `position indisponible` si aucune source exploitable n'est disponible.

Une mémoire interne séparée du dernier point réel/local peut être conservée pour certains contrôles et usages internes, mais le partage manuel n'est plus limité à ce seul point : il suit le même resolver canonique que les demandes normales et l'urgence.

Les coordonnées du lieu de repli de la protection ciblée sont stockées séparément et ne sont jamais utilisées par le resolver normal.

Chaque point conserve son heure d'acquisition afin que l'ancienneté puisse être indiquée. Les positions signalées comme simulées par Android sont refusées. Les positions mémorisées ne sont pas exportées dans les sauvegardes `.vvk`.

## Rafraîchissement périodique optionnel

Lors d'une nouvelle configuration, VeVak présente `Essayer de garder une dernière position récente` comme un réglage recommandé, **précoché par défaut**. La fréquence cible est de 30 minutes, modifiable à 15, 30 ou 60 minutes. L'utilisateur peut décocher cette option pendant l'assistant ou la désactiver ensuite dans Sécurité.

Cette fonction remplace toujours un seul point local : elle ne crée aucun historique. Elle programme un prochain passage ponctuel à la fois et n'utilise ni WorkManager périodique, ni alarme répétitive exacte, ni service de localisation permanent. Pour acquérir un nouveau point Android lorsque VeVak n'est pas affiché, Android impose une autorisation distincte de localisation en arrière-plan. La préférence précochée n'accorde pas cette autorisation : le propriétaire doit l'accepter explicitement dans Android, et peut la refuser ou continuer sans. L'accès hors écran n'est jamais nécessaire pour les réponses SMS ordinaires. Le planificateur ne démarre qu'après la fin de la configuration et en présence d'une autorisation de contact active. Sans accès Android hors écran, il peut uniquement renouveler la zone réseau/IP si cette autre option a été activée séparément (elle est désactivée par défaut) ; sinon il reste suspendu. Android et Doze peuvent malgré tout retarder ou espacer une tentative.

À chaque passage, VeVak vérifie que l'option est toujours active et qu'au moins un contact dispose encore d'une autorisation active. L'estimation réseau/IP n'est utilisée que si elle a été activée séparément.

Une option distincte, recommandée par défaut lorsque le rafraîchissement est activé, permet de reprogrammer ce fonctionnement après le redémarrage du téléphone ; le propriétaire peut la désactiver. Elle n'ouvre pas l'interface et ne crée pas de notification permanente.

## Estimation par antenne cellulaire (opt-in distinct)

Le repli par antenne est **désactivé par défaut**, distinct de la localisation par IP. Quand le propriétaire l'active et qu'Android autorise encore la localisation précise, VeVak peut lire l'identité de **l'antenne en service** (type radio, MCC, MNC, zone, identifiant de cellule), puis l'envoyer en HTTPS au service public beaconDB. Celui-ci voit également l'adresse IP de la connexion. Aucun identifiant d'antenne n'est enregistré dans VeVak, dans les sauvegardes ou dans les diagnostics. La zone estimée reste approximative, avec son rayon, et peut être indisponible si beaconDB ne connaît pas l'antenne ou si Android refuse de l'exposer.

**Android Localisation désactivée : VeVak ne consulte ni ne transmet les identifiants d'antennes.** Il peut alors utiliser une position effectivement mémorisée localement, ou la simple estimation IP si celle-ci a été activée séparément. Le consentement cellulaire n'est pas rétabli lors d'une restauration de configuration. Le rafraîchissement périodique en arrière-plan n'interroge jamais les antennes et ne transmet pas leurs identifiants.

## Estimation réseau facultative

L'estimation réseau est désactivée par défaut. Lorsqu'elle est activée, VeVak peut envoyer une requête HTTPS fondée uniquement sur l'adresse IP au service public beaconDB. VeVak n'envoie dans cette requête ni SSID, ni BSSID, ni Cell ID, ni numéro de téléphone, ni contenu SMS, ni phrase-clé, ni coordonnée locale.

Le service distant voit nécessairement l'adresse IP publique de la connexion. Le résultat reste présenté comme une zone approximative et ne devient jamais un faux point GPS précis. Le client accepte une réponse valide même si beaconDB omet le champ indicatif `fallback`, puisque la requête envoyée ne contient aucune balise Wi-Fi ou cellulaire et demande explicitement le repli IP.

## Wi-Fi Maison

VeVak peut associer la connexion Wi-Fi courante à un libellé local comme `Maison`. Lorsque le SSID est accessible, VeVak n'en conserve qu'une empreinte SHA-256, jamais le nom en clair. Lorsque les signaux disponibles sont insuffisants, VeVak préfère ne pas reconnaître Maison plutôt que risquer un faux positif.

Le Wi-Fi Maison n'est jamais consulté pour une demande relevant de la protection ciblée.

## Protection ciblée par contact

L'utilisateur choisit le contact dont il craint un usage abusif de la phrase-clé. Ce contact continue à envoyer sa phrase habituelle. Pour ce contact seulement, la réponse utilise exclusivement le lieu de repli préenregistré.

Dans ce chemin, VeVak ne consulte ni vraie position, ni Wi-Fi Maison, ni estimation réseau. Les autres contacts conservent le resolver canonique.

Cette fonction n'est jamais proposée automatiquement à partir du nombre de SMS reçus. Elle reste désactivée par défaut et se configure uniquement à la demande dans les paramètres supplémentaires protégés.

Les anciennes sauvegardes contenant une seconde phrase de protection restent lisibles pour migration, mais l'interface actuelle ne demande plus de créer une seconde phrase.

## Paramètres supplémentaires et mot de passe local

La première création du mot de passe local demande une confirmation du verrouillage Android du téléphone. VeVak ne conserve pas ce mot de passe : il enregistre uniquement un vérificateur PBKDF2-HMAC-SHA256 salé dans le stockage privé de l'application.

Cet espace se verrouille lorsque l'utilisateur quitte l'écran. Son contenu n'est pas affiché dans l'accueil ou le diagnostic standard.

Une fois le mot de passe local défini, il est aussi nécessaire avant l'export, la restauration ou la réinitialisation de la configuration depuis VeVak. Ce mot de passe est distinct du mot de passe utilisé pour chiffrer un fichier de sauvegarde `.vvk` et n'est lui-même jamais inclus dans cette sauvegarde.

## Partage manuel et urgence

Le partage manuel exige une sélection locale du destinataire et une confirmation explicite. Il utilise le resolver canonique partagé : position Android, lieu reconnu, estimation réseau/IP uniquement si déjà activée volontairement, puis dernière coordonnée mémorisée. Il utilise la SIM définie par Android comme SIM SMS par défaut.

Les destinataires de l'urgence sont choisis à l'avance parmi les contacts autorisés. L'urgence locale n'est pas soumise au quota anti-suivi des demandes distantes et utilise le même resolver canonique. L'estimation réseau est signalée comme non exacte. Aucune adresse géocodée n'est ajoutée au SMS d'urgence.

VeVak peut créer un raccourci SMS urgence et une tuile Réglages rapides facultative. Un appui demande immédiatement l’envoi ; les appuis répétés sur le raccourci sont ignorés. Il n’existe pas de délai garanti pour annuler : l’annulation ne peut aboutir qu’avant la prise en charge par le récepteur. L’annulation est explicite via la tuile ou la notification facultative, jusqu’au claim durable par le receiver. La persistance locale arm/cancel/claim est sérialisée et écrite hors UI. Aucun historique de destinataires, positions ou messages n’est ajouté pour cette coordination.

Le retour utilisateur de cette action est configurable : silence par défaut, vibration courte ou notification temporaire sans son. La notification éventuelle ne contient ni position, ni destinataire, ni contenu SMS ; elle est masquée sur écran verrouillé et ne constitue jamais une preuve de livraison.

## Informations des réponses

Le SMS peut contenir le lien cartographique choisi, l'ancienneté du point, la batterie si cette option est activée et la précision/rayon si cette option est activée. Pour une coordonnée réelle, le géocodeur système Android peut ajouter `Adresse approx.` aux réponses normales et au partage manuel. L'échec du géocodeur ne bloque jamais l'envoi des coordonnées.

L'urgence reste plus compacte et n'ajoute pas cette adresse.

## Audit et diagnostics

VeVak conserve au maximum 20 résultats génériques récents de demandes. Cet audit ne contient ni coordonnées, ni texte SMS, ni numéro, ni phrase-clé, ni identifiant Wi-Fi et ne révèle pas si le lieu de repli a été utilisé.

Les diagnostics sont expurgés : ils peuvent afficher des comptages et états techniques, mais pas les coordonnées, numéros, phrases, SSID/BSSID ou identifiants cellulaires bruts. Ils n'affichent pas non plus l'état de la protection ciblée.

## Sauvegarde chiffrée

L'export `.vvk` est chiffré et authentifié avec AES-GCM à partir d'une clé dérivée du mot de passe utilisateur par PBKDF2-HMAC-SHA256. Le mot de passe de sauvegarde n'est pas enregistré par VeVak.

La sauvegarde peut conserver les préférences de rafraîchissement périodique, fréquence et reprise après redémarrage, mais jamais les positions mémorisées ni l'historique des demandes. Après restauration, toutes les autorisations de contacts restent révoquées jusqu'à une nouvelle validation locale.

Le vérificateur du mot de passe des paramètres supplémentaires n'est jamais inclus dans la sauvegarde. Si ce mot de passe local est déjà configuré sur l'appareil, sa confirmation est nécessaire avant l'export ou l'import.

## Réseau SMS et variantes

Les SMS passent par le réseau et l'application de messagerie Android. VeVak utilise les API SMS Android ; l'acceptation d'un envoi par Android n'est pas une preuve de livraison au destinataire.

La variante `foss` n'utilise pas Google Play Services. La variante `play` utilise le fournisseur de localisation Google, isolé dans sa flavor dédiée.

Voir aussi [`ABUSE-PREVENTION.md`](ABUSE-PREVENTION.md) et [`docs/final-hardening-0.3.11.md`](docs/final-hardening-0.3.11.md).
