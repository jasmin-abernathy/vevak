# Canal chiffré facultatif — bêta, non validé sur appareils

Le SMS reste le canal par défaut. Réglages → Partage chiffré (bêta) → choisir un
distributeur UnifiedPush installé. Chaque téléphone présente son QR et importe la
photo du QR de l'autre téléphone, puis confirme l'empreinte en présence du contact.
Ne pas transmettre le QR dans un canal public : il contient un secret de réception.
Les deux appareils doivent disposer d'une autorisation locale active et finie.
Une nouvelle autorisation exige un nouvel appairage. En cas de changement d'adresse
du distributeur, répéter l'échange de QR (pas de réassociation automatique).

Le canal est configurable par contact : SMS, chiffré seul ou chiffré avec repli SMS.
Le repli d'un envoi volontaire n'est possible que sur échec certain avant acceptation
ou refus explicite du relais. Jamais sur résultat réseau ambigu, jamais si
l'appairage a été supprimé ou a expiré. Les demandes cryptographiques entrantes ne
se replient jamais automatiquement sur SMS. Le raccourci urgence reste local et
utilise le canal choisi par destinataire.

Les messages sont signés (ECDSA P-256, Android Keystore), chiffrés (RFC 8291),
adressés à une identité précise, bornés et horodatés. Les nonces/replays sont
contrôlés localement. Pas de suivi continu, pas d'historique de position, pas de
notification permanente. La réception affichée après ACK signé atteste le
traitement par l'application du contact, pas sa lecture. Les résultats reçus
restent en mémoire vive uniquement. Le relais peut voir des métadonnées et refuser
ou différer des messages ; pas de forward secrecy ni de garantie de livraison.
Ce n'est pas un remplacement des services de secours.
Les appairages ne font pas partie des exports ; reset/import les supprime.

## Recette bloquante avant diffusion

- Deux appareils avec distributeurs libres ; inscription, QR mutuel, vérification
  des empreintes, identité différente, faux QR, changement d'adresse et ré-appairage.
- SMS par défaut, demande chiffrée, partage manuel, urgence locale, ACK, aucun
  doublon ni livraison prétendue après acceptation par relais.
- Tester absence d'Internet, Wi-Fi sans SIM, absence de SIM par défaut, refus du
  relais, délai réseau ambigu, écran éteint/Doze et arrêt forcé du distributeur.
- Rejouer une demande signée, mauvaise identité, autre destinataire, timestamp
  expiré ; quota global 15 minutes / quatre demandes sur 24 h entre SMS et push.
- Contact protégé, repli manquant, révocation pendant acquisition, fin de
  l'autorisation, suppression du contact, restauration et reset ; pas de vraie
  position exposée par le chemin automatique protégé.
- Vérifier l'absence de trafic d'enregistrement et de transmission quand désactivé,
  absence de données sensibles dans les logs/exports, pas de polling ni historique.
- Mesurer mémoire, APK, batterie ; vérifier les dépendances transitives FOSS.
