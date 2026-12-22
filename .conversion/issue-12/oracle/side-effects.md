# Store database side effects

Reset state before the scenario:

- `stores`: synthetic row id `1`, name `Synthetic Main`, location `Synthetic Town`.
- `products`: synthetic row id `1`, `store_id = 1`, name `Synthetic Pen`, `price_cents = 150`, `stock = 10`, `sku = SYN-PEN`, `reorder_level = 0`.

Writing scenario effects:

| Probe | Endpoint | SQL/result effect | Rejected state change |
|---|---|---|---|
| stores/005 | `POST /stores` | Insert one stores row id `2`, with the synthetic accepted name/location. | none |
| stores/006 | `POST /stores` | No insert; body must be a JSON object and name/location validation occurs. | 400; row count unchanged |
| stores/007 | `POST /stores` | No insert; blank name rejected. | 400; row count unchanged |
| stores/008 | `POST /stores` | No insert; malformed JSON is handled by Express. | 400; row count unchanged |
| stores/009 | `POST /stores` | No insert; array is not a JSON object. | 400; row count unchanged |
| stores/012 | `PUT /stores/2` | Update exactly row id `2`: name and location change. | none |
| stores/013 | `PUT /stores/999` | No row matches; lookup 404. | unchanged |
| stores/014 | `PUT /stores/2` | No update; invalid location rejected. | 400; row id 2 remains unchanged |
| stores/015 | `PUT /stores/not-an-id` | No update; malformed ID rejected as 404. | unchanged |
| stores/016 | `DELETE /stores/1` | Delete is attempted but PostgreSQL foreign key `23503` blocks it. | 409; seed store and product remain |
| stores/017 | `DELETE /stores/999` | No row matches; 404. | unchanged |
| stores/018 | `DELETE /stores/not-an-id` | No delete; malformed ID 404. | unchanged |
| stores/019 | `DELETE /stores/2` | Delete row id `2`; no inbound dependent rows exist. | 204; row absent |

No test touches `store_java`.
