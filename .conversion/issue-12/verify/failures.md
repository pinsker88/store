# Verification findings — issue-12

The frozen stores contract passed 22/22 exchanges. The expanded probe compared 43 requests; 27 matched and 16
server-policy differences remain. Evidence is in `probe.json`; each difference was rerun after the request-parser
repair and remains assigned to `store-global` as `needs_human`.

The profile-sized differential fuzz test compared 40,000 requests over 40 deterministic sessions; all matched. Evidence
is in `fuzz.json`. Request-body edge cases that initially differed were corrected and the final frozen contract,
probe, and fuzz results all use the current target digest.

| ID | Type | Owning unit | Round | Status | Cause |
|---|---|---|---:|---|---|
| `probe/query brackets` | server-policy | `store-global` | 1 | needs_human | Tomcat rejects raw bracket query syntax accepted by Express. |
| `probe/query braces` | server-policy | `store-global` | 1 | needs_human | Tomcat rejects raw brace query syntax accepted by Express. |
| `probe/query pipe` | server-policy | `store-global` | 1 | needs_human | Tomcat rejects a raw query pipe accepted by Express. |
| `probe/query angle` | server-policy | `store-global` | 1 | needs_human | Tomcat rejects raw angle/quote query characters accepted by Express. |
| `probe/query utf8` | server-policy | `store-global` | 1 | needs_human | Tomcat rejects raw UTF-8 query bytes accepted by Express. |
| `probe/query 10KB` | server-policy | `store-global` | 1 | needs_human | Tomcat rejects a large query accepted by Express. |
| `probe/cookie 10KB` | server-policy | `store-global` | 1 | needs_human | Tomcat rejects a large cookie accepted by Express. |
| `probe/cookie 15KB` | server-policy | `store-global` | 1 | needs_human | Tomcat rejects a large cookie accepted by Express. |
| `probe/150 headers` | server-policy | `store-global` | 1 | needs_human | Tomcat rejects the header count accepted by Express. |
| `probe/host with underscore` | server-policy | `store-global` | 1 | needs_human | Tomcat rejects a Host value accepted by Express. |
| `probe/accept text/html` | server-policy | `store-global` | 1 | needs_human | Spring returns 406 while Express returns JSON 200. |
| `probe/accept application/xml` | server-policy | `store-global` | 1 | needs_human | Spring returns 406 while Express returns JSON 200. |
| `probe/accept foo` | server-policy | `store-global` | 1 | needs_human | Spring returns 500 while Express returns JSON 200. |
| `probe/cors preflight` | server-policy | `store-global` | 1 | needs_human | Spring returns 403 while Express returns its OPTIONS response. |
| `probe/upper case path` | server-policy | `store-global` | 1 | needs_human | Spring does not match the uppercase route that Express matches. |
| `probe/path /error` | server-policy | `store-global` | 1 | needs_human | Spring's reserved `/error` behavior returns 500 while Express returns 404. |
