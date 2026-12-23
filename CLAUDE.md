# CLAUDE.md — PawTrace

PawTrace es una app Android libre (GPL-3.0) y offline-first para localizar animales en montaña con rastreadores LoRa y la red Meshtastic, sin cobertura ni internet. Este archivo te dice cómo trabajar en el repositorio. La especificación completa está en los documentos de abajo: léelos antes de escribir código.

## Documentos fuente (en este orden de autoridad)

1. `docs/SDD.md` — especificación de diseño: requisitos (RF-*, RNF-*), arquitectura, protocolo, modelo de datos, máquinas de estado, Apéndice A (parámetros y valores por defecto). **Es la fuente de verdad.** Dentro del SDD, las decisiones aprobadas de la sección 20.8 prevalecen sobre las secciones 1 a 19 que modifican (requisitos nuevos, parámetros nuevos o sustituidos, hitos).
2. `docs/adr/` — decisiones de arquitectura. Una decisión aceptada prevalece sobre una frase ambigua del SDD.
3. `docs/SPRINTS.md` — plan de trabajo. Trabaja siempre en la primera tarea no terminada cuyas dependencias estén ✅, salvo que el usuario indique otra.
4. Este archivo — cómo trabajar.

Si `docs/SDD.md` no existe, detente y pide al usuario que lo exporte en Markdown desde el documento del SDD y lo guarde en esa ruta.

## Flujo de trabajo por tarea

1. Lee la tarea en `docs/SPRINTS.md` y TODAS las secciones del SDD que cita.
2. Antes de tocar código, resume en 3–6 líneas qué vas a hacer y en qué módulos. Si la tarea es grande, divídela en pasos y enséñalos.
3. Escribe primero las pruebas del dominio o a la vez que el código.
4. Implementa respetando las reglas de arquitectura de abajo.
5. Ejecuta `./gradlew check`. No des una tarea por terminada con fallos, pruebas desactivadas o umbrales rebajados.
6. Marca los criterios cumplidos en `docs/SPRINTS.md` y el título de la tarea con ✅.
7. Un commit por tarea, Conventional Commits en inglés: `feat(map): render subject freshness styles [S3-T03]`.
8. Las tareas `[HUMANO]` necesitan hardware o una decisión del propietario: prepara todo lo que puedas (checklists, scripts, plantillas) y detente pidiendo el resultado.

## Comandos

```bash
./gradlew assembleDebug            # compilar
./gradlew check                    # formato, Detekt, Lint, pruebas y cobertura (obligatorio antes de cada commit)
./gradlew spotlessApply            # formatear
./gradlew :core:domain:test        # pruebas de un módulo JVM
./gradlew :core:database:testDebugUnitTest   # pruebas de un módulo Android (Robolectric)
./gradlew koverHtmlReport          # informe de cobertura
./gradlew recordRoborazziDebug     # regenerar capturas (solo si el cambio visual es intencionado)
./gradlew verifyRoborazziDebug     # comprobar capturas
./gradlew connectedDebugAndroidTest # pruebas instrumentadas (requiere emulador)
```

Si un comando no existe todavía porque su tarea no se ha hecho, dilo; no lo inventes.

## Arquitectura (SDD §8)

- Hexagonal en módulos Gradle. `:core:common`, `:core:model`, `:core:geo` y `:core:domain` son **Kotlin JVM puro**: prohibido importar `android.*`, MapLibre, Room o tipos de Meshtastic.
- Los adaptadores (`:core:mesh`, `:core:database`, `:core:datastore`, `:core:maps`, `:core:location`, `:core:notifications`) implementan puertos definidos en `:core:domain`.
- Un `:feature:*` nunca depende de otro `:feature:*`. La navegación entre features se resuelve en `:app` con rutas tipadas.
- Solo `:app` conoce los adaptadores y los inyecta con Hilt.
- Los tipos generados del protocolo Meshtastic **nunca salen de `:core:mesh`**: se mapean a `MeshEvent` y tipos de dominio.
- Room es la fuente de verdad (ADR-004). La UI lee de consultas reactivas; nunca de eventos de la malla directamente.
- UI con flujo unidireccional: cada pantalla expone `UiState` inmutable, recibe `UiEvent` y emite `UiEffect` de un solo uso.

## Reglas innegociables

Estas reglas implementan los principios P1–P9 del SDD (§2.5). Romper una es un fallo aunque las pruebas pasen.

