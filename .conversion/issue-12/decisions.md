# Dependency Decisions: issue-12

Decision context: node-spring stores slice, Spring Boot 3 / Java 21, strict wire semantics. Profile
precedence and the completed issue-9 category decision are the repository precedent.

Weights: compatibility 0.25, maintenance 0.15, adoption 0.10, security 0.20, licence 0.10,
footprint 0.05, convention_fit 0.10, precedent 0.05.

## be.http-framework (Express HTTP routing)

- Source: `express` 5.3.0 used by `src/routes/stores.js`, mounted at `/stores` by `src/app.js`
- Status: decided
- Decided by: precedent
- Chosen: Spring MVC (`builtin`, none)
- Why: issue-9 established Spring MVC as the repository precedent for Express route conversion.
  The existing target's `spring-boot-starter-web` already provides it, so no framework package is
  added or duplicated.
- Risk reasons: none

| Option | kind | compat | maint | adoption | security | licence | footprint | fit | precedent | total | flags |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| Spring MVC | builtin | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 1.0000 | none |

Arithmetic: `0.25*1.0 + 0.15*1.0 + 0.10*1.0 + 0.20*1.0 + 0.10*1.0 + 0.05*1.0 + 0.10*1.0 + 0.05*1.0 = 1.0000`.

Facts used: inventory route evidence and existing target reuse of
`org.springframework.boot:spring-boot-starter-web`; issue-9 chose Spring MVC for the same
node-spring category capability. Wire-preservation requirement: `/stores` CRUD plus
`GET /stores/{id}/products`, the recorded statuses, JSON bodies and 400/404/409/500 error bodies.

## be.persistence (PostgreSQL stores and products persistence)

- Source: `pg` 8.23.1 used through `src/db.js`; store and product SQL is in `src/routes/stores.js`
- Status: decided
- Decided by: precedent
- Chosen: Spring Data JPA + `JdbcClient` for raw SQL (`builtin`, none)
- Why: issue-9 established this as the repository persistence convention. The target already
  includes JPA and JDBC starters plus the PostgreSQL JDBC runtime, so stores reuse those
  dependencies. Raw SQL remains appropriate for exact store ordering, updates and product-row
  selection without schema or behavior expansion.
- Risk reasons: none

| Option | kind | compat | maint | adoption | security | licence | footprint | fit | precedent | total | flags |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| Spring Data JPA + JdbcClient | builtin | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 0.95 | 1.0 | 0.9950 | none |

Arithmetic: `0.25*1.0 + 0.15*1.0 + 0.10*1.0 + 0.20*1.0 + 0.10*1.0 + 0.05*1.0 + 0.10*0.95 + 0.05*1.0 = 0.9950`.

Facts used: the target already declares
`org.springframework.boot:spring-boot-starter-data-jpa`,
`org.springframework.boot:spring-boot-starter-jdbc`, and
`org.postgresql:postgresql:42.7.15`; issue-9 recorded PostgreSQL 42.7.15 from Maven Central
as BSD-2-Clause with no recorded advisories at that version. Fresh live Maven Central probing
returned HTTP 429, so no new registry fact or package pin is asserted here.

Schema-preservation requirement: `stores.id` is `bigint` identity generated always and primary
key; `name` and `location` are not nullable. Preserve ordered lists, exact insert/update
returning behavior, `23503` delete conflicts, and `GET /stores/{id}/products` ordered by id.

## be.validation (stores request validation)

- Source: `src/validation.js` used for store POST/PUT `requireBody` and `requireString`
- Status: decided
- Decided by: precedent
- Chosen: Bean Validation (`spring-boot-starter-validation`, reused from target; managed by Spring Boot 3.5.16)
- Why: issue-9 selected Bean Validation for the same shared Node validation construct. The
  target already includes `spring-boot-starter-validation`, so no duplicate dependency is needed.
- Risk reasons: none

| Option | kind | compat | maint | adoption | security | licence | footprint | fit | precedent | total | flags |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---|---|
| Bean Validation (starter) | builtin | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 0.95 | 1.0 | 0.9950 | none |
| Hand-written controller validation | custom | 1.0 | 0.6 | 0.5 | 0.9 | 1.0 | 0.5 | 0.4 | 0.5 | 0.7850 | none |

Top-two arithmetic:

- Bean Validation: `0.25*1.0 + 0.15*1.0 + 0.10*1.0 + 0.20*1.0 + 0.10*1.0 + 0.05*1.0 + 0.10*0.95 + 0.05*1.0 = 0.9950`
- Hand-written validation: `0.25*1.0 + 0.15*0.6 + 0.10*0.5 + 0.20*0.9 + 0.10*1.0 + 0.05*0.5 + 0.10*0.4 + 0.05*0.5 = 0.7850`

