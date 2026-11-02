# VeVak — dossier de réexamen et démonstration

État au 2 novembre 2026 : dossier préparatoire, non envoyé. Vidéo non enregistrée. Aucun accord Google présumé.

## Résultat nouveau fourni par le propriétaire

L'APK publié avant le repli cellulaire est maintenant bloqué lui aussi sur son téléphone. Auparavant, son APK GitHub pouvait être installé après une analyse Play Protect. Cela montre que le nouveau code cellulaire n'est pas nécessaire au déclenchement du blocage observé aujourd'hui ; cela ne permet pas d'identifier la règle exacte appliquée par Google.

Les trois workflows du commit 2bbd210e434d4c4e70ff91af5905fea093981d51 sont désormais en succès : Android CI 41435131094, F-Droid 41435131114, Secret scan 41435131098. Ces contrôles ne constituent pas une approbation Play Protect.

## Deux procédures distinctes

1. Réexamen Play Protect : concerne l'APK FOSS distribué directement, package com.vevak.app.beta.
2. Déclaration Google Play : concerne un AAB Play, package vevak.lepotager.org. Ne pas remplacer le hash ni l'identité de l'un par ceux de l'autre. Les notes de version ne remplacent pas les formulaires de permissions.

## Brouillon de demande Play Protect (anglais)

Subject: Request for review of VeVak FOSS installation block

I am the developer of VeVak, an open-source Android personal safety application. On my test device, installation is blocked with the warning that the app may request access to sensitive data and increase the risk of identity theft or financial fraud. An older published APK is now blocked as well, although earlier GitHub installations had been allowed following a Play Protect scan.

The affected signed tester APK has package com.vevak.app.beta, version 0.3.15-beta, SHA-256 af3f1cbef76c49e9f2b20dbc8c34e2fef92b181e85c5c0d1e7776098927e7d6f, and signing certificate SHA-256 e854afbd29e57dbe7576c4fd0ec131df05e6198b276cae97f0c8a44e47087d85. Its source revision is f31dd05f1e36b0443341e05298f5ef19b2e5f7ee. Subsequent network hardening changes are available in PR 39; they are not included in this binary.

SEND_SMS supports emergency messages initiated by the device owner and replies to authorized requests. RECEIVE_SMS supports incoming request processing: the app checks completed setup, the configured contact/request match, active authorization, sending permission and rate limits before responding. It does not declare READ_SMS, an accessibility service or a notification listener. We do not claim that an emergency SEND_SMS exception automatically covers RECEIVE_SMS.

Location supports the requested safety functions. Optional background location is used for a single locally remembered position. Optional cellular estimation sends serving-cell identifiers to beaconDB following a separate opt-in; it defaults off and is excluded from periodic refresh. The app also provides an independent optional network/IP fallback. We will provide an accurate demonstration and disclose emulator limitations rather than claim carrier delivery has been tested.

Please review the installation block and identify any policy or implementation requirements that remain unmet. Source: https://github.com/jasmin-abernathy/vevak/tree/f31dd05f1e36b0443341e05298f5ef19b2e5f7ee

## Pièces à joindre avant envoi

- Capture du blocage déjà fournie par le propriétaire.
- APK correspondant exactement au hash ci-dessus ; ne pas présenter le nouveau code comme déjà inclus.
- Version Android, modèle du téléphone, version Play Protect/Play Store si disponible, date et chemin d'installation. Informations encore à relever, ne pas inventer.
- Politique de confidentialité et parcours de consentement correspondant au binaire soumis.
- Vidéo réelle de l'application, à enregistrer ; aucune vidéo fictive ou maquette.

## Scénario de vidéo sur émulateur

Utiliser des contacts et coordonnées fictifs. Afficher dès le départ « Démonstration sur émulateur — SMS entrants simulés, livraison opérateur non vérifiée » et la version de l'application.

1. Montrer l'installation et l'ouverture du binaire identifié, puis l'explication de ses fonctions.
2. Montrer le consentement SMS et localisation ; ne pas préaccorder les permissions par commande pour filmer un faux parcours utilisateur.
3. Configurer un contact fictif autorisé et une demande reconnue selon l'interface réelle.
4. Injecter un SMS venant de ce contact via les contrôles téléphonie de l'émulateur. Montrer le traitement observable ; ne pas assimiler une tentative d'envoi à une réception réseau réelle.
5. Injecter une demande depuis un numéro non autorisé ; vérifier l'absence de réponse avec les preuves de test disponibles.
6. Révoquer l'autorisation du contact et refaire la demande ; vérifier le refus.
7. Montrer les options réseau désactivées par défaut et leur information avant activation ; aucune fausse démonstration de couverture d'antenne dans l'émulateur.
8. Montrer l'action d'urgence et son destinataire fictif. Distinguer l'action déclenchée et l'acheminement SMS non validé.
9. Si la mémoire locale est démontrée, indiquer explicitement que la position de l'émulateur est simulée et afficher son ancienneté.

Environnement Work vérifié : /dev/kvm absent ; aucun émulateur fonctionnel ni enregistrement n'a été démontré ici. Préparer un environnement Android Studio ou un runner compatible avant d'annoncer la vidéo livrée. Utiliser une variante non-debug pour démontrer les limites de fréquence réelles, car le mode debug les assouplit.

## Points à traiter dans la déclaration Play

- Justifier SEND_SMS et RECEIVE_SMS séparément, sans masquer la réponse automatique de localisation.
- Déclarer la localisation en arrière-plan si conservée et expliquer sa nécessité, son activation facultative et la divulgation visible.
- Décrire correctement les flux réseau optionnels dans les documents de confidentialité et les formulaires applicables.
- Ne pas cocher une exception sans correspondance réelle avec le produit ; la décision appartient à Google.

Références officielles :
- https://developers.google.com/android/play-protect/warning-dev-guidance
- https://support.google.com/googleplay/android-developer/answer/9214102
- https://support.google.com/googleplay/android-developer/answer/10208820

Aucune fusion, publication stable, soumission Google, rotation de clé ou suppression des données du téléphone effectuée.
