# PawTrace — Plan de sprints para Claude Code

Este plan convierte el SDD (`docs/SDD.md`) en 15 sprints (S0–S14) con tareas pequeñas, ordenadas por dependencias y verificables. Cada tarea cita las secciones del SDD y los requisitos que cubre. Incluye las decisiones aprobadas en la revisión v1.1 (SDD §20.8), que prevalecen sobre las secciones del SDD que modifican; las tareas que las aplican citan su código (REV-xx o NF-xx).

- **Hitos:** v0.1 alfa al cerrar S4 · v0.5 beta al cerrar S9 · v1.0 al cerrar S14 (SDD §20.8).
- **Estado:** marca `[x]` en cada criterio al completarlo y la tarea con `✅` en su título. No borres tareas; si una se descarta, márcala `~~tachada~~` y explica el motivo debajo.
- **Tareas `[HUMANO]`:** requieren hardware real, salir al campo o una decisión del propietario. Claude Code prepara todo lo posible (scripts, checklists, plantillas) y se detiene para pedir el resultado.
- **Fuera de la hoja de ruta** (SDD §20.8): modo perdido comunitario, espejo propio de mapas, kit de animal perdido, curvas de nivel, importar rutas GPX, regiones predefinidas, avisos por voz, Wear OS, widget, diseño para tabletas, ayuda integrada. No los implementes.

## Mapa de la hoja de ruta

| Sprint | Tema | Hito |
| --- | --- | --- |
| S0 | Fundaciones, spike de hardware y gobierno del proyecto | |
| S1 | Dominio, geodesia, incertidumbre y registro de hardware | |
| S2 | Persistencia, ingesta y simulador | |
| S3 | Mapa en vivo con el simulador | |
| S4 | Conexión real y estado del gateway | v0.1 |
| S5 | Animales y nodos | |
| S6 | Mapas offline I: PMTiles | |
| S7 | Mapas offline II: catálogo, estilos e interfaz | |
| S8 | Alertas y salidas | |
| S9 | Búsqueda guiada y acciones remotas | v0.5 |
| S10 | Provisión y compartir | |
| S11 | Seguridad y multiusuario | |
| S12 | Actividad por animal | |
| S13 | Historial, diagnóstico, ajustes y perfiles de uso | |
| S14 | Pulido, calidad y publicación | v1.0 |

## Trazabilidad de la revisión v1.1

| Código | Dónde se implementa |
| --- | --- |
| REV-01 Incertidumbre por DOP | S1-T07, S3-T03 |
| REV-02 Flags de posición | S0-T09 (verificación), S9-T06 (tiempo de aire), S10-T01 (plantilla) |
| REV-03 Intervalo esperado efectivo | S1-T05, S8-T01 |
| REV-04 Posiciones de la base de nodos | S2-T01, S2-T06 |
| REV-05 Ubicación sin Google y batería | S3-T04, S4-T08, S12-T02 |
| REV-06 Estado "Perdido" | S1-T05 |
| REV-07 Handshake por inactividad | S1-T04, S4-T02 |
| REV-08 Declinación magnética | S3-T04 |
| REV-09 Una salida activa | S8-T04 |
| REV-10 Seguridad Bluetooth | S0-T09 (verificación), S11-T01 |
| REV-11 Multiusuario y admin keys | S11-T02 |
| REV-12 Límite de respuestas de posición | S0-T09, S9-T02 |
| REV-13 Malla compartida o aislada | S10-T02 |
| REV-14 Glifos | S3-T02, S7-T03 |
| REV-15 Fuente de elevación | S0-T10 |
| REV-16 Canal del grupo | S2-T06, S10-T04 |
| REV-17 Perfiles de uso | S13-T06 |
| REV-18 Fuentes de mapa con varias URLs | S7-T01, S14-T11 |
| REV-19 Restricciones de Android | S4-T04 |
| REV-20 Compatibilidad con firmware | S4-T09 |
| REV-21 Uso indebido | S13-T05 |
| REV-22 Spike de hardware temprano | S0-T09 |
| REV-23 División de sprints | Estructura de este plan |
| NF-02 Inmovilidad | S8-T07 |
| NF-06 Estado del gateway | S4-T08 |
| NF-10 Copia de configuración del collar | S11-T03 |
| NF-11 Registro de hardware | S1-T08, S9-T06, S10-T01 |
| NF-15 Fix GPS antes de salir | S8-T08 |
| §20.5 Proyecto de código abierto | S0-T11, S14-T07 a S14-T12 |

---

## Cómo trabajar cada tarea

1. Lee la tarea completa y las secciones del SDD que cita, incluida §20.8 si la tarea cita un código REV o NF. Si algo contradice el SDD, el SDD manda (y §20.8 manda sobre el resto del SDD); si el SDD es ambiguo, aplica la sección "Cuando dudes" de `CLAUDE.md`.
2. Comprueba que sus dependencias están marcadas ✅.
3. Escribe primero las pruebas del dominio (o al menos a la vez que el código).
4. Implementa en el módulo indicado respetando las reglas de dependencias.
5. Ejecuta `./gradlew check` (y las pruebas del módulo) hasta que todo pase.
6. Marca los criterios cumplidos en este archivo.
7. Haz un commit por tarea: `feat(<módulo>): <resumen> [S3-T02]`.

## Definición de terminado (aplica a TODAS las tareas)

- [ ] Compila y `./gradlew check` pasa en local.
- [ ] Pruebas nuevas para la lógica añadida; cobertura del módulo sin bajar de su umbral.
- [ ] Ningún texto visible fuera de `strings.xml` (es y en); ningún parámetro del Apéndice A ni de §20.8 del SDD como literal.
- [ ] Sin `TODO` sin ticket; sin código comentado.
- [ ] KDoc en la API pública nueva de módulos `core`.
- [ ] Si la tarea toca UI: estados cargando/vacío/error/contenido, accesibilidad (etiquetas, 48 dp) y capturas Roborazzi en tema claro y oscuro.
- [ ] Si la tarea cambia una función visible para el usuario (desde S3): actualiza la página correspondiente en `docs/user/`.
- [ ] Si toma una decisión de arquitectura no prevista: ADR nuevo en `docs/adr/`.

---

## S0 — Fundaciones, spike de hardware y gobierno del proyecto

**Objetivo:** repositorio compilable con todos los módulos vacíos, calidad automatizada, ADR-001 decidido y el comportamiento real de los collares verificado antes de diseñar sobre él.
**Salida:** CI en verde con `./gradlew check`; ADR-001 cerrado; informe del spike de hardware; fuente de elevación decidida.

### S0-T01 · Proyecto Gradle multimódulo y `build-logic` ✅
- **SDD:** §8.2, §8.4 · **Requisitos:** RNF-MAINT-01
- Crea el proyecto con `settings.gradle.kts`, catálogo `gradle/libs.versions.toml` (últimas versiones estables; MapLibre Android ≥ 11.7), JDK 21 toolchain, `minSdk 26`, `compileSdk`/`targetSdk` = última API estable.
- Plugins de convención en `:build-logic`: `pawtrace.android.application`, `pawtrace.android.library`, `pawtrace.android.feature` (library + Compose + Hilt + dependencias comunes de UI), `pawtrace.android.compose`, `pawtrace.kotlin.jvm`, `pawtrace.hilt`, `pawtrace.room`, `pawtrace.test.jvm` (JUnit 5), `pawtrace.test.android`.
- **Aceptación:**
  - [x] `./gradlew assembleDebug` genera un APK que arranca y muestra una pantalla vacía.
  - [x] Ningún `build.gradle.kts` de módulo repite configuración que pueda vivir en un plugin de convención.

### S0-T02 · Esqueleto de todos los módulos ✅
- **SDD:** §8.2 · **Depende de:** S0-T01
- Crea los 28 módulos de la tabla §8.2 con paquete `org.pawtrace.<módulo>` (ver "Identificadores" en `CLAUDE.md`), cada uno con un archivo marcador y su plugin de convención.
- Configura las dependencias permitidas y añade una prueba de arquitectura (Konsist o ArchUnit) que falle si: un `feature` depende de otro `feature`; `:core:domain`, `:core:model`, `:core:geo` o `:core:common` importan `android.*`, MapLibre o tipos de Meshtastic; cualquier módulo depende de `com.google.android.gms`.
- **Aceptación:**
  - [x] La prueba de arquitectura pasa y falla si se introduce una dependencia prohibida (demostrado en la propia prueba con un caso negativo).

