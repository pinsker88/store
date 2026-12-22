import express from 'express';
import { HttpError, notFound } from './errors.js';
import storesRouter from './routes/stores.js';
import categoriesRouter from './routes/categories.js';
import productsRouter from './routes/products.js';
import inventoryRouter from './routes/inventory.js';
import buyersRouter from './routes/buyers.js';
import purchasesRouter from './routes/purchases.js';
import promotionsRouter from './routes/promotions.js';
import couponsRouter from './routes/coupons.js';
import ordersRouter from './routes/orders.js';
import ticketsRouter from './routes/tickets.js';
import reportsRouter from './routes/reports.js';

const UNIQUE_MESSAGES = {
  buyers_email_key: 'Email already in use',
  categories_name_key: 'Category already exists',
  products_store_sku_key: 'SKU already exists in this store',
  coupons_pkey: 'Coupon code already exists',
};

export function createApp(db) {
  const app = express();
  app.use(express.json());
  app.use('/stores', storesRouter(db));
  app.use('/categories', categoriesRouter(db));
  app.use('/products', productsRouter(db));
  app.use('/inventory', inventoryRouter(db));
  app.use('/buyers', buyersRouter(db));
  app.use('/purchases', purchasesRouter(db));
  app.use('/promotions', promotionsRouter(db));
  app.use('/coupons', couponsRouter(db));
  app.use('/orders', ordersRouter(db));
  app.use('/tickets', ticketsRouter(db));
  app.use('/reports', reportsRouter(db));
  app.use((req, res, next) => next(notFound('Route not found')));
  // eslint-disable-next-line no-unused-vars
  app.use((err, req, res, next) => {
    if (err instanceof HttpError) {
      return res.status(err.status).json({ error: err.message });
    }
    if (err.type === 'entity.parse.failed') {
      return res.status(400).json({ error: 'Malformed JSON' });
    }
    if (err.status >= 400 && err.status < 500) {
      return res.status(err.status).json({ error: 'Invalid request' });
    }
    if (UNIQUE_MESSAGES[err.constraint]) {
      return res.status(409).json({ error: UNIQUE_MESSAGES[err.constraint] });
    }
    console.error(err);
    res.status(500).json({ error: 'Internal server error' });
  });
  return app;
}
