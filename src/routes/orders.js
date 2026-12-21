import { Router } from 'express';
import { badRequest } from '../errors.js';
import {
  cancelOrder, completeOrder, createOrder, getOrder, payOrder, readyOrder, returnItems,
} from '../services/orders.js';
import {
  optional, queryInt, requireBody, requireId, requireInt, requireOneOf, requireString,
} from '../validation.js';

const STATUSES = ['PENDING', 'PAID', 'READY', 'COMPLETED', 'CANCELLED', 'EXPIRED', 'RETURNED'];

function requireItems(body) {
  if (!Array.isArray(body.items) || body.items.length < 1 || body.items.length > 50) {
    throw badRequest('items must be an array of 1 to 50 items');
  }
  const items = body.items.map((item) => ({
    productId: requireId(requireBody(item), 'productId'),
    quantity: requireInt(item, 'quantity', 1, 1000),
  }));
  if (new Set(items.map((i) => i.productId)).size < items.length) {
    throw badRequest('items must not repeat a product');
  }
  return items;
}

export default function ordersRouter(db) {
  const r = Router();

  r.get('/', async (req, res) => {
    const status = optional(requireOneOf, req.query, 'status', null, STATUSES);
    const buyerId = queryInt(req.query, 'buyerId', null, 1);
    const page = queryInt(req.query, 'page', 1, 1);
    const pageSize = queryInt(req.query, 'pageSize', 20, 1, 100);
    const where = 'where ($1::text is null or status = $1) and ($2::bigint is null or buyer_id = $2)';
    const { total } = await db.one(`select count(*) as total from orders ${where}`, [status, buyerId]);
    const items = await db.many(
      `select * from orders ${where} order by id desc limit $3 offset $4`,
      [status, buyerId, pageSize, (page - 1) * pageSize],
    );
    res.json({ items, page, pageSize, total });
  });

  r.post('/', async (req, res) => {
    const body = requireBody(req.body);
    res.status(201).json(await createOrder(db, {
      buyerId: requireId(body, 'buyerId'),
      storeId: requireId(body, 'storeId'),
      items: requireItems(body),
      couponCode: optional(requireString, body, 'couponCode', null)?.toUpperCase() ?? null,
      redeemPoints: optional(requireInt, body, 'redeemPoints', 0, 0),
    }));
  });

  r.get('/:id', async (req, res) => res.json(await getOrder(db, req.params.id)));
  r.post('/:id/pay', async (req, res) => res.json(await payOrder(db, req.params.id)));
  r.post('/:id/ready', async (req, res) => res.json(await readyOrder(db, req.params.id)));
  r.post('/:id/complete', async (req, res) => res.json(await completeOrder(db, req.params.id)));
  r.post('/:id/cancel', async (req, res) => res.json(await cancelOrder(db, req.params.id)));

  r.post('/:id/returns', async (req, res) => {
    const body = requireBody(req.body);
    const items = requireItems(body);
    const reason = requireOneOf(body, 'reason', ['UNWANTED', 'DAMAGED']);
    res.json(await returnItems(db, req.params.id, { items, reason }));
  });

  return r;
}