### S0-T03 · Calidad: formato, análisis estático y cobertura ✅
- **SDD:** §16.5 · **Requisitos:** RNF-MAINT-02 · **Depende de:** S0-T02
- Spotless + ktlint, Detekt (config en `config/detekt/detekt.yml`), Android Lint (`warningsAsErrors` para las reglas de accesibilidad y textos fijos), Kover con umbrales por módulo (80 % dominio/protocolo/geo, 60 % resto).
- Tarea agregada `./gradlew check` que ejecuta todo lo anterior y las pruebas.
- **Aceptación:**
  - [x] Un archivo mal formateado o un texto fijo en un `Text("…")` hace fallar `check`.

### S0-T04 · Reglas Detekt propias ✅
- **SDD:** §2.5 (P1), §16.5 · **Depende de:** S0-T03
- Módulo `:build-logic:detekt-rules` con tres reglas: `NoHardcodedUuid` (UUID literal fuera de `DefaultProtocolProfile`), `NoSystemTime` (`System.currentTimeMillis`, `Instant.now`, `Clock.System.now` fuera del adaptador de `Clock`), `NoMagicSettings` (prohibir literales numéricos en `:core:domain` salvo 0, 1, -1 y constantes en `Defaults`).
- **Aceptación:**
  - [x] Cada regla tiene pruebas con un caso que la dispara y otro que no.

### S0-T05 · Integración continua
- **SDD:** §17.2 · **Depende de:** S0-T03
- `.github/workflows/pr.yml` (check + pruebas + artefacto de informes) y `main.yml` (lo mismo; el e2e se añade en S14). Caché de Gradle. Plantilla de PR con checklist de la definición de terminado.
- **Aceptación:**
  - [ ] Un PR de prueba ejecuta el flujo y publica los informes de Detekt, Lint y Kover.

### S0-T06 · Documentación del repositorio ✅
- **SDD:** §17.1, §18.2 · **Depende de:** S0-T01
- `README.md` (qué es, estado, cómo compilar, licencia GPL-3.0, aviso de marca, uso previsto: animales, no personas), `LICENSE` (GPL-3.0), `docs/adr/0001…0008` a partir de la tabla §18.2 (formato: contexto, opciones, decisión, consecuencias, estado), `docs/adr/README.md` con el índice, y `docs/user/README.md` como índice vacío de la documentación de usuario.
- **Aceptación:**
  - [x] Los 8 ADR existen; ADR-001 en estado "Propuesto" hasta S0-T07; ADR-007 recoge que el proveedor fusionado del sistema (`LocationManager.FUSED_PROVIDER`) está permitido por ser parte de Android, no de Google Play Services.

### S0-T07 · Spike ADR-001: SDK oficial de Meshtastic ✅
- **SDD:** §9, §18.2 (ADR-001), §18.3 · **Depende de:** S0-T02
- En una rama de spike, prueba `org.meshtastic:sdk-core` (y sus transportes) desde un test JVM:
  1. ¿Expone una interfaz de transporte que podamos implementar (para inyectar UUID y marcos desde `ProtocolProfile`)?
  2. ¿Permite acceder a `FromRadio` crudo o al menos a todos los eventos que necesita §9.4 (posición con `precision_bits`, PDOP/HDOP, `rx_snr`, `rx_rssi`, `hop_start`/`hop_limit`, canal, `queueStatus`, respuestas admin con `session_passkey`)?
  3. ¿Permite enviar `MeshPacket` arbitrarios (puerto, `want_response`, `want_ack`) y `AdminMessage`?
  4. ¿Licencia, tamaño, dependencias transitivas (Ktor, SQLDelight…) aceptables y sin Google Play Services?
- Documenta hallazgos y la decisión en ADR-001: **(A)** motor del SDK con transportes propios, o **(B)** motor propio sobre `org.meshtastic:protobufs` (Wire).
- **Aceptación:**
  - [x] ADR-001 en estado "Aceptado" con la opción elegida y evidencias (fragmentos de código del spike).
  - [x] Si se elige (B), el plan de S4 no cambia; si se elige (A), anota en S4-T02 qué partes desaparecen.

### S0-T08 · `:core:common` ✅
- **SDD:** §8.5 · **Depende de:** S0-T02
- `AppResult<T>` (sealed: `Ok`, `Err`), `AppError` (jerarquía sellada con `code: String` estable, `messageRes` abstracto como clave, `suggestedAction`), `Clock` (interfaz + `SystemClock` en el adaptador Android, `FakeClock` en `:core:testing`), `DispatcherProvider`, `Logger` (interfaz con niveles y enmascarado de secretos; implementación con búfer circular en S13).
- **Aceptación:**
  - [x] Pruebas de `AppResult` (map, flatMap, recover) y del enmascarado (`Logger` nunca imprime un valor registrado como secreto).

### S0-T09 · `[HUMANO]` Spike de hardware de los collares
- **SDD:** §9.5, §9.8, §20.8 · **Origen:** REV-22, REV-02, REV-10, REV-12 · **Depende de:** S0-T01
- Claude Code prepara `docs/testing/hardware-spike.md` con el protocolo y una plantilla de resultados, y los comandos de la CLI oficial de Meshtastic necesarios para cada prueba. El propietario ejecuta las pruebas con un SenseCAP T1000-E (collar) y un LilyGO T-Beam Supreme (gateway) y rellena los resultados.
- Pruebas, por modelo:
  1. Aviso por campana con zumbador: ¿suena al recibir un mensaje con el carácter de campana?
  2. Rol `TRACKER`: ¿recibe y aplica comandos de administración remota entre dos envíos de posición? ¿Con qué ajustes de ahorro de energía?
  3. Peticiones de posición: ¿responde siempre o hay un límite de frecuencia? ¿Cuál?
  4. Flags de posición: con ALTITUDE, DOP, SATINVIEW, SPEED, HEADING y TIMESTAMP activados, ¿llegan todos los campos? Tamaño del paquete resultante.
  5. Bluetooth: modos disponibles (PIN aleatorio, PIN fijo, desactivado) y cómo se administra el nodo en cada uno.
  6. Autonomía real del collar en los perfiles normal (60 s), salida (30 s) y búsqueda (15 s).
- **Aceptación:**
  - [ ] Resultados anotados y convertidos en datos del registro de hardware (S1-T08) y, si contradicen el SDD, en un ADR y una propuesta de corrección.

### S0-T10 · `[HUMANO]` Fuente de elevación
- **SDD:** §12.4, §20.2 · **Origen:** REV-15 · **Depende de:** —
- Claude Code investiga y presenta 2–3 fuentes de elevación (formato, licencia, condiciones de descarga, cobertura, tamaño por región) en `docs/adr/0009-elevation-source.md` con estado "Propuesto". El propietario elige.
- **Aceptación:**
  - [ ] ADR-009 aceptado con la fuente elegida, o con la decisión de usar solo PMTiles de elevación importados por el usuario.

