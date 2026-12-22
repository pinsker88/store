# Existing-test baseline

## Result

- Framework: Node `node:test`, using the repository HTTP helper and scratch PostgreSQL.
- Test files: `test/api.test.js`, `test/store.test.js`, `test/pricing.test.js`.
- Test declarations: 31.
- Stability runs: 3.
- Each run: 31 passed, 0 failed, 0 skipped.
- Flaky: 0; broken original tests: 0.

## Store scope

`test/api.test.js` contains the existing stores CRUD test and store invalid-input/404 tests.
The store oracle suite adds isolated HTTP coverage for every route and for fixed exact error bodies.

## Coverage

No coverage runner or coverage dependency is present in `package.json` or the frozen lockfile.
A measured line/branch baseline is therefore unavailable. This is recorded as unavailable, not as 0%.

## Commands

```sh
cd /tmp/store-oracle-issue-12
npm test
```
