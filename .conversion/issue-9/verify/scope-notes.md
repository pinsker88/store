# Verification scope

The frozen category oracle includes two supporting API calls: `categories-013-create-synthetic-store` and
`categories-014-create-product-referencing-category`. They exercise `/stores` and `/products`, which are outside this
slice's planned category scope. They are excluded from the contract comparison; the oracle itself is unchanged.

Before replaying `categories-015-foreign-key-delete-conflict`, the target scratch database is seeded directly with the
same synthetic store and product fields recorded by those two setup calls. This preserves the foreign-key state
required by the in-scope category delete check without claiming parity for the out-of-scope endpoints. The 14
in-scope category exchanges match the source contract.