1. **Nada fijado en el código.** Todo parámetro del Apéndice A sale de `SettingsRepository`; sus valores por defecto viven solo en `Defaults`. Las constantes de protocolo (UUID, MTU, bytes de marco, puertos, tiempos) viven solo en `DefaultProtocolProfile` (JSON de recursos) y se leen de `ProtocolProfile`. Ningún número de animales, nombre, color o UUID en el código de negocio.
2. **Persistir antes de mostrar.** Toda posición recibida se escribe en Room en una transacción antes de que la UI la vea (RNF-REL-01).
3. **La antigüedad siempre visible.** Ninguna posición se muestra sin su edad ni su estado de frescura (§11.2).
4. **Tiempo inyectado.** Usa el puerto `Clock`. Prohibido `System.currentTimeMillis()`, `Instant.now()` o `Clock.System.now()` fuera del adaptador (hay una regla de Detekt).
5. **Errores como valores.** Los casos de uso devuelven `AppResult<T>`; las excepciones no cruzan capas. Cada `AppError` tiene código estable, mensaje localizable y acción sugerida.
6. **Textos en recursos.** Todo texto visible en `strings.xml` con traducción es y en; plurales con `plurals`. Identificadores, KDoc, comentarios y commits en inglés.
7. **Sin Google Play Services** (ADR-007): ubicación con `LocationManager`, QR con ZXing + CameraX.
8. **Red solo para mapas y catálogo.** Ninguna otra petición de red; sin analítica ni SDK que envíen datos.
9. **Secretos protegidos.** Claves de canal, claves de API y contraseñas solo en `SecretStore` (Keystore). Nunca en logs, Room, DataStore, `toString()` ni mensajes de error.
10. **Accesibilidad.** Zonas táctiles ≥ 48 dp (≥ 56 dp en acciones críticas), `contentDescription` en todo lo interactivo, ningún estado comunicado solo por color.

## Meshtastic (SDD §9)

- Consulta ADR-001 para saber si se usa el motor del SDK oficial con transportes propios o un motor propio sobre `org.meshtastic:protobufs`.
- BLE: una operación GATT a la vez en una cola serializada con tiempo límite; MTU solicitado del perfil; tras cada notificación de `FromNum`, leer `FromRadio` en bucle hasta vacío; tratar el estado 133 cerrando el GATT y reintentando con espera.
- Handshake con `want_config_id` = nonce aleatorio; el estado `Ready` solo llega con `config_complete_id == nonce`.
- Coordenadas en enteros 1e-7 (`latitude_i`, `longitude_i`); descarta (0, 0) y valores fuera de rango.
- Todo comando saliente pasa por `CommandScheduler` (presupuesto de transmisión, prioridades, `queueStatus`).
- Nunca cambies parámetros de radio (región, preset) salvo en el asistente de provisión y con la vista de diferencias confirmada por el usuario.
- Los cambios de intervalo del collar (perfiles normal, salida y búsqueda) siguen la máquina de estados de §9.8: leer el valor real antes de cambiarlo, cambiar envío y lectura de GPS a la vez, confirmar con evidencia y restaurar siempre. Un collar nunca debe quedarse en un perfil rápido sin que la UI lo muestre.
- Para desarrollar y probar sin hardware, usa `:core:mesh-simulator` y sus escenarios en `src/main/resources/scenarios/`.

## Decisiones de la revisión v1.1 (SDD §20.8)

- **Precisión:** `precision_bits` es un truncado de privacidad, no el error del GPS. La incertidumbre se calcula con DOP × `pos.uereM` (más el truncado si lo hay); sin datos, "precisión desconocida".
- **Flags de posición:** sin `tpl.tracker.positionFlags` el collar no envía altitud, DOP, satélites ni velocidad. Ninguna función puede suponer que llegan; trátalos siempre como opcionales.
- **Frescura y alertas:** los umbrales se calculan sobre el intervalo esperado efectivo (perfil confirmado del collar o mediana observada), nunca con segundos fijos. "Perdido" solo con alerta crítica o marca manual.
- **Posiciones de la base de nodos:** las que llegan en `node_info` durante el handshake (`source = NODEDB`) son antiguas: usan la hora del fix, no disparan ni resuelven alertas y no cuentan como recepción reciente.
- **Ubicación sin Google:** `LocationManager.FUSED_PROVIDER` (parte de Android 12+) o `GPS_PROVIDER`; nunca `com.google.android.gms`.
- **Seguridad Bluetooth:** ningún nodo provisionado conserva el PIN por defecto; el PIN aleatorio vive en `SecretStore`.
- **Fuera de alcance:** no implementes el modo perdido comunitario, un espejo propio de mapas, el kit de animal perdido ni ninguna funcionalidad marcada como no aprobada en §20.8, aunque aparezca en §20.4.

