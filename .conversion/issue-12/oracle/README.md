# Store oracle

## Working copy

- Scratch worktree: `/tmp/store-oracle-issue-12`
- Working-copy HEAD: detached at the source fingerprint commit
- Original repository source, test files, package files, target code, and `.github` were not modified.
- PostgreSQL source scratch database: `store` on `localhost:5432`.
- Target database `store_java` was not accessed.
- Credentials and database URLs are supplied by environment variables and are not stored here.

## Versions

- Node.js: 22.24.0
- npm: 10.9.9
- Express: 5.3.0
- PostgreSQL: 17.12

## Existing tests

```sh
cd /tmp/store-oracle-issue-12
npm test
```

The suite was run 3 times in the source worktree.

## Record probes

Reset and record from the working-copy root:

```sh
python3 /home/runner/work/store/store/.github/skills/convert/scripts/replay.py record .conversion/issue-12 --of source --cmd "npm start" --reset "node .conversion/issue-12/oracle/reset.js" --out oracle/baseline
python3 /home/runner/work/store/store/.github/skills/convert/scripts/replay.py record .conversion/issue-12 --of source --cmd "npm start" --reset "node .conversion/issue-12/oracle/reset.js" --out oracle/rerun-1
python3 /home/runner/work/store/store/.github/skills/convert/scripts/replay.py record .conversion/issue-12 --of source --cmd "npm start" --reset "node .conversion/issue-12/oracle/reset.js" --out oracle/rerun-2
```

Compare stability:

```sh
python3 /home/runner/work/store/store/.github/skills/convert/scripts/replay.py compare .conversion/issue-12 --candidate oracle/rerun-1 --baseline oracle/baseline --into oracle
python3 /home/runner/work/store/store/.github/skills/convert/scripts/replay.py compare .conversion/issue-12 --candidate oracle/rerun-2 --baseline oracle/baseline --into oracle
```

## Evidence

- Probe scenario: `oracle/scenarios/stores.json`
- Contract: `oracle/contract.json`
- Stability recordings: `oracle/recording-1.json`, `oracle/recording-2.json`
- Contract pair diff: `oracle/contract-diff.json`
- Replay evidence: `oracle/replay-source.json`
- Schema: `oracle/schema.md`
- Side effects: `oracle/side-effects.md`