### S0-T11 · Gobierno del proyecto y cadena de suministro
- **SDD:** §20.5 · **Depende de:** S0-T05
- `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `SECURITY.md` (proceso de divulgación de vulnerabilidades), plantillas de incidencias (fallo, propuesta, hardware nuevo), política de versiones y soporte en `docs/RELEASES.md`.
- Verificación de dependencias de Gradle (`gradle/verification-metadata.xml`) y Renovate configurado (agrupación por ecosistema, sin fusión automática de dependencias mayores).
- **Aceptación:**
  - [ ] Una dependencia con suma de comprobación alterada hace fallar la compilación en CI.

---

## S1 — Dominio, geodesia, incertidumbre y registro de hardware

**Objetivo:** modelo de dominio, ajustes, perfil de protocolo y reglas puras, sin Android.
**Salida:** dominio con ≥ 80 % de cobertura.

### S1-T01 · Modelo de dominio
- **SDD:** §10, §3 · **Depende de:** S0-T08
- Value classes: `SubjectId`, `NodeNum`, `OutingId`, `GatewayId`, `RuleId`, `RegionId`. Tipos: `LatLonE7` (con conversión a grados), `Subject`, `Species`, `SubjectGroup`, `Node`, `NodeAssignment`, `PositionFix` (con `source`: RADIO, NODEDB, SIMULATED; y canal), `Telemetry`, `Outing`, `AlertRule` (sealed por tipo §13.1, incluido `IMMOBILE`), `AlertEvent`, `Geofence`, `UserMarker`, `Gateway`, `GatewayTarget`, `MapSource` (con lista ordenada de URLs), `OfflineRegion`.
- **Aceptación:**
  - [ ] Validaciones en constructores (`require`) para rangos (latitud ±90, longitud ±180, colores ARGB, nombres no vacíos).

### S1-T02 · `:core:geo`
- **SDD:** §8.2 · **Requisitos:** RF-MAP-09, RF-MAP-10, RF-ALR-05 · **Depende de:** S1-T01
- Distancia (Vincenty o Karney, con fallback haversine), rumbo inicial, punto destino, conversión WGS84↔UTM (incluidas zonas especiales de Noruega/Svalbard), formato decimal y GMS, punto en polígono (con agujeros), simplificación Douglas–Peucker.
- **Aceptación:**
  - [ ] Pruebas con valores de referencia publicados (distancias conocidas, coordenadas UTM de vértices geodésicos) con error < 0,5 % y < 1 m respectivamente.
  - [ ] Pruebas basadas en propiedades: `distance(a,b) == distance(b,a)`, `distance(a,a) == 0`, ida y vuelta UTM.

### S1-T03 · Ajustes: `AppSettings` y `Defaults`
- **SDD:** Apéndice A, §20.8 · **Requisitos:** RF-CFG-01 · **Depende de:** S1-T01
- `AppSettings` con TODAS las claves del Apéndice A más las nuevas o cambiadas de §20.8 (las sustituidas, como `fresh.staleAfterSec`, no existen); `Defaults` como única fuente de valores por defecto; `SettingsSchema` declarativo (clave, tipo, rango, valor por defecto, ámbito, si admite valor por animal) que luego generará la UI de ajustes (S13-T03).
- Resolución por animal: `EffectiveSubjectSettings` que combina el valor del animal con el global e indica el origen.
- **Aceptación:**
  - [ ] Prueba que recorre la lista de claves del Apéndice A y de §20.8 (en un recurso de prueba) y verifica valor y rango en `SettingsSchema`.

### S1-T04 · Perfil de protocolo
- **SDD:** §9.6, §20.8 · **Requisitos:** RF-CFG-05 · **Origen:** REV-07 · **Depende de:** S1-T01
- `ProtocolProfile` serializable (kotlinx.serialization), validador (formato UUID, rangos), `DefaultProtocolProfile` cargado desde un JSON de recursos con los valores de §9.6 (el ÚNICO lugar donde aparecen los UUID). El tiempo límite del handshake son dos campos: inactividad (15 s) y máximo total (180 s).
- **Aceptación:**
  - [ ] Ida y vuelta JSON; perfiles inválidos devuelven `AppError` con el campo exacto.

### S1-T05 · Frescura con intervalo esperado efectivo
- **SDD:** §11.2, §20.1, §20.8 · **Requisitos:** RF-MAP-02 · **Origen:** REV-03, REV-06 · **Depende de:** S1-T03
- `EffectiveIntervalResolver`: intervalo esperado = el del perfil de intervalo confirmado del collar (§9.8; hasta S9 solo existe el normal); si el collar no está provisionado, la mediana de los últimos `fresh.observedIntervalFixes` intervalos observados.
- `FreshnessCalculator` (función pura): umbral de caducidad = máx(`fresh.minStaleAfterSec`, `fresh.staleAfterIntervals` × intervalo efectivo); umbral de pérdida análogo con `fresh.lostAfterIntervals` y `fresh.minLostAfterSec`. "Perdido" solo con alerta crítica activa o marca manual (no al superar la correa con severidad de aviso).
- `FreshnessTicker` (Flow que emite cada `fresh.tickSec`).
- **Aceptación:**
  - [ ] Pruebas de todas las transiciones de §11.2 corregidas por REV-06, con `FakeClock`, incluida hora aproximada.
  - [ ] Un collar de fábrica parado (un envío cada 15 min) no pasa a "Caducado" mientras sigue su ritmo; un collar en modo búsqueda (15 s) pasa a "Retrasado" en menos de 1 min sin señal.

### S1-T06 · Puertos del dominio
- **SDD:** §8.1, §9.1 · **Depende de:** S1-T01
- Interfaces: `MeshGateway`, `SubjectRepository`, `NodeRepository`, `PositionRepository`, `TelemetryRepository`, `OutingRepository`, `AlertRepository`, `SettingsRepository`, `SecretStore`, `LocationSource`, `HeadingSource`, `Notifier`, `MapRegionStore`, `MapSourceRegistry`, `HardwareRegistry`. `MeshEvent` sellado.
- Fakes en memoria de todos en `:core:testing`.
- **Aceptación:**
  - [ ] Cada fake tiene una prueba de contrato compartida que luego reutilizarán las implementaciones reales (patrón "contract test").

### S1-T07 · Incertidumbre de la posición
- **SDD:** §20.1 · **Requisitos:** RF-MAP-05 · **Origen:** REV-01 · **Depende de:** S1-T02, S1-T03
- `PositionUncertainty` (función pura): si el paquete trae DOP, radio = DOP × `pos.uereM`; si `precision_bits` < 32, se suma el radio del truncado de privacidad; sin datos, resultado "desconocida" (no un número inventado).
- **Aceptación:**
  - [ ] Pruebas con DOP presente y ausente, precisión completa y truncada, y combinaciones.
  - [ ] Ningún código usa `precision_bits` como estimación del error del GPS.

### S1-T08 · Registro de hardware
- **SDD:** §20.8 · **Requisitos:** RF-PRV-07 · **Origen:** NF-11 · **Depende de:** S1-T06
- Esquema JSON versionado por modelo (`hwModel` de Meshtastic): zumbador sí/no, radio escucha entre envíos con el rol de rastreador sí/no, flags de posición admitidos, curva de batería (voltaje → %), capacidad de batería, límite conocido de respuestas de posición, modos Bluetooth admitidos. Registro incluido en recursos con los datos del spike S0-T09; modelo desconocido = capacidades conservadoras.
- **Aceptación:**
  - [ ] Añadir un modelo de prueba solo requiere un archivo JSON (prueba que lo carga sin cambiar código).
  - [ ] Un JSON inválido se rechaza con un error que indica el campo.

---

## S2 — Persistencia, ingesta y simulador

**Objetivo:** datos que fluyen del simulador a Room sin perder nada.
**Salida:** prueba de integración simulador → Room en verde; estrés de 10.000 paquetes sin pérdidas.

### S2-T01 · Room v1
- **SDD:** §10.1–§10.3, §10.5, §20.1 · **Origen:** REV-04 · **Depende de:** S1-T01
- Entidades, DAOs, índices y exportación de esquema a `core/database/schemas/`. WAL activado. Conversores para `Instant` y value classes.
- `POSITION_FIX` incluye `source` y `channelIndex`/`channelHash`. Deduplicación persistente con dos índices únicos parciales: (`nodeNum`, `packetId`) cuando hay ID de paquete, y (`nodeNum`, `fixTime`, `latE7`, `lonE7`) cuando no lo hay (en SQLite los `NULL` no colisionan en un índice único).
- **Aceptación:**
  - [ ] Pruebas de DAO con Room en memoria (Robolectric) para cada consulta usada por el dominio, incluida la deduplicación sin `packetId`.

### S2-T02 · Repositorios
- **SDD:** §8.1, ADR-004 · **Requisitos:** RNF-REL-01 · **Depende de:** S2-T01, S1-T06
- Implementaciones de los puertos sobre Room. `PositionRepository.ingest(fix)` en una transacción: inserta la posición (ignorando duplicados por índice único), actualiza el nodo y devuelve si era nueva.
- **Aceptación:**
  - [ ] Pasan las pruebas de contrato de S1-T06.

### S2-T03 · DataStore y secretos
- **SDD:** §15.2, §10.2 · **Requisitos:** RNF-SEC-01 · **Depende de:** S1-T03
- `SettingsRepository` sobre DataStore (serializador JSON con migración de versiones). `SecretStore` con clave AES-GCM en Android Keystore; los secretos se guardan cifrados en un archivo propio excluido de copias de seguridad (`data_extraction_rules.xml`).
- **Aceptación:**
  - [ ] Prueba instrumentada (o Robolectric con Keystore simulado) de ida y vuelta; reglas de copia verificadas en el manifiesto.

### S2-T04 · Simulador de malla
- **SDD:** §16.2 · **Requisitos:** RF-SIM-01, RF-SIM-02 · **Depende de:** S1-T06, S1-T02
- `:core:mesh-simulator`: parser de escenarios JSON, motor determinista (semilla), trayectorias (`random_walk`, `geojson_route`, `static`), batería, eventos (`signal_loss`, `node_reboot`, `public_key_change`, `duplicate_paths`, `bad_time`, `collar_dropped`, `smart_broadcast`), respuestas a comandos, factor de tiempo, posiciones de la base de nodos en el handshake. Implementa `MeshGateway`.
- **Aceptación:**
  - [ ] Mismo escenario + misma semilla ⇒ misma secuencia de eventos (prueba de determinismo).

### S2-T05 · Escenarios incluidos
- **SDD:** §16.2 · **Depende de:** S2-T04
- `walk.json`, `lost-dog.json`, `battery-drain.json`, `gateway-flaps.json`, `herd-100.json`, `bad-time.json`, `duplicates.json`, `collar-dropped.json`, `factory-collar.json` (envío inteligente de fábrica) en recursos.
- **Aceptación:**
  - [ ] Cada escenario carga y produce eventos en una prueba.

### S2-T06 · Pipeline de ingesta
- **SDD:** §9.4, §11.3, §20.1 · **Requisitos:** RF-NOD-01, RF-SAL-02 · **Origen:** REV-04, REV-16 · **Depende de:** S2-T02, S2-T04
- `IngestionPipeline` en `:core:domain`: consumidor secuencial de `MeshEvent`, validación, normalización de hora (`pos.timeSkewToleranceSec`), deduplicación en ventana (`pos.dedupWindowSec`), resolución del animal por asignación activa, persistencia primero.
- Posiciones con `source = NODEDB` (las que llegan en `node_info` durante el handshake): usan la hora del fix y nunca la de recepción, no disparan ni resuelven alertas y no cuentan como recepción reciente.
- Filtro por canal: solo se atribuyen a animales las posiciones del canal del grupo; el resto queda en diagnóstico.
- **Aceptación:**
  - [ ] Pruebas para cada rama del diagrama §11.3 y para posiciones de la base de nodos antiguas (un animal perdido no aparece "en vivo" tras reconectar).

### S2-T07 · Prueba de estrés de ingesta
- **Requisitos:** RNF-REL-01 · **Depende de:** S2-T06
- 10.000 paquetes del simulador (con duplicados) a máxima velocidad.
- **Aceptación:**
  - [ ] Número de posiciones únicas en Room = número de posiciones únicas generadas.

---

## S3 — Mapa en vivo (con simulador)

**Objetivo:** ver animales moviéndose en un mapa en modo demo.
**Salida:** modo demo de punta a punta, con estados de frescura visibles.

### S3-T01 · Sistema de diseño
- **SDD:** §14.4 · **Requisitos:** RF-CFG-03, RNF-A11Y-01..04 · **Depende de:** S0-T02
- Temas claro, oscuro, alto contraste y nocturno; tipografía con cifras tabulares; tokens de espaciado; componentes: `StatusChip`, `SubjectRow`, `BigNumber`, `FreshnessBadge`, `ActionButtonLarge` (≥ 56 dp), `EmptyState`, `ErrorState`, `SkeletonList`.
- **Aceptación:**
  - [ ] Capturas Roborazzi de cada componente en los 4 temas y con fuente al 200 %.

### S3-T02 · Componente de mapa
- **SDD:** §12.6, §20.2 · **Requisitos:** RF-MAP-12 · **Origen:** REV-14 · **Depende de:** S3-T01
- `:core:map-ui`: wrapper Compose de `MapView` de MapLibre con ciclo de vida correcto; `StyleComposer` inicial que genera un estilo sin regiones (fondo neutro + cuadrícula + escala) con glifos y sprites desde `asset://`. Solo se empaquetan glifos latinos, griegos y cirílicos (licencia compatible, por ejemplo OFL).
- **Aceptación:**
  - [ ] El mapa se muestra sin red y sin regiones; no hay peticiones de red (verificado con un interceptor de prueba o modo avión en el emulador).
  - [ ] El tamaño de los glifos empaquetados se documenta en el ADR-002.

