# Dependency Decisions: issue-9

Decision context: node-spring category slice, Spring Boot 3 / Java 21, strict wire semantics. Registry facts were checked live on 2026-12-22. Profile precedent file was absent, so no recorded precedent affected the choices.

Weights: compatibility 0.25, maintenance 0.15, adoption 0.10, security 0.20, licence 0.10, footprint 0.05, convention_fit 0.10, precedent 0.05.

## be.http-framework (Express HTTP routing)

- Source: `express` 5.3.0 used by `src/routes/categories.js`, `src/app.js`
- Status: decided
- Decided by: score
- Chosen: Spring MVC (`builtin`, none)
- Why: Spring MVC is the catalog's native Spring Boot 3 mapping for Express routing. `Spring MVC` preserves the mounted `/categories` paths and HTTP methods/status bodies while avoiding an extra framework package.
- Risk reasons: none

| Option | kind | compat | maint | adoption | security | licence | footprint | fit | precedent | total | flags |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| Spring MVC | builtin | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 0.5 | 0.9750 | none |

Arithmetic: `0.25*1.0 + 0.15*1.0 + 0.10*1.0 + 0.20*1.0 + 0.10*1.0 + 0.05*1.0 + 0.10*1.0 + 0.05*0.5 = 0.9750`.

Facts used: source Express 5.3.0 MIT; npm registry check confirmed Express 5.3.0. OSV returned no advisories for the source version.

Wire-preservation requirement: expose `GET /categories`, `POST /categories`, and `DELETE /categories/{id}` with the recorded JSON and error status bodies.

## be.persistence (PostgreSQL categories persistence)

- Source: `pg` 8.23.1 used by `src/db.js`, shared category SQL through `src/records.js`
- Status: decided
- Decided by: score
- Chosen: Spring Data JPA + `JdbcClient` for raw SQL (`builtin`, none)
- Why: this is the profile's configured persistence convention and fits the existing category SQL/schema. Spring Data JPA is used for mapped category access; `JdbcClient` is retained for SQL that does not fit JPA cleanly.
- Risk reasons: none

| Option | kind | compat | maint | adoption | security | licence | footprint | fit | precedent | total | flags |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| Spring Data JPA + JdbcClient | builtin | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 0.95 | 0.5 | 0.9700 | none |

Arithmetic: `0.25*1.0 + 0.15*1.0 + 0.10*1.0 + 0.20*1.0 + 0.10*1.0 + 0.05*1.0 + 0.10*0.95 + 0.05*0.5 = 0.9700`.

Only one persistence option is listed in the capability catalog; no second catalog option is scored. The PostgreSQL JDBC runtime dependency is pinned separately below.

Facts used: Maven Central metadata verified on 2026-12-22 lists `org.postgresql:postgresql:42.7.15` as latest and confirms the artifact exists; the 42.7.15 POM declares BSD-2-Clause. OSV for `org.postgresql:postgresql` reports 2 advisories at 42.7.7 (GHSA-98qh-xjc8-98pq, GHSA-j92g-9f8w-j867), and 0 at both 42.7.12 and 42.7.15. Choose 42.7.15 as the verified latest with no reported advisories. Maven Central confirmed `org.springframework.boot:spring-boot-starter-data-jpa:3.5.3`. Source `pg` 8.23.1 and Express 5.3.0 npm facts: MIT, and OSV returned no advisories for those source versions.

Schema-preservation requirement: `categories.id` is `bigint` identity generated always/primary key and `categories.name` is non-null text with `categories_name_key`; preserve duplicate and foreign-key/delete 409 behavior.

## be.validation (category request validation)

- Source: `src/validation.js` shared `requireBody` and `requireString`; category POST is `{ name: string }`
- Status: decided
- Decided by: score
- Chosen: Bean Validation (`spring-boot-starter-validation`, `builtin`, managed by Spring Boot 3.5.3 BOM)
- Why: Bean Validation is the catalog-native 0.95 convention fit and is closer to Spring MVC than hand-written controller checks.
- Risk reasons: none

| Option | kind | compat | maint | adoption | security | licence | footprint | fit | precedent | total | flags |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| Bean Validation (starter) | builtin | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 0.95 | 0.5 | 0.9700 | none |
| Hand-written controller validation | custom | 1.0 | 0.6 | 0.5 | 0.9 | 1.0 | 0.5 | 0.4 | 0.5 | 0.7600 | incomplete data: footprint |

Top two arithmetic:

- Bean Validation: `0.25*1.0 + 0.15*1.0 + 0.10*1.0 + 0.20*1.0 + 0.10*1.0 + 0.05*1.0 + 0.10*0.95 + 0.05*0.5 = 0.9700`
- Hand-written validation: `0.25*1.0 + 0.15*0.6 + 0.10*0.5 + 0.20*0.9 + 0.10*1.0 + 0.05*0.5 + 0.10*0.4 + 0.05*0.5 = 0.7600`

