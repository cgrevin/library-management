# Diagramme de classes de la bibliothèque

Ce document décrit le modèle de [`diagramme_classes_bibliotheque.png`](diagramme_classes_bibliotheque.png)
(« Défi Atelier 1 » : 17 classes et interfaces, 3 énumérations) tel qu'il est implémenté dans `src/main/java`.
Il indique aussi les endroits où le code s'écarte du diagramme, et pourquoi.

Légende des écarts : **+** ajouté par le code · **−** absent du code · **≠** différent.

## 1. Classes, interfaces et énumérations

Tout est sous `com.example.library`.

| Package | Type | Élément | Rôle |
|---|---|---|---|
| `model` | classe | `Author` | Auteur (`id`, `name`, `birthYear`) ; `getBooks()` |
| `model` | classe | `Category` | Catégorie (`code`, `label`) ; `getBooks()` |
| `model` | classe | `Book` | Livre (`isbn`, `title`, `publicationYear`) ; `addAuthor`, `addCopy`, `getCopy`, `removeCopy`, `availableCopies()` |
| `model` | classe | `BookCopy` | Exemplaire (`copyId`, `status`) ; `markBorrowed`, `markReturned`, `markReserved`, `releaseReservation`, `markLost` |
| `model` | classe abstraite | `Member` | Membre (`id`, `name`, `email`) ; `maxLoans()`, `getType()`, `unpaidFines()`, `canBorrow()`, `getRemainingCapacity()` |
| `model` | classe | `RegularMember` | Membre standard : 3 emprunts, `REGULAR` (**+**, voir § 3) |
| `model` | classe | `StudentMember` | Étudiant (`school`) : 5 emprunts, `STUDENT` |
| `model` | classe | `PremiumMember` | Premium (`subscriptionEnd`) : 10 emprunts, `PREMIUM` |
| `model` | classe | `Loan` | Emprunt (`id`, `borrowedAt`, `dueDate`, `returnedAt`, `status`) ; `renew(today)`, `isOverdue(date)`, `close(returnDate)`, `dueReminderMessage(today)`, `sendDueReminder(today)`, `accruedFine(date)` |
| `model` | classe | `Reservation` | Réservation (`id`, `createdAt`, `active`) ; `cancel()`, `fulfill(copy)`, `collect()`, `isPending()` |
| `model` | classe | `Fine` | Amende (`id`, `amount`, `paid`, `daysLate`) ; `pay()` |
| `model` | énumération | `MembershipType` | `REGULAR`, `STUDENT`, `PREMIUM` |
| `model` | énumération | `LoanStatus` | `ACTIVE`, `RETURNED`, `OVERDUE`, `LOST` |
| `model` | énumération | `CopyStatus` | `AVAILABLE`, `BORROWED`, `RESERVED`, `LOST` |
| `policy` | classe | `LoanPolicy` | `loanDays` (14), `maxRenewals` (2) ; `canBorrow(member)`, `dueDate(from)` |
| `policy` | interface | `FineCalculator` | `compute(daysLate)` |
| `policy` | classe | `StandardFineCalculator` | `ratePerDay` (0,20), `cap` (10,00) |
| `policy` | classe | `ProgressiveFineCalculator` | `thresholdDays` (7), `firstRatePerDay` (0,20), `secondRatePerDay` (0,50), `cap` (10,00) (**+**, voir § 3) |
| `notification` | interface | `Notifier` | `send(member, message)` |
| `notification` | classe | `EmailNotifier` | `smtpHost` ; affiche un e-mail simulé (identifiant du membre et adresse masquée, `maskEmail(email)`), n'envoie rien |
| `service` | classe | `Library` | Catalogue, membres, emprunts, réservations ; `addBook`, `registerMember`, `borrow`, `giveBack`, `renew`, `reserve`, `search`, `sendDueReminders()` ; constante `REMINDER_DAYS_BEFORE_DUE` (3) |
| `service` | classe | `Librarian` | Bibliothécaire (`id`, `name`) ; `addCopy(book)`, `removeCopy(copyId)`, `collectFine(fine)` |
| `service` | record | `SearchCriteria` | Critères de `search` : titre, auteur, catégorie, disponibilité (**+**) |

`LibraryApp`, à la racine du package, est le point d'entrée de démonstration (`mvn compile exec:java`). Il ne fait pas partie du modèle.

Bilan : les 17 classes et interfaces et les 3 énumérations du diagramme sont présentes. Le code ajoute
`RegularMember`, `SearchCriteria` et `ProgressiveFineCalculator`.

## 2. Relations

