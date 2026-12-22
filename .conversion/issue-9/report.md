<!-- summary -->
- All 8 conversion units are done and the final `bootJar` build passed.
- The frozen categories contract passed 14/14; the expanded HTTP probe matched 27/43, with 16 differences still needing human disposition.
- The latest clean check passed 59/59 tests; all 36/36 acceptance criteria are proven (32/32 must and 4/4 should). No tests were skipped or quarantined.
- Coverage is 95.22% lines and 93.75% branches, against measured baseline coverage of 32.80% lines and 8.33% branches. Three CRAP indications exceed the warn maximum of 8; two per-file coverage indications are below target.
- There are 0 open critical/high findings and 1 open medium finding: source-supported Brotli-compressed JSON is unsupported by the target.
Needs attention: the 16 expanded server-policy differences, Brotli support, the separate compressed-wire cap, CRAP warnings, and per-file coverage shortfalls remain unresolved. This is a categories API slice only, not a full application conversion or release approval.
<!-- /summary -->

# Conversion report — issue-9

Target branch: `conv/issue-9`. Scope is the categories API only; this does not convert the full Store application.

## Before and after

| Section | Original/source evidence | Converted target evidence |
|---|---|---|
| Scope | Category route behavior is the source scope; other application routes are not represented in this slice. | Categories API only; other API resources, authentication, and frontend behavior remain outside scope. |
| Existing tests | 31 declarations; 31 passed in each of 3 stability runs. | 59 tests passed, with 0 failed, 0 errors, and 0 skipped in the latest clean check. |
| Coverage — lines | 41/125 (32.80%), from `quality/baseline-coverage.json`. | 219/230 (95.22%); overall blocking coverage gate passed. |
| Coverage — branches | 5/60 (8.33%), from `quality/baseline-coverage.json`. | 135/144 (93.75%); overall blocking coverage gate passed. |
| Frozen categories contract | Source contract recording is the comparison baseline. | 14/14 passed. |
| Expanded HTTP probe | Source behavior is the comparison baseline. | 27/43 matched; 16 server-policy differences remain `needs_human`. |
| Build | No directly comparable source build result is recorded. | Final clean `bootJar` build passed. |
| Quality gates | Source had no coverage runner/config in the original test package; the baseline coverage values above are the separate measured source-baseline artifact. | Latest clean check passed; CRAP warn-mode indications and per-file coverage shortfalls remain. |

## Needs human

- **Conversion-unit status:** all eight planned units are marked done; none is marked `needs_human`. This does not resolve the open behavior differences listed below.
- **Unresolved expanded probe:** 16 server-policy differences remain under `categories.global`: raw query characters and UTF-8/size handling; large cookies and header count; Host validation; Accept negotiation; CORS preflight; case-insensitive paths; and the reserved `/error` path. Each probe is individually listed in `metrics.json` and `decisions.md`; these are not parity.
- **Additional controller cases:** valid Brotli-compressed JSON is supported by the source but not by the target. A separate target cap on compressed wire input can reject requests over 1 MiB even when the inflated JSON is within 100 KiB. Neither case was exercised by the expanded probe.
- **Open review finding:** one medium finding remains for Brotli support. There are no open critical or high findings. The API review's SQL behavior is based partly on static inspection; no source SQL statement log was captured.
- **Tests:** none quarantined; zero skipped in the recorded fresh test result.
- **Exemptions:** no code-quality rules were disabled and no test/quality thresholds were relaxed. The scaffold-approved `Application` entry class is the sole JaCoCo coverage exclusion (`framework-startup-file`).
- **Coverage/floor gaps:** all 36 acceptance criteria are proven and the overall line/branch coverage gate passed. Two per-file coverage indications remain below 90%: `CreateCategoryRequest.java` (0/1 lines) and `CategoryService.java` (43/48 lines). Three CRAP indications exceed the warn-mode maximum of 8; see `quality/coverage-shortfalls.md`.
- The initial prerequisites stage recorded that a system Gradle CLI was unavailable; the committed wrapper later built the target and the clean check passed.

## Quirks and deviations

- The target preserves the measured category contract, including JSON validation/error behavior, category listing/creation/deletion, duplicate-name conflict, foreign-key delete conflict, and ordinary unmatched-route behavior.
- The target handles identity, gzip, and deflate request bodies and applies the 100 KiB limit after inflation. It separately bounds wire reads at 1 MiB; source behavior has no equivalent compressed-wire cap.
- Brotli (`br`) remains unsupported because the approved dependency decision did not add a decoder. This is an open difference, not accepted parity.
- Some framework/server-policy behavior differs as listed above. The 14/14 frozen contract result must not be read as proof of expanded HTTP or full-application equivalence.

## Source integrity

Baseline: `.conversion/issue-9/source-fingerprint.json`. Final check: **clean**, run at `2026-12-22T16:14:50.000Z`; 579 files and 4,346,773 bytes, with no added, removed, or changed paths. The current and baseline root SHA-256 is `4fac61c5e5b8fb80eb91e811f17a88f1053b3875b71f0042d6315677efa0c77f`.

## Limits

- The oracle covers the recorded categories contract and the listed probes, not the whole application or all possible request/server interactions. The expanded probe still has 16 unresolved differences; the frozen contract is not a substitute for those checks.
- Valid Brotli requests and the greater-than-1-MiB compressed-wire boundary were not probed.
- No differential fuzz generator was present, so fuzzing was not run. The review did not execute the runtime capability check for conditional source zstd support; zstd parity is unverified.
- No combined verification against an Angular frontend was possible because no partner frontend slice was available.
- This report does not establish parity for other API resources, authentication, frontend behavior, or deployment behavior.

## Reproduce

Run from the repository root; the replay and integration test require the configured target scratch database, not the source database.

```sh
python3 .github/skills/convert/scripts/replay.py build .conversion/issue-9
cd services/target/store-java
env -u DATABASE_URL -u JDBC_DATABASE_URL -u JDBC_DATABASE_USERNAME -u JDBC_DATABASE_PASSWORD \
  GRADLE_USER_HOME=/home/runner/work/store/store/.conversion/issue-9/.gradle ./gradlew clean check
cd ../../..
node .conversion/issue-9/verify/run-in-scope-contract.mjs final
node .github/skills/convert/scripts/source-integrity.mjs check .conversion/issue-9 --source .
```

The in-scope contract runner asserts the target scratch database is `store_java` before resetting its test data.
