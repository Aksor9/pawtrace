# ADR-005: Run the foreground service only during outings

- **Status:** Accepted

## Context

Receiving positions with the screen off needs a foreground service, which uses battery.

## Options

- Run the service during outings, or when the user asks to keep the connection.
- Run it all the time.

## Decision

The service lives during outings, or when the user enables it.

## Consequences

It uses less battery. Outside an outing, the connection depends on the app being in the foreground.