| Relation | Type | Multiplicités | Mise en œuvre |
|---|---|---|---|
| `StudentMember`, `PremiumMember`, `RegularMember` → `Member` | héritage | — | `extends Member` (`RegularMember` : **+**) |
| `EmailNotifier` → `Notifier` | implémentation | — | `implements Notifier` |
| `StandardFineCalculator` → `FineCalculator` | implémentation | — | `implements FineCalculator` |
| `ProgressiveFineCalculator` → `FineCalculator` | implémentation (**+**) | — | `implements FineCalculator` |
| `Book` ◆ `BookCopy` « exemplaires » | composition | 1 → 1..* (code : 0..*) | Constructeur de `BookCopy` package-private, appelé uniquement par `Book.addCopy` |
| `Loan` ◆ `Fine` « génère » | composition | 1 → 0..1 | Constructeur de `Fine` package-private, appelé uniquement par `Loan.close` en cas de retard |
| `Library` ◇ `Book` « catalogue » | agrégation | 1 → * | `addBook` (ISBN unique) |
| `Library` ◇ `Member` « membres » | agrégation | 1 → * | `registerMember` (id unique) |
| `Library` — `Librarian` « travaille dans » | association | 1 — * | `new Librarian(id, name, library)` s'inscrit auprès de la bibliothèque |
| `Author` — `Book` « écrit » | association bidirectionnelle | 1..* — * | Au moins un auteur exigé ; `Book` met à jour `Author.getBooks()` |
| `Book` — `Category` « classé dans » | association bidirectionnelle | * — 1 | `Book` met à jour `Category.getBooks()` |
| `Reservation` — `Book` « porte sur » | association | * — 1 | `Reservation.getBook()` |
| `Reservation` — `Member` « réserve » | association bidirectionnelle | * — 1 | `Reservation` s'enregistre auprès de `Member` |
| `Member` — `Loan` « emprunte » | association bidirectionnelle | 1 — * | `Loan` s'enregistre auprès de `Member` |
| `BookCopy` — `Loan` « concerne » | association | 1 — * | `Loan.getCopy()` (navigable de `Loan` vers `BookCopy` seulement) |
| `Library` ⇢ `LoanPolicy` « applique » | dépendance | — | Injectée par le constructeur |
| `Loan` ⇢ `Notifier` « rappel d'échéance » | dépendance | — | Injecté ; utilisé par `sendDueReminder`. `Library.sendDueReminders()` construit le message par `Loan.dueReminderMessage` et l'envoie par son propre `Notifier` (le même objet, transmis aux `Loan` à leur création) |
| `Library` ⇢ `Notifier` « rappel d'échéance » | dépendance (**+**) | — | `sendDueReminders()` envoie elle-même les rappels construits par `Loan.dueReminderMessage`, pour n'intercepter que les échecs d'envoi |
| `Fine` ⇢ `FineCalculator` « calculée par » | dépendance | — | Passé au constructeur de `Fine`, qui calcule `amount` |
| `Library` — `Reservation` | association (**+**) | 1 → * | `reserve` crée la réservation et la conserve |
| `Reservation` → `BookCopy` | association (**+**) | * → 0..1 | Exemplaire mis de côté (`getFulfilledBy()`) |
| `Reservation` ⇢ `Notifier` | dépendance (**+**) | — | Notifie le membre quand un exemplaire lui est réservé |
| `Library` ⇢ `FineCalculator`, `Notifier`, `Clock` ; `Loan` ⇢ `LoanPolicy`, `FineCalculator` | dépendances (**+**) | — | Injectées et transmises aux objets créés (`Notifier` : aussi utilisé directement par `sendDueReminders()`) |

## 3. Écarts justifiés

