# Discovery Inventory: issue-12

## Scope

- Conversion target: `services/target/store-java`
- Source kind: `node-spring`
- Selected unit: `src/routes/stores.js`
- Mount: `app.use('/stores', storesRouter(db))` at `src/app.js:25`
- Default scope follows imports and required app/schema context; all other route resources remain same-side context.

## Stack summary

- Node.js 22.24.0; npm 10.9.9
- ES modules (`"type": "module"` in `package.json:6`)
- Express 5.3.0 and PostgreSQL `pg` 8.23.1 (`package.json:11-12`, `package-lock.json`)
- Capability keys: `express` -> `be.http-framework`; `pg` -> `be.persistence`
- Server entry creates the database schema, starts on `PORT || 3000`, and runs a background order-expiration timer (`src/server.js:5-8`)
- Test runner: Node `node:test`; 3 `*.test.js` files, 31 test declarations, plus `test/helpers.js`

## Mounted store routes

| Method | Full path | Parameters/body | Success | Evidence |
|---|---|---|---|---|
| GET | `/stores` | none | 200 JSON `Store[]`, ordered by `id` | `src/routes/stores.js:13`; mount `src/app.js:25` |
| POST | `/stores` | JSON `{name:string, location:string}` | 201 JSON `Store` | `src/routes/stores.js:15` |
| GET | `/stores/:id` | `id` path string | 200 JSON `Store` | `src/routes/stores.js:17` |
| PUT | `/stores/:id` | `id` path string; JSON `{name:string, location:string}` | 200 JSON `Store` | `src/routes/stores.js:19-22` |
| DELETE | `/stores/:id` | `id` path string | 204 empty | `src/routes/stores.js:24-27` |
| GET | `/stores/:id/products` | `id` path string | 200 JSON `Product[]`, ordered by `id` | `src/routes/stores.js:29-32` |

Shapes:
- `Store`: `{ "id": number, "name": string, "location": string }`.
- `Product` is the full selected row, converted by the database wrapper from snake_case to camelCase: `{ "id": number, "storeId": number, "name": string, "priceCents": number, "stock": number, "sku": string|null, "categoryId": number|null, "reorderLevel": number }` (`src/db.js:7-13`, `src/schema.sql:16-26`).
- Extra POST/PUT fields are ignored because the route passes only `name` and `location` (`src/routes/stores.js:7-10`, `src/routes/stores.js:15`, `src/routes/stores.js:20-21`).
- The database wrapper parses PostgreSQL `INT8` values as JavaScript numbers and camel-cases row keys (`src/db.js:3-13`).

## Validation and error behavior

- Global JSON parsing is `express.json()` before route mounts (`src/app.js:24-25`).
- `requireBody` accepts only non-null, non-array objects; otherwise 400 `{ "error": "Request body must be a JSON object" }` (`src/validation.js:6-11`).
- `requireString` accepts only a string whose `trim()` is nonempty and that contains no NUL; otherwise 400 `{ "error": "name must be a non-empty string" }` or the same shape with `location` (`src/validation.js:13-20`).
- Malformed JSON: 400 `{ "error": "Malformed JSON" }`; other 4xx: 400 `{ "error": "Invalid request" }` (`src/app.js:42-46`).
- Unknown store ids and IDs not matching `^\d{1,15}$`: 404 `{ "error": "Not found" }` (`src/records.js:4-7`, `src/records.js:9-13`).
- Unknown route: 404 `{ "error": "Route not found" }` (`src/app.js:36`).
- Store delete blocked by a foreign-key violation (`23503`) or known in-use store: 409 `{ "error": "Store has products and cannot be deleted" }` (`src/records.js:24-30`, `src/routes/stores.js:24-27`).
- Other server failures: 500 `{ "error": "Internal server error" }` (`src/app.js:51-52`).

## Middleware and app context

