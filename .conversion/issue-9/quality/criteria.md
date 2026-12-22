# Acceptance-criteria evidence

Only passing fresh JUnit XML results with criterion-named display names count as proof. The latest `clean check`
proves **32/32 must, 4/4 should, and 36/36 total criteria**.

## Fresh test results (2026-12-22)

JUnit reports:

- `services/target/store-java/build/test-results/integrationTest/TEST-com.example.store.CategoryAcceptanceIT.xml`
- `services/target/store-java/build/test-results/integrationTest/TEST-com.example.store.ApplicationIT.xml`
- `services/target/store-java/build/test-results/test/TEST-com.example.store.DatabaseConfigurationTest.xml`
- `services/target/store-java/build/test-results/test/TEST-com.example.store.config.DatabaseConfigurationUrlParsingTest.xml`
- `services/target/store-java/build/test-results/test/TEST-com.example.store.CategoryServiceValidationTest.xml`
- `services/target/store-java/build/test-results/test/TEST-com.example.store.ArchitectureTest.xml`

They contain 59 tests: 59 passed, 0 failed, 0 errors, 0 skipped. The pass count by suite is
`CategoryAcceptanceIT` 39/39, `ApplicationIT` 1/1, `DatabaseConfigurationTest` 12/12,
`DatabaseConfigurationUrlParsingTest` 3/3, `CategoryServiceValidationTest` 1/1, and
`ArchitectureTest` 3/3.

## Must criteria

| Unit | Proven | Passing display-name evidence |
|---|---:|---|
| `categories.entity` | 3/3 | `categories.entity AC1, AC2, AC3: generated id, unique name and persisted values follow the existing table contract` |
| `categories.create-request-dto` | 3/3 | `categories.create-request-dto AC1, AC4: valid names insert only requested category fields`; AC2 missing/blank validation; AC3 non-object JSON rejected |
| `categories.response-dto` | 2/2 | `categories.response-dto AC1, AC3: response retains the inserted id and name`; AC2 list rows preserve ids and names |
| `app.database-config` | 3/3 | AC1 postgres `DATABASE_URL` conversion and credentials; AC2 test/explicit JDBC precedence; AC3 `PORT` and source default 3000 |
| `categories.repository` | 5/5 | AC1 ordered listing; AC2 inserted row; AC3 delete; AC4 unique conflict; AC5 foreign-key violation |
| `categories.service` | 5/5 | AC1 empty list; AC2 HTTP 201; AC3 conflict response; AC4 malformed/missing ids; AC5 in-use delete conflict |
| `categories.controller` | 6/6 | AC1 empty list; AC2 valid create; AC3 request validation; AC4 invalid ID; AC5 delete success; AC6 foreign-key conflict |
| `categories.global` | 5/5 | AC1 malformed JSON; AC2 validation; AC3 duplicate conflict; AC4 unmapped client error; AC5 unknown route |

## Should criteria

| Unit | Proven | Passing display-name evidence |
|---|---:|---|
| `categories.create-request-dto` | AC4 | Included in the passing AC1, AC4 valid-name test |
| `categories.response-dto` | AC3 | Included in the passing AC1, AC3 persisted-response test |
| `app.database-config` | AC4 | Unset `DATABASE_URL` leaves the explicit target JDBC URL usable |
| `categories.global` | AC6 | Unexpected errors use the generic internal-server-error response |

The XML display names were matched to the eight current `test-plans/*.json` files; no planned criterion is
unproven.

## Additional fresh request and URL regressions

These are supplementary tests, not extra acceptance criteria:

- `app.database-config: a raw colon in URI user-info remains part of the password`
- UTF-8 URL credentials preserve raw Unicode, literal plus, and encoded colons; malformed escapes remain explicit errors
- Empty chunked and body-less JSON requests retain the expected source-compatible classifications
- UTF-8 JSON charset is accepted; unsupported and non-UTF charsets return HTTP 415
- Gzip and deflate request bodies are inflated; identity encoding remains unchanged; invalid gzip is rejected
- Inflated payloads beyond 100 KiB return the payload-too-large response
- Brotli (`br`) is rejected because no Brotli dependency is configured
- Existing empty JSON, JSON `null`/primitives, non-JSON media types, trailing slashes, multipart, and unreadable request cases pass

The category acceptance tests use real PostgreSQL, with an isolated `quality_issue9` schema in `store_java`.
For the Gradle run, only `TEST_JDBC_URL` supplied test database selection; `DATABASE_URL` and the
`JDBC_DATABASE_*` application overrides were unset. No converted classes were mocked.
