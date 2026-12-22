# categories.controller — independent source/target evidence

S1 `src/app.js:23-39` — Express JSON parser precedes category mount; catch-all follows mounted routes.
S2 `src/routes/categories.js:5-18` — category GET/POST/DELETE handlers; static list SQL and create/delete calls.
S3 `src/records.js:4-10,23-31` — category ids must be 1–15 decimal digits; delete lookup is by bound id and DELETE has a `WHERE id` predicate, mapping FK violations.
S4 `src/validation.js:6-18` — object and category-name validation.
T1 `services/target/store-java/src/main/java/com/example/store/web/CategoryController.java:44-53,161-175` — GET/POST collection routes and DELETE id routes delegate to `CategoryService`.
T2 `services/target/store-java/src/main/java/com/example/store/web/CategoryExceptionHandler.java:21-79` — maps service errors, ordinary missing routes/methods, unreadable bodies, multipart failures and unexpected errors.
T3 `services/target/store-java/src/integrationTest/java/com/example/store/CategoryAcceptanceIT.java:334-378,392-466,520-536` — covers body framing, JSON parser behavior, charsets, compression and trailing-slash behavior.
T4 `.conversion/issue-9/verify/in-scope-result.json` — recorded frozen category contract result: 14/14 passed, no differences.
T5 `.conversion/issue-9/verify/probe.json` — recorded expanded run: 43 requests, 16 mismatches; these are the documented `needs_human` server-policy differences.
S6 `node_modules/body-parser/lib/types/json.js:51-57` and `node_modules/iconv-lite/encodings/utf16.js:64-73,157-186` — source accepts UTF-prefixed JSON charsets and contains UTF-16/UTF-16BE decoders.
S7 `node_modules/body-parser/lib/read.js:104-134,214-231` and `node_modules/body-parser/lib/utils.js:39-52` — source decompresses non-identity content before applying the 102400-byte parsed-body limit.
S8 `node_modules/body-parser/lib/read.js:214-231` — source supports gzip, deflate and Brotli; zstd is conditional on runtime zlib support.
T6 `services/target/store-java/src/main/java/com/example/store/web/CategoryController.java:132-139` — target uses the declared Java charset when its name starts with `UTF-`; otherwise it rejects the charset. The UTF-16LE path is separately covered by T9.
T7 `services/target/store-java/src/main/java/com/example/store/web/CategoryController.java:25-27,67-89,149-158` — target has a separate 1 MiB wire-read cap before inflation, then applies the 100 KiB limit to decoded bytes.
T8 `services/target/store-java/src/main/java/com/example/store/web/CategoryController.java:141-158` — target allows identity, gzip and deflate only; `br` is not accepted.
T9 `services/target/store-java/src/integrationTest/java/com/example/store/CategoryAcceptanceIT.java:461-480,510-536` — UTF-16LE JSON is accepted; Brotli is rejected; oversized wire input is bounded. The expanded probe does not exercise valid Brotli.
D1 `.conversion/issue-9/decisions.md`, `be.http-framework` and category body-parser notes — preserves category route behavior; 16 expanded server-policy cases, Brotli support and the target's separate 1 MiB compressed-wire cap remain explicitly `needs_human`.

Imports/callers: target controller calls `CategoryService`; source category router imports `remove`, `requireBody` and `requireString`. Neither side defines an authentication/authorization guard for these mutating routes.
