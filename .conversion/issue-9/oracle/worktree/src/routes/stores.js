import { Router } from 'express';
import { findById, remove } from '../records.js';
import { requireBody, requireString } from '../validation.js';

const fields = (body) => {
  requireBody(body);
  return { name: requireString(body, 'name'), location: requireString(body, 'location') };
};

export default function storesRouter(db) {
  const r = Router();

  r.get('/', async (req, res) => res.json(await db.many('select * from stores order by id')));

  r.post('/', async (req, res) => res.status(201).json(await db.insert('stores', fields(req.body))));

  r.get('/:id', async (req, res) => res.json(await findById(db, 'stores', req.params.id)));

  r.put('/:id', async (req, res) => {
    const { id } = await findById(db, 'stores', req.params.id);
    res.json(await db.update('stores', id, fields(req.body)));
  });

  r.delete('/:id', async (req, res) => {
    await remove(db, 'stores', req.params.id, 'Store has products and cannot be deleted');
    res.status(204).end();
  });

  r.get('/:id/products', async (req, res) => {
    const { id } = await findById(db, 'stores', req.params.id);
    res.json(await db.many('select * from products where store_id = $1 order by id', [id]));
  });

  return r;
}
