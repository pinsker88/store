import { createApp } from './app.js';
import { createDb } from './db.js';
import { expireOrders } from './services/orders.js';

const port = process.env.PORT || 3000;
const db = createDb();
await db.createTables();
createApp(db).listen(port, () => console.log(`Listening on port ${port}`));
setInterval(() => expireOrders(db).catch((err) => console.error('Expiring orders failed', err)), 60_000);
