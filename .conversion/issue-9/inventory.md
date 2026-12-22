# Discovery Inventory: issue-9

## Scope

- Conversion target: `services/target/store-java`
- Source kind: `node-spring`
- Selected unit: `src/routes/categories.js`
- Mount: `app.use('/categories', categoriesRouter(db))` in `src/app.js:26`
- Default scope follows only imports and required app/schema context; all other route resources remain context.

## Stack summary

- Node.js 22.24.0; npm 10.9.9
- ES modules (`"type": "module"` in `package.json:6`)
- Express 5.3.0 and PostgreSQL `pg` 8.23.1 (`package.json:14-18`)
- Capability keys: `express` -> `be.http-framework`; `pg` -> `be.persistence`
- Server entry creates the database, creates tables, starts listening on `PORT || 3000`, and runs an order expiration timer (`src/server.js:5-8`)
- Test runner: Node `node:test`; 3 `*.test.js` files and 31 test declarations (`test/store.test.js`, `test/pricing.test.js`, `test/api.test.js`)

## Mounted category routes

| Method | Full path | Parameters/body | Success | Evidence |
|---|---|---|---|---|
| GET | `/categories` | none | 200 JSON `Category[]`, ordered by `id` | `src/routes/categories.js:8`; mount `src/app.js:26` |
| POST | `/categories` | JSON body `{name:string}` | 201 JSON `Category` | `src/routes/categories.js:10-13` |
| DELETE | `/categories/:id` | `id` path string | 204 empty | `src/routes/categories.js:15-17` |

Shapes:
- `Category`: `{ "id": number, "name": string }`. The database pool parses `INT8` as JavaScript numbers; row keys are converted from snake_case to camelCase (`src/db.js:3-12,16-18`).
- POST input only reads `name`; extra fields are ignored by `db.insert` because only `{ name }` is passed (`src/routes/categories.js:11-12`).
- No query parameters or required headers are read for category routes.

## Validation and error behavior

- Global JSON parsing is `express.json()` (`src/app.js:24`).
- `requireBody` accepts only non-null, non-array objects; otherwise 400 `{ "error": "Request body must be a JSON object" }` (`src/validation.js:7-12`).
- `requireString` accepts only trimmed-nonempty, NUL-free strings; otherwise 400 `{ "error": "name must be a non-empty string" }` (`src/validation.js:14-21`).
- Malformed JSON: 400 `{ "error": "Malformed JSON" }`; other 4xx: 400 `{ "error": "Invalid request" }` (`src/app.js:33-38`).
- Unknown category ids and IDs not matching `^\d{1,15}$`: 404 `{ "error": "Not found" }` (`src/records.js:3-7`, `src/records.js:11-14`).
- Unknown route: 404 `{ "error": "Route not found" }` (`src/app.js:31`).
- Duplicate `categories_name_key`: 409 `{ "error": "Category already exists" }` (`src/app.js:15-18`, `src/app.js:39-42`).
- Foreign-key/delete conflict (`23503`): 409 `{ "error": "Category is in use and cannot be deleted" }` (`src/records.js:17-23`; `src/routes/categories.js:16`).
- Other server failures: 500 `{ "error": "Internal server error" }` (`src/app.js:43-44`).

## SQL and schema facts

- GET: `select * from categories order by id` (`src/routes/categories.js:8`).
- POST: generic insert `insert into categories (name) values ($1) returning *` (`src/db.js:19-24`; route passes `{ name }`).
- DELETE: resolves id, then `delete from categories where id = $1` (`src/records.js:10-12`, `src/records.js:17-21`).
- `categories.id`: `bigint`, identity generated always, primary key (`src/schema.sql:10-14`).
- `categories.name`: `text`, not null, unique constraint `categories_name_key` (`src/schema.sql:10-14`).
- Foreign-key references: `products.category_id -> categories.id` and `promotions.category_id -> categories.id` (`src/schema.sql:22-24`, `src/schema.sql:61-66`).
- Database default: `DATABASE_URL || postgres://store:store@localhost:5432/store` (`src/db.js:29-33`).
- The SQL file is the schema source. A live scratch PostgreSQL introspection was not run because discovery is read-only and the task disallows starting services. Exact live defaults/identity metadata should therefore be confirmed later against the same schema.

## Middleware and app context

- Global: `express.json()` before route mounts (`src/app.js:23-24`).
- Category mount prefix: `/categories` (`src/app.js:26`).
- Mount-level route matching is provided by Express `Router`.
- No category auth or guard; no route-level middleware.
- Order: JSON parser, category router, not-found handler, global error handler (`src/app.js:23-44`).

## Tests where evident

- Category create duplicate 409: `test/store.test.js:223-224`.
- Category delete blocked with in-use foreign key 409: `test/store.test.js:237`.
- `test/helpers.js` provides a per-test schema/reset and HTTP `call` helper.
- No dedicated category-only list/create/delete status-shape test was found beyond the category usages above.

## Import/dependency graph

- In-scope: `src/routes/categories.js`
- Direct imports: `src/records.js`, `src/validation.js`, external `express`
- Transitive: `src/records.js -> src/errors.js`; `src/validation.js -> src/errors.js`
- Runtime DB context: `src/db.js -> src/schema.sql`, external `pg`
- Composition context: `src/app.js -> src/routes/categories.js` and every other route; `src/server.js -> src/app.js`, `src/db.js`
- Category route receives the `db` object supplied by `createApp`; it does not directly import `db.js`.

## External-unit/context routes

All are server-side and out of scope:
- `/stores` — `src/routes/stores.js`
- `/products` — `src/routes/products.js`
- `/inventory` — `src/routes/inventory.js`
- `/buyers` — `src/routes/buyers.js`
- `/purchases` — `src/routes/purchases.js`
- `/promotions` — `src/routes/promotions.js`
- `/coupons` — `src/routes/coupons.js`
- `/orders` — `src/routes/orders.js`
- `/tickets` — `src/routes/tickets.js`
- `/reports` — `src/routes/reports.js`

Shared external-unit candidates: `src/db.js`, `src/records.js`, `src/validation.js`, `src/errors.js`, `src/schema.sql`, `src/app.js`, `src/server.js`. Default if used by decide/plan: stub behavior from signatures unless evidence requires a direct implementation dependency.

## Risk flags and unanswered items

- Default convention: PostgreSQL/JDBC and Spring Data mapping will preserve SQL and status behavior; no target code exists yet.
- No live DB schema introspection or live HTTP replay in discovery; conventional defaults are used only where already evidenced.
- Unanswered: exact PostgreSQL catalog metadata beyond `src/schema.sql`; unresolved and not plan-changing because SQL facts are explicit.
- Unanswered: category-specific test coverage for GET, POST success body, DELETE success, and malformed IDs; not blocking discovery because behavior is direct from handlers and shared tests establish conventions.
- No missing secret values observed. `DATABASE_URL` has a literal local default and is recorded by name only as required.

## Counts

- In-scope category unit: 1
- Transitive/scoped support files: 7 (`records`, `validation`, `db`, `app`, `errors`, `server`, `schema`)
- External backend route files: 10
- Test files: 3 `*.test.js` plus 1 helper
- Test declarations: 31
- Package dependencies: 2 runtime (`express`, `pg`)

## Source fingerprint

- Baseline: clean at `2026-12-22T13:57:55.707Z`
- Baseline: 579 files, 4,344,677 bytes, root SHA-256 `4fac61c5e5b8fb80eb91e811f17a88f1053b3875b71f0042d6315677efa0c77f`
- Post-discovery check: clean; 0 added, 0 removed, 0 changed
