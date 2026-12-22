# Existing test assessment

Classification uses one intent label per test. Mutation sampling is skipped for this warn-mode gate.

| Subject file | Test | Framework | Flags | Classification | Reason |
|---|---|---|---|---|---|
| test/api.test.js | stores CRUD and listing products | node:test | none | port | HTTP behavior for store create/read/update/delete and products list |
| test/api.test.js | products CRUD; storeId not editable | node:test | implementation_coupled? | drop | Outside `/stores` scope; tests products behavior |
| test/api.test.js | product validation: 400 for bad input, 404 for unknown store | node:test | none | drop | Outside `/stores` scope |
| test/api.test.js | buyers CRUD, default balance, purchases listing | node:test | none | drop | Outside `/stores` scope |
| test/api.test.js | duplicate buyer email is 409, ignoring case | node:test | none | drop | Outside `/stores` scope |
| test/api.test.js | successful purchase updates stock and balance | node:test | none | drop | Outside `/stores` scope |
| test/api.test.js | insufficient stock and balance change nothing | node:test | none | drop | Outside `/stores` scope |
| test/api.test.js | purchase validation: 400 for bad input, 404 for unknown references | node:test | none | drop | Outside `/stores` scope |
| test/api.test.js | deletes blocked when purchases exist | node:test | implementation_coupled? | port | Also asserts store deletion 409 and shared dependent-row behavior |
| test/api.test.js | invalid input on stores and buyers returns 400 with error body | node:test | none | port | Store blank-name validation behavior |
| test/api.test.js | malformed, missing and non-object bodies give 400 | node:test | none | port | Store JSON parsing and body-object behavior |
| test/api.test.js | 404 for unknown ids, non-integer ids and unknown routes | node:test | none | port | Store IDs and catch-all behavior |
| test/api.test.js | PUT /buyers requires balanceCents and leaves the buyer unchanged otherwise | node:test | none | drop | Outside `/stores` scope |
| test/store.test.js | order reserves stock, then charges and earns points when paid | node:test | none | drop | Outside `/stores` scope |
| test/store.test.js | cancelling a paid order gives everything back | node:test | none | drop | Outside `/stores` scope |
| test/store.test.js | unpaid orders expire | node:test | none | drop | Outside `/stores` scope |
| test/store.test.js | partial returns refund exactly what was paid; damaged items are not restocked | node:test | none | drop | Outside `/stores` scope |
| test/store.test.js | returns end after 30 days | node:test | none | drop | Outside `/stores` scope |
| test/store.test.js | order validation | node:test | implementation_coupled? | drop | Outside `/stores` scope |
| test/store.test.js | order listing filters and pages | node:test | none | drop | Outside `/stores` scope |
| test/store.test.js | parallel orders, purchases and transfers never oversell or deadlock | node:test | none | drop | Outside `/stores` scope |
| test/store.test.js | transfer lists the product in the other store once | node:test | none | drop | Outside `/stores` scope |
| test/store.test.js | low stock lists products at or below their reorder level | node:test | none | drop | Outside `/stores` scope |
| test/store.test.js | tier follows spending and sets discount, segment and ticket priority | node:test | none | drop | Outside `/stores` scope |
| test/store.test.js | ticket workflow | node:test | none | drop | Outside `/stores` scope |
| test/store.test.js | promotions apply to their category and period | node:test | none | drop | Outside `/stores` scope |
| test/store.test.js | reports cover purchases and paid orders within the period | node:test | none | drop | Outside `/stores` scope |
| test/pricing.test.js | the best promotion wins and promotions do not add up | node:test | none | drop | Pure pricing outside `/stores` scope |
| test/pricing.test.js | discounts apply in order, each on the remainder | node:test | none | drop | Pure pricing outside `/stores` scope |
| test/pricing.test.js | coupon: minimum spend counts after promotions, and it never exceeds the price | node:test | none | drop | Pure pricing outside `/stores` scope |
| test/pricing.test.js | line shares add up to the total | node:test | none | drop | Pure pricing outside `/stores` scope |

## Summary

- Stable original suite: 31/31 in 3 runs.
- Store-behaviour tests to port: `stores CRUD and listing products`, store invalid-input/JSON/404 assertions, and store deletion conflict assertions.
- Coverage target: profile minimum 90% lines and branches for the converted store unit.
- Coverage gap: no source coverage package or script, and no store-only isolated test file; the oracle suite supplies missing HTTP contract coverage.
- Mutation sampling: skipped as optional under warn-mode; no source file mutation was applied.