## Actividad (SDD §10.6)

- Las métricas son datos derivados: nunca modifiques posiciones para calcularlas; guarda `algorithmVersion` y recalcula cuando cambie.
- El cálculo incremental (en vivo) y el completo usan el mismo código y deben dar el mismo resultado.
- Toda métrica se muestra con su calidad de datos (intervalo mediano, cobertura). La distancia medida es un mínimo; no la presentes como exacta.

## Mapas (SDD §12)

- Toda región termina como archivo PMTiles local y se carga con `pmtiles://file://<ruta absoluta>` (MapLibre Android ≥ 11.7). `pmtiles://asset://` no funciona.
- Glifos y sprites empaquetados en `assets/` y referenciados con `asset://`: el renderizado nunca hace peticiones de red.
- Las fuentes `raster-dem` se declaran en el JSON del estilo (la API programática no permite indicar la codificación).
- Respeta la `policy` de cada fuente del catálogo. Nunca añadas al catálogo las teselas de openstreetmap.org para descarga offline.

## Android

- `minSdk 26`; `compileSdk` y `targetSdk` en la última API estable. JDK 21.
- Servicio en primer plano `MeshForegroundService` con tipos `connectedDevice|location`; vive durante las salidas (ADR-005).
- Permisos en contexto y con explicación (SDD §15.1). No pidas `ACCESS_BACKGROUND_LOCATION` ni la exención de optimización de batería.
- Exporta e importa archivos solo con el selector del sistema (SAF); sin permisos de almacenamiento.

## Pruebas (SDD §16)

- Dominio, geodesia, máquinas de estado, motor de alertas, decodificador y PMTiles: JUnit 5 con `FakeClock` y fakes de `:core:testing`. Objetivo ≥ 80 % de cobertura.
- Repositorios y Room: Robolectric con base de datos en memoria; reutiliza las pruebas de contrato de los puertos.
- Red: MockWebServer (incluidas peticiones por rangos).
- UI: Compose UI Test para flujos y Roborazzi para capturas de los 4 estados (cargando, vacío, error, contenido) en temas claro, oscuro y alto contraste, y con fuente al 200 %.
- Protocolo: fixtures en `core/mesh/src/test/resources/fixtures/`. Nunca cambies un fixture para que pase una prueba; si el fixture es correcto, el código está mal.
- No marques pruebas con `@Ignore` para avanzar. Si una prueba es inestable, arréglala o abre una tarea y avisa.

## Identificadores

- Paquete base: `org.pawtrace` (provisional, pregunta abierta en SDD §18.3). Cada módulo usa `org.pawtrace.<area>.<module>`, por ejemplo `org.pawtrace.core.domain`, `org.pawtrace.feature.map`.
- `applicationId`: `org.pawtrace.app` (provisional). Si el usuario lo cambia, actualízalo en un único sitio (plugin de convención).

## Cuando dudes

- Si el SDD no cubre un caso, elige la opción más conservadora con los principios P1–P9, impleméntala detrás de una interfaz fácil de cambiar y regístrala en un ADR nuevo con estado "Propuesto". Menciónalo al terminar la tarea.
- Si una decisión es irreversible o cambia el alcance (licencia, dependencias nuevas de peso, esquema de datos publicado, permisos nuevos), pregunta antes.
- Si una dependencia o API no se comporta como dice el SDD (por ejemplo, una versión de una librería), verifica en su documentación oficial, documenta la diferencia en el ADR correspondiente y propón la corrección del SDD.

## Qué no hacer

- No reescribas módulos ajenos a la tarea "de paso". Si ves un problema fuera de alcance, anótalo en la respuesta.
- No añadas dependencias sin justificarlo en la descripción del commit; ninguna dependencia con licencia incompatible con GPL-3.0 ni que requiera Google Play Services.
- No uses `GlobalScope`, `runBlocking` en código de producción ni `!!` salvo con comentario que lo justifique.
- No uses `lateinit` para estado de UI ni `LiveData` (usa `StateFlow`).
- No incluyas "Meshtastic" en el nombre de la app ni uses su logotipo.