### S3-T03 · Capas de animales, incertidumbre, rastros y usuario
- **SDD:** §11.2, §14.3 · **Requisitos:** RF-MAP-01..05 · **Origen:** REV-01 · **Depende de:** S3-T02, S1-T05, S1-T07
- Fuentes GeoJSON y capas con estilo dirigido por datos (color del animal, frescura → opacidad, contorno discontinuo, insignia). Círculo de incertidumbre con `PositionUncertainty`; sin datos, no se dibuja círculo y la ficha dice "precisión desconocida". Agrupación de marcadores superpuestos. Rastro simplificado con `pos.trackSimplifyToleranceM`.
- **Aceptación:**
  - [ ] 60 fps con `herd-100.json` en el emulador de referencia (medido con macrobenchmark o `FrameMetrics`).

### S3-T04 · Ubicación y orientación del móvil (sin Google)
- **SDD:** §8.2, ADR-007, §20.1 · **Requisitos:** RF-MAP-03, RNF-BAT-02/03 · **Origen:** REV-05, REV-08 · **Depende de:** S1-T06
- `LocationSource` con `LocationManager`: `FUSED_PROVIDER` del sistema en Android 12+ y `GPS_PROVIDER` en versiones anteriores, con `minTime` y `minDistance` adaptados al uso (navegación, mapa visible, pantalla apagada). Nunca el proveedor de red como requisito.
- `HeadingSource` con el sensor de vector de rotación, corrección de declinación magnética con `GeomagneticField` (sin conexión) y detección de descalibración.
- **Aceptación:**
  - [ ] Los sensores se liberan al salir de las pantallas que los usan (prueba con un registro de suscripciones).
  - [ ] Prueba de la declinación con valores de referencia del modelo geomagnético para dos puntos.
  - [ ] Ninguna clase importa `com.google.android.gms` (prueba de arquitectura de S0-T02).

### S3-T05 · Pantalla de mapa
- **SDD:** §14.3 · **Requisitos:** RF-MAP-06, RF-MAP-07, RF-CON-07 · **Depende de:** S3-T03, S3-T04
- Barra de estado, panel inferior con la lista ordenable, botones flotantes, tarjeta al tocar un marcador. `MapViewModel` con `UiState`/`UiEvent`/`UiEffect`.
- **Aceptación:**
  - [ ] Pruebas de UI: tocar una fila centra el animal; el panel en reposo muestra el animal en peor estado.

### S3-T06 · Onboarding: ruta demo
- **SDD:** UJ-01 · **Requisitos:** RF-SIM-03 · **Depende de:** S3-T05, S2-T05
- Bienvenida, descargo de responsabilidad (§15.4), botón "Probar en modo demo" que activa el simulador; franja "Datos simulados" global.
- **Aceptación:**
  - [ ] Prueba e2e en emulador: primer arranque → demo → mapa con animales moviéndose.

### S3-T07 · Navegación principal
- **SDD:** §14.1 · **Depende de:** S3-T05
- Barra inferior (Mapa, Animales, Salidas, Más) y rutas tipadas en `:app`; pantallas aún no implementadas muestran un `EmptyState` "Próximamente" (solo en compilaciones de depuración).
- **Aceptación:**
  - [ ] La navegación conserva el estado de cada pestaña.

---

## S4 — Conexión real y estado del gateway

**Objetivo:** gateway real por BLE y TCP alimentando el mapa.
**Salida:** **v0.1 alfa interna**.

### S4-T01 · Transportes BLE y TCP
- **SDD:** §9.2, §9.6 · **Requisitos:** RF-CON-01..03 · **Depende de:** S1-T04, S0-T07
- BLE: cola GATT serializada con tiempo límite por operación, MTU, notificaciones de `FromNum`, bucle de lectura de `FromRadio`, emparejamiento, tratamiento del estado 133 (cerrar, esperar, reintentar). TCP: marcos con bytes de inicio y longitud del perfil. Todo parametrizado por `ProtocolProfile`.
- **Aceptación:**
  - [ ] Pruebas unitarias del marco TCP (incluidos marcos partidos y basura entre marcos) y de la cola GATT con un `BluetoothGatt` falso.

### S4-T02 · Motor de protocolo
- **ADR-001 (opción A):** el handshake, el códec de marcos, la correlación de respuestas y las claves de sesión los resuelve el SDK oficial. Quedan aquí el mapeo a `MeshEvent`, la normalización, la deduplicación y la comprobación del firmware mínimo.
- **SDD:** §9.3, §9.4, §20.8 · **Origen:** REV-07 · **Depende de:** S4-T01
- Según ADR-001: handshake con nonce, decodificación de `FromRadio`, mapeo a `MeshEvent`. Los tipos generados del protocolo no salen de `:core:mesh`. Tiempo límite del handshake por inactividad y máximo total, según el perfil.
- **Aceptación:**
  - [ ] Pruebas de contrato con archivos de referencia en `core/mesh/src/test/resources/fixtures/` (al principio generados con el simulador; S4-T07 añade capturas reales).
  - [ ] Un handshake lento pero continuo (500 nodos) no expira; uno que se detiene, sí.

