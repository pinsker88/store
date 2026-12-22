# Release-risk escalation — issue-9

No critical or high security findings were identified; there is no critical/high release-risk escalation.

One medium code-level finding remains: source-supported Brotli-compressed JSON is unsupported by the target.
`decisions.md` records this as `needs_human` pending an approved decoder/dependency decision and a valid request
probe. The separate target 1 MiB compressed-wire cap is also an explicitly documented `needs_human` behavior
difference when a larger compressed body inflates to no more than 100 KiB.

The 16 expanded HTTP server-policy differences remain `needs_human` as listed in `decisions.md` and `api-review.md`.
They are not parity and were not lowered by the 14/14 frozen contract result.
