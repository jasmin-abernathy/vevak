# Composants tiers

| Composant | Variante | Licence / conditions | Rôle |
|---|---|---|---|
| Kotlin | toutes | Apache-2.0 | langage et bibliothèques |
| AndroidX / Compose / Material 3 | toutes | Apache-2.0 | interface et compatibilité |
| kotlinx.coroutines | toutes | Apache-2.0 | concurrence structurée |
| Google Play services Location | `play` uniquement | conditions Google applicables | localisation fusionnée |

La variante `foss` ne doit pas résoudre ni embarquer Google Play Services. Vérifier les dépendances transitives à chaque mise à jour.

## Partage chiffré (0.4.0 bêta)

Les fichiers `push/WebPushCrypto.kt`, `IdentityKeyStore.kt`, `MessageAuth.kt`,
`P2pEnvelope.kt` et leurs tests sont adaptés de [SOS Ring](https://github.com/JackRushante/SOSRing)
(commit `5eeb494b6362f92d2a8718e6383ba4f5e6b60b83`), copyright Lorenzo Marci, GPL-3.0-or-later.
Modifications VeVak : espace de noms, alias Keystore, validation et taille bornée.
Le code complet et les notices sont distribués sous la GPL compatible.

- UnifiedPush Android connector 3.3.3 : bibliothèque de transport open source.
- ZXing core 3.5.3 (Apache-2.0) : génération et lecture QR.
