# ADR-001: Use the official Meshtastic SDK engine with our own transports

- **Status:** Accepted
- **Date:** 2026-12-23
- **Task:** S0-T07

## Context

All mesh access goes through the `MeshGateway` port (SDD §9). Behind it we need the PhoneAPI handshake, node database, packet correlation and remote administration. The configurable protocol profile (SDD §9.6) also requires that UUIDs, frame markers, ports and MTU are not fixed by a library.

## Options

- **A.** The engine of the [official Kotlin SDK](https://github.com/meshtastic/meshtastic-sdk) with our own transports.
- **B.** Our own engine on top of the official protocol models, `org.meshtastic:protobufs`.
- Rejected earlier: rewriting the models by hand, or using the official app as an intermediate service.

## Evidence

A JVM spike against `org.meshtastic:sdk-core:0.9.3` on Kotlin 2.5.0, with a scripted radio. All three tests passed.

| Question | Answer |
| --- | --- |
| Can we inject a transport? | Yes. `RadioTransport` is a public interface. A transport that used other frame markers on the wire (`0x11 0x22`) completed the handshake. |
| Do we see everything SDD §9.4 needs? | Yes. `RadioClient.packets` delivers whole `MeshPacket`s: `rx_snr`, `rx_rssi`, `hop_start`, `hop_limit`, channel and packet id, and the payload keeps `precision_bits`, PDOP, HDOP, satellites and altitude. `RadioClient.fromRadio` exposes every raw envelope, `queueStatus` included. |
| Can we send arbitrary packets and administration messages? | Yes. `send(MeshPacket)` kept the port, `want_ack` and `want_response`. `admin.forNode(node).getConfig(…)` obtained the session passkey of a remote node and read its position configuration. |
| Licence, size and dependencies? | GPL-3.0. About 1.3 MB for the engine and 2.6 MB for the models, before shrinking. It brings coroutines, okio, Wire, kotlinx-datetime, atomicfu and Kermit. No Ktor, SQLDelight or Google Play Services in `sdk-core`. |

```kotlin
class ProfileTransport(private val profile: Profile) : RadioTransport {
    override suspend fun send(frame: Frame) {
        val bytes = frame.bytes.toByteArray()
        link.write(byteArrayOf(profile.start1, profile.start2) + bytes.copyOfRange(2, bytes.size))
    }
    // identity, state, connect(), disconnect(), frames()
}

val client = RadioClient.Builder()
    .transport(ProfileTransport(profile))
    .storage(InMemoryStorageProvider())
    .build()
```

The tests used a simulated radio. Behaviour with real hardware is still to be verified in S4-T07.

**Update, 25 December 2026 (S9-T03).** `admin.forNode(node).getConfig(…)` works only with the neighbours of the gateway. SDK 0.9.3 sends it without `want_ack` and with `hop_limit` 0, and the firmware only gives hops to a packet of the phone when it has `want_ack` ([`Router::sendLocal`](https://github.com/meshtastic/firmware/blob/master/src/mesh/Router.cpp)). So `:core:mesh` builds that packet, with `want_ack`, and sends it with `send(MeshPacket)`. The engine still adds the session passkey and the encryption. `setConfig(…)` has `want_ack`, and outside a batch it does not have this problem. The whole exchange is tested between two nodes with the real firmware ([compatibility](../COMPATIBILITY.md#orders-to-a-collar)).

## Decision

Option **A**: the SDK engine with our own BLE and TCP transports, isolated in `:core:mesh`.

## Consequences

- S4-T02 no longer implements the handshake, frame codec, request correlation or session passkeys. It still owns the mapping to `MeshEvent`, position normalisation, deduplication and the minimum firmware check.
- The SDK uses the two fixed nonces that the firmware reserves for a staged handshake (69420 and 69421), not a random one as SDD §9.3 used to say. The SDD was corrected in version 1.2.
- Handshake timeouts are fixed inside the SDK, based on inactivity plus a total cap: 20 s and 200 s for the configuration, 30 s and 600 s for the node database. That is what REV-07 asked for, but `ProtocolProfile` cannot change them.
- `ProtocolProfile` keeps `handshakeInactivitySec` (15 s) and `handshakeMaxSec` (180 s) as an outer limit for the whole handshake (decided in S1-T04). Our own transports see every frame, so they can measure both, and they close the connection when either is exceeded. With the default values our limits always act first, and those of the SDK are only a safety net. A value above that of the SDK has no effect.
- Room stays the source of truth (ADR-004), so we use the SDK's in-memory storage. Channel keys are therefore never written to disk by the SDK.
- The SDK is pre-1.0 and may break its API in minor versions. We pin the version and update it deliberately.
- `RadioClient.fromRadio` carries channel keys. It must never be logged unredacted.
