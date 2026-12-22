# Prerequisites

Status: `warned`

## Source and scope

- Source: repository root (`.`), resolved and readable/non-empty.
- Bounded backend scope: `src/routes/categories.js`, category CRUD behavior.
- Selected routes: `GET /`, `POST /`, `DELETE /:id` in `src/routes/categories.js:4-16`.
- Source fingerprint: `clean`; baseline created at `source-fingerprint.json`; 579 files, 4,346,773 bytes, root SHA-256 `4fac61c5e5b8fb80eb91e811f17a88f1053b3875b71f0042d6315677efa0c77f`.

## Target state

- Target path `services/target/store-java`: `empty` / not present.
- Current branch: `conv/issue-9`; no branch switching or source/target modifications performed.
- No existing target content is available to overwrite.

## Toolchain

- Node.js: `v22.24.0` — present.
- npm: `10.9.9` — present; `package-lock.json` is lockfile v3 and public npm package resolutions are recorded (`package-lock.json:1-12`).
- Java: `21.0.13.1` — present and compatible with the Java 21 target profile.
- Docker: `29.4.2` — present.
- Docker Compose: `v5.1.3` — present.
- PostgreSQL CLI: `psql 18.7` — present.
- Gradle CLI: not found — warning; later Gradle stages require the committed Gradle Wrapper or a successful Wrapper setup.

## Registries and credentials

- npm registry: public registry host `registry.npmjs.org` in `package-lock.json:17` and onward.
- No repository `.npmrc`, `.yarnrc.yml`, Gradle project properties, or Maven settings file was found.
- No private-registry credential variable is referenced by the inspected source/config.

## Runtime and database

- npm package metadata: Express `^5.3.0`, pg `^8.23.1`, npm test script and Node start scripts (`package.json:1-16`).
- Compose service: PostgreSQL 17, database `store`, port `5432` (`docker-compose.yml:1-8`).
- Source database connection has a deducible default `postgres://store:store@localhost:5432/store` (`src/db.js:34`).
- Database tables are created by the source at startup (`src/server.js:7-9`).
- No services were started.

## Environment variable names

- `DATABASE_URL`: present in this environment; source also has a default, so state is `deducible/present` (`src/db.js:34`, `README.md:16`).
- `PORT`: missing in this environment, but the source has a safe default `3000`; state is `mockable/deducible` (`src/server.js:5`).
- No `.env.example` or secret-looking required variable without a default was found.
- No secret values were read, printed, or recorded.

## Services and external dependencies

- PostgreSQL is a local scratch/mock candidate for later oracle work; compose uses PostgreSQL 17.
- No MongoDB, Redis, queue, S3, SMTP, Azure storage, OIDC, or other external SDK/host dependency is identified for the bounded categories API.
- No external host beyond npm and the PostgreSQL connection is identified in the inspected scope/config.

## Classification

- `present`: Node/npm, Java 21, Docker/Compose, PostgreSQL CLI, package lock, Compose database.
- `deducible`: `PORT=3000`, default PostgreSQL connection string.
- `mockable`: local PostgreSQL scratch service; the app's configured `DATABASE_URL` wins if set.
- `required`: none identified with no safe fallback.
- `unknown`: Gradle wrapper availability in the target, because `services/target/store-java` is empty.

## Outcome

- `warned`: continuation is safe, but Gradle tool availability is unconfirmed and the target is empty.
- No missing credential or required secret was identified.
- No blocker prevents moving to discovery.
