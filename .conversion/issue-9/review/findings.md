# Independent review findings — issue-9

## Medium — `categories.controller`: Brotli-compressed JSON remains unsupported

Source body-parser supports `Content-Encoding: br`; the target accepts identity, gzip and deflate only and returns
415 `Invalid request` for Brotli. `decisions.md` explicitly records valid Brotli as `needs_human` because no
approved decoder was added. Neither the 14-case frozen contract nor the 43-case expanded probe exercised a valid
Brotli body. Resolve the dependency/compatibility decision and test a valid Brotli request before claiming content
encoding parity.

Evidence: `review/evidence/categories.controller.md` rows S8 and T8.
Owner: `categories.controller`. Not fixable under the current approved dependency decision; no target repair was
made in this review.

## Confirmed fixes; removed from findings

- UTF-16LE JSON is decoded using the declared UTF charset; source and target evidence are in
  `evidence/categories.controller.md` rows S6, T6 and T9.
- The target enforces its 100 KiB limit after inflation and separately bounds wire reads at 1 MiB. The remaining
  >1 MiB compressed-wire case is explicitly documented as `needs_human`, not the former 100 KiB pre-inflation
  mismatch; see rows S7, T7 and D1.
- Category-name blank validation follows JavaScript whitespace semantics, and tests include U+2003, NBSP and BOM;
  see `evidence/categories.service.md` rows S5, T4 and T5.

No high or critical finding was identified.
