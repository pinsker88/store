import { Router } from 'express';
import { findById, lookup, remove } from '../records.js';
import { changeStock } from '../services/inventory.js';
import { optional, requireBody, requireId, requireInt, requireString } from '../validation.js';

const fields = (body) => {
  requireBody(body);
  return {
    name: requireString(body, 'name'),
    priceCents: requireInt(body, 'priceCents', 0),
    stock: requireInt(body, 'stock', 0),
    sku: optional(requireString, body, 'sku', null),
    categoryId: optional(requireId, body, 'categoryId', null),
    reorderLevel: optional(requireInt, body, 'reorderLevel', 0, 0),
  };
};

export default function productsRouter(db) {
  const r = Router();

  r.get('/', async (req, res) => res.json(await db.many('select * from products order by id')));

  r.post('/', async (req, res) => {
    const { stock, ...data } = fields(req.body);
    const storeId = requireId(req.body, 'storeId');
    const product = await db.tx(async (tx) => {
      await lookup(tx, 'stores', storeId, 'Store');
      if (data.categoryId !== null) await lookup(tx, 'categories', data.categoryId, 'Category');
      const { id } = await tx.insert('products', { storeId, ...data, stock: 0 });
      await changeStock(tx, id, stock, 'INITIAL');
      return lookup(tx, 'products', id, 'Product');
    });
    res.status(201).json(product);
  });

  r.get('/:id', async (req, res) => res.json(await findById(db, 'products', req.params.id)));

  r.put('/:id', async (req, res) => {
    const { id } = await findById(db, 'products', req.params.id);
    const product = await db.tx(async (tx) => {
      const old = await lookup(tx, 'products', id, 'Product', true);
      const { stock, ...data } = fields(req.body); // storeId is not editable
      if (data.categoryId !== null) await lookup(tx, 'categories', data.categoryId, 'Category');
      await tx.update('products', id, data);
      await changeStock(tx, id, stock - old.stock, 'ADJUSTMENT');
      return lookup(tx, 'products', id, 'Product');
    });
    res.json(product);
  });

  r.delete('/:id', async (req, res) => {
    await remove(db, 'products', req.params.id, 'Product has purchases and cannot be deleted');
    res.status(204).end();
  });

  r.get('/:id/movements', async (req, res) => {
    const { id } = await findById(db, 'products', req.params.id);
    res.json(await db.many('select * from stock_movements where product_id = $1 order by id', [id]));
  });

  return r;
}
