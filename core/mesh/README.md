# `:core:mesh`

Meshtastic adapter: transports, protocol profile and mapping of packets to domain events. Generated protocol types never leave this module.

## Transports

The engine of the official SDK does the handshake and the protocol (ADR-001). This module gives it a `RadioTransport` of its own, so that every constant comes from `ProtocolProfile`:

```
RadioClient (SDK) ── ProfileTransport ── NodeLink ─┬─ TcpLink ── FrameCodec
                                                   └─ BleLink ── GattSession ── GattQueue ── Gatt ── PhoneGatt (Android)
```

- `ProfileTransport` is common to all of them: states, one new link for each connection, and the time limits of the handshake.
- `GattQueue` runs one Bluetooth operation at a time. After a timeout the connection is closed, because nobody knows what the Bluetooth stack is still doing. The time that the user takes to write the PIN does not count.
- `Gatt` is the seam for the tests: `FakeNode` fails if two operations overlap.
- `LinkFailure` says what went wrong and whether trying again makes sense. A transport never tries again by itself. When Android answers with status 133 it closes the GATT, and the connection manager waits and tries again with the settings `conn.reconnect.*`.

## Connection

- `ConnectionManager` keeps the connection until somebody ends it. The states and the waits are pure and live in `:core:domain` (`ConnectionMachine`, `reconnectDelay`). This module only gives them what happens: the link, the handshake and the phone.
- `PhoneConditions` says what the user has to solve in the phone (Bluetooth off, permission). It notices the changes, so nobody else has to watch them.
- `MeshtasticGateway` is the port that the app uses. It adds the commands (`MeshCommands`) and the configuration of nodes (`NodeAdmin`).

## Protocol

- `MeshSession` is one connection, from the first byte until it is lost. It uses the engine of the SDK with its memory storage and without its reconnection, which belongs to the app.
- `Handshake` says which gateway it is and what it needs before it can work (region, minimum firmware).
- `PacketMapper` turns packets and nodes into `MeshEvent`. It does not discard repeated positions or correct their time: ingestion does it for every gateway (`:core:domain`).
- The tests replay [captures](src/test/resources/fixtures/README.md) of what a node sends.

## Not verified yet

Without hardware (S4-T07), nobody has checked the codes that each phone gives for a wrong PIN and for an old pairing, nor the way to open the connection that is new in Android 17.
