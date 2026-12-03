# Budget — Gestion de budget personnel (Android 16 / API 36)

Application 100 % hors ligne de gestion de budget personnel : revenus, charges, budgets
enveloppes, épargne & placements, comparaisons mensuelles (M-1 / N-1) et annuelles,
import/export signés. Aucune publicité, aucun pistage : les données ne quittent jamais
l'appareil sans action explicite de l'utilisateur.

## Stack

- **Kotlin + Jetpack Compose + Material 3 (Material You)**, edge-to-edge, predictive back
  (`android:enableOnBackInvokedCallback`), thème clair/sombre dynamique.
- **Room + SQLCipher** : base chiffrée AES-256, phrase de passe enveloppée par une clé
  Android Keystore, déverrouillage par code PIN (haché SHA-256 + sel) ou biométrie.
- **MVVM** : ViewModels + `StateFlow`, repositories au-dessus des DAOs, logique métier pure
  dans `domain/` (testable JVM).
- **DataStore** pour la session (profil actif, verrouillage, devise).
- **Glance** : widget d'accueil redimensionnable (reste à vivre + saisie rapide).
- Export/import : JSON signé **SHA-256** (checksum embarquée), CSV, prévisualisation à
  l'import, stratégies de fusion (fusionner / écraser / ignorer).

## Structure

```
app/src/main/java/com/merennevers/budget/
├── domain/                 # logique pure (BudgetMath, parseur vocal FR, checksum)
├── data/
│   ├── db/                 # entités Room, DAOs, AppDatabase (SQLCipher)
│   ├── crypto/             # Keystore, PIN
│   ├── prefs/              # DataStore
│   ├── repository/         # BudgetRepository
│   ├── exporter/           # export/import signé + CSV
│   └── demo/               # jeu de données de démonstration (14 mois)
├── di/                     # module Hilt (DB chiffrée)
├── navigation/             # AppNav, bottom bar 4 onglets + FAB central
├── ui/theme, ui/components # Material You + composants + graphiques Compose (Canvas)
├── feature/
│   ├── onboarding/         # 3 écrans guidés + données démo
│   ├── home/               # accueil : reste à vivre, budgets, prélèvements, patrimoine
│   ├── quickadd/           # saisie rapide (+ vocal, photo, récurrente)
│   ├── allocation/         # ouverture de mois & répartition (curseurs + suggestions)
│   ├── analysis/           # comparaisons M-1 / N-1 / annuelle, KPIs, rapport "story"
│   ├── wealth/             # patrimoine, objectifs, projection
│   ├── more/               # budgets, opérations, import/export, paramètres
│   └── lock/               # verrouillage PIN / empreinte
└── widget/                 # widget Glance
```

## Parcours implémentés

1. **Onboarding** (3 écrans) avec option de données de démonstration réalistes sur 14 mois.
2. **Ouverture du mois** : revenus, charges récurrentes, épargne planifiée → reste à répartir.
3. **Répartition** par curseurs avec suggestions basées sur le mois précédent ; validation
   enregistre le mois et les allocations.
4. **Saisie rapide** d'une dépense/revenu (< 5 s) : montant, budget ou compte d'épargne,
   date, note, moyen de paiement, récurrence, photo (Photo Picker), saisie vocale FR
   (« douze euros cinquante »).
5. **Suivi temps réel** : alloué / dépensé / restant, barre de progression,
   alertes vert → orange (80 %) → rouge (100 %), transferts entre budgets.
6. **Analyse** : mois courant vs M-1 et vs N-1 (variances € et % par catégorie), comparaison
   annuelle, taux d'épargne, meilleur/pire mois, top hausses/baisses, graphiques
   (barres comparatives, aires empilées, waterfall, anneaux, courbe de patrimoine),
   rapport mensuel partageable (texte / PDF).
7. **Patrimoine** : comptes (livret A, LDD, PEA, assurance-vie, immobilier, crypto…),
   objectifs avec effort mensuel calculé, projection 5/10/20 ans (indicative).
8. **Import/export** : appareil complet, profil seul, CSV ; vérification SHA-256,
   prévisualisation (« 14 mois, 1 profil, N opérations »), doublons gérés.

## Build

Prérequis : JDK 17, Android SDK avec plateforme 36, `ANDROID_HOME` renseigné.

> Note : le dépôt contient `gradle/wrapper/gradle-wrapper.properties` (Gradle 8.12.1) mais
> pas le `gradle-wrapper.jar` ; exécutez une fois `gradle wrapper --gradle-version 8.12.1`
> (ou utilisez une installation Gradle locale ≥ 8.12) pour générer le wrapper, puis :

```bash
./gradlew assembleDebug          # APK debug
./gradlew testDebugUnitTest      # tests unitaires (calculs, parseur vocal, checksum)
./gradlew assembleRelease        # APK release (minifié, ProGuard)
```

`minSdk 28` (Android 9), `targetSdk/compileSdk 36` (Android 16).

## Tests

`app/src/test/` : tests JUnit sur `BudgetMath` (reste à répartir, alertes 80/100 %,
variances, taux d'épargne, effort mensuel d'objectif, projection composée, agrégats
annuels), `SpokenAmountParser` (montants parlés en français) et `Checksum` (vecteurs
SHA-256 connus).

## Confidentialité

Base SQLCipher chiffrée, clé dans le Keystore, `allowBackup=false`,
`dataExtractionRules` excluant la base du cloud. Aucun accès réseau requis.
