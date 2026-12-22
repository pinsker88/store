import { Router } from 'express';
import { findById, remove } from '../records.js';
import { profile } from '../services/loyalty.js';
import { requireBody, requireInt, requireString } from '../validation.js';

const COLUMNS = 'id, name, email, balance_cents'; // the rest is in the profile

const fields = (body) => {
  requireBody(body);
  return { name: requireString(body, 'name'), email: requireString(body, 'email') };
};

export default function buyersRouter(db) {
  const r = Router();

  r.get('/', async (req, res) => res.json(await db.many(`select ${COLUMNS} from buyers order by id`)));

  r.post('/', async (req, res) => {
    const data = fields(req.body);
    data.balanceCents = req.body.balanceCents === undefined ? 0 : requireInt(req.body, 'balanceCents', 0);
    res.status(201).json(await db.insert('buyers', data, COLUMNS));
  });

  r.get('/:id', async (req, res) => res.json(await findById(db, 'buyers', req.params.id, COLUMNS)));

  r.put('/:id', async (req, res) => {
    const { id } = await findById(db, 'buyers', req.params.id);
    const data = { ...fields(req.body), balanceCents: requireInt(req.body, 'balanceCents', 0) };
    res.json(await db.update('buyers', id, data, COLUMNS));
  });

  r.delete('/:id', async (req, res) => {
    await remove(db, 'buyers', req.params.id, 'Buyer has purchases, orders or tickets and cannot be deleted');
    res.status(204).end();
  });

  r.get('/:id/purchases', async (req, res) => {
    const { id } = await findById(db, 'buyers', req.params.id);
    res.json(await db.many('select * from purchases where buyer_id = $1 order by id', [id]));
  });

  r.get('/:id/profile', async (req, res) => {
    res.json(await profile(db, await findById(db, 'buyers', req.params.id)));
  });

  return r;
}
