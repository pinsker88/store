# Scaffold verification — issue-12

The target scaffold predates this slice and already contains the Spring Boot 3.5.16 / Java 21 / Gradle 9.9.4
quality configuration, full PostgreSQL schema fixture, and existing category implementation. No target scaffold
changes were needed. All resolved versions are recorded in `run.json`.

The current target digest is `51cb3201ae2ac9c860f774a6ff1af1030a784a59626d9966b0a500bd6df33354`, matching
`.conversion/issue-9/build.json`, whose final clean `bootJar` build and clean `check` were recorded as passing.

A fresh `./gradlew clean check` was attempted twice. Gradle 9.9.4 ran, but Maven Central returned HTTP 429 while
resolving existing Spring Boot plugin dependencies, so the current-run build could not be repeated. The retries
used `GRADLE_USER_HOME=/home/runner/work/_temp/store-gradle` for downloads and caches. The target sources and
configuration remain unchanged from the previously built digest.
