# Spécification : amende progressive (`ProgressiveFineCalculator`)

## Points d'attention (à lire en premier)

La demande ne contredit aucune règle métier existante. Elle ajoute une **stratégie** de calcul : `FineCalculator`
est déjà l'interface prévue pour cela (diagramme : `StandardFineCalculator` ⇢ `FineCalculator`).

1. **Le calcul par défaut ne change pas.** `StandardFineCalculator` (0,20 par jour, plafond 10,00) reste celui de
   `LibraryApp` et celui que décrit `CLAUDE.md`. Aucun test existant ne doit changer.
2. **Aucune modification de `Library`, `Loan` ni `Fine`.** `Library` reçoit déjà un `FineCalculator` par son
   constructeur et le transmet à chaque `Loan` (`createLoan`). `Loan.close` (création de la `Fine`) et
   `Loan.accruedFine` (avis de retard, voir `docs/specs/rappels-echeance.md`) appellent tous les deux
   `fineCalculator.compute(joursDeRetard)` avec le même calcul de jours. Ils restent donc cohérents quel que soit
   le calculateur injecté.
3. **Le plafond est atteint bien plus tôt.** Avec le calcul progressif, le plafond de 10,00 est atteint au
   **25ᵉ jour** de retard, contre le 50ᵉ avec le calcul standard. Le montant progressif est toujours supérieur ou
   égal au montant standard (égal jusqu'au 7ᵉ jour, puis au plafond à partir du 50ᵉ jour).
4. **`support.ReferenceDelay` est propre au tarif standard** (sa Javadoc le dit). Il ne doit pas servir à tester
   le calcul progressif : ses montants attendus seraient faux (10 jours : 2,00 en standard, 2,90 en progressif).

## 1. Objectif

Offrir une deuxième implémentation de `FineCalculator`, plus sévère pour les longs retards :
0,20 par jour pour les 7 premiers jours de retard, puis 0,50 par jour, avec un plafond de 10,00.
La bibliothèque choisit le calcul en passant l'une ou l'autre implémentation au constructeur de `Library`.

## 2. Règles métier

- **R1. Tranches.** Pour `d` jours de retard (`d >= 0`), avec le seuil `S = 7`, le tarif `T1 = 0,20` et le tarif `T2 = 0,50` :
  - jours `1` à `S` (les 7 premiers) : `T1` par jour ;
  - jours `S + 1` et suivants (à partir du 8ᵉ) : `T2` par jour.
  - Formule : `brut = min(d, S) × T1 + max(0, d − S) × T2`.
  - **Le 8ᵉ jour est facturé 0,50** (validé : voir § 8).
- **R2. Plafond.** `montant = min(brut, plafond)`, plafond `10,00`. Le plafond s'applique au total, pas à chaque tranche.
- **R3. Arrondi.** Le résultat est un `BigDecimal` à 2 décimales, `RoundingMode.HALF_EVEN`, arrondi **une seule fois**,
  après le plafonnement (comme `StandardFineCalculator`). Aucune tranche n'est arrondie séparément. Avec les valeurs
  par défaut, tous les montants sont exacts et l'arrondi ne change rien.
- **R4. Zéro jour.** `compute(0)` renvoie `0.00`. (`Loan.close` ne crée pas de `Fine` sans retard, mais
  `Loan.accruedFine` appelle `compute(0)` avant l'échéance.)
- **R5. Retard négatif.** `compute(d)` avec `d < 0` lève `IllegalArgumentException`, comme le contrat de `FineCalculator`.
- **R6. Pas de débordement.** `compute(Long.MAX_VALUE)` renvoie le plafond `10.00`, sans exception ni débordement.
  Le calcul se fait en `BigDecimal` (`BigDecimal.valueOf(long)`), jamais en `long` × tarif ni en `double`.
  `d − S` ne déborde pas puisque `d >= 0` et `S >= 0`. Variante acceptable : renvoyer le plafond dès que le brut
  le dépasse, sans changer le résultat.
- **R7. Jamais de `double`.** Tarifs, plafond et montants sont des `BigDecimal`.
- **R8. Sans état.** L'objet est immuable : `compute` ne dépend que de `d` et des paramètres du constructeur.
  Un même calculateur peut être partagé par plusieurs bibliothèques.
- **R9. Calcul par défaut inchangé.** `StandardFineCalculator` et `LibraryApp` ne changent pas. Le choix du
  calcul se fait uniquement par injection dans `new Library(policy, fineCalculator, notifier, clock)`.

### Paramétrage (validé : § 8)

Sur le modèle de `StandardFineCalculator` (constructeur par défaut + constructeur paramétré, constantes `DEFAULT_*`) :

| Paramètre | Constante | Valeur par défaut | Contrainte |
|---|---|---|---|
| seuil `thresholdDays` | `DEFAULT_THRESHOLD_DAYS` | `7` | `>= 0` (0 : tout au tarif `T2`) |
| tarif 1 `firstRatePerDay` | `DEFAULT_FIRST_RATE_PER_DAY` | `0.20` | non `null`, `>= 0` |
| tarif 2 `secondRatePerDay` | `DEFAULT_SECOND_RATE_PER_DAY` | `0.50` | non `null`, `>= 0` |
| plafond `cap` | `DEFAULT_CAP` | `10.00` | non `null`, `>= 0` |

Une valeur invalide lève `IllegalArgumentException` à la construction. La spec **n'exige pas** `T2 >= T1`
(un calcul « dégressif » resterait possible) : décision validée (§ 8, point 3).

## 3. Cas limites (valeurs par défaut)

| Jours de retard | Calcul | Montant attendu |
|---|---|---|
| 0 | 0 | `0.00` |
| 1 | 1 × 0,20 | `0.20` |
| 7 | 7 × 0,20 | `1.40` |
| 8 | 1,40 + 1 × 0,50 | `1.90` |
| 9 | 1,40 + 2 × 0,50 | `2.40` |
| 10 | 1,40 + 3 × 0,50 | `2.90` |
| 24 | 1,40 + 17 × 0,50 = 9,90 | `9.90` (dernier jour sous le plafond) |
| 25 | 1,40 + 18 × 0,50 = 10,40 | `10.00` (**premier jour plafonné**) |
| 26 | 1,40 + 19 × 0,50 = 10,90 | `10.00` |
| 100 | 1,40 + 93 × 0,50 = 47,90 | `10.00` |
| `Long.MAX_VALUE` | très grand | `10.00`, sans exception |
| −1, `Long.MIN_VALUE` | — | `IllegalArgumentException` |

Le plafond n'est jamais atteint exactement : on passe de 9,90 (jour 24) à 10,40 brut (jour 25), ramené à 10,00.

Comparaison avec le calcul standard : jours 1 à 7 identiques ; 10 jours : 2,90 contre 2,00 ;
24 jours : 9,90 contre 4,80 ; 25 jours : 10,00 contre 5,00 ; à partir de 50 jours : 10,00 des deux côtés.

Cas des paramètres personnalisés :

| Paramètres (seuil, T1, T2, plafond) | Jours | Attendu | Remarque |
|---|---|---|---|
| (0, 0.20, 0.50, 10.00) | 3 | `1.50` | seuil 0 : tout au tarif 2 |
| (7, 0.20, 0.50, 0) | 10 | `0.00` | plafond nul |
| (7, 0, 0, 10.00) | 30 | `0.00` | tarifs nuls |
| (1, 0.125, 0.125, 100) | 1 | `0.12` | 0,125 arrondi `HALF_EVEN` (HALF_UP donnerait 0,13) |
| (1, 0.125, 0.125, 100) | 2 | `0.25` | arrondi unique : arrondir chaque tranche donnerait 0,24 |
| (7, 0.20, 0.50, 2.345) | 10 | `2.34` | plafond atteint, arrondi après plafonnement |

## 4. Critères d'acceptation

Tests JUnit 5. Les montants sont comparés par `assertEquals(new BigDecimal("1.90"), ...)`, qui vérifie aussi
l'échelle (2 décimales) : `1.9` ou `1.900` doivent échouer.

**`policy/ProgressiveFineCalculatorTest`**

1. `new ProgressiveFineCalculator()` expose seuil `7`, tarifs `0.20` et `0.50`, plafond `10.00` (getters).
2. Test paramétré (`@ParameterizedTest` + `@CsvSource`) : pour 0, 1, 7, 8, 9, 10, 24, 25, 26 et 100 jours, `compute`
   renvoie exactement les montants du tableau du § 3 (`0.00`, `0.20`, `1.40`, `1.90`, `2.40`, `2.90`, `9.90`,
   `10.00`, `10.00`, `10.00`).
3. Le 8ᵉ jour coûte 0,50 : `compute(8) − compute(7) = 0.50`, et `compute(7) − compute(6) = 0.20`.
4. Le plafond est atteint pour la première fois au 25ᵉ jour : `compute(24) < 10.00` et `compute(25) == 10.00`.
5. Pour tout `d` de 0 à 100, le montant est à 2 décimales, compris entre `0.00` et le plafond, et ne décroît pas
   quand `d` augmente.
6. `compute(Long.MAX_VALUE)` renvoie `10.00` sans lever d'exception.
7. `compute(-1)` et `compute(Long.MIN_VALUE)` lèvent `IllegalArgumentException`.
8. Le constructeur paramétré applique les cas du second tableau du § 3 (seuil 0, plafond nul, tarifs nuls,
   arrondi `HALF_EVEN`, arrondi unique, arrondi après plafonnement).
9. Le constructeur paramétré lève `IllegalArgumentException` pour : seuil négatif, tarif 1 `null` ou négatif,
   tarif 2 `null` ou négatif, plafond `null` ou négatif (test paramétré avec `nullValues`).
10. Pour 0 à 7 jours, `ProgressiveFineCalculator` et `StandardFineCalculator` par défaut renvoient le même montant.

**Intégration (`service/LibraryTest` ou `service/LibraryScenarioTest`)**, avec une `Library` construite avec
`new ProgressiveFineCalculator()`, une `LoanPolicy` par défaut, un `Notifier` doublé par Mockito
(`@ExtendWith(MockitoExtension.class)`, `@Mock Notifier`) et
une `support.MutableClock` partant de `Clock.fixed(2026-01-05, UTC)` :

11. Un membre emprunte un exemplaire (échéance 2026-01-19) ; l'horloge avance de 22 jours (2026-01-27) ;
    `giveBack(copyId)` renvoie une `Fine` avec `getDaysLate() == 8` et `getAmount()` égal à `1.90`.
12. Même scénario avec 39 jours (25 jours de retard) : `getAmount()` égal à `10.00`.
13. Avant le retour, `loan.accruedFine(library.today())` est égal au `getAmount()` de la `Fine` obtenue ensuite
    par `giveBack` le même jour, et `sendDueReminders()` envoie un message se terminant par
    `retard de 8 jour(s). Amende due à ce jour : 1,90 €.`
14. Après ce retour, `member.unpaidFines()` vaut `1.90` et le membre ne peut plus emprunter (règle existante inchangée).
15. Non-régression : tous les tests existants passent sans modification, `LibraryApp` affiche toujours une amende
    de `1.00` pour 5 jours de retard (`mvn test`, `mvn compile exec:java`).

## 5. Classes existantes réutilisées

- `FineCalculator` (policy) : interface implémentée, contrat inchangé (`compute(long daysLate)`, 2 décimales, IAE si négatif).
- `StandardFineCalculator` (policy) : modèle de style (constructeurs, constantes, validation, messages) ; sa
  constante package-private `SCALE` (2) est réutilisée depuis le même package plutôt que redéfinie. Elle n'est
  pas modifiée et n'est pas étendue (voir § 6).
- `Library` (service) : inchangée, reçoit le calculateur par son constructeur.
- `Loan` (model) : inchangé ; `close` et `accruedFine` utilisent le calculateur injecté.
- `Fine` (model) : inchangée ; vérifie déjà que le montant n'est ni `null` ni négatif.
- `LibraryApp` : inchangé (reste sur `StandardFineCalculator`). Proposition : pas de démonstration du calcul progressif.
- Tests : `support.MutableClock`, Mockito pour le `Notifier`, `support.Fixtures` si utile.
  `support.ReferenceDelay` n'est pas utilisé (montants du tarif standard).

## 6. Classe à ajouter

### `com.example.library.policy.ProgressiveFineCalculator implements FineCalculator`

Choix : classe indépendante qui **implémente** `FineCalculator`, **sans hériter** de `StandardFineCalculator`.
Un héritage exposerait `getRatePerDay()`, qui n'a pas de sens avec deux tarifs, et lierait les deux stratégies.

```java
/**
 * Amende progressive, plafonnée : thresholdDays premiers jours à firstRatePerDay, jours suivants à
 * secondRatePerDay, total plafonné à cap. Montants BigDecimal à 2 décimales (HALF_EVEN), arrondis
 * une seule fois après plafonnement.
 */
public class ProgressiveFineCalculator implements FineCalculator {

    public static final long DEFAULT_THRESHOLD_DAYS = 7;
    public static final BigDecimal DEFAULT_FIRST_RATE_PER_DAY = new BigDecimal("0.20");
    public static final BigDecimal DEFAULT_SECOND_RATE_PER_DAY = new BigDecimal("0.50");
    public static final BigDecimal DEFAULT_CAP = new BigDecimal("10.00");

    /** 7 premiers jours à 0,20, puis 0,50 par jour, plafond 10,00. */
    public ProgressiveFineCalculator()

    /** @throws IllegalArgumentException si le seuil est négatif, ou si un tarif ou le plafond est absent ou négatif */
    public ProgressiveFineCalculator(long thresholdDays, BigDecimal firstRatePerDay,
            BigDecimal secondRatePerDay, BigDecimal cap)

    public long getThresholdDays()
    public BigDecimal getFirstRatePerDay()
    public BigDecimal getSecondRatePerDay()
    public BigDecimal getCap()

    /** @throws IllegalArgumentException si daysLate est négatif */
    @Override
    public BigDecimal compute(long daysLate)
}
```

Aucune autre méthode publique n'est ajoutée ni modifiée.

## 7. Impact sur le diagramme

- Le PNG `docs/diagramme_classes_bibliotheque.png` n'est pas modifié ; l'ajout est documenté comme écart dans `docs/DIAGRAMME.md`.
- § 1 : nouvelle ligne `policy` | classe | `ProgressiveFineCalculator` | `thresholdDays` (7), `firstRatePerDay` (0,20),
  `secondRatePerDay` (0,50), `cap` (10,00) (**+**). Le bilan sous le tableau cite aussi `ProgressiveFineCalculator`
  parmi les classes ajoutées par le code.
- § 2 : nouvelle relation `ProgressiveFineCalculator` → `FineCalculator` | implémentation | — | `implements FineCalculator` (**+**).
  Les dépendances `Library` ⇢ `FineCalculator`, `Loan` ⇢ `FineCalculator` et `Fine` ⇢ `FineCalculator` sont inchangées :
  elles portent sur l'interface.
- § 3 : nouvelle ligne `ProgressiveFineCalculator` (**+** classe) : deuxième stratégie d'amende demandée, injectable
  dans `Library` à la place de `StandardFineCalculator`, qui reste le calcul par défaut. La ligne « `double` → `BigDecimal` »
  s'applique aussi à ses tarifs et à son plafond.
- Hors diagramme (à faire par l'implémenteur) : mentionner `ProgressiveFineCalculator` dans `CLAUDE.md`
  (liste du package `policy` et paragraphe « Loans »).

## 8. Décisions du demandeur

Spécification validée avec toutes les propositions ci-dessous, et Mockito imposé pour le `Notifier` dans les tests.

1. **Jour 8 facturé 0,50** (proposition : oui, « les 7 premiers jours » à 0,20, à partir du 8ᵉ à 0,50).
2. **Paramétrable ou non** (proposition : oui, constructeur par défaut + constructeur à 4 paramètres, comme
   `StandardFineCalculator`). Alternative : seul le constructeur par défaut, valeurs figées en constantes.
3. **Contrainte `T2 >= T1`** (proposition : non exigée). Si elle est exigée, un tarif 2 inférieur au tarif 1
   lève `IllegalArgumentException`.
4. **Constantes** : propres à `ProgressiveFineCalculator` (proposition) ou réutilisation de
   `StandardFineCalculator.DEFAULT_RATE_PER_DAY` / `DEFAULT_CAP` pour le tarif 1 et le plafond (évite la duplication
   mais lie les deux tarifs : changer le standard changerait le progressif).
5. **Type du seuil** : `long` (proposition, cohérent avec `compute(long)`) ou `int`.
6. **Démo `LibraryApp`** (proposition : inchangée). Alternative : une étape supplémentaire montrant les deux calculs.
7. **Emplacement du test d'intégration** : `LibraryTest` (proposition, cas unitaires de `giveBack`) ou `LibraryScenarioTest`.
