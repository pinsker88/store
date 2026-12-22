# Schema Evidence for issue-12

## Database and safety

- Source SQL: `src/schema.sql`
- Database used: scratch PostgreSQL database `issue12_discovery` in the already-running scratch Postgres container
- PostgreSQL: 17.12
- Safety: the source schema was loaded into an isolated scratch database; no original application/database data was read or modified.

The scratch database was created and `src/schema.sql` was applied before catalog introspection.

## `public.stores`

| Column | PostgreSQL type | Nullability | Default | Identity | Key/constraint |
|---|---|---:|---|---|---|
| `id` | bigint | NOT NULL | | generated always | primary key |
| `name` | text | NOT NULL |  |  |  |
| `location` | text | NOT NULL |  |  |  |

- Primary key: `stores_pkey (id)`
- No unique constraints beyond the primary key.
- Referenced by:
  - `products.store_id -> stores.id`
  - `purchases.store_id -> stores.id`
  - `orders.store_id -> stores.id`

## `public.products`

| Column | PostgreSQL type | Nullability | Default | Identity | Key/constraint |
|---|---|---:|---|---|---|
| `id` | bigint | NOT NULL |  | generated always | primary key |
| `store_id` | bigint | NOT NULL |  |  | foreign key to `stores(id)` |
| `name` | text | NOT NULL |  |  |  |
| `price_cents` | bigint | NOT NULL |  |  | check `price_cents >= 0` |
| `stock` | bigint | NOT NULL |  |  | check `stock >= 0` |
| `sku` | text | NULL |  |  |  |
| `category_id` | bigint | NULL |  |  | foreign key to `categories(id)` |
| `reorder_level` | bigint | NOT NULL | `0` |  |  |

- Primary key: `products_pkey (id)`
- Unique constraint: `products_store_sku_key (store_id, sku)`
- Foreign keys:
  - `products_store_id_fkey (store_id) -> stores(id)`
  - `products_category_id_fkey (category_id) -> categories(id)`
- Checks: `products_price_cents_check`, `products_stock_check`

## Delete behavior and inbound references

The store route delete is expected to encounter PostgreSQL 23503 when a store has dependent products or other rows.

Tables referencing `stores.id`:

- `products.store_id`
- `purchases.store_id`
- `orders.store_id`

The route explicitly maps SQL foreign-key violation code 23503 to 409 with `{ "error": "Store has products and cannot be deleted" }`.
