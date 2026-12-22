---
gate: decisions
status: recorded
slice: issue-12
requested: 2026-12-22T16:52:36.803Z
decided_by: conversion-agent
decided_on: 2026-12-22T16:52:36.803Z
---

# Checkpoint: decisions for slice issue-12

## What to review

Read `decisions.md` for the stores capability decisions and package reuse evidence.

## Open risks and defaults

- Fresh Maven Central validation: HTTP 429 prevented live metadata lookup during decide. Default:
  reuse the dependencies already declared and compiled in `services/target/store-java/build.gradle.kts`;
  add no package or version change. Repository precedent issue-9 supplies the PostgreSQL 42.7.15
  BSD-2-Clause and advisory context, but it is not a fresh registry check.

## Reviewer comment

Automatic local decision. No human approval is required to continue.
