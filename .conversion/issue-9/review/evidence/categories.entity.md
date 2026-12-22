# categories.entity — source/target evidence

S1 `src/schema.sql:10-14` — `categories.id` is `bigint generated always as identity primary key`; `name` is non-null text and has unique constraint `categories_name_key`.
S2 `src/schema.sql:23,65` — product and promotion rows reference category ids.
T1 `services/target/store-java/src/main/java/com/example/store/entity/Category.java:12-23` — maps categories table, named unique constraint, identity id and non-null name; generated id is nullable before persistence.
T2 `services/target/store-java/src/test/resources/schema/001-schema.sql:10-14,23,65` — target test schema retains category identity, uniqueness and reference constraints.
D1 `decisions.md`, `be.persistence` — reuse existing schema, preserving generated id and constraints; `ddl-auto: validate`.

Imports/callers: `CategoryRepository` persists `Category`; `CategoryService` constructs it and maps generated id/name into `CategoryResponse`. No target schema migration changes this entity.
