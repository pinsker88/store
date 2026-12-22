import { createDb } from './db.js';

const db = createDb();
await db.reset();
await db.close();
