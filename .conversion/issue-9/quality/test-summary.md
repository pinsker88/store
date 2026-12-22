# Unit and integration test summary

## Fresh run

Results are from the fresh `clean check` on 2026-12-22 at
`services/target/store-java/build/test-results/`. **59 tests; 59 passed, 0 failed, 0 errors, 0 skipped.**

| Suite | Tests | Passed | Failed | Errors | Skipped |
|---|---:|---:|---:|---:|---:|
| `CategoryAcceptanceIT` | 39 | 39 | 0 | 0 | 0 |
| `ApplicationIT` | 1 | 1 | 0 | 0 | 0 |
| `DatabaseConfigurationTest` | 12 | 12 | 0 | 0 | 0 |
| `DatabaseConfigurationUrlParsingTest` | 3 | 3 | 0 | 0 | 0 |
| `CategoryServiceValidationTest` | 1 | 1 | 0 | 0 | 0 |
| `ArchitectureTest` | 3 | 3 | 0 | 0 | 0 |
| **Total** | **59** | **59** | **0** | **0** | **0** |

Passing criterion-named JUnit displays prove **32/32 must and 4/4 should criteria (36/36 total)**.
The machine-readable result is in `criteria.md`.

The expanded request-parity tests passed for raw-colon URL passwords; framed empty and body-less JSON;
UTF-8 and rejected charsets; gzip and deflate inflation; invalid compression; the 100 KiB inflated-body
limit; and Brotli (`br`) rejection. Existing malformed/primitive JSON, non-JSON media types, route
trailing slashes, and unreadable-request classification tests also passed.

The category integration suite uses a real PostgreSQL database and isolated `quality_issue9` schema.
`TEST_JDBC_URL` was checked without displaying credentials and selects only `store_java`; `DATABASE_URL`,
`JDBC_DATABASE_URL`, `JDBC_DATABASE_USERNAME`, and `JDBC_DATABASE_PASSWORD` were unset for Gradle.
No converted classes were mocked.

## JUnit evidence

- `services/target/store-java/build/test-results/integrationTest/TEST-com.example.store.CategoryAcceptanceIT.xml`
- `services/target/store-java/build/test-results/integrationTest/TEST-com.example.store.ApplicationIT.xml`
- `services/target/store-java/build/test-results/test/TEST-com.example.store.DatabaseConfigurationTest.xml`
- `services/target/store-java/build/test-results/test/TEST-com.example.store.config.DatabaseConfigurationUrlParsingTest.xml`
- `services/target/store-java/build/test-results/test/TEST-com.example.store.CategoryServiceValidationTest.xml`
- `services/target/store-java/build/test-results/test/TEST-com.example.store.ArchitectureTest.xml`

Fresh JaCoCo XML: `services/target/store-java/build/reports/jacoco/test/jacocoTestReport.xml`.
