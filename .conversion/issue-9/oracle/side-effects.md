# Category probe side effects

All resets start from the source scratch PostgreSQL database `store` in a schema-reset state.

| Probe | Table | Expected effect |
|---|---|---|
| POST valid category | `categories` | one row with synthetic name `ORACLE_CATEGORY_ACCEPT_7f3a`; generated id in the recording |
| POST duplicate category | `categories` | no row created |
| POST empty/malformed/non-object category | `categories` | no row created |
| DELETE malformed/nonexistent category | `categories` | no row changed or deleted |
| DELETE valid category | `categories` | delete row containing synthetic accepted name |
| POST conflict category | `categories` | one row with synthetic name `ORACLE_CATEGORY_CONFLICT_9c2e` |
| POST synthetic store | `stores` | one synthetic row |
| POST synthetic product | `products` | one synthetic row referencing the conflict category |
| DELETE conflict category | `categories` | no row deleted; foreign key violation is converted to 409 |
| Unknown route and GET list | none | no data change |
