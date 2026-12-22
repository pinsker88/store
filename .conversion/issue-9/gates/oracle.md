---
gate: oracle
status: auto-accepted
slice: issue-9
requested: 2026-12-22T13:59:50.550Z
decided_by: conv-oracle-author
decided_on: 2026-12-22T13:59:50.550Z
---

# Checkpoint: oracle for slice issue-9

## What to review

- Scope and working copy: `.conversion/issue-9/oracle/README.md`; backend category routes only.
- Existing-test inventory and assessment: `.conversion/issue-9/oracle/test-assessment.md`.
- Existing-test stability baseline: `.conversion/issue-9/oracle/baseline.md`; 31/31 passed across 3 runs, 0 flaky, 0 broken.
- Live PostgreSQL schema evidence: `.conversion/issue-9/oracle/schema.md`; source SQL `src/schema.sql`.
- Stable probe scenario: `.conversion/issue-9/oracle/scenarios/category-crud.json`.
- Contract: `.conversion/issue-9/oracle/contract.json`, with 16 recorded exchanges.
- Fresh-state stability recordings: `recording-1`, `recording-2`, `recording-3`; replay comparison has 8 core and 8 edge matches, with 16 wire matches and 0 mismatches.
- Database side effects: `.conversion/issue-9/oracle/side-effects.md`.
- Probe manifest and exclusions: `.conversion/issue-9/oracle/manifest.json`.
- No credential or environment values are stored; synthetic category/store/product names are unique and reset-scoped.

## Probe coverage

- `GET /categories`: empty list, list after create, list after delete.
- `POST /categories`: valid create, duplicate 409, empty 400, malformed JSON 400, non-object 400.
- `DELETE /categories/:id`: malformed ID 404, nonexistent ID 404, valid delete 204, foreign-key delete conflict 409.
- Unknown route floor: 404 with `Route not found`.

## Open risks and defaults

- Coverage baseline could not be measured because the source has no coverage script or coverage package in the frozen lockfile; this is recorded as unavailable, not weakened.
- Mutation sampling was skipped as optional for the warn-mode gate and is recorded in the test assessment.
- No protected category route exists, so no credential/no-auth probe is applicable.
- No category route has update behavior, so update probes are out of scope.
- Volatile fields: generated category and product IDs are stable after identity sequences under identical resets; no differing field required normalization.