### S4-T03 · `ConnectionManager`
- **SDD:** §11.1 · **Requisitos:** RF-CON-05..08 · **Depende de:** S4-T02
- Máquina de estados pura + adaptador; espera exponencial con `conn.reconnect.*`; eventos del sistema (Bluetooth on/off, permisos) como entradas.
- **Aceptación:**
  - [ ] Pruebas de todas las transiciones de §11.1 y de que las inválidas se ignoran y registran.

### S4-T04 · Servicio en primer plano y restricciones de Android
- **SDD:** §8.3, ADR-005, §15.1, §20.3 · **Requisitos:** RF-CON-09, RF-SAL-05, RNF-REL-02 · **Origen:** REV-19 · **Depende de:** S4-T03
- `MeshForegroundService` con tipos `connectedDevice|location`, notificación persistente (canal `service_status`) con resumen, arranque/parada según ADR-005, recuperación tras muerte del proceso.
- Verifica en Android 12, 14 y la última versión qué escenarios permiten reiniciar el servicio desde segundo plano (muerte del proceso, reinicio del móvil, actualización de la app). Donde no esté permitido: notificación "Toca para reanudar el seguimiento" y registro del hueco de datos.
- **Aceptación:**
  - [ ] Prueba instrumentada: matar el proceso durante una sesión simulada y comprobar que se restablece en < 10 s o que aparece la notificación de reanudar.
  - [ ] Resultados por versión de Android documentados en `docs/testing/android-background.md`.

### S4-T05 · Pantalla de gateways
- **SDD:** §14.2 · **Requisitos:** RF-CON-01..05, RF-CON-10 · **Depende de:** S4-T03
- Búsqueda BLE, conexión con PIN y mensajes específicos, gateways guardados, predeterminado, alta manual TCP (host, puerto) y olvidar.
- **Aceptación:**
  - [ ] Pruebas de UI con un `MeshGateway` falso para cada error tipificado.

### S4-T06 · Onboarding: ruta real
- **SDD:** UJ-01 · **Requisitos:** RF-CON-08 · **Depende de:** S4-T05
- Permisos en contexto (§15.1), selección de transporte, conexión, validación de región/firmware/canal con mensajes claros.
- **Aceptación:**
  - [ ] Cada permiso denegado lleva a la explicación y degradación descritas en §15.1.

### S4-T07 · `[HUMANO]` Prueba con hardware y capturas
- **SDD:** §16.1 · **Depende de:** S4-T06
- Claude Code prepara: modo de captura en diagnóstico que guarda `FromRadio` crudo a archivo, y un checklist en `docs/testing/hardware-checklist.md`.
- El propietario conecta un T-Beam Supreme (gateway) y un T1000-E, sigue el checklist y aporta las capturas.
- **Aceptación:**
  - [ ] Capturas añadidas como fixtures y pruebas de contrato en verde con ellas.

### S4-T08 · Estado del gateway y GPS de respaldo
- **SDD:** §20.8 · **Requisitos:** RF-CON-11 · **Origen:** NF-06, REV-05 · **Depende de:** S4-T03, S3-T05
- Barra de estado con batería y uso del canal del gateway (telemetría propia del gateway), con aviso de batería baja.
- Si el gateway tiene GPS y `loc.useGatewayGps` lo permite, su posición sirve de respaldo de la del usuario (sin GPS en el móvil o con el ahorro de batería activado), marcada como tal en la interfaz y en la correa virtual.
- **Aceptación:**
  - [ ] Prueba con el simulador: sin posición del móvil, la correa virtual usa la del gateway y lo indica.

### S4-T09 · Matriz de compatibilidad con el firmware
- **SDD:** §9.7, §20.3 · **Origen:** REV-20 · **Depende de:** S4-T02
- `docs/COMPATIBILITY.md` con versiones de firmware y modelos probados. Investiga si el demonio Linux de Meshtastic (`meshtasticd`) en modo simulado sirve para pruebas de integración por TCP en CI; si sirve, flujo nocturno `nightly-firmware.yml` contra la última versión publicada; si no, documenta por qué en un ADR.
- La app avisa si el firmware de un nodo es más nuevo que la última versión probada o más antiguo que el mínimo.
- **Aceptación:**
  - [ ] Decisión documentada y, si procede, flujo nocturno en verde.

---

## S5 — Animales y nodos

**Objetivo:** gestión completa de animales, nodos y asignaciones.
**Salida:** 100 animales sin degradación.

### S5-T01 · Lista y edición de animales
- **SDD:** §14.2 · **Requisitos:** RF-ANI-01, RF-ANI-03, RF-ANI-06 · **Depende de:** S3-T07, S2-T02
- Formulario con nombre, especie (catálogo editable con especies iniciales en recursos), selector de color con comprobación de contraste ≥ 3:1, set de iconos, foto (Photo Picker), notas, identificación; parámetros heredados mostrando el origen.
- **Aceptación:**
  - [ ] Pruebas de validación y de herencia de valores.

### S5-T02 · Nodos y asignación
- **Requisitos:** RF-NOD-01..03, RF-ANI-02 · **Depende de:** S5-T01
- Lista de nodos con filtros, asignar/reasignar con historial, ocultar nodos ajenos, retención corta de nodos no asignados (`retention.unassignedNodesHours`).
- **Aceptación:**
  - [ ] Reasignar un collar no cambia el `subjectId` de las posiciones antiguas.

### S5-T03 · Grupos y archivado
- **Requisitos:** RF-ANI-04, RF-ANI-05 · **Depende de:** S5-T01
- **Aceptación:**
  - [ ] Un animal archivado desaparece del mapa y sigue en el historial.

### S5-T04 · Fijación de clave pública
- **SDD:** §15.2 · **Depende de:** S5-T02
- Si cambia la clave pública de un nodo asignado, se marca, se avisa y se pide confirmación antes de seguir atribuyendo posiciones al animal.
- **Aceptación:**
  - [ ] Prueba con el evento `public_key_change` del simulador.

### S5-T05 · Ficha técnica del nodo (C)
- **Requisitos:** RF-NOD-04 · **Depende de:** S5-T02, S1-T08
- Incluye las capacidades del modelo según el registro de hardware.

---

## S6 — Mapas offline I: PMTiles

**Objetivo:** leer, escribir y extraer archivos PMTiles en Kotlin puro.
**Salida:** extracción de una región de prueba reanudable y validada.

### S6-T01 · Lector PMTiles
- **SDD:** §12.2 · **Depende de:** S0-T02
- Kotlin puro en `:core:maps` (subpaquete sin Android): cabecera v3, directorios comprimidos, IDs de tesela (curva de Hilbert), búsqueda de tesela; comprobación de límites en cada lectura.
- **Aceptación:**
  - [ ] Pruebas con archivos PMTiles pequeños de referencia en `src/test/resources`.
  - [ ] Fuzzing: 100.000 entradas sin excepciones no controladas (RNF-REL-03).

### S6-T02 · Escritor PMTiles
- **Depende de:** S6-T01
- **Aceptación:**
  - [ ] Archivo escrito → leído por el lector propio y validado con `pmtiles verify` en CI (descargar el binario de go-pmtiles en el flujo).

### S6-T03 · `PmtilesExtractor`
- **SDD:** §12.2, §12.5, §11.5 · **Requisitos:** RF-OFF-02..04 · **Depende de:** S6-T02
- Rangos HTTP, cálculo exacto del tamaño antes de descargar, agrupación de rangos contiguos, concurrencia `maps.downloadConcurrency`, diario de progreso para reanudar, escritura en temporal y movimiento atómico.
- **Aceptación:**
  - [ ] Pruebas con MockWebServer: corte a mitad y reanudación; servidor que no admite rangos → `AppError` claro.

### S6-T04 · `XyzTileDownloader`
- **Requisitos:** RF-OFF-03 · **Depende de:** S6-T02
- `User-Agent` identificable, respeto de la política (zoom máximo, bytes máximos), concurrencia limitada, reintentos.
- **Aceptación:**
  - [ ] Nunca supera la política (prueba que intenta superarla).

---

## S7 — Mapas offline II: catálogo, estilos e interfaz

**Objetivo:** descargar, importar y renderizar regiones sin red.
**Salida:** región descargada visible en modo avión.

