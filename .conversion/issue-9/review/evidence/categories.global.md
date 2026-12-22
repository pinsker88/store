# categories.global — fresh source/target evidence

S1 `src/app.js:23-49` — JSON parser, category mount, route catch-all and shared error middleware; malformed JSON maps to `Malformed JSON`, other 4xx parser errors to `Invalid request`.
S2 `src/validation.js:6-18` — route rejects null/non-object/array bodies and invalid names.
S3 `node_modules/body-parser/lib/types/json.js:73-91` — strict parser turns empty input into `{}` and rejects top-level primitives other than object/array.
S4 `node_modules/body-parser/lib/read.js:51-67` and `node_modules/type-is/index.js:98-101` — parser skips requests without framing or without matching JSON content type.
T1 `services/target/store-java/src/main/java/com/example/store/web/CategoryExceptionHandler.java:21-79` — target response/error mappings and ordinary route fallback.
T2 `services/target/store-java/src/main/java/com/example/store/web/CategoryController.java:53-117` — target manually classifies raw JSON request and validation cases.
T3 `services/target/store-java/src/integrationTest/java/com/example/store/CategoryAcceptanceIT.java:392-466,520-536` — tests framing, charset, encoding and parser error responses.
T4 `.conversion/issue-9/verify/probe.json` — 16 current expanded-probe differences, with detailed ids in `decisions.md`.
D1 `.conversion/issue-9/decisions.md`, `be.http-framework` — listed query/header/host/content-negotiation/CORS/case/path server-policy differences are needs_human, not claimed parity.

Imports/callers: `@RestControllerAdvice` applies to the target category controller; source error middleware is app-global and runs after all source routers.

## Current parser/body cross-check

- Literal JSON `null`: source strict JSON parsing returns malformed JSON; target returns 400 `Malformed JSON`.
- Framed empty JSON: source parser supplies `{}` and category validation returns the missing-name error; target reaches the same validation response.
- No request framing: source parser skips parsing, leaving `req.body` undefined; target explicitly checks absent Content-Length and Transfer-Encoding and returns the object-body error.
- Missing/non-JSON media type: source parser skips JSON parsing and route validation returns the object-body error; target returns the same response.
- Target supports declared UTF-prefixed charsets, with UTF-16LE integration coverage. It applies the 100 KiB body limit after inflation and separately bounds wire reads at 1 MiB. Its unsupported Brotli behavior and separate compressed-wire cap are documented in `decisions.md`; Brotli is the remaining code-level finding, and requests exceeding the separate wire cap remain `needs_human`.

The current 14/14 frozen contract and 27/43 expanded probe are recorded artifacts; no new live HTTP replay was executed during this review.
