---
gate: oracle
status: auto-accepted
slice: issue-12
requested: 2026-12-22T16:50:00.000Z
decided_by: conv-oracle-author
decided_on: 2026-12-22T16:55:00.000Z
---

# Checkpoint: oracle for slice issue-12

## What to review

- Scope and working copy: `.conversion/issue-12/oracle/README.md`; Node store routes mounted at `/stores`, source file `src/routes/stores.js`.
- Existing-test inventory and assessment: `.conversion/issue-12/oracle/test-assessment.md`.
- Existing-test stability baseline: `.conversion/issue-12/oracle/baseline.md`; 31/31 passed across 3 runs, 0 flaky, 0 broken.
- Live PostgreSQL schema evidence: `.conversion/issue-12/oracle/schema.md`; source SQL `src/schema.sql`.
- Stable probe scenario: `.conversion/issue-12/oracle/scenarios/stores.json`.
- Contract: `.conversion/issue-12/oracle/contract.json`, with 22 recorded exchanges.
- Fresh-state stability recordings: baseline plus rerun-1 and rerun-2. All 22 core/edge/wire probes match the baseline in each rerun; contract pair diff passes 22/22.
- Database side effects: `.conversion/issue-12/oracle/side-effects.md`.
- Probe manifest and exclusions: `.conversion/issue-12/oracle/manifest.json`; no excluded or flaky tests.
- No credential or environment values are stored; synthetic store/product names are reset-scoped.

## Probe coverage

- `GET /stores`: seeded list and list after valid create.
- `POST /stores`: valid create 201, empty object 400, blank name 400, malformed JSON 400, and array/non-object 400.
- `GET /stores/:id`: created store 200, missing 404, malformed ID 404.
- `PUT /stores/:id`: valid update 200, missing 404, invalid location 400, malformed ID 404.
- `DELETE /stores/:id`: valid delete 204, missing 404, malformed ID 404, foreign-key conflict 409.
- `GET /stores/:id/products`: existing seeded product 200 and missing store 404.
- Catch-all: unknown route 404 with `Route not found`.

## Open risks and defaults

- Coverage baseline could not be measured because the source has no coverage script or coverage package in the frozen lockfile; this is recorded as unavailable, not as 0% or a weakened gate.
- Mutation sampling was skipped as optional for the warn-mode gate and is recorded in the test assessment.
- No protected route exists, so no credential/no-auth probe is applicable.
- Volatile fields: no fields differ between the two actual contract recordings; no volatile normalization is required.
- Database safety: only scratch source database `store` was used. `store_java` was not accessed.
