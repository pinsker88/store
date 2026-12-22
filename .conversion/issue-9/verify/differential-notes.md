# Expanded differential probe

The source and target both started against their separate scratch databases. The latest probe ran 43 requests for
`GET /categories` and `POST /categories`; 27 matched and 16 differed. The frozen category contract remains separately
passing at 14/14.

Unresolved probe differences (each is also listed as `needs_human` in `decisions.md`):

- Tomcat rejects raw bracket, brace, pipe, angle-bracket, UTF-8 and 10KB query inputs that the source accepts.
- Tomcat rejects 10KB and 15KB cookies, 150 request headers, and a Host value containing an underscore.
- Spring content negotiation returns 406/500 for three `Accept` values where the source returns JSON 200.
- CORS preflight returns 403 in Spring rather than the source's Express OPTIONS response.
- The source matches an uppercase route and treats `/error` as an ordinary unknown path; Spring does neither.

The latest rework brought false-gzip handling and the 3MB body limit into parity. Unit/integration tests also cover
gzip and deflate inflation, body framing, UTF-16 JSON, and non-UTF/unknown charset rejection. Brotli remains
unsupported, and the 1 MiB compressed-wire safety cap is a documented difference for compressed requests whose
decoded body remains below 100 KiB; neither was part of this probe.

These differences require a compatibility decision about embedded-server parsing, request limits, CORS, and media
handling; no policy-changing connector settings were inferred. They are not represented in the frozen oracle and are
not claimed as parity. Differential fuzzing was not run because `oracle/fuzz_gen.py` is absent; the oracle directory
was not modified.
