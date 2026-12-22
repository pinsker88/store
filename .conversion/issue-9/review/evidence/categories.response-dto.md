# categories.response-dto — source/target evidence

S1 `src/routes/categories.js:8-13` — GET serializes database category rows; POST serializes insert result with 201.
S2 `src/db.js:13-26` — database rows retain selected columns; insert returns requested `returning` columns.
T1 `services/target/store-java/src/main/java/com/example/store/dto/CategoryResponse.java:3` — wire DTO has id and name.
T2 `services/target/store-java/src/main/java/com/example/store/service/CategoryService.java:24-25,59-64` — maps ordered entity list and persisted entity to DTO.
T3 `services/target/store-java/src/main/java/com/example/store/web/CategoryController.java:34-37,39-73` — returns list and 201 DTO.
D1 `decisions.md`, `be.http-framework` — preserve response JSON shape and status codes.

Imports/callers: `CategoryController` returns `List<CategoryResponse>` from GET and `CategoryResponse` from POST. Integration assertions in `CategoryAcceptanceIT` verify returned id/name.
