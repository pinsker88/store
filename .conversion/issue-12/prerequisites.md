# Prerequisites — issue-12

## Exit assessment

**Status: passed**

The source and scoped route are readable, the target is a safe prior-run scaffold, required local tools are available,
and the source baseline is clean. No credential or secret-looking variable is required with no safe fallback.

## Source

- Source root: `.`; readable and non-empty.
- Slice scope: `src/routes/stores.js`.
- Mounting context: `src/app.js` mounts the stores router at `/stores` (`src/app.js:7` imports it and `src/app.js:15`
  registers `app.use('/stores', storesRouter(db))`).
- Route evidence: `src/routes/stores.js` defines GET/POST/GET-by-id/PUT/DELETE and store-products routes.
- Schema: `src/schema.sql` contains the `stores` and `products` tables used by the route group.

## Source integrity

- Baseline: `.conversion/issue-12/source-fingerprint.json`
- Baseline write: 579 files, 4,348,188 bytes.
- Root SHA-256: `731f71de8ae103137fea5eb7c5a73ea59b6cd67239e947861579861f5cdf6d0a`
- Fresh check: clean; 0 added, 0 removed, 0 changed.

## Target

- Path: `services/target/store-java`
- Classification: `prior-run`
- Evidence: the target README says it implements only category management from an earlier bounded conversion
  (`README.md`), and git history identifies commit `b45414f` as `Convert issue-9 to Spring Boot`.
- State: existing files are present and the target is on branch `conv/issue-12`; no target files were modified during
  prerequisites. The target is safe to extend rather than cleaned or overwritten.

## Toolchain

- Node.js: present (`v22.24.0`)
- npm: present (`10.9.9`)
- package lock: `package-lock.json` (`npm`)
- Java: present (OpenJDK/Javac `21.0.13.1`)
- Gradle: system Gradle present (`9.9.4`)
- Target Gradle Wrapper: present (`gradlew`)
- PostgreSQL CLI: present (`psql 18.7`)
- Docker: present (`29.4.2`)
- No tool required by this stage is missing.

## Registries and credentials

- No `.npmrc`, `.yarnrc.yml`, Maven `settings.xml`, or private-registry configuration was found in the source scope.
- npm registry tokens named `NPM_TOKEN` and `NODE_AUTH_TOKEN` are unset, but no registry variable is referenced by the
  repository and package dependencies were not installed or resolved during this stage.
- Classification: no required registry credential.

## Runtime and services

- Express/Node source: `package.json` is npm-managed and pins Express `^5.3.0` and `pg` `^8.23.1`.
- Java profile: Java 21, Spring Boot major 3, Gradle, PostgreSQL, package root `com.example.store`.
- Compose service: `docker-compose.yml` defines PostgreSQL 17 at port 5432 (`docker-compose.yml:2-8`).
- Application database default: `postgres://store:store@localhost:5432/store` in `src/db.js:34`.
- Server port default: `3000` in `src/server.js:5`.

## Environment variables

| Name | Where | Classification | Prerequisites handling |
|---|---|---|---|
| `DATABASE_URL` | `src/db.js:34` | present; default exists | Present now; default `postgres://...` is a safe deducible fallback. Value not recorded. |
| `PORT` | `src/server.js:5` | deducible; default `3000` | Mocked/continued by default; no value read or stored. |
| `JDBC_DATABASE_URL` | target `application.yml` | mockable/deducible | Scratch/test fallback in later stages; target default is localhost/store Java database. |
| `JDBC_DATABASE_USERNAME` | target `application.yml` | mockable/deducible | Target default `store`; no secret value recorded. |
| `JDBC_DATABASE_PASSWORD` | target `application.yml` | mockable/deducible | Target default `store`; credential-like but repository-provided dev default. No value read or stored. |
| `TEST_JDBC_URL` | target README | mockable | Oracle/test fallback: scratch or Testcontainers. |
| `TEST_JDBC_USERNAME` | target README | mockable | Scratch/test fallback. |
| `TEST_JDBC_PASSWORD` | target README | mockable | Scratch/test fallback. |

No `.env` or `.env.example` file was found. Secret-looking names checked without reading values:
`AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`, `AZURE_CLIENT_SECRET`, `SMTP_PASSWORD`, and `OIDC_CLIENT_SECRET`
were unset or not referenced; `NPM_TOKEN` and `NODE_AUTH_TOKEN` were unset and not referenced.

## External hosts and mocks

- PostgreSQL is the only external service identified for this route. `docker-compose.yml` uses PostgreSQL 17.
- Oracle/prerequisites safe fallback: scratch PostgreSQL/Testcontainers, never the application database.
- No AWS, Azure, SMTP, OIDC, Redis, MongoDB, S3, queue, or outbound HTTP integration was found in the scoped stores
  route or its compose configuration.

## Warnings and blockers

- No blockers.
- Warning: the existing target is a prior-run implementation for a different issue/scope (categories), so stores
  endpoints remain to be converted and compatibility must be established against the scratch database.
