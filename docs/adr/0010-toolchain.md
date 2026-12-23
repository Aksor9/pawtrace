# ADR-010: Use a detekt 2 pre-release and JUnit 6

- **Status:** Proposed
- **Date:** 2026-12-23

## Context

The plan asks for the latest stable versions. The latest stable detekt, 1.23.8, is built for Kotlin 2.0.21, while the project uses Kotlin 2.5.0. The plan also names JUnit 5, whose current major version is 6.

## Options

- detekt 2.0.0-alpha.8, [built and tested](https://detekt.dev/docs/introduction/compatibility) with Gradle 9.9.4, Kotlin 2.5.0 and AGP 9.5.3, the exact versions of this project.
- detekt 1.23.8, holding Kotlin back or analysing code with an older compiler.

## Decision

detekt 2.0.0-alpha.8 and JUnit Jupiter 6. detekt is a development tool and never reaches the app.

## Consequences

Custom rules use the detekt 2 API, which may still change. Kotlin, Gradle, AGP and detekt are updated together. We move to detekt 2.0.0 when it is released.
