# Spécification : rappels d'échéance (`Library.sendDueReminders()`)

## Points d'attention (à lire en premier)

La demande ne contredit aucune règle métier existante de façon bloquante. Elle touche quatre points du
comportement actuel :

1. **Comportement existant modifié.** `Loan.sendDueReminder(today)` envoie aujourd'hui, pour un emprunt en retard,
   « devait être rendu le … : retard de N jour(s). », sans montant. La demande exige le montant de l'amende.
   La spécification choisit d'**étendre** ce message (voir § 6). Le test existant
   `LoanTest.dueReminderWhenOverdueGivesDaysLate` devra être mis à jour : c'est un changement visible d'une méthode publique.
2. **« Perdu » n'existe pas au niveau de l'emprunt.** `LoanStatus.LOST` (comme `OVERDUE`) n'est jamais affecté.
   Seul l'exemplaire peut être perdu (`BookCopy.markLost()`, permis depuis `BORROWED`). L'emprunt reste alors `ACTIVE`.
   Ce cas est incohérent mais possible aujourd'hui. Le § 2 (R3) définit « perdu » pour cette fonctionnalité.
3. **L'« amende déjà due » n'est pas une `Fine`.** Une `Fine` n'est créée qu'à `Loan.close` (composition 0..1).
   Le montant annoncé est une **estimation à la date du jour**. Il ne crée aucune `Fine`, ne compte pas dans
   `Member.unpaidFines()` et ne bloque ni l'emprunt ni la réservation.
4. **Pas de changement d'état.** `sendDueReminders()` n'affecte pas `LoanStatus.OVERDUE`. Le retard reste calculé
   par `Loan.isOverdue(date)`, comme le dit l'écart restant de `docs/DIAGRAMME.md` § 4.

## 1. Objectif

Permettre à la bibliothèque de prévenir, en un seul appel, chaque membre dont un emprunt arrive à échéance
(3 jours ou moins) ou est en retard. Le message de retard indique le montant de l'amende accumulée à ce jour.
La méthode renvoie le nombre de messages envoyés.

## 2. Règles métier

- **R1. Date de référence.** `today = library.today()`, c'est-à-dire `LocalDate.now(clock)`. Aucun appel à `LocalDate.now()` sans horloge.
- **R2. Emprunts parcourus.** Tous les emprunts de la bibliothèque (`loans`), dans leur ordre de création.
- **R3. Emprunts ignorés.** Un emprunt est ignoré (aucun message) s'il remplit l'une de ces conditions :
  - son statut n'est pas `ACTIVE` (rendu `RETURNED`, ou `LOST` / `OVERDUE` s'ils venaient à être utilisés) ;
  - son exemplaire est `CopyStatus.LOST` : **« perdu » = emprunt au statut `LOST` ou exemplaire au statut `LOST`**.
- **R4. Jours restants.** `joursRestants = ChronoUnit.DAYS.between(today, loan.getDueDate())`.
- **R5. Rappel d'échéance.** Si `0 <= joursRestants <= REMINDER_DAYS_BEFORE_DUE` (3), le membre reçoit un rappel. L'échéance du jour même (0) est
  un rappel, pas un retard, comme pour `isOverdue` (strictement après l'échéance) et `close` (pas d'amende le jour de l'échéance).
- **R6. Avis de retard.** Si `loan.isOverdue(today)` (donc `joursRestants < 0`), le membre reçoit un avis de retard :
  - `joursDeRetard = ChronoUnit.DAYS.between(loan.getDueDate(), today)` (≥ 1), le même calcul que `Loan.close` ;
  - `montant = fineCalculator.compute(joursDeRetard)`, avec le `FineCalculator` de l'emprunt (le même que celui de la
    bibliothèque, transmis par `createLoan`). Le montant est donc exactement celui de la `Fine` qui serait créée
    si l'exemplaire était rendu aujourd'hui, plafond compris.
- **R7. Rien d'autre.** Si `joursRestants > 3`, aucun message.
- **R8. Un message au plus par emprunt et par appel.** Rappel et avis de retard s'excluent (R5 et R6 sont disjoints).
  Deux emprunts du même membre donnent deux messages distincts, sans regroupement.
- **R9. Pas de mémoire entre les appels.** La méthode est sans état : deux appels le même jour envoient deux fois les
  mêmes messages. Planifier les appels (par exemple une fois par jour) est l'affaire de l'appelant.
- **R10. Valeur de retour.** Le nombre de messages envoyés avec succès par cet appel (`int`, ≥ 0). Un envoi qui
  échoue (R13) n'est pas compté.
