import { Router } from 'express';
import { badRequest } from '../errors.js';
import { lookup, remove } from '../records.js';
import {
  optional, requireBody, requireDate, requireId, requireInt, requireOneOf, requireString,
} from '../validation.js';

const fields = (body) => {
  requireBody(body);
  const data = {
    name: requireString(body, 'name'),
    type: requireOneOf(body, 'type', ['PERCENT', 'BUY_X_GET_Y']),
    categoryId: optional(requireId, body, 'categoryId', null),
    startsAt: optional(requireDate, body, 'startsAt', new Date()),
    endsAt: optional(requireDate, body, 'endsAt', null),
  };
  if (data.endsAt && data.endsAt <= data.startsAt) throw badRequest('endsAt must be after startsAt');
  if (data.type === 'PERCENT') return { ...data, percent: requireInt(body, 'percent', 1, 100) };
  return {
    ...data,
    buyQuantity: requireInt(body, 'buyQuantity', 1),
    getQuantity: requireInt(body, 'getQuantity', 1),
  };
};

export default function promotionsRouter(db) {
  const r = Router();

  r.get('/', async (req, res) => res.json(await db.many('select * from promotions order by id')));

  r.post('/', async (req, res) => {
    const data = fields(req.body);
    if (data.categoryId !== null) await lookup(db, 'categories', data.categoryId, 'Category');
    res.status(201).json(await db.insert('promotions', data));
  });

  r.delete('/:id', async (req, res) => {
    await remove(db, 'promotions', req.params.id);
    res.status(204).end();
  });

  return r;
}
