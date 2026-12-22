# Existing test assessment

Framework: Node `node:test`, with per-test HTTP helper using `fetch`/`supertest`-style calls.

| Subject file | Test name | Framework | Flags | Classification | Reason |
|---|---|---|---|---|---|
| `src/routes/categories.js` and `src/app.js` | `promotions apply to their category and period` (`test/store.test.js:223`) | Node test + fetch | none | port | Includes category duplicate 409 and category behavior used by promotions; category intent is secondary |
| `src/routes/categories.js` and `src/app.js` | `promotions apply to their category and period` (`test/store.test.js:237`) | Node test + fetch | none | port | Category delete with a promotion/product foreign-key conflict returns 409; intent is behavioral |

## Summary

- 31 existing test declarations found; 31 passed in 3 stability runs.
- Category-specific acceptance, validation, malformed id, missing id, delete success, and unknown-route cases are not isolated in the existing suite.
- No category-only test file is present.
- Existing broad tests that exercise category duplicate or in-use delete are ported as intent coverage.
- Coverage gap: no dedicated baseline coverage report was produced because no coverage runner/config was present and installing outside the frozen package setup was not justified.
- Ported category checks are represented in `oracle/scenarios/category-crud.json` and `oracle/contract.json`.
- Mutation sampling: skipped; optional at gate mode `warn`, and the stability oracle is complete enough for the current stage.