- **R11. Canal.** Les messages passent par le `Notifier` injecté dans `Library` (le même objet que celui transmis aux `Loan`).
  Le texte est construit par `Loan.dueReminderMessage(today)`. Aucun `Notifier` n'est créé.
- **R12. Données personnelles.** Le texte du message ne contient ni le nom ni l'e-mail du membre ni son identifiant.
  Il contient seulement le titre du livre, les dates, le nombre de jours et le montant. Le destinataire est
  transmis par le paramètre `member` de `Notifier.send`. L'affichage de `EmailNotifier` désigne le destinataire par
  son identifiant et son adresse masquée (`a***@example.com`, `EmailNotifier.maskEmail`), jamais par son nom ni son
  adresse complète (décision prise après la revue de sécurité).
- **R13. Erreur du `Notifier`.** Si `Notifier.send` lève une `RuntimeException`, elle est interceptée dans
  `sendDueReminders()` : cet emprunt n'est pas compté et l'envoi **continue** avec les emprunts suivants. Aucune exception
  n'est propagée par `sendDueReminders()` à cause d'un échec d'envoi. Seul l'envoi est intercepté : le message est construit
  avant, hors du `try`, et une erreur de construction (par exemple une exception du `FineCalculator`) est propagée. L'erreur n'est pas journalisée (le projet n'a pas
  de journal) ; en particulier, aucune adresse e-mail ni aucun nom n'est écrit sur la console. `Loan.sendDueReminder`
  appelé directement continue, lui, de propager l'exception.

### Format des messages

Les dates sont au format ISO (`2026-01-15`, comme aujourd'hui). Le montant est au format français : 2 décimales,
**virgule** décimale, sans séparateur de milliers, suivi d'une espace et de `€` (`2,00 €`). Il est obtenu à partir de
`accruedFine(today).toPlainString()` en remplaçant le point par une virgule, indépendamment de la `Locale` du système.
`accruedFine` renvoie toujours un `BigDecimal` (`2.00`) : seul le texte du message utilise la virgule.

| Cas | Message |
|---|---|
| Rappel (inchangé) | `"<titre>" est à rendre au plus tard le <dueDate>.` |
| Retard (étendu) | `"<titre>" devait être rendu le <dueDate> : retard de <N> jour(s). Amende due à ce jour : <montant> €.` (ex. `2,00 €`) |

## 3. Cas limites

Ils sont tous donnés avec `StandardFineCalculator` par défaut (0,20 par jour, plafond 10,00) et une échéance au 2026-01-15.

| Aujourd'hui | Situation | Résultat |
|---|---|---|
| 2026-01-11 | échéance dans 4 jours | aucun message |
| 2026-01-12 | échéance dans 3 jours | rappel |
| 2026-01-13 | échéance dans 2 jours | rappel |
| 2026-01-14 | échéance dans 1 jour | rappel |
| 2026-01-15 | échéance aujourd'hui (0 jour) | rappel, pas d'avis de retard |
| 2026-01-16 | 1 jour de retard | avis de retard, `0,20 €` |
| 2026-01-25 | 10 jours de retard | avis de retard, `2,00 €` |
| 2026-03-01 | 45 jours de retard | avis de retard, `9,00 €` |
| 2026-03-07 | 51 jours de retard (≥ 50) | avis de retard plafonné, `10,00 €` |
| — | aucun emprunt dans la bibliothèque | renvoie 0, `Notifier` jamais appelé |
| — | emprunt rendu (`RETURNED`), même en retard | ignoré |
| — | exemplaire `LOST` avec emprunt `ACTIVE` | ignoré |
| — | emprunt renouvelé | la nouvelle échéance est utilisée |
| — | deux emprunts du même membre dans la fenêtre | deux messages, même destinataire |
| — | deux appels successifs le même jour | chaque appel renvoie le même nombre et renvoie les messages |
| — | `FineCalculator` qui renvoie `0.00` | avis de retard envoyé avec `0,00 €` |
| — | le `Notifier` échoue pour un emprunt sur trois | les deux autres reçoivent leur message, renvoie `2`, aucune exception |

## 4. Critères d'acceptation

Les tests doublent le `Notifier` avec Mockito (`@ExtendWith(MockitoExtension.class)`, `@Mock Notifier`) et utilisent
`Clock.fixed(...)` ou `support.MutableClock`.

1. Sans aucun emprunt, `sendDueReminders()` renvoie `0` et n'envoie aucun message.
2. Un emprunt actif dont l'échéance est dans 4 jours ou plus ne reçoit aucun message.
3. Un emprunt actif dont l'échéance est dans 3 jours, 2 jours, 1 jour ou aujourd'hui reçoit exactement un message
   `"<titre>" est à rendre au plus tard le <dueDate>.`, adressé à son membre.
4. Un emprunt actif en retard de 1 jour reçoit exactement un message se terminant par
   `retard de 1 jour(s). Amende due à ce jour : 0,20 €.`
5. Un emprunt en retard de 10 jours annonce `2,00 €`, et un emprunt en retard de 51 jours annonce `10,00 €` (plafond).
6. Le montant annoncé (virgule remplacée par un point) est égal à `getAmount()` de la `Fine` obtenue en rendant
   l'exemplaire le même jour (`giveBack`).
7. Un emprunt `RETURNED` ne reçoit aucun message, qu'il ait été rendu à temps ou en retard.
8. Un emprunt `ACTIVE` dont l'exemplaire a été marqué `LOST` ne reçoit aucun message.
9. Deux emprunts du même membre dans la fenêtre donnent deux messages, et la méthode renvoie `2`.
10. Pour un mélange d'emprunts (hors fenêtre, rappel, retard, rendu, perdu), la valeur renvoyée est égale au nombre
    de messages reçus par le `Notifier`, et chaque emprunt concerné reçoit au plus un message.
11. Deux appels consécutifs sans avancer l'horloge renvoient la même valeur et envoient les messages deux fois.
12. Après `MutableClock` avancé d'un jour, un emprunt passé de « échéance aujourd'hui » à « 1 jour de retard »
    reçoit un avis de retard au lieu d'un rappel.
13. Aucun message ne contient le nom, l'e-mail ou l'identifiant du membre.
14. `sendDueReminders()` ne modifie ni le statut des emprunts ni celui des exemplaires, ne crée aucune `Fine`
    et ne change pas `Member.unpaidFines()`.
15. `Loan.sendDueReminder(today)` appelé directement garde ses règles : `IllegalArgumentException` si la date est `null`,
    `IllegalStateException` si l'emprunt est clos, rappel pour toute date antérieure ou égale à l'échéance
    (pas de fenêtre de 3 jours à ce niveau). Seul le message de retard change (CA 4).
16. `Loan.accruedFine(date)` renvoie `0.00` (`compute(0)`) si l'emprunt n'est pas en retard à cette date, et
    `compute(joursDeRetard)` s'il l'est. Il lève `IllegalArgumentException` si `date` est `null` et
    `IllegalStateException` si l'emprunt est clos.
17. Si le `Notifier` lève une `RuntimeException` pour l'un des emprunts, `sendDueReminders()` ne lève pas d'exception,
    envoie quand même les messages des emprunts suivants et renvoie le nombre d'envois réussis (l'emprunt en échec n'est
    pas compté). Rien n'est écrit sur la console.
