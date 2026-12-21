import { Router } from 'express';
import { conflict, notFound } from '../errors.js';
import { findById, lookup, parseId } from '../records.js';
import { tierOf } from '../services/loyalty.js';
import { optional, requireBody, requireId, requireOneOf, requireString } from '../validation.js';

// Better customers get a faster answer.
const SERVICE = {
  GOLD: { priority: 'HIGH', hours: 4 },
  SILVER: { priority: 'NORMAL', hours: 24 },
  BRONZE: { priority: 'LOW', hours: 72 },
};

const NEXT = {
  OPEN: ['IN_PROGRESS', 'RESOLVED'],
  IN_PROGRESS: ['RESOLVED'],
  RESOLVED: ['OPEN', 'CLOSED'],
  CLOSED: [],
};

export default function ticketsRouter(db) {
  const r = Router();

  const getTicket = async (client, id) => ({
    ...await findById(client, 'tickets', id),
    comments: await client.many(
      'select id, author, body, created_at from ticket_comments where ticket_id = $1 order by id',
      [parseId(id)],
    ),
  });

  // Most urgent first. ?overdue=true gives unresolved tickets past their due time.
  r.get('/', async (req, res) => {
    const status = optional(requireOneOf, req.query, 'status', null, Object.keys(NEXT));
    const overdue = optional(requireOneOf, req.query, 'overdue', 'false', ['true', 'false']);
    res.json(await db.many(
      `select * from tickets where ($1::text is null or status = $1)
         and (not $2::boolean or (status in ('OPEN', 'IN_PROGRESS') and due_at < now()))
       order by due_at, id`,
      [status, overdue],
    ));
  });

  r.post('/', async (req, res) => {
    const body = requireBody(req.body);
    const buyerId = requireId(body, 'buyerId');
    const orderId = optional(requireId, body, 'orderId', null);
    const subject = requireString(body, 'subject');

    const buyer = await lookup(db, 'buyers', buyerId, 'Buyer');
    if (orderId !== null) {
      const order = await lookup(db, 'orders', orderId, 'Order');
      if (order.buyerId !== buyerId) throw notFound('Order not found');
    }
    const { priority, hours } = SERVICE[tierOf(buyer).name];
    const dueAt = new Date(Date.now() + hours * 3600_000);
    const { id } = await db.insert('tickets', { buyerId, orderId, subject, priority, dueAt });
    res.status(201).json(await getTicket(db, String(id)));
  });

  r.get('/:id', async (req, res) => res.json(await getTicket(db, req.params.id)));

  r.put('/:id/status', async (req, res) => {
    const id = parseId(req.params.id);
    const status = requireOneOf(requireBody(req.body), 'status', Object.keys(NEXT));
    await db.tx(async (tx) => {
      const ticket = await lookup(tx, 'tickets', id, 'Ticket', true);
      if (!NEXT[ticket.status].includes(status)) {
        throw conflict(`Ticket is ${ticket.status} and cannot become ${status}`);
      }
      await tx.update('tickets', id, { status });
    });
    res.json(await getTicket(db, req.params.id));
  });

  // A buyer's comment on a resolved ticket opens it again.
  r.post('/:id/comments', async (req, res) => {
    const id = parseId(req.params.id);
    const body = requireBody(req.body);
    const author = requireOneOf(body, 'author', ['BUYER', 'AGENT']);
    const text = requireString(body, 'body');
    await db.tx(async (tx) => {
      const ticket = await lookup(tx, 'tickets', id, 'Ticket', true);
      if (ticket.status === 'CLOSED') throw conflict('Ticket is closed');
      await tx.insert('ticket_comments', { ticketId: id, author, body: text });
      if (author === 'BUYER' && ticket.status === 'RESOLVED') await tx.update('tickets', id, { status: 'OPEN' });
    });
    res.status(201).json(await getTicket(db, req.params.id));
  });

  return r;
}
