import { Router } from 'express';
import { optional, requireBody, requireDate, requireInt, requireString } from '../validation.js';

export default function couponsRouter(db) {
  const r = Router();

  r.get('/', async (req, res) => res.json(await db.many('select * from coupons order by code')));

  r.post('/', async (req, res) => {
    const body = requireBody(req.body);
    res.status(201).json(await db.insert('coupons', {
      code: requireString(body, 'code').toUpperCase(),
      amountCents: requireInt(body, 'amountCents', 1),
      minSpendCents: optional(requireInt, body, 'minSpendCents', 0, 0),
      usageLimit: requireInt(body, 'usageLimit', 1),
      expiresAt: optional(requireDate, body, 'expiresAt', null),
    }));
  });

  return r;
}