### S7-T01 · Catálogo de fuentes con varias URLs
- **SDD:** §12.3, §12.4, §20.8 · **Requisitos:** RF-OFF-01, RF-OFF-08 · **Origen:** REV-18 · **Depende de:** S6-T03
- Esquema versionado con una lista ordenada de URLs por fuente (si la primera falla o no tiene la versión, se prueba la siguiente), catálogo incluido (solo Protomaps activo por defecto), actualización desde `maps.catalogUrl`, fuentes del usuario con aceptación explícita de condiciones, `versionResolver` `DATE_TEMPLATE`, claves de API en `SecretStore`. Sin espejo propio del proyecto.
- **Aceptación:**
  - [ ] Catálogo inválido rechazado conservando el anterior.
  - [ ] Prueba con MockWebServer: la primera URL devuelve error y la descarga usa la segunda.

### S7-T02 · `RegionStore` y trabajador de descargas
- **SDD:** §11.5 · **Requisitos:** RF-OFF-04, RF-OFF-06 · **Depende de:** S7-T01
- WorkManager con restricciones de red y almacenamiento, notificación de progreso, estados de §11.5, verificación de integridad, cuotas (`maps.maxStorageMb`, `maps.freeSpaceMarginMb`).
- **Aceptación:**
  - [ ] Pruebas de cada transición de §11.5 con `WorkManagerTestInitHelper`.

### S7-T03 · `StyleComposer` completo
- **SDD:** §12.6, §20.2 · **Requisitos:** RF-OFF-07, RF-OFF-09 · **Origen:** REV-14 · **Depende de:** S7-T02, S3-T02, S0-T10
- Plantillas de estilo por `styleFamily` y tema, una fuente por región activa con `pmtiles://file://`, activación por intersección con la vista, capa de relieve `raster-dem` declarada en el JSON con la fuente elegida en ADR-009. Glifos de alfabetos no incluidos en el APK: se descargan junto con la región cuando la región los necesita.
- **Aceptación:**
  - [ ] Prueba en emulador en modo avión con una región de prueba incluida en los recursos de test.

### S7-T04 · Pantallas de mapas offline
- **SDD:** UJ-03, §14.2 · **Requisitos:** RF-OFF-02, RF-OFF-05, RF-OFF-06 · **Depende de:** S7-T03
- Lista con tamaños, selector de área (rectángulo, vista actual, radio), zoom, estimación, importar `.pmtiles` por SAF, actualizar, borrar, uso de espacio.
- **Aceptación:**
  - [ ] Pruebas de UI de la estimación y de los avisos de límite.

---

## S8 — Alertas y salidas

**Objetivo:** alertas fiables, salidas con lista de comprobación y detección de inmovilidad.
**Salida:** alertas con pantalla apagada verificadas.

### S8-T01 · Motor de alertas
- **SDD:** §13.1–§13.3, §13.5, §20.1 · **Requisitos:** RF-ALR-01..06, RF-ALR-08 · **Origen:** REV-03 · **Depende de:** S2-T06, S1-T05
- Función pura de evaluación; ciclo de vida de §13.2 (pendiente, histéresis, enfriamiento, escalado); entradas degradadas de §13.5. `STALE_POSITION` usa los umbrales de `FreshnessCalculator` (intervalo efectivo), nunca segundos fijos.
- **Aceptación:**
  - [ ] Pruebas de cada tipo de regla y de cada transición con `FakeClock`; una posición oscilando en el umbral genera una sola alerta.
  - [ ] El escenario `factory-collar.json` no genera alertas de "sin señal" mientras el collar sigue su ritmo.

### S8-T02 · Notificaciones
- **SDD:** §13.4 · **Requisitos:** RF-ALR-07, RF-ALR-09, RF-ALR-10 · **Depende de:** S8-T01
- Canales por severidad, repetición de críticas, acciones rápidas (Reconocer, Ver en el mapa, Pedir posición), pantalla completa opcional, enlace a ajustes del canal.
- **Aceptación:**
  - [ ] Pruebas Robolectric de creación de canales y de acciones.

### S8-T03 · Pantallas de alertas
- **Requisitos:** RF-ALR-01..05, RF-ALR-09, RF-ALR-11 · **Depende de:** S8-T02
- Editor de reglas por tipo y alcance (todos, grupos, animales), registro, reconocer.

### S8-T04 · Salidas
- **SDD:** UJ-04, §11.4, §20.1 · **Requisitos:** RF-SAL-01, RF-SAL-03, RF-SAL-05 · **Origen:** REV-09 · **Depende de:** S8-T01, S4-T04
- Ciclo de vida, lista de comprobación con semáforo, inicio/fin acoplado al servicio, resumen. Una sola salida activa a la vez; al iniciar, opción de incluir los últimos `outing.includePreviousMin` minutos.
- **Aceptación:**
  - [ ] La lista refleja el estado real (pruebas con fakes de cada punto).
  - [ ] No se puede iniciar una segunda salida con otra activa.

### S8-T05 · Geovallas
- **Requisitos:** RF-ALR-05, RF-MAP-08, RF-MAP-11 · **Depende de:** S8-T03
- Dibujo en el mapa e importación GeoJSON; marcadores del usuario como centro.

### S8-T06 · `[HUMANO]` Alertas con pantalla apagada
- **SDD:** §16.3 · **Depende de:** S8-T04
- Checklist en `docs/testing/field-alerts.md` para Pixel, Samsung y Xiaomi.
- **Aceptación:**
  - [ ] Resultados anotados; fallos convertidos en tareas.

### S8-T07 · Alerta de inmovilidad prolongada
- **SDD:** §13, §20.8 · **Requisitos:** RF-ALR-11 · **Origen:** NF-02 · **Depende de:** S8-T01
- Regla `IMMOBILE`: todas las posiciones de los últimos `alert.immobile.durationMin` minutos dentro de un radio de `alert.immobile.radiusM` (teniendo en cuenta la incertidumbre) y el animal a más de `alert.immobile.minDistanceFromUserM` del usuario. Mensaje: "Luna lleva 25 min sin moverse a 1,2 km. Puede haber perdido el collar o necesitar ayuda."
- **Aceptación:**
  - [ ] Detecta el escenario `collar-dropped.json`; un animal tumbado junto al usuario no la dispara; el ruido GPS en parado no la impide.

### S8-T08 · Comprobación de fix GPS antes de salir
- **SDD:** UJ-04, §20.8 · **Requisitos:** RF-SAL-06 · **Origen:** NF-15 · **Depende de:** S8-T04, S1-T07
- En la lista de comprobación, cada collar muestra si tiene fix GPS válido (posición reciente con calidad aceptable) y el tiempo desde su último fix válido; sin fix, en rojo con la sugerencia "Deja el collar al aire libre unos minutos".
- **Aceptación:**
  - [ ] Pruebas con posiciones sin fix, con fix antiguo y con fix reciente.

---

## S9 — Búsqueda guiada y acciones remotas

**Objetivo:** encontrar un animal perdido.
**Salida:** **v0.5 beta cerrada**.

### S9-T01 · `CommandScheduler`
- **SDD:** §9.5, §11.6 · **Requisitos:** RF-ACT-04 · **Depende de:** S4-T02
- Cubo de fichas (`cmd.maxPerMinute`), prioridades, respeto de `queueStatus`, estados observables, `COMMAND_LOG`.
- **Aceptación:**
  - [ ] Pruebas de cada transición de §11.6 y del bloqueo por presupuesto con mensaje explicativo.

### S9-T02 · Pedir posición y hacer sonar
- **Requisitos:** RF-ACT-01, RF-ACT-02 · **Origen:** REV-12 · **Depende de:** S9-T01, S1-T08
- Respeta el límite de respuestas de posición del modelo (registro de hardware): la interfaz indica cuándo se podrá volver a pedir y el planificador no reintenta antes. "Hacer sonar" solo se ofrece si el modelo tiene zumbador.

### S9-T03 · Administración remota y perfiles de intervalo
- **SDD:** §9.5, §9.8 · **Requisitos:** RF-ACT-03 · **Depende de:** S9-T01
- Lectura con clave de sesión y escritura de `position_broadcast_secs` y `gps_update_interval` a la vez.
- Máquina de estados de §9.8 (`Normal`, `Salida`, `Busqueda`, `Restaurando`, `Desincronizado`) en `:core:domain`, persistida en `TRACKER_INTERVAL_STATE` (migración de Room). El perfil confirmado alimenta `EffectiveIntervalResolver` (S1-T05).
- Antes de cambiar, leer y guardar el intervalo real del collar; confirmación por respuesta admin o por el ritmo de las posiciones; cola de reenvío cuando el collar vuelve a oírse; reintentos cada `cmd.intervalRestoreRetrySec`.
- Restauración automática al marcar encontrado o tras `cmd.searchMode.maxDurationMin`.
- **Aceptación:**
  - [ ] Pruebas de todas las transiciones de §9.8 con el simulador (incluido collar fuera de alcance durante la restauración).
  - [ ] Si falla la restauración, se reintenta y se avisa; nunca queda el collar en un perfil rápido sin que el usuario lo sepa.

