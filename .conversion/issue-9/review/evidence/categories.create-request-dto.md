# categories.create-request-dto — independent source/target evidence

S1 `src/app.js:23-27` — Express installs `express.json()` before mounting `/categories`.
S2 `src/routes/categories.js:10-12` — POST requires an object and string `name`, then inserts only that name.
S3 `src/validation.js:6-18` — objects only (not null/arrays); `name` must be a nonblank string without NUL.
S4 `node_modules/body-parser/lib/types/json.js:51-57` — JSON parser accepts charset names beginning `utf-`.
S5 `node_modules/body-parser/lib/read.js:72-88,102-134` — charset is lowercased and decoded through the configured decoder; `getBody` reads the selected stream with the parser limit.
S6 `node_modules/iconv-lite/encodings/utf16.js:64-73,157-186` — iconv-lite provides UTF-16 and UTF-16BE decoders, so UTF-16 JSON is supported by the source parser.
S7 `node_modules/body-parser/lib/utils.js:39-52` — JSON parser default limit is 102400 bytes (100 KiB).
S8 `node_modules/body-parser/lib/read.js:104-134,214-231` — non-identity input is decompressed before `getBody` applies the 100 KiB limit; supported encodings include gzip, deflate and Brotli, plus zstd when the running Node zlib exposes `createZstdDecompress`.
S9 `node_modules/type-is/index.js:98-101` — source considers a request to have a body only with Transfer-Encoding or numeric Content-Length; body-parser skips parsing otherwise.
S10 `src/app.js:39-49` — parser syntax errors become 400 `Malformed JSON`; other 4xx parser errors become 4xx `Invalid request`.

T1 `services/target/store-java/src/main/java/com/example/store/web/CategoryController.java:53-90,132-139` — target POST validates JSON media type and accepts a declared charset whose Java name begins with `UTF-`; other charset values return 415 `Invalid request`.
T2 `services/target/store-java/src/main/java/com/example/store/web/CategoryController.java:25-27,67-89` — target caps raw wire reads at 1 MiB, inflates supported input, then applies the 100 KiB decoded-body limit.
T3 `services/target/store-java/src/main/java/com/example/store/web/CategoryController.java:81-89,141-158` — target inflates gzip/deflate and caps inflated bytes, but does not support Brotli or zstd.
T4 `services/target/store-java/src/main/java/com/example/store/web/CategoryController.java:141-148` — explicit content-encoding whitelist is identity, gzip and deflate.
T5 `services/target/store-java/src/integrationTest/java/com/example/store/CategoryAcceptanceIT.java:408-536` — tests reject ISO-8859-1/unknown charset, accept UTF-8 and UTF-16LE, inflate gzip/deflate, reject Brotli, and exercise the decoded-body and 1 MiB wire bounds. Valid Brotli and requests above the 1 MiB cap with a decoded body under 100 KiB are not parity probes.
T6 `services/target/store-java/src/main/java/com/example/store/service/CategoryService.java:30-39` — validates the decoded name and persists only `name`.
D1 `.conversion/issue-9/decisions.md`, `be.validation` and category body-parser notes — preserve source validation; Brotli and the 1 MiB compressed-wire bound remain explicitly `needs_human`.

Imports/callers: `CategoryController.create` obtains raw request bytes and passes the name value to `CategoryService.create`; source app middleware runs before the category router. Extra POST properties are not persisted.
