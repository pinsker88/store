# Stage 10 — refreshed quality evidence

## Result

- Fresh `clean check` on 2026-12-22: **passed** (`BUILD SUCCESSFUL`; 21 actionable tasks, 20 executed and 1 from cache).
- The check included compile with `-Werror`, Error Prone and NullAway; Spotless; Checkstyle; PMD; SpotBugs/FindSecBugs;
  architecture checks; unit and real-PostgreSQL integration tests; JaCoCo report and coverage verification.
- Tests: **59 passed, 0 failed, 0 errors, 0 skipped**; **32/32 must and 4/4 should criteria proven**.
- Coverage: lines **95.22% (219/230)**; branches **93.75% (135/144)**; worse counter **93.75%**, meeting
  the 0.90 minimum and exceeding the 0.85 reject threshold.
- CRAP indication exceeds the warn-mode maximum 8 for three methods; see `coverage-shortfalls.md`.
- `gates.code_quality.disabled_rules` is empty. No tests, rules, thresholds, or exclusions were changed.

## Database selection

`TEST_JDBC_URL` was parsed with credentials withheld and verified as PostgreSQL on `localhost`, database
`store_java`. For the Gradle invocation `DATABASE_URL`, `JDBC_DATABASE_URL`, `JDBC_DATABASE_USERNAME`, and
`JDBC_DATABASE_PASSWORD` were unset. Integration tests created and removed their isolated `quality_issue9`
schema in that target database; no source database was selected.

## Commands

| Command | Result |
|---|---|
| Verify `TEST_JDBC_URL` destination (credential-redacted) | Passed; `store_java` |
| `cd services/target/store-java && env -u DATABASE_URL -u JDBC_DATABASE_URL -u JDBC_DATABASE_USERNAME -u JDBC_DATABASE_PASSWORD GRADLE_USER_HOME=/home/runner/work/store/store/.conversion/issue-9/.gradle ./gradlew clean check` | **Passed**; fresh test and JaCoCo outputs |
| `node .github/skills/convert/scripts/coverage-summary.mjs --jacoco services/target/store-java/build/reports/jacoco/test/jacocoTestReport.xml --min 0.90 --reject 0.85 --crap --crap-max 8 --out .conversion/issue-9/quality/coverage.json` | **Passed** overall line and branch coverage gate |

`spotlessCheck` passed as part of `check`. No formatter was applied because the request prohibits production-code
edits. No quality diagnostics attributable to a converted unit remain.

## Warnings

- CRAP indication > 8: `CategoryController.create` 21.0621, `DatabaseConfiguration.dataSource` 13.0008,
  and `DatabaseConfiguration.toJdbcUrl` 9.0286. CRAP is warn-mode.
- Per-class items below the 90% coverage indication and remedies are recorded in `coverage-shortfalls.md`;
  the overall blocking coverage gate passed.
- Gradle reports deprecated features incompatible with Gradle 10; the JVM emitted a class-data-sharing warning.
  Neither affected the successful check.