### S9-T04 · Pantalla de navegar
- **SDD:** UJ-05, §14.4 · **Requisitos:** RF-GUI-01..05 · **Depende de:** S9-T02, S3-T04
- Flecha grande (rumbo geográfico corregido por declinación), distancia, desnivel, antigüedad, vector de movimiento, medidor de señal con tendencia, sugerencias, marcar encontrado, compartir posición (decimal + UTM + `geo:`).
- **Aceptación:**
  - [ ] Capturas en los 4 temas; prueba de que la flecha se congela con la brújula descalibrada.

### S9-T05 · `[HUMANO]` Prueba de campo 1
- **SDD:** §16.3, §9.8 · **Depende de:** S9-T07
- Claude Code genera `docs/testing/field-test-1.md` con el protocolo de §16.3 y una plantilla de resultados.
- Incluye la autonomía real en los perfiles normal, salida y búsqueda (para actualizar el registro de hardware) y la alerta de inmovilidad con un collar dejado en el suelo.

### S9-T06 · Modo búsqueda en la interfaz
- **SDD:** §14.6, §9.8, §20.1 · **Requisitos:** RF-ACT-05, RF-ACT-06 · **Origen:** REV-02, NF-11 · **Depende de:** S9-T03, S9-T04
- Botón en ficha y navegar, "Buscar a todos" en el mapa, acción en la notificación crítica, franja de estado con intervalo, tiempo restante y estado, y botón "Desactivar".
- Hoja de coste: tiempo de aire por paquete calculado con la fórmula de LoRa, los parámetros del preset activo y el tamaño real del paquete con los flags de posición configurados; porcentaje de ciclo de trabajo; autonomía estimada con la tendencia de la batería y la curva del registro de hardware.
- Activación automática según `cmd.searchMode.autoOnCritical` (nunca, preguntar, siempre).
- **Aceptación:**
  - [ ] Pruebas unitarias del cálculo de tiempo de aire contra valores de referencia de la calculadora de Semtech para varios presets y tamaños.
  - [ ] Pruebas de UI de los tres puntos de entrada y de los estados pendiente, confirmado y desincronizado.

### S9-T07 · Modo salida
- **SDD:** §9.8 · **Requisitos:** RF-ACT-07 · **Depende de:** S9-T03, S8-T04
- Opción por animal (`cmd.outingMode.enabled`); al iniciar la salida se pasa al perfil Salida y al finalizarla se restaura; la búsqueda tiene prioridad y, al terminar, vuelve a Salida si la salida sigue activa.
- **Aceptación:**
  - [ ] Pruebas de la interacción salida + búsqueda + finalizar salida en todos los órdenes posibles.

---

## S10 — Provisión y compartir

**Objetivo:** configurar collares y compartir el grupo sin otras apps.

### S10-T01 · Plantillas de configuración
- **SDD:** §9.5, Apéndice A, §20.8 · **Requisitos:** RF-PRV-01, RF-PRV-02, RF-PRV-07 · **Origen:** REV-02, NF-11 · **Depende de:** S9-T03, S1-T08
- Modelo de plantilla (solo campos que cambia), editor, vista de diferencias, escritura transaccional local (inicio y confirmación de edición). La plantilla de rastreador incluye `tpl.tracker.positionFlags` y se adapta a las capacidades del modelo según el registro de hardware (por ejemplo, sin zumbador no activa el aviso por campana).
- **Aceptación:**
  - [ ] Pruebas de la plantilla aplicada a dos modelos con capacidades distintas.

### S10-T02 · Asistente de provisión
- **SDD:** UJ-02, §20.2 · **Requisitos:** RF-PRV-03, RF-PRV-05, RF-PRV-09 · **Origen:** REV-13 · **Depende de:** S10-T01
- Conexión directa al collar, plantilla de rastreador, admin key del gateway, reconexión y verificación en la malla, diagnóstico guiado si no aparece.
- Elección del modo de red (`prv.networkMode`): malla pública compartida (más repetidores, más tráfico) o red aislada (menos tráfico, sin repetidores públicos), explicada en lenguaje claro y aplicada a todos los nodos del grupo.
- RF-PRV-05 también avisa si faltan flags de posición en algún collar.
- **Aceptación:**
  - [ ] Pruebas del asistente con el simulador en ambos modos de red.

### S10-T03 · Canal privado
- **Requisitos:** RF-PRV-04 · **Depende de:** S10-T01
- PSK de 256 bits con `SecureRandom`; reautenticación para ver o exportar la clave.

### S10-T04 · Paquete de grupo y QR
- **SDD:** UJ-06, §15.2, §20.2 · **Requisitos:** RF-EXP-02, RF-EXP-04, RNF-SEC-04 · **Origen:** REV-16 · **Depende de:** S10-T03
- Esquema JSON versionado (incluye nombre y hash del canal del grupo), cifrado opcional (AES-GCM + KDF lento), QR con `FLAG_SECURE`, lectura con CameraX + ZXing, importación con revisión previa. Evaluar también la importación de URLs de canal de la app oficial (pregunta abierta §18.3).

### S10-T05 · Copias de seguridad y exportaciones
- **Requisitos:** RF-EXP-01, RF-EXP-03 · **Depende de:** S2-T02
- GPX 1.1, GeoJSON, CSV y copia de configuración, todo por SAF.
- **Aceptación:**
  - [ ] GPX validado contra el XSD oficial en las pruebas.

---

## S11 — Seguridad y multiusuario

**Objetivo:** que nadie ajeno pueda tocar los collares y que varios acompañantes convivan sin conflictos.

### S11-T01 · Seguridad Bluetooth de los nodos
- **SDD:** §15.2, §20.2 · **Requisitos:** RF-PRV-08 · **Origen:** REV-10 · **Depende de:** S10-T02, S0-T09
- La provisión aplica `prv.nodeBluetooth`: PIN aleatorio guardado en `SecretStore` (la app lo usa para reconectar) o Bluetooth desactivado tras provisionar (administración solo remota). Lo mismo para el gateway. Validador que avisa de nodos del grupo con el PIN por defecto.
- **Aceptación:**
  - [ ] Ningún nodo provisionado en las pruebas conserva el PIN por defecto; el PIN nunca aparece en registros.

### S11-T02 · Propietario del collar y admin keys
- **SDD:** §9.8, §20.2 · **Requisitos:** RF-EXP-05 · **Origen:** REV-11 · **Depende de:** S10-T04, S9-T03
- El paquete de grupo indica el propietario de cada collar. Restauración condicional: una app solo restaura el intervalo si el valor actual del collar es el que ella misma puso. Pantalla de las tres ranuras de admin key de cada collar (qué gateway ocupa cada una) con alta y baja.
- **Aceptación:**
  - [ ] Prueba con dos gateways simulados que activan y desactivan el modo búsqueda en todos los órdenes: el collar termina en el intervalo correcto.

### S11-T03 · Copia de la configuración de cada collar
- **SDD:** §20.8 · **Requisitos:** RF-PRV-06 · **Origen:** NF-10 · **Depende de:** S10-T01, S11-T01
- Instantánea completa de la configuración del collar tras cada provisión o cambio, guardada localmente (secretos aparte) e incluida en la copia de seguridad; restauración guiada tras un reseteo, con vista de diferencias.
- **Aceptación:**
  - [ ] Un collar simulado reseteado recupera toda su configuración.

---

## S12 — Actividad por animal

**Objetivo:** registro de actividad tipo app deportiva para cada animal.

### S12-T01 · Motor de métricas de actividad
- **SDD:** §10.6 · **Requisitos:** RF-EST-01, RF-EST-02, RF-EST-03 · **Depende de:** S1-T02, S1-T07, S2-T02
- `:core:domain` (paquete `activity`): las 11 etapas del algoritmo de §10.6 como funciones puras (la etapa 2 usa `PositionUncertainty`), `ActivityAccumulator` (incremental) y cálculo completo; `algorithmVersion` constante del algoritmo.
- **Aceptación:**
  - [ ] Trayectorias sintéticas con resultado teórico conocido (recta, círculo, subida constante, zigzag, animal quieto con ruido GPS, salto de 5 km, hueco largo): error < 2 % en distancia y < 5 % en desnivel.
  - [ ] Prueba de propiedad: incremental y completo dan el mismo resultado para cualquier secuencia generada.
  - [ ] Ningún umbral literal: todos salen de `stats.*`.

