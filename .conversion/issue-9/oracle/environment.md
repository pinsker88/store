# Oracle environment

- Working copy: `.conversion/issue-9/oracle/worktree`
- Node: use the scratch copy's local dependencies and `npm start`.
- Database: PostgreSQL scratch database `store` on localhost:5432.
- `DATABASE_URL` is supplied by the environment and is never stored in artifacts.
- `PORT=3000` for the app's local default; replay assigns its own free port.
- Reset command: `cd .conversion/issue-9/oracle/worktree && npm run db:reset`
- Synthetic names and IDs are isolated to the reset database.
