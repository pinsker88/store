import { conflict, notFound } from '../errors.js';
import { lookup } from '../records.js';

// Every stock change goes through here, so a product's movements always add up to its stock.
export async function changeStock(tx, productId, change, reason) {
  if (change === 0) return;
  await tx.many('update products set stock = stock + $2 where id = $1', [productId, change]);
  await tx.insert('stock_movements', { productId, change, reason });
}

// Locks products in id order, so that concurrent requests cannot deadlock.
export function lockProducts(tx, ids) {
  return tx.many('select * from products where id = any($1::bigint[]) order by id for update', [ids]);
}

// Moves stock to the product with the same SKU in another store, listing it there if needed.
export function transfer(db, { productId, toStoreId, quantity }) {
  return db.tx(async (tx) => {
    const product = await lookup(tx, 'products', productId, 'Product');
    await lookup(tx, 'stores', toStoreId, 'Store');
    if (product.sku === null) throw conflict('Product has no SKU');
    if (product.storeId === toStoreId) throw conflict('Product is already in this store');

    await tx.many(
      `insert into products (store_id, name, price_cents, stock, sku, category_id, reorder_level)
       values ($1, $2, $3, 0, $4, $5, $6) on conflict (store_id, sku) do nothing`,
      [toStoreId, product.name, product.priceCents, product.sku, product.categoryId, product.reorderLevel],
    );
    const target = await tx.one('select id from products where store_id = $1 and sku = $2', [toStoreId, product.sku]);
    const locked = await lockProducts(tx, [productId, target?.id]);
    if (locked.length < 2) throw notFound('Product not found');
    if (locked.find((p) => p.id === productId).stock < quantity) throw conflict('Insufficient stock');

    await changeStock(tx, productId, -quantity, 'TRANSFER_OUT');
    await changeStock(tx, target.id, quantity, 'TRANSFER_IN');
    return {
      from: await lookup(tx, 'products', productId, 'Product'),
      to: await lookup(tx, 'products', target.id, 'Product'),
    };
  });
}
