import { createDb } from '../../../src/db.js';

const db = createDb();
await db.reset();
await db.many(
  "insert into stores (name, location) values ('Synthetic Main', 'Synthetic Town')",
);
await db.many(
  "insert into products (store_id, name, price_cents, stock, sku, reorder_level) values (1, 'Synthetic Pen', 150, 10, 'SYN-PEN', 0)",
);
await db.close();
