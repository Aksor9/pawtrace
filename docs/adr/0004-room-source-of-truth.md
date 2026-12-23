# ADR-004: Room is the source of truth, and we store before we show

- **Status:** Accepted

## Context

A lost position can mean a lost animal. Android may kill the process at any time.

## Options

- Write each position to the database first and let the UI observe the database.
- Keep state in memory and persist it later.

## Decision

Room is the source of truth. A received position is committed in a transaction before the UI can see it.

## Consequences

No received position is lost and the UI has one source of state. It adds a small delay, within the one-second target.
