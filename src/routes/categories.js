import { Router } from 'express';
import { remove } from '../records.js';
import { requireBody, requireString } from '../validation.js';

export default function categoriesRouter(db) {
  const r = Router();

  r.get('/', async (req, res) => res.json(await db.many('select * from categories order by id')));

  r.post('/', async (req, res) => {
    const name = requireString(requireBody(req.body), 'name');
    res.status(201).json(await db.insert('categories', { name }));
  });

  r.delete('/:id', async (req, res) => {
    await remove(db, 'categories', req.params.id, 'Category is in use and cannot be deleted');
    res.status(204).end();
  });

  return r;
}