Margin: `0.9950 - 0.7850 = 0.2100`, not close.

Facts used: existing target Spring Boot 3.5.16 build plus issue-9's Bean Validation precedent.
Wire-preservation requirement: reject null/non-object bodies and trimmed/empty/NUL-containing
`name` or `location` with the exact existing 400 JSON; ignore extra POST/PUT fields.

## be.config (database and server environment)

- Source: `src/db.js` reads `DATABASE_URL` with a local fallback; shared server context reads `PORT`
- Status: decided
- Decided by: profile
- Chosen: `@Value` / `@ConfigurationProperties` with the same env vars (`builtin`, none)
- Why: the profile's database convention and existing target configuration require
  `DATABASE_URL` for PostgreSQL connectivity. The environment names and defaults remain the
  source compatibility contract; no package is needed.
- Risk reasons: none

| Option | kind | compat | maint | adoption | security | licence | footprint | fit | precedent | total | flags |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| @Value / ConfigurationProperties | builtin | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 1.0000 | none |

Arithmetic: `0.25*1.0 + 0.15*1.0 + 0.10*1.0 + 0.20*1.0 + 0.10*1.0 + 0.05*1.0 + 0.10*1.0 + 0.05*1.0 = 1.0000`.

Facts used: inventory evidence and the profile. `DATABASE_URL` fallback is
`postgres://store:store@localhost:5432/store`; shared `PORT` fallback is `3000`. Secrets remain
environment-supplied and are not recorded as values.

## Pinned packages

No new packages are pinned. The stores slice uses dependencies already present in
`services/target/store-java/build.gradle.kts`:

- reused: `org.springframework.boot:spring-boot-starter-web` (Spring MVC)
- reused: `org.springframework.boot:spring-boot-starter-validation`
- reused: `org.springframework.boot:spring-boot-starter-data-jpa`
- reused: `org.springframework.boot:spring-boot-starter-jdbc`
- reused: `org.postgresql:postgresql:42.7.15`

No team replacement was configured. The profile allows no denied package; none of these is denied.

## Open risk

Fresh registry validation of the reused coordinates was blocked by HTTP 429 on Maven Central
during decide. The exact target build and issue-9 precedent provide reuse evidence, but current
registry/advisory confirmation is incomplete. This is recorded in `gates/decisions.md` as a local
default: retain the existing target dependencies and add no new package.

## Accepted differences

The expanded HTTP probe found these server-policy differences outside the stores route's application logic. Each
remains `needs_human`; no parity or harmlessness is claimed:

- `probe/query brackets`: needs_human, unit `store-global`; Tomcat rejects raw bracket query syntax while Express returns the stores list.
- `probe/query braces`: needs_human, unit `store-global`; Tomcat rejects raw brace query syntax while Express returns the stores list.
- `probe/query pipe`: needs_human, unit `store-global`; Tomcat rejects a raw pipe in the query while Express returns the stores list.
- `probe/query angle`: needs_human, unit `store-global`; Tomcat rejects raw angle/quote query characters while Express returns the stores list.
- `probe/query utf8`: needs_human, unit `store-global`; Tomcat rejects raw UTF-8 query bytes accepted by Express.
- `probe/query 10KB`: needs_human, unit `store-global`; Tomcat rejects the large query accepted by Express.
- `probe/cookie 10KB`: needs_human, unit `store-global`; Tomcat rejects the 10KB cookie accepted by Express.
- `probe/cookie 15KB`: needs_human, unit `store-global`; Tomcat rejects the 15KB cookie accepted by Express.
- `probe/150 headers`: needs_human, unit `store-global`; Tomcat rejects the request header count accepted by Express.
- `probe/host with underscore`: needs_human, unit `store-global`; Tomcat rejects the Host value accepted by Express.
- `probe/accept text/html`: needs_human, unit `store-global`; Spring returns 406 while Express returns JSON 200.
- `probe/accept application/xml`: needs_human, unit `store-global`; Spring returns 406 while Express returns JSON 200.
- `probe/accept foo`: needs_human, unit `store-global`; Spring returns 500 while Express returns JSON 200.
- `probe/cors preflight`: needs_human, unit `store-global`; Spring returns 403 while Express returns its OPTIONS response.
- `probe/upper case path`: needs_human, unit `store-global`; Spring does not match the uppercase route that Express matches.
- `probe/path /error`: needs_human, unit `store-global`; Spring's reserved `/error` behavior returns 500 while Express returns 404.
