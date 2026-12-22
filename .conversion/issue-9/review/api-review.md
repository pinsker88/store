# Independent API and security review — issue-9

## Result basis and limits

- The current recorded frozen category contract is **14/14** passed.
- The current expanded HTTP artifact is **27/43** matched; the remaining **16** differences are listed as
  `needs_human` in `decisions.md` and `verify/probe.json`.
- The workflow runner refreshed quality after target rework: `clean check` passed with **59/59** tests and
  **95.22% lines / 93.75% branches**. The workflow runner also refreshed the 14/14 frozen contract and
  27/43 expanded probe on the latest target.
- I inspected source and target code independently. The independent reviewer did not run those commands; their
  fresh results are separately recorded by the workflow runner. Source integrity was freshly checked after review:
  no source files were added, removed or changed; see `review/source-integrity.md`.
- Source SQL is static source inspection; no SQL statement log was captured during replay. Target SQL below is
  inferred from Spring Data/JPA calls and mappings, not SQL logger output.

## Deterministic API/security checks

| Check | Independent result |
|---|---|
| Mutating endpoint without guard | POST and DELETE have no authentication/authorization guard on either side. The source has no such guard to drop; target preserves source exposure. Production deployment perimeter/authentication remains an application-level concern. |
| Source guard dropped | None identified for the planned category routes. |
| Missing or added endpoint | None within the slice: GET, POST, DELETE and ordinary unmatched-route handling exist on both sides. Other resource groups are outside scope. |
| SQL interpolation/concatenation | Target category operations use repository-derived SQL; no request-derived SQL fragments are assembled. Source generic DB helpers interpolate table/column identifiers, but category callers pass fixed internal identifiers and bind values. |
| UPDATE/DELETE without WHERE | No category UPDATE. Source DELETE uses `where id = $1`; target deletes by primary key. |
| `SELECT *` / sensitive columns | Source list uses `SELECT *`; `src/schema.sql` defines only `id` and `name` for categories, both required by the response. No sensitive category column is selected or returned. |
| Destructive migrations | No destructive production migration found; Hibernate uses `ddl-auto: validate`. `CategoryAcceptanceIT` drops/recreates only `quality_issue9` under `TEST_JDBC_URL` and drops it at teardown. Quality evidence says this was the target scratch DB; future runs remain destructive if that variable is misdirected. |
| Secrets | No production secret material found. Source and target have development fallback credentials `store/store`; production must override them. |

## Endpoint explanations and SQL

### GET `/categories` — both

Source returns `db.many('select * from categories order by id')`. SQL #1 is a constant ordered read; only `id` and
`name` exist in the category table and both are returned. Target calls `CategoryService.list`, then
`findAllByOrderByIdAsc`; SQL #1 is the corresponding generated SELECT ordered by id. No SQL fragment is
request-controlled. Ordinary responses are JSON 200; the expanded Accept/header/query differences remain
separate server-policy risks.

### POST `/categories` — both

Source `express.json()` runs before the category router; the handler requires an object and nonblank string `name`,
ignores extra fields, then inserts. SQL #1 is `insert into categories (name) values ($1) returning *`; the name is
bound and the unique constraint supplies duplicate protection. Target reads raw request bytes, validates/parses,
calls `CategoryService.create`, and saves through JPA. SQL #1 is a generated parameterized INSERT into
`categories(name)` with generated identity retrieval.

The target accepts declared UTF-prefixed charsets (including tested UTF-16LE), handles identity/gzip/deflate and
applies the 100 KiB limit after inflation. It separately bounds raw wire reads at 1 MiB. Source-supported Brotli
remains unsupported and returns 415; this is the one current code-level finding, explicitly `needs_human`. The
separate 1 MiB wire cap can reject compressed input that source would process if decoded JSON remains within 100 KiB;
that boundary is also documented as `needs_human`, not as the former incorrect claim that the 100 KiB cap runs before
inflation. Source's zstd support is runtime-conditional; this review did not execute a Node capability check and
does not claim zstd parity.

### DELETE `/categories/{id}` — both

Source requires 1–15 decimal digits. SQL #1 checks existence with `select id from categories where id = $1`; SQL #2
is `delete from categories where id = $1`. Both values are bound and the delete is constrained by id. A source
foreign-key violation maps to the documented 409. Target applies the same digit form, calls `findById`, then
`deleteById`; SQL #1 is the service's generated primary-key SELECT, SQL #2 is the additional lookup performed by
Spring Data's `deleteById` implementation before entity removal, and SQL #3 is the generated primary-key DELETE.
The extra read is statically inferred from the repository call sequence (not SQL-logger captured); it adds a
database round trip but does not widen the delete predicate. The target maps FK violations to 409. Ordinary
outcomes are 204, 404, or 409.

### Unmatched route/method — both

Source app catch-all returns 404 `{error:"Route not found"}` after its route mounts. Target advice maps ordinary
`NoResourceFoundException` and unsupported-method exceptions to the same status/body. Neither path runs SQL.
Reserved `/error`, case handling and other connector/framework parsing behavior are among the 16 expanded
`needs_human` differences and are not claimed as parity.

## Finding

One medium code-level finding remains: **Brotli-compressed JSON is supported by source but not target**. Evidence is
`review/evidence/categories.controller.md` rows S8 and T8. The converter needs the approved dependency/compatibility
decision and a valid Brotli request check before the API can be described as content-encoding equivalent.

There are no critical or high API/security findings; no critical/high release-risk escalation is required.

## Expanded HTTP `needs_human` differences

Each item remains open at its recorded medium compatibility risk; findings do not lower these risks, and the 14/14
frozen contract result does not imply parity for these server-policy cases.

| Probe id | Current documented difference |
|---|---|
| query brackets | Source returns category list; Tomcat rejects raw query. |
| query braces | Source returns category list; Tomcat rejects raw query. |
| query pipe | Source returns category list; Tomcat rejects raw query. |
| query angle | Source returns category list; Tomcat rejects raw query. |
| query utf8 | Source accepts raw UTF-8 query; Tomcat rejects it. |
| query 10KB | Source accepts large query; Tomcat rejects it. |
| cookie 10KB | Source accepts cookie header; Tomcat rejects it. |
| cookie 15KB | Source accepts cookie header; Tomcat rejects it. |
| 150 headers | Source accepts request; Tomcat rejects header set. |
| host with underscore | Source accepts Host value; Tomcat rejects it. |
| accept text/html | Source returns JSON 200; Spring returns 406. |
| accept application/xml | Source returns JSON 200; Spring returns 406. |
| accept foo | Source returns JSON 200; Spring returns 500. |
| CORS preflight | Source returns Express OPTIONS response; Spring returns 403. |
| upper case path | Express matches route case-insensitively; Spring does not. |
| path `/error` | Source catch-all returns 404; Spring reserved error path returns 500. |

The separate compressed-wire cap and valid Brotli behavior remain additional `needs_human` items in
`decisions.md`; they are not included in the 43-probe count.
