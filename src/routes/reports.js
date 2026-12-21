import { Router } from 'express';
import { optional, queryInt, requireDate } from '../validation.js';

// Both reports take ?from= (inclusive) and ?to= (exclusive) and are net of returns.
export default function reportsRouter(db) {
  const r = Router();

  const period = (query) => [
    optional(requireDate, query, 'from', null),
    optional(requireDate, query, 'to', null),
  ];
  const inPeriod = '($1::timestamptz is null or sold_at >= $1) and ($2::timestamptz is null or sold_at < $2)';

  // Every store is listed, also without sales.
  r.get('/sales', async (req, res) => {
    res.json(await db.many(
      `select s.id as store_id, s.name, coalesce(sum(v.quantity), 0)::bigint as units,
         coalesce(sum(v.total_cents), 0)::bigint as revenue_cents, count(distinct v.buyer_id) as buyers
       from stores s left join sales v on v.store_id = s.id and ${inPeriod}
       group by s.id order by revenue_cents desc, s.id`,
      period(req.query),
    ));
  });

  r.get('/top-products', async (req, res) => {
    const limit = queryInt(req.query, 'limit', 10, 1, 100);
    res.json(await db.many(
      `select p.id as product_id, p.name, sum(v.quantity)::bigint as units,
         sum(v.total_cents)::bigint as revenue_cents
       from sales v join products p on p.id = v.product_id
       where ${inPeriod}
       group by p.id having sum(v.quantity) > 0 order by units desc, p.id limit $3`,
      [...period(req.query), limit],
    ));
  });

  return r;
}
