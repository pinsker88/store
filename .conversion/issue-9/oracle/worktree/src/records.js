import { conflict, notFound } from './errors.js';

// Parses a :id path parameter; anything that cannot be a record's id is a 404.
export function parseId(rawId) {
  if (!/^\d{1,15}$/.test(rawId)) throw notFound();
  return Number(rawId);
}

export async function findById(db, table, rawId, columns = '*') {
  const row = await db.one(`select ${columns} from ${table} where id = $1`, [parseId(rawId)]);
  if (!row) throw notFound();
  return row;
}

// Loads a record that a request refers to, e.g. lookup(db, 'stores', 1, 'Store').
// With lock, other transactions cannot change it until this one ends. To avoid deadlocks,
// always lock in this order: order, buyer, products by id, coupon.
export async function lookup(db, table, id, label, lock = false) {
  const row = await db.one(`select * from ${table} where id = $1 ${lock ? 'for update' : ''}`, [id]);
  if (!row) throw notFound(`${label} not found`);
  return row;
}

export async function remove(db, table, rawId, inUseMessage) {
  const { id } = await findById(db, table, rawId, 'id');
  try {
    await db.many(`delete from ${table} where id = $1`, [id]);
  } catch (err) {
    if (err.code === '23503') throw conflict(inUseMessage); // foreign key violation
    throw err;
  }
}