Margin: `0.9700 - 0.7600 = 0.2100`, not close. Hand-written footprint was absent from the catalog and is recorded as incomplete data but was not chosen.

Facts used: Maven Central confirmed `org.springframework.boot:spring-boot-starter-validation:3.5.3` for Spring Boot 3.5.3.

Wire-preservation requirement: reject null/non-object bodies and trimmed/empty/NUL-containing names with the exact existing 400 JSON; ignore extra POST fields; malformed JSON 400 `Malformed JSON`.

## be.config (database and server environment)

- Source: `src/db.js` uses `DATABASE_URL` with a local default; `src/server.js` uses `PORT` in shared server context
- Status: decided
- Decided by: profile
- Chosen: `@Value` / `@ConfigurationProperties` with the same env vars (`builtin`, none)
- Why: this capability is needed for category persistence because `DATABASE_URL` supplies PostgreSQL connectivity. Preserve environment names and defaults for shared target startup.
- Risk reasons: none

| Option | kind | compat | maint | adoption | security | licence | footprint | fit | precedent | total | flags |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| @Value / ConfigurationProperties | builtin | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 1.0 | 0.5 | 0.9750 | none |

Arithmetic: `0.25*1.0 + 0.15*1.0 + 0.10*1.0 + 0.20*1.0 + 0.10*1.0 + 0.05*1.0 + 0.10*1.0 + 0.05*0.5 = 0.9750`.

Facts used: inventory evidence only. `DATABASE_URL` default is `postgres://store:store@localhost:5432/store`; shared `PORT` default is `3000`. No secret values are needed in the target decision record.

## Pinned packages

- `org.springframework.boot:spring-boot-starter-validation:3.5.3` — Maven Central, managed Spring Boot 3.5.3 starter
- `org.springframework.boot:spring-boot-starter-data-jpa:3.5.3` — Maven Central, managed Spring Boot 3.5.3 starter
- `org.postgresql:postgresql:42.7.15` — Maven Central, runtime PostgreSQL JDBC coordinate; Java 21 / Spring Boot 3 target

No team replacement was configured. The PostgreSQL JDBC licence is verified from its 42.7.15 POM as BSD-2-Clause. Profile policy has no denied or allow-only packages.

## Accepted differences

These are not accepted as behavior parity; each is explicitly routed as `needs_human` because the expanded differential
probe exposed server-level behavior beyond the frozen category contract. Changes to HTTP parsing, header limits, CORS,
or request-size/encoding policy need a deliberate compatibility and deployment decision.

- `probe/query brackets`: needs_human, unit `categories.global`; source returns the category list while Tomcat rejects the raw query.
- `probe/query braces`: needs_human, unit `categories.global`; source returns the category list while Tomcat rejects the raw query.
- `probe/query pipe`: needs_human, unit `categories.global`; source returns the category list while Tomcat rejects the raw query.
- `probe/query angle`: needs_human, unit `categories.global`; source returns the category list while Tomcat rejects the raw query.
- `probe/query utf8`: needs_human, unit `categories.global`; source accepts the raw UTF-8 query while Tomcat rejects it.
- `probe/query 10KB`: needs_human, unit `categories.global`; source accepts the large query while Tomcat rejects it.
- `probe/cookie 10KB`: needs_human, unit `categories.global`; source accepts the cookie header while Tomcat rejects it.
- `probe/cookie 15KB`: needs_human, unit `categories.global`; source accepts the cookie header while Tomcat rejects it.
- `probe/150 headers`: needs_human, unit `categories.global`; source accepts the request while Tomcat rejects the header set.
- `probe/host with underscore`: needs_human, unit `categories.global`; source accepts the Host value while Tomcat rejects it.
- `probe/accept text/html`: needs_human, unit `categories.global`; source returns JSON 200 while Spring returns 406.
- `probe/accept application/xml`: needs_human, unit `categories.global`; source returns JSON 200 while Spring returns 406.
- `probe/accept foo`: needs_human, unit `categories.global`; source returns JSON 200 while Spring returns 500.
- `probe/cors preflight`: needs_human, unit `categories.global`; source returns the Express OPTIONS response while Spring returns 403.
- `probe/upper case path`: needs_human, unit `categories.global`; Express matches the route case-insensitively while Spring does not.
- `probe/path /error`: needs_human, unit `categories.global`; the source catch-all returns 404 while Spring's reserved error path returns 500.
- `categories.controller`: needs_human for valid Brotli (`Content-Encoding: br`) JSON bodies; source body-parser inflates them, while the target has no Brotli decoder in its approved dependency set and returns 415. This was not included in the expanded probe.
- `categories.controller`: needs_human for compressed request bodies over the 1 MiB wire-read cap that inflate to at most 100 KiB; the target bounds transport input while the source limits decoded JSON size. This boundary was not probed.
