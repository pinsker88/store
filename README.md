# Store API

Express 5 and PostgreSQL API for a retail chain: stores, stock, orders, promotions, loyalty and customer support.

## Run

```
npm install
docker compose up -d   # PostgreSQL on port 5432
npm start              # PORT or 3000; creates missing tables
npm run dev            # restart on file changes
npm test               # needs the database, but uses its own schema
npm run db:reset       # deletes all data
```

Set `DATABASE_URL` to use another database (default `postgres://store:store@localhost:5432/store`).

## Endpoints

| Resource | Endpoints |
|---|---|
| Stores | `GET/POST /stores`, `GET/PUT/DELETE /stores/:id`, `GET /stores/:id/products` |
| Categories | `GET/POST /categories`, `DELETE /categories/:id` |
| Products | `GET/POST /products`, `GET/PUT/DELETE /products/:id`, `GET /products/:id/movements` |
| Inventory | `GET /inventory/low-stock?storeId=`, `POST /inventory/transfers` |
| Buyers | `GET/POST /buyers`, `GET/PUT/DELETE /buyers/:id`, `GET /buyers/:id/purchases`, `GET /buyers/:id/profile` |
| Purchases | `GET/POST /purchases`, `GET /purchases/:id` |
| Promotions | `GET/POST /promotions`, `DELETE /promotions/:id` |
| Coupons | `GET/POST /coupons` |
| Orders | `GET /orders?status=&buyerId=&page=&pageSize=`, `POST /orders`, `GET /orders/:id`, `POST /orders/:id/{pay,ready,complete,cancel,returns}` |
| Tickets | `GET /tickets?status=&overdue=`, `POST /tickets`, `GET /tickets/:id`, `PUT /tickets/:id/status`, `POST /tickets/:id/comments` |
| Reports | `GET /reports/sales?from=&to=`, `GET /reports/top-products?from=&to=&limit=` |

Errors are `{ "error": "message" }` with 400 (invalid input), 404, 409 (rule conflict) or 500.
Money is in integer cents. A product's `storeId` cannot be changed after creation.
On buyers, `balanceCents` defaults to 0 on POST but is required on PUT.

## Rules

- **Purchases** are a single product, paid on the spot at full price. **Orders** have several products and all the rules below.
- **Order status**: `PENDING → PAID → READY → COMPLETED → RETURNED`. Orders can be cancelled until completed. Unpaid orders expire after 30 minutes.
- **Discounts** apply in this order, each on the remainder: best promotion per product, coupon, loyalty tier, points (1 point = 1 cent, up to half).
- **Loyalty** depends on lifetime spend: Bronze, Silver from $500 (2% off, 2 points per dollar), Gold from $2000 (5% off, 3 points per dollar).
- **Returns** are accepted for 30 days and refund what was paid for the item. Damaged items are not restocked.
- **Transfers** move stock to the product with the same SKU in another store, and list it there if needed.
- **Tickets** are due in 4, 24 or 72 hours for Gold, Silver and Bronze. A buyer's comment reopens a resolved ticket.

## Example

```
curl -X POST localhost:3000/stores -H 'content-type: application/json' -d '{"name":"Main","location":"Town"}'
curl -X POST localhost:3000/products -H 'content-type: application/json' -d '{"storeId":1,"name":"Pen","priceCents":150,"stock":10}'
curl -X POST localhost:3000/buyers -H 'content-type: application/json' -d '{"name":"Ann","email":"ann@x.com","balanceCents":1000}'
curl -X POST localhost:3000/orders -H 'content-type: application/json' -d '{"buyerId":1,"storeId":1,"items":[{"productId":1,"quantity":3}]}'
curl -X POST localhost:3000/orders/1/pay
curl localhost:3000/buyers/1/profile
```

## Convert to Spring Boot from an issue

Open an issue that contains the words "convert" and "spring-boot" and names what to convert:

> Convert `src/routes/categories.js` to spring-boot, with the same endpoints and error responses.

The `Convert issue` workflow then runs the conversion agent, opens a draft pull request from `conv/issue-<number>` and comments the result on the issue.

- Name a small part. For the whole application, the agent picks one small first part itself.
- Comment `/convert` on the issue to continue a run that was blocked or not finished.
- Only the owner and collaborators can start a run. Run logs are as public as the repository.
- The workflow needs the secret `COPILOT_GITHUB_TOKEN` (fine-grained token with "Copilot Requests") and the setting Actions → General → "Allow GitHub Actions to create and approve pull requests". The variable `COPILOT_MODEL` is optional.
