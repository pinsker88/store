# Live scratch schema evidence

Introspection performed after `npm run db:reset` against the source scratch PostgreSQL database `store`.

- `categories.id`: `bigint`, `NOT NULL`, identity generated always, primary key.
- `categories.name`: `text`, `NOT NULL`, unique constraint `categories_name_key`.
- Foreign-key references: `products.category_id -> categories.id`; `promotions.category_id -> categories.id`.
- Public schema tables present: categories, stores, products, promotions and all other source tables from `src/schema.sql`.

Source SQL: `src/schema.sql`.
