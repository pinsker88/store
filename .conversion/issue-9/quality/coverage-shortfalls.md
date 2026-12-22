# Coverage measurement and shortfalls

## Fresh measurement

Measured the fresh JaCoCo report at
`services/target/store-java/build/reports/jacoco/test/jacocoTestReport.xml` using
`.github/skills/convert/scripts/coverage-summary.mjs` with `--min 0.90 --reject 0.85 --crap --crap-max 8`.
The machine-readable result is `coverage.json`.

| Measurement | Original baseline | Fresh target |
|---|---:|---:|
| Lines | 41/125 = 32.80% | 219/230 = 95.22% |
| Branches | 5/60 = 8.33% | 135/144 = 93.75% |
| Worse counter | 8.33% | 93.75% |
| Profile minimum / reject | 90% / 85% | 90% met / 85% met |

The original measured baseline is in `baseline-coverage.json`. Overall line and branch requirements and
Gradle's JaCoCo verification pass.

## Per-file indications below 90%

The blocking gate is the overall coverage ratio. These per-file items appear in the coverage summary, not as
global gate failures:

| File | Lines | Branches | Reason and remedy |
|---|---:|---:|---|
| `com/example/store/dto/CreateCategoryRequest.java` | 0/1 = 0% | 0/0 = n/a | `tests-cover-too-little`: the active endpoint parses raw request text to preserve source body semantics rather than constructing this record. Endpoint validation and object-body behavior are covered. If this record becomes active or per-file coverage becomes a gate, add a focused contract test or route its use through conversion; no exclusion was added. |
| `com/example/store/service/CategoryService.java` | 43/48 = 89.58% | 28/30 = 93.33% | `tests-cover-too-little`: the remaining misses are defensive branches around generated IDs and validation. Persisted entities receive database-generated IDs and real PostgreSQL integration tests exercise stored values. Add focused defensive-state coverage if a per-file gate is introduced. |

`CategoryController` now meets the per-file indication: lines 77/80
(96.25%), branches 53/56 (94.64%). The sole JaCoCo exclusion remains the scaffold-approved `Application`
entry class (`framework-startup-file`).

## CRAP indication

| Method | Complexity | Instruction coverage | CRAP | Profile maximum / mode |
|---|---:|---:|---:|---|
| `CategoryController.create` | 20 | 96.57% | 20.0161 | 8 / warn |
| `DatabaseConfiguration.dataSource` | 13 | 98.32% | 13.0008 | 8 / warn |
| `DatabaseConfiguration.toJdbcUrl` | 9 | 92.93% | 9.0286 | 8 / warn |

CRAP is configured warn-mode and remains a warning, not a blocking failure. No suppressions, test exclusions,
profile exemptions, or coverage exclusions were added.
