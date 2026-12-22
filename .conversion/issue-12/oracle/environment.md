# Oracle environment

- Working copy: `/tmp/store-oracle-issue-12`
- Source runtime: Node.js 22.24.0, npm 10.9.9
- Source start: `npm start`
- Mount: `/stores`
- Scratch database: PostgreSQL 17.12; source database name `store`
- Reset: `.conversion/issue-12/oracle/reset.js`
- Synthetic seed: one store (`Synthetic Main`) and one product (`Synthetic Pen`)
- Target database `store_java` was not accessed.
- Credentials and database URLs are supplied by the environment and are not stored.
