# Store API (Spring Boot)

This project is the first bounded conversion slice of the Node.js Store API: category management only. It preserves
`GET /categories`, `POST /categories`, and `DELETE /categories/{id}`. Other Store API resources remain in the original
Node.js application and are not implemented here.

## Requirements

- Java 21
- Gradle Wrapper (included as `./gradlew` once the scaffold is complete)
- PostgreSQL

## Build and test

```sh
./gradlew clean check
```

Integration tests use `TEST_JDBC_URL`, `TEST_JDBC_USERNAME`, and `TEST_JDBC_PASSWORD` when set. Otherwise they use a
PostgreSQL Testcontainer and load `src/test/resources/schema/001-schema.sql`.

## Configuration and startup

```sh
JDBC_DATABASE_URL=jdbc:postgresql://localhost:5432/store_java ./gradlew bootRun
```

- `PORT` sets the HTTP port; the default is `3000`.
- `JDBC_DATABASE_URL`, `JDBC_DATABASE_USERNAME`, and `JDBC_DATABASE_PASSWORD` configure a JDBC connection and take
  precedence when set.
- `DATABASE_URL` accepts a `postgres://`, `postgresql://`, or `jdbc:postgresql:` URL when no JDBC URL is set. Its
  source-compatible fallback is `store`; always set `JDBC_DATABASE_URL` as shown when running this target locally.
- The target database in the example is `store_java` with the local `store` credentials. The application validates
  the existing schema and never creates or migrates tables.

Configure `store_java` with the schema before startup. Do not run this target against the original `store` database.
