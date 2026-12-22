# Category oracle

## Working copy

- Scratch copy: `.conversion/issue-9/oracle/worktree`
- The original repository, `src`, `test`, package files and `.github` were not modified.
- PostgreSQL source scratch database: `store` on `localhost:5432`.
- Database credentials are supplied by the environment and are not stored here.

## Versions

- Node.js 22.24.0
- npm 10.9.9
- Express 5.3.0
- PostgreSQL 17 scratch service

## Existing tests

```sh
cd .conversion/issue-9/oracle/worktree
npm test
```

Run this three times for the profile baseline already captured in `baseline.md`.

## Record probes

Reset and record from the repository root:

```sh
python3 .github/skills/convert/scripts/replay.py record .conversion/issue-9 --of source --cmd "node .conversion/issue-9/oracle/worktree/src/server.js" --reset "npm --prefix .conversion/issue-9/oracle/worktree run db:reset" --out oracle/recording-1
python3 .github/skills/convert/scripts/replay.py record .conversion/issue-9 --of source --cmd "node .conversion/issue-9/oracle/worktree/src/server.js" --reset "npm --prefix .conversion/issue-9/oracle/worktree run db:reset" --out oracle/recording-2
python3 .github/skills/convert/scripts/replay.py record .conversion/issue-9 --of source --cmd "node .conversion/issue-9/oracle/worktree/src/server.js" --reset "npm --prefix .conversion/issue-9/oracle/worktree run db:reset" --out oracle/recording-3
```

Compare stability:

```sh
python3 .github/skills/convert/scripts/replay.py compare .conversion/issue-9 --baseline oracle/recording-1 --candidate oracle/recording-2 --into oracle
python3 .github/skills/convert/scripts/replay.py compare .conversion/issue-9 --baseline oracle/recording-1 --candidate oracle/recording-3 --into oracle
```

## Evidence

- Probe scenario: `oracle/scenarios/category-crud.json`
- Contract: `oracle/contract.json`
- Stability recordings: `oracle/recording-1`, `recording-2`, `recording-3`
- Comparison evidence: `oracle/replay-source.json`
- Schema: `oracle/schema.md`
- Side effects: `oracle/side-effects.md`