| Élément | Écart | Justification |
|---|---|---|
| `RegularMember` | **+** classe | `Member` est abstrait et `MembershipType` contient `REGULAR`, mais le diagramme ne prévoit aucune sous-classe pour ce type. Sans `RegularMember`, un membre standard ne pourrait pas être créé. C'est une lacune du diagramme. |
| `Library.reserve(isbn, memberId)` | **+** méthode | Le diagramme définit `Reservation` mais aucune classe qui la crée. `reserve` est le point d'entrée qui applique les règles. Une réservation est refusée si un exemplaire est disponible, si le membre a une amende impayée, s'il a atteint sa limite, s'il a déjà réservé le livre ou s'il l'emprunte déjà. Elle entraîne l'association `Library` — `Reservation`. |
| `Library.renew(copyId)` | **+** méthode | Expose `Loan.renew`, avec une règle de plus : refus tant qu'une réservation attend le livre. |
| `Library.sendDueReminders()` | **+** méthode | Envoi groupé des rappels (échéance dans 0 à `REMINDER_DAYS_BEFORE_DUE` = 3 jours) et des avis de retard, à la date de l'horloge. Ignore les emprunts qui ne sont pas `ACTIVE` et les exemplaires `LOST`. Un échec d'envoi (exception du `Notifier`) n'interrompt pas les suivants ; une erreur de construction du message est propagée. Renvoie le nombre d'envois réussis. |
| `SearchCriteria` | **+** record | Donne un type au paramètre `criteria` de `search`, qui n'est pas typé dans le diagramme. |
| `ProgressiveFineCalculator` | **+** classe | Deuxième stratégie d'amende (0,20 par jour pour les 7 premiers jours, puis 0,50, plafond 10,00 atteint au 25ᵉ jour), injectable dans `Library` à la place de `StandardFineCalculator`, qui reste le calcul par défaut. |
| `amount`, `ratePerDay`, `firstRatePerDay`, `secondRatePerDay`, `cap`, `unpaidFines()`, `compute()` | ≠ `double` → `BigDecimal` | Montants exacts à 2 décimales (`HALF_EVEN`), sans erreur d'arrondi flottant. |
| `Loan.renew()`, `isOverdue()`, `close()` | ≠ date en paramètre | `renew(today)`, `isOverdue(date)`, `close(returnDate)` (et `accruedFine(date)`, `dueReminderMessage(today)`, `sendDueReminder(today)`, ajoutées par le code) : le code n'appelle jamais `LocalDate.now()`, ce qui rend les tests déterministes. `Library` fournit la date grâce à une `Clock` injectée. |
| `Loan.close()` | ≠ retourne `Optional<Fine>` | Renvoie l'amende éventuelle à l'appelant (`Library.giveBack`). |
| `Loan.accruedFine(date)` | **+** méthode | Amende accumulée à une date, sans créer de `Fine`. Utilise le même `FineCalculator` et le même calcul de jours que `close`. |
| `Loan.sendDueReminder(today)` | **+** méthode, ≠ message | Met en œuvre la dépendance « rappel d'échéance » du diagramme, qui ne prévoit pas de méthode. L'avis de retard ajoute « `Amende due à ce jour : <montant> €` » (format `2,00 €`, indépendant de la `Locale`). |
| `Loan.dueReminderMessage(today)` | **+** méthode | Construit le texte du rappel sans l'envoyer. Permet à `Library.sendDueReminders()` de n'intercepter que les échecs d'envoi, et non les erreurs de calcul. |
| `Member.type` | ≠ méthode `getType()` | Fixé par chaque sous-classe : le type ne peut pas contredire la classe. |
| `LoanPolicy.maxLoans` | **−** attribut | La limite dépend du type de membre (`Member.maxLoans()` : 3, 5 ou 10). `LoanPolicy.canBorrow(member)` s'appuie dessus plutôt que sur une valeur globale. |
| `BookCopy.markReserved()`, `releaseReservation()` | **+** méthodes | Le diagramme prévoit l'état `RESERVED` mais aucune transition pour y entrer ou en sortir. |
| `Reservation.collect()`, `fulfilledBy`, `collected` | **+** | Distinguent trois états : la réservation attend, l'exemplaire est mis de côté, le membre l'a retiré. Une réservation en cours compte dans la limite du membre. |
| `Fine.daysLate` | **+** attribut | Conserve l'origine du montant. |
| `EmailNotifier.out` | **+** attribut | `PrintStream` cible de l'affichage simulé (`System.out` par défaut), remplaçable dans les tests. |
| `EmailNotifier.maskEmail(email)` | **+** méthode statique | Protection des données personnelles : l'affichage désigne le destinataire par son identifiant et son adresse masquée (`a***@example.com`), jamais par son nom ni son adresse complète. |
| Multiplicité `Book` → `BookCopy` | ≠ 0..* au lieu de 1..* | Un livre est créé avant ses exemplaires, qui sont ajoutés ensuite par le bibliothécaire, et un exemplaire peut être retiré. Un livre sans exemplaire est donc un état normal du catalogue. |
| Navigabilité `BookCopy` — `Loan` | ≠ unidirectionnelle | `Library`, propriétaire des emprunts, retrouve l'emprunt en cours d'un exemplaire. Cela évite de dupliquer l'historique dans `BookCopy`. |

## 4. Écarts restants

Ces écarts ne sont pas justifiés à ce stade :

- `Library.name` n'existe pas dans le code.
- `LoanStatus.OVERDUE` et `LOST` existent mais ne sont jamais affectés : le retard est calculé par `Loan.isOverdue(date)`,
  et « perdu » se lit sur `CopyStatus.LOST` (l'emprunt reste `ACTIVE`, et `Library.sendDueReminders()` l'ignore).