### S12-T02 · Rastro propio del usuario
- **SDD:** §10.6, §20.8 · **Requisitos:** RF-EST-04 · **Origen:** REV-05 · **Depende de:** S8-T04, S3-T04
- Grabación en `USER_TRACK_POINT` durante la salida con `stats.userTrack.intervalSec` (10 s) y `stats.userTrack.minDistanceM` (10 m), dentro del servicio en primer plano, con el `LocationSource` sin Google.
- **Aceptación:**
  - [ ] Prueba instrumentada con ubicaciones simuladas y pantalla apagada.

### S12-T03 · Persistencia y estadísticas en vivo
- **SDD:** §10.6 · **Requisitos:** RF-EST-05, RF-EST-10 · **Depende de:** S12-T01, S12-T02
- Tabla `ACTIVITY_STATS` (migración de Room probada), recálculo al finalizar, al editar y al cambiar `algorithmVersion` (trabajador en segundo plano); estadísticas en vivo en el panel del mapa; recorte y exclusión de animales.
- **Aceptación:**
  - [ ] Editar una salida recalcula sus métricas y los récords afectados.
  - [ ] Una salida de 10 h con 5 animales a 15 s se recalcula en < 1 s en el móvil de referencia.

### S12-T04 · Resumen de salida
- **SDD:** §14.6, UJ-08 · **Requisitos:** RF-EST-06, RF-EST-07, RF-EST-11 · **Depende de:** S12-T03
- Mapa con rutas y huecos discontinuos, tarjetas por animal y del usuario, comparativa, gráficas de altitud y velocidad con Vico y cursor sincronizado con el mapa, parciales por km (C), tarjeta compartible como imagen (C).
- **Aceptación:**
  - [ ] Capturas en los temas claro, oscuro y alto contraste; las gráficas tienen descripción para lector de pantalla con los valores clave.

### S12-T05 · Actividad del animal y récords
- **SDD:** §14.6 · **Requisitos:** RF-EST-08, RF-EST-09 · **Depende de:** S12-T03
- Pestaña Actividad en la ficha: totales por semana, mes y año (con `stats.weekStartsOn`), gráfico por periodo, lista de salidas, récords con enlace.
- **Aceptación:**
  - [ ] Los totales coinciden con la suma de las salidas en pruebas con datos generados.

---

## S13 — Historial, diagnóstico, ajustes y perfiles de uso

**Objetivo:** historial reproducible, herramientas de soporte y una configuración manejable.

### S13-T01 · Historial y reproducción
- **Requisitos:** RF-SAL-04 · **Depende de:** S8-T04

### S13-T02 · Diagnóstico e informes de fallo
- **SDD:** §17.5, §20.8 · **Requisitos:** RF-DIA-01..03, RNF-OBS-01, RNF-SEC-02 · **Depende de:** S4-T02
- Registro de paquetes y eventos (búfer circular), exportación con secretos enmascarados, informe de cierre inesperado local, prueba de alcance (C). El informe de fallo es opcional y se comparte manualmente (correo o incidencia); no hay servidor del proyecto.
- **Aceptación:**
  - [ ] Prueba automatizada que busca claves conocidas en una exportación y no las encuentra.

### S13-T03 · Ajustes generados desde el esquema
- **Requisitos:** RF-CFG-01..06 · **Depende de:** S1-T03
- La UI de ajustes se genera a partir de `SettingsSchema` (nada se olvida), con valor por defecto visible, restablecer y modo avanzado con el editor del perfil de protocolo.
- **Aceptación:**
  - [ ] Prueba que comprueba que cada clave del esquema aparece en la UI.

### S13-T04 · Retención
- **SDD:** §10.4 · **Depende de:** S2-T02
- Trabajador periódico por lotes, nunca durante una salida activa.

### S13-T05 · Privacidad, licencias, uso previsto y acerca de
- **SDD:** §15.3, §15.4, §20.3 · **Requisitos:** RNF-LEGAL-01 · **Origen:** REV-21 · **Depende de:** S3-T07
- Pantalla de privacidad con borrado total, licencias de terceros generadas en compilación (plugin compatible con F-Droid), aviso de marca, descargo de responsabilidad y términos de uso que declaran el propósito (animales, no seguimiento de personas sin consentimiento). Ninguna función de ocultación.

### S13-T06 · Perfiles de uso
- **SDD:** §20.2, §20.8 · **Requisitos:** RF-CFG-07 · **Origen:** REV-17 · **Depende de:** S13-T03
- Perfiles en JSON (senderismo con perros, ganadería, rescate, caza) que fijan un conjunto de claves; selector en el onboarding y en ajustes, con vista previa de lo que cambia y opción de deshacer; `ui.usageProfile` pasa a "personalizado" si el usuario cambia una clave del perfil.
- **Aceptación:**
  - [ ] Aplicar y deshacer un perfil deja los ajustes exactamente como estaban.

---

## S14 — Pulido, calidad y publicación

**Salida:** **v1.0**.

### S14-T01 · Auditoría de accesibilidad
- **Requisitos:** RNF-A11Y-01..04 · Matriz de capturas completa; revisión con TalkBack de los journeys UJ-01, UJ-04 y UJ-05.

### S14-T02 · Idiomas base
- **Requisitos:** RF-CFG-04, RNF-I18N-01/02 · es y en al 100 %, plurales, pseudolocalización en CI, idioma por app (Android 13+).

### S14-T03 · Rendimiento
- **Requisitos:** RNF-PERF-01..05 · Perfiles de referencia (baseline profiles), macrobenchmarks de arranque y del mapa, prueba de 1 millón de posiciones.

### S14-T04 · `[HUMANO]` Prueba de campo 2 y ajuste de valores por defecto
- **Requisitos:** RNF-BAT-01 · Resultados en `docs/testing/field-test-2.md`; actualizar el Apéndice A del SDD (o §20.8), `Defaults` y el registro de hardware si cambian valores. Incluye el consumo con el rastro propio activo (REV-05).

### S14-T05 · Publicación
- **SDD:** §17.2–§17.4 · E2E en CI (`main.yml`), `release.yml` con firma desde secretos, metadatos de F-Droid (`fastlane/metadata/android/{es-ES,en-US}`), registro de cambios.

### S14-T06 · Trazabilidad final
- Genera `docs/TRACEABILITY.md`: cada requisito M y S del SDD (incluidos los de §20.8) → pruebas que lo verifican (nombre de clase y método). Ningún requisito M sin prueba.

### S14-T07 · Traducciones abiertas
- **SDD:** §20.5 · **Depende de:** S14-T02
- Proyecto en Weblate conectado al repositorio; catalán, euskera, gallego, francés, alemán, italiano y portugués abiertos a la comunidad (se publican cuando superan el 90 %).

### S14-T08 · SBOM y compilaciones reproducibles
- **SDD:** §17.3, §20.5 · **Depende de:** S14-T05
- SBOM CycloneDX adjunto a cada versión; compilación reproducible verificada compilando dos veces en CI y comparando; custodia de la clave de firma documentada en `docs/RELEASES.md`.

### S14-T09 · `[HUMANO]` Banco de hardware
- **SDD:** §20.5 · **Depende de:** S4-T07
- Claude Code prepara el flujo `hil-nightly.yml` para un runner autoalojado y los scripts de prueba; el propietario monta el runner con dos nodos por USB.
- **Aceptación:**
  - [ ] Flujo nocturno en verde contra hardware real.

### S14-T10 · Pruebas de mutación
- **SDD:** §20.5 · Pitest (o equivalente para Kotlin) en `:core:domain` y `:core:geo`, con umbral mínimo documentado en CI.

### S14-T11 · Documentación de usuario y política de privacidad
- **SDD:** §20.5, §20.8 · **Origen:** REV-18 · Web estática generada desde `docs/user/` (guía de inicio, hardware recomendado, provisión, mapas offline, cómo generar un PMTiles propio con Planetiler o `pmtiles extract`, solución de problemas) y política de privacidad pública.

### S14-T12 · Canal beta
- **SDD:** §20.5 · Versiones preliminares en GitHub Releases (y canal beta de F-Droid si procede) con un formulario de resultados para probadores de campo.