18. `Library.REMINDER_DAYS_BEFORE_DUE` vaut `3`.

## 5. Classes existantes réutilisées

- `Library` (service) : `loans`, `today()` / `Clock`, `FineCalculator` et `Notifier` déjà injectés et transmis aux `Loan`.
- `Loan` (model) : `getStatus()`, `getDueDate()`, `isOverdue(date)`, `getCopy()`, `sendDueReminder(today)`, et ses
  `FineCalculator` et `Notifier` injectés.
- `BookCopy.getStatus()` et `CopyStatus.LOST`, pour exclure les exemplaires perdus.
- `FineCalculator` / `StandardFineCalculator` : calcul du montant (aucun nouveau calcul ni arrondi).
- `Notifier` (doublé par Mockito dans les tests) : canal d'envoi.
- `LoanPolicy` : inchangée. Elle continue de calculer les échéances, y compris après renouvellement.

Aucune nouvelle classe ni interface.

## 6. Méthodes publiques à ajouter ou modifier

### Choix : réutiliser et étendre `Loan.sendDueReminder`, sans construire le message dans `Library`

- `Loan` possède déjà le `Notifier` (dépendance « rappel d'échéance » du diagramme), le `FineCalculator` qui calculera
  la vraie `Fine` et le format du message. Construire le message dans `Library` dupliquerait ce format et le calcul des jours.
- `Library` se charge seulement de l'orchestration : date du jour, filtrage (R3), fenêtre de 3 jours (R5), comptage et tolérance aux échecs d'envoi (R13).
- Le montant vient du `FineCalculator` de l'emprunt. L'avis de retard et la `Fine` de `close` ne peuvent donc pas diverger.

### `Library` (service)

```java
/** Nombre de jours avant l'échéance à partir duquel un rappel est envoyé. */
public static final int REMINDER_DAYS_BEFORE_DUE = 3;

/**
 * Envoie, pour chaque emprunt actif dont l'exemplaire n'est pas perdu, un rappel si l'échéance tombe
 * dans 0 à 3 jours, ou un avis de retard avec l'amende due à ce jour. Sans mémoire entre les appels.
 * Un envoi qui échoue n'interrompt pas les suivants et n'est pas compté.
 *
 * @return le nombre de messages envoyés avec succès
 */
public int sendDueReminders()
```

Pour chaque emprunt retenu, la méthode construit le message par `loan.dueReminderMessage(today)`, puis l'envoie par
`notifier.send(loan.getMember(), message)` dans un `try/catch (RuntimeException)` qui n'entoure que l'envoi (R13).

### `Loan` (model)

```java
/**
 * Amende accumulée à {@code date} si l'exemplaire était rendu ce jour-là, calculée par le FineCalculator
 * (0 jour de retard si l'échéance n'est pas dépassée). Ne crée aucune Fine.
 *
 * @throws IllegalArgumentException si la date est absente
 * @throws IllegalStateException    si l'emprunt est clos
 */
public BigDecimal accruedFine(LocalDate date)
```

```java
/**
 * Texte du rappel d'échéance, sans l'envoyer.
 *
 * @throws IllegalArgumentException si la date est absente
 * @throws IllegalStateException    si l'emprunt est clos
 */
public String dueReminderMessage(LocalDate today)
```

- `sendDueReminder(today)` envoie `dueReminderMessage(today)` par le `Notifier` de l'emprunt.
- `sendDueReminder(today)` : la signature ne change pas. Le message de retard est complété par
  ` Amende due à ce jour : <montant> €.`, où `<montant>` est `accruedFine(today).toPlainString()` avec une virgule
  à la place du point (`2,00`).

## 7. Impact sur le diagramme

- Le PNG `docs/diagramme_classes_bibliotheque.png` reste la référence et n'est pas modifié. Les ajouts sont documentés
  comme écarts dans `docs/DIAGRAMME.md`.
- `docs/DIAGRAMME.md` § 1 :
  - ligne `Library` : ajouter `sendDueReminders()` ;
  - ligne `Loan` : ajouter `accruedFine(date)`.
- § 2 : aucune nouvelle relation. `Library ⇢ Notifier` et `Loan ⇢ Notifier` / `FineCalculator` existent déjà.
  La dépendance « rappel d'échéance » `Loan ⇢ Notifier` est désormais aussi déclenchée par `Library`.
- § 3, trois nouvelles lignes d'écarts justifiés :
  - `Library.sendDueReminders()` (**+** méthode) : envoi groupé des rappels et avis de retard, à partir de la date de l'horloge ;
  - `Loan.accruedFine(date)` (**+** méthode) : amende accumulée sans créer de `Fine`, avec le même calcul que `close` ;
  - `Loan.sendDueReminder(today)` (≠) : l'avis de retard inclut le montant de l'amende due à ce jour.
- § 4 : l'écart « `LoanStatus.OVERDUE` et `LOST` jamais affectés » reste valable. Préciser que « perdu » se lit
  sur `CopyStatus.LOST`.
- Hors diagramme (à faire par l'implémenteur, pas dans cette spec) : la section « Library » de `CLAUDE.md` et,
  éventuellement, une démonstration dans `LibraryApp`.

## 8. Décisions du demandeur

0. **Fenêtre de rappel portée à 3 jours** (la demande initiale disait 2) : rappel si l'échéance tombe dans 0 à 3 jours.
1. **Format du montant** : format français `2,00 €` (virgule décimale, indépendant de la `Locale`).
2. **Fenêtre de rappel** : constante `Library.REMINDER_DAYS_BEFORE_DUE = 3`, `LoanPolicy` inchangée.
3. **Pas de mémoire** entre les appels (R9) : les doublons le même jour sont à éviter par l'appelant.
4. **Exemplaire perdu avec emprunt actif** : ignoré (R3). Le passage de l'emprunt en `LoanStatus.LOST` est hors périmètre.
5. **Échec du `Notifier`** : on continue avec les emprunts suivants et on ne compte que les envois réussis (R13).
6. **Message de retard** : étendu pour tous les appelants de `Loan.sendDueReminder` (pas de variante séparée).
7. **Après revue de sécurité** : le `try/catch` est réduit au seul envoi (`Loan.dueReminderMessage` ajoutée), et
   `EmailNotifier` affiche l'identifiant du membre et son adresse masquée au lieu de son nom et de son adresse complète.
