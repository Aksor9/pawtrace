# `:core:mesh-simulator`

Simulated gateway and scenario engine, for tests, development and the demo mode. Pure Kotlin.

`SimulatedMeshGateway` implements the same port as the real gateway. It plays a scenario: a JSON file that says
where the user and the collars are, how they move and what goes wrong. The same scenario with the same seed always
gives the same events.

## Bundled scenarios

They are in [`src/main/resources/scenarios`](src/main/resources/scenarios).

| Scenario | What happens |
| --- | --- |
| `demo` | What the demo mode shows by default: three animals, one that goes silent now and then, and one with a low battery and unknown accuracy |
| `walk` | Two animals around a user who walks along a trail |
| `lost-dog` | One animal leaves and is not heard for half an hour. The gateway remembers an old position |
| `battery-drain` | A battery runs out in less than 40 minutes |
| `gateway-flaps` | The phone loses the gateway four times |
| `herd-100` | One hundred animals |
| `bad-time` | A clock 1,024 weeks behind (the GPS week rollover), one an hour ahead and one without time |
| `duplicates` | Each packet of one collar arrives three times through different paths |
| `collar-dropped` | A collar falls off and stays in the same place |
| `factory-collar` | Two collars as they come from the factory, one moving and one at rest |

## Writing a scenario

SDD section 16.2 has an example, and `Scenario.kt` describes every field and its default. Times are in seconds from
the connection, and `timeScale` makes them go faster. A wrong or unknown field is an error that names it.
