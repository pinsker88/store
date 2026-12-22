# Final verification — issue-9

## Final build

- Command: `python3 .github/skills/convert/scripts/replay.py build .conversion/issue-9`
- Result: `./gradlew clean bootJar` passed; produced
  `services/target/store-java/build/libs/store-java-0.1.0.jar`.
- Target digest: `51cb3201ae2ac9c860f774a6ff1af1030a784a59626d9966b0a500bd6df33354`.
- Jar SHA-256: `fddeee9f74f52c9fd9378fd6356ea277eacf335ffe289ca957a801125d4fe2b0`.

## Final behavioral replay

- Frozen in-scope category contract: **14/14 passed**, 0 failures; see `in-scope-result.json` and
  `recording-in-scope.json`.
- Expanded source-target HTTP probe: **27/43 matched**; 16 differences remain. All are recorded as
  `needs_human` in `../decisions.md`; details are in `probe.json`.
- Latest quality run after final code changes: `./gradlew clean check` passed with **59/59 tests**, 0 failed,
  0 errors, 0 skipped; coverage is **95.22% lines / 93.75% branches**. Three CRAP indications exceed 8 in warn mode;
  per-file shortfalls are recorded in `../quality/coverage-shortfalls.md`.
- Source integrity: clean, 579 files, no additions/removals/changes; SHA-256 root
  `4fac61c5e5b8fb80eb91e811f17a88f1053b3875b71f0042d6315677efa0c77f`.

## Remaining risks and scope

- The 16 expanded-probe differences are server-policy behavior: raw query/header limits and parsing, Accept
  negotiation, CORS preflight, case-insensitive paths, and reserved `/error`.
- Source-supported Brotli JSON remains unsupported by the target. A separate 1 MiB compressed-wire cap can also
  reject requests that the source would accept after inflation. Both are explicitly recorded as `needs_human`;
  valid Brotli and the wire-cap boundary are not in the 43-probe set.
- This is a categories API slice only, not a full Store application migration. Other API resources, authentication,
  and frontend behavior remain outside this slice. No partner frontend slice was available for combined verification.
- No differential fuzz generator was present, so fuzzing was not run. HTTP server-policy limits remain outside the
  frozen category contract.
