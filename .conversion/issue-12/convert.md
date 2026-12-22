# Convert stage follow-up — issue-12

The converter's initial Gradle unit checks could not start because Maven Central returned HTTP 429. After confirming
the public Google Maven Central mirror returned the same artifacts, Gradle was configured for this validation run
using a temporary init script and `GRADLE_USER_HOME=/home/runner/work/_temp/store-gradle`.

The target passed `spotlessApply`, `compileJava`, `spotlessCheck`, `checkstyleMain`, and
`validate-spring-structure.mjs`. No dependencies or version pins were changed in the target. An update-order
compatibility fix was also applied: `PUT /stores/:id` first checks the store id, then validates the body, matching
the source route's 404-before-400 behavior for a missing store with invalid input.

The nine planned units are now marked `done`. The original HTTP 429 attempt remains in each unit's history.
