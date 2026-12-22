# app.database-config — fresh source/target evidence

S1 `src/db.js:32-36` — passes `DATABASE_URL` unchanged to `pg.Pool` as `connectionString`; source fallback is `postgres://store:store@localhost:5432/store`.
S2 `node_modules/pg-connection-string/index.js:18-45` — Node URL parsing reads username/password fields from URL user-info and percent-decodes them as complete values.
S3 `src/server.js:5-9` — `PORT` defaults to 3000; database/schema initialization precedes listening.
T1 `services/target/store-java/src/main/java/com/example/store/config/DatabaseConfiguration.java:28-72` — selects test/Spring/JDBC/DATABASE_URL settings, applies credential priority and configures Hikari.
T2 `services/target/store-java/src/main/java/com/example/store/config/DatabaseConfiguration.java:76-110` — builds the JDBC URL, splits raw user-info at its first colon, preserves the complete password suffix and percent-decodes while retaining literal plus signs.
T3 `services/target/store-java/src/main/resources/application.yml:1-18` — preserves the PORT/JDBC environment settings and defaults.
T4 `services/target/store-java/src/test/java/com/example/store/config/DatabaseConfigurationUrlParsingTest.java:10-30` — covers Unicode/plus/encoded-colon credentials, a raw `pa:ss` password and malformed escapes.
D1 `.conversion/issue-9/decisions.md`, `be.config` — preserve source environment names/defaults while permitting explicit target JDBC overrides.

Imports/callers: `DatabaseConfiguration` supplies the `DataSource` used by JPA. Source `createDb` constructs `pg.Pool` directly from its connection string. The raw-colon defect recorded by the prior review is repaired in current code and covered by the current regression test; it is not a current finding.