- Global: `express.json()`; stores mount; not-found handler; global error handler (`src/app.js:24-25`, `src/app.js:36`, `src/app.js:38-52`).
- Mount prefix: `/stores` (`src/app.js:25`).
- No auth, headers, cookies, CORS, or route-level middleware are read or set.
- Middleware order: JSON parser, stores/router and other mounts, not-found handler, global error handler.

## SQL and schema facts

- GET stores: `select * from stores order by id` (`src/routes/stores.js:13`).
- POST store: generic insert into `stores(name, location)` returning `*` (`src/routes/stores.js:15`; `src/db.js:18-24`).
- GET/PUT store: find/update by bigint id with $1/$2/$3 placeholders (`src/routes/stores.js:17-22`; `src/records.js:9-13`; `src/db.js:25-28`).
- DELETE: find id, then `delete from stores where id = $1`; foreign-key violations become conflict 409 (`src/routes/stores.js:24-27`; `src/records.js:24-30`).
- Store products: `select * from products where store_id = $1 order by id` (`src/routes/stores.js:29-32`).
- `stores.id`: bigint, identity generated always, primary key (`src/schema.sql:4-8`).
- `stores.name` and `stores.location`: text, not null (`src/schema.sql:4-8`).
- `products.store_id -> stores.id` is not null and references stores; deleting a store is blocked by products and also by purchases/orders in the full schema (`src/schema.sql:16-26`, `src/schema.sql:47-55`, `src/schema.sql:79-100`).
- Database default: `DATABASE_URL || postgres://store:store@localhost:5432/store` (`src/db.js:34`).
- No route reads environment variables directly; DB and server composition context supplies `DATABASE_URL` and `PORT`.

## Import/dependency graph

- In-scope: `src/routes/stores.js`
- Direct imports: `src/records.js`, `src/validation.js`, external `express`
- Transitive: `src/records.js -> src/errors.js`; `src/validation.js -> src/errors.js`
- Runtime DB context: `src/db.js -> src/schema.sql`, external `pg`
- Composition context: `src/app.js -> src/routes/stores.js` and every other route; `src/server.js -> src/app.js`, `src/db.js`
- Stores route receives `db` from `createApp`; it does not directly import `db.js`.

## External-unit/context routes

All are server-side and outside the selected scope:
- `/categories`, `/products`, `/inventory`, `/buyers`, `/purchases`, `/promotions`, `/coupons`, `/orders`, `/tickets`, `/reports`

Shared context candidates: `src/db.js`, `src/records.js`, `src/validation.js`, `src/errors.js`, `src/schema.sql`, `src/app.js`, `src/server.js`.
Default for planning: signatures and direct SQL behavior are context, not converted units.

## Risk flags and open questions

- Existing target is a prior category-only scaffold and remains safe to extend; stores endpoints are not implemented in the target.
- Conventional local default: map raw SQL with `JdbcClient`/Spring Data as the mapping rules require, while retaining exact SQL order and 23503 handling.
- Live scratch schema was introspected in PostgreSQL 17.12; no original application database was used. Evidence is in `oracle/schema.md`.
- No store-specific isolated test file was found; stores CRUD is covered by `test/api.test.js:1-12` and its HTTP helper.
- No missing credentials or secret values are required for discovery. `DATABASE_URL` has a literal local fallback; only the name is recorded.
- No client/static/out-of-side files are present in scope.

## Counts

- In-scope controller unit: 1
- Context/support entries: 8 (`records`, `validation`, `db`, `app`, `errors`, `server`, `stores` entity, `products` entity)
- External backend route groups: 10
- Test files: 3 `*.test.js` plus 1 helper
- Test declarations: 31
- Package dependencies: 2 runtime (`express`, `pg`)

## Package capability mapping

- `express` -> `be.http-framework` (framework package; capability catalog ignores it for decide package selection)
- `pg` -> `be.persistence`

## Source fingerprint

- Baseline: `.conversion/issue-12/source-fingerprint.json`
- Status from prerequisites: clean; 579 files, 4,348,188 bytes, root SHA-256 `731f71de...`
