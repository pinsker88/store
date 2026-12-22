# Intake: issue-9

- **Requested scope:** Convert the Node.js application to Spring Boot.
- **Selected first slice:** Categories API only, implemented under `src/routes/categories.js`. The request names the whole application; repository guidance says to begin with one small, clear API resource. Categories is a bounded first slice, not a claim that the rest of the application has been migrated.
- **Classification:** `node-spring`, high confidence. `package.json` declares Express 5 and `pg`, and its `start` script launches `src/server.js`; that entry point creates the Express app, connects the database, and calls `listen`.
- **Source:** repository root `.`; route slice `src/routes/categories.js`.
- **Target:** `services/target/store-java`, Spring Boot 3 / Java 21 / Gradle / PostgreSQL.
- **Package root:** `com.example.store` (conventional default from the app name).
- **Branch:** `conv/issue-9`, already checked out; no branch operation performed.
- **Risks/limits:** The full-app acceptance criteria exceed this first resource slice. Remaining API resources and global application behavior must be handled in subsequent slices.
