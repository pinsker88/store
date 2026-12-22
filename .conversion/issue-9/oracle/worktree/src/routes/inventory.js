import { Router } from 'express';
import { transfer } from '../services/inventory.js';
import { queryInt, requireBody, requireId, requireInt } from '../validation.js';

export default function inventoryRouter(db) {
  const r = Router();

  r.get('/low-stock', async (req, res) => {
    const storeId = queryInt(req.query, 'storeId', null, 1);
    res.json(await db.many(
      `select * from products where stock <= reorder_level and ($1::bigint is null or store_id = $1)
       order by stock - reorder_level, id`,
      [storeId],
    ));
  });

  r.post('/transfers', async (req, res) => {
    const body = requireBody(req.body);
    res.status(201).json(await transfer(db, {
      productId: requireId(body, 'productId'),
      toStoreId: requireId(body, 'toStoreId'),
      quantity: requireInt(body, 'quantity', 1),
    }));
  });

  return r;
}
