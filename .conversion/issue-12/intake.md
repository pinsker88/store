# Intake: issue-12

- **Requested scope:** Convert `src/routes/stores.js` to Spring Boot with the same endpoints and error responses, adding it to the existing Java service.
- **Classification:** `node-spring`, high confidence. Root `package.json` declares Express 5 and `pg`, and its `start` script launches `src/server.js`.
- **Source:** repository root `.`; route slice `src/routes/stores.js`.
- **Target:** `services/target/store-java`, the existing Spring Boot 3 / Java 21 / Gradle / PostgreSQL service.
- **Package root:** `com.example.store`, evidenced by the existing target Java package.
- **Branch:** `conv/issue-12`; no branch operation performed.
- **Profile:** Existing root `conversion.profile.yaml`; unchanged.
- **Scope note:** This slice is limited to the stores route group and its directly required behavior. Other routes remain outside scope.
