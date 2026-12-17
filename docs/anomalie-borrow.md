# Anomalie : un emprunt peut passer devant une réservation en attente

**Statut :** ouverte, non corrigée.
**Classe concernée :** `com.example.library.service.Library`, méthode `borrow(isbn, memberId)`.

## Règle attendue

Une réservation n'est acceptée que pour un livre sans exemplaire `AVAILABLE`. Elle attend ensuite un exemplaire. Dès qu'un exemplaire du livre redevient disponible, il doit revenir à la plus ancienne réservation en attente de ce livre (`Library.giveBack`, `Librarian.addCopy`). Personne ne doit pouvoir le prendre avant elle.

## Comportement observé

`Library` donne l'exemplaire à la réservation dans deux cas seulement :

- quand l'exemplaire est rendu (`giveBack`) ;
- quand il est ajouté par le bibliothécaire (`Librarian.addCopy`).

Un exemplaire peut aussi devenir `AVAILABLE` sans passer par `Library`, car les méthodes du modèle sont publiques :

- `Book.addCopy(copyId)` appelé directement sur un livre du catalogue ;
- `BookCopy.markReturned()` ou `BookCopy.releaseReservation()` appelés directement.

Dans ce cas, l'exemplaire reste `AVAILABLE` alors qu'une réservation attend toujours. `borrow` se comporte alors ainsi (`Library.java`, lignes 186 à 207) :

1. **Le membre qui a réservé est refusé.** Sa réservation n'a pas d'exemplaire mis de côté, donc la ligne 194 lève `IllegalStateException` (« La réservation … attend encore un exemplaire »).
2. **Tout autre membre peut emprunter l'exemplaire.** Rien ne vérifie qu'une réservation d'un autre membre attend ce livre : le premier exemplaire `AVAILABLE` lui est prêté (ligne 202).

## Scénario de reproduction

1. Le livre `978-…` a un seul exemplaire, emprunté par le membre A.
2. Le membre B réserve le livre. Sa réservation attend.
3. Un exemplaire est ajouté par `book.addCopy("X2")` directement, sans passer par `Librarian.addCopy`. `X2` est `AVAILABLE` et n'est pas mis de côté pour B.
4. `library.borrow(isbn, B)` lève `IllegalStateException`.
5. `library.borrow(isbn, C)` réussit. C obtient `X2` et B continue d'attendre.

## Impact

- Le membre qui a réservé perd sa priorité : un autre membre emprunte l'exemplaire qui lui revenait.
- Le membre qui a réservé ne peut pas emprunter l'exemplaire disponible lui-même, alors qu'il est le premier en file.
- Le scénario suppose un appel au modèle qui ne passe pas par `Library`. Il n'arrive donc pas avec l'API de service seule, mais rien ne l'empêche.

## Pistes de correction (non appliquées)

- Dans `borrow`, si une réservation active d'un autre membre attend ce livre, refuser l'emprunt. Ou bien attribuer d'abord les exemplaires disponibles aux réservations en attente, avant de prêter.
- Dans `borrow`, quand la réservation du membre lui-même attend et qu'un exemplaire est `AVAILABLE`, la satisfaire puis la transformer en emprunt au lieu de refuser.
- Limiter la visibilité de `Book.addCopy` et des transitions de `BookCopy` pour que `Library` reste le seul point d'entrée. Ce changement casse l'API publique du modèle.

## Tests

Le refus du membre qui a réservé est couvert par `LibraryTest.borrowWhileOwnReservationStillWaitingThrowsIllegalStateException`. Volontairement, aucun test ne vérifie qu'un autre membre peut emprunter l'exemplaire : ce comportement est l'anomalie et ne doit pas être garanti.
