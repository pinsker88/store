import { Router } from 'express';
import { conflict } from '../errors.js';
import { findById, lookup } from '../records.js';
import { changeStock } from '../services/inventory.js';
import { charge } from '../services/loyalty.js';
import { requireBody, requireId, requireInt } from '../validation.js';

// A purchase is a single product paid on the spot at full price. See orders for the rest.
export default function purchasesRouter(db) {
  const r = Router();

  r.get('/', async (req, res) => res.json(await db.many('select * from purchases order by id')));

  r.post('/', async (req, res) => {
    const body = requireBody(req.body);
    const buyerId = requireId(body, 'buyerId');
    const productId = requireId(body, 'productId');
    const quantity = requireInt(body, 'quantity', 1);

    const purchase = await db.tx(async (tx) => {
      const buyer = await lookup(tx, 'buyers', buyerId, 'Buyer', true);
      const product = await lookup(tx, 'products', productId, 'Product', true);
      if (product.stock < quantity) throw conflict('Insufficient stock');
      const totalCents = product.priceCents * quantity;
      if (buyer.balanceCents < totalCents) throw conflict('Insufficient balance');

      await changeStock(tx, productId, -quantity, 'PURCHASE');
      await charge(tx, buyer, totalCents);
      return tx.insert('purchases', {
        buyerId,
        productId,
        storeId: product.storeId,
        quantity,
        unitPriceCents: product.priceCents,
        totalCents,
      });
    });
    res.status(201).json(purchase);
  });

  r.get('/:id', async (req, res) => res.json(await findById(db, 'purchases', req.params.id)));

  return r;
}
