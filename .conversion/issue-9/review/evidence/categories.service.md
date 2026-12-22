# categories.service — independent source/target evidence

S1 `src/routes/categories.js:8-17` — category list/create/delete flow and exact in-use message.
S2 `src/records.js:4-10,23-31` — ids must be 1–15 decimal digits; absent rows are 404; FK errors become conflicts.
S3 `src/validation.js:6-18` — category name type, blank and NUL restrictions; source uses JavaScript `String.trim()`.
S4 `src/errors.js:1-10` — shared HTTP error status/message types.
T1 `services/target/store-java/src/main/java/com/example/store/service/CategoryService.java:20-68` — list/create/delete, id pattern and exception mapping.
T2 `services/target/store-java/src/main/java/com/example/store/service/CategoryNotFoundException.java:3-8` and `CategoryConflictException.java:3-9` — typed not-found/conflict messages.
T3 `services/target/store-java/src/integrationTest/java/com/example/store/CategoryAcceptanceIT.java:316-331` — verifies signed and overlong ids are 404.
S5 `src/validation.js:13-18` — source rejects a string when JavaScript `v.trim()` is empty.
T4 `services/target/store-java/src/main/java/com/example/store/service/CategoryService.java:30-32,68-99` — target tests emptiness using an explicit JavaScript-whitespace predicate, including Unicode space chars and BOM.
T5 `services/target/store-java/src/test/java/com/example/store/CategoryServiceValidationTest.java:10-20` — rejects tab, NBSP, BOM and U+2003 whitespace-only values and verifies no repository interaction.
D1 `.conversion/issue-9/decisions.md`, `be.persistence` and `be.validation` — preserve persistence constraints and validation behavior.

Imports/callers: `CategoryController` calls list/create/delete. Service calls `CategoryRepository`; it does not depend on controller/web classes.
