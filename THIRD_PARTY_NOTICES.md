# Composants tiers

| Composant | Variante | Licence / conditions | Rôle |
|---|---|---|---|
| Kotlin | toutes | Apache-2.0 | langage et bibliothèques |
| AndroidX / Compose / Material 3 | toutes | Apache-2.0 | interface et compatibilité |
| kotlinx.coroutines | toutes | Apache-2.0 | concurrence structurée |
| Google Play services Location | `play` uniquement | conditions Google applicables | localisation fusionnée |

La variante `foss` ne doit pas résoudre ni embarquer Google Play Services. Vérifier les dépendances transitives à chaque mise à jour.


## Données cartographiques cellulaires

Les données [OpenCellID](https://opencellid.org) et l'index dérivé distribué éventuellement
dans `app/src/main/assets/cells/` sont sous [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/),
distincte de la GPL du code de VeVak. L'index sélectionne les colonnes utiles, filtre les
enregistrements invalides, insuffisamment observés ou anciens, et déduplique les identités radio.
Le rayon d'affichage est indicatif, ajusté à 500 m minimum. La provenance et l'empreinte
de la base embarquée figurent dans les manifestes `208.json`, `234.json` et `310.json`.
