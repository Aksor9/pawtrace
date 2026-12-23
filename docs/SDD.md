# PawTrace — SDD: localizador de animales sobre Meshtastic

Versión 1.1 · 2 de noviembre de 2026 · @Oscar

> Documento de diseño de software (SDD). La sección 20 recoge la revisión de diseño v1.1. **Las decisiones aprobadas en la sección 20.8 prevalecen sobre las secciones 1 a 19 que modifican.**

## 1. Resumen ejecutivo

PawTrace es una app Android libre y offline-first que muestra en tiempo real, sobre un mapa descargado previamente, la posición de animales que llevan rastreadores LoRa con firmware Meshtastic. Funciona sin cobertura móvil ni internet. La app se conecta a un nodo Meshtastic del usuario (el gateway) por Bluetooth LE, TCP/IP o USB. Nada está fijado en el código: el número de animales, sus nombres, colores e iconos, los dispositivos, los parámetros del protocolo, las reglas de alerta y las fuentes de mapa son configurables por el usuario.

### 1.1 Problema

- Los localizadores que dependen de redes colaborativas (AirTag, SmartTag) o de cobertura móvil (collares GPS con SIM) dejan de funcionar en montaña.
- Los sistemas profesionales de radio para perros cuestan cientos de euros y son ecosistemas cerrados.
- Meshtastic resuelve la parte de radio con hardware barato (unos 40–50 € por rastreador), pero su app oficial es una herramienta generalista de mensajería. No tiene el concepto de "animal", ni alertas de distancia o de posición caducada, ni un modo de búsqueda guiada, ni gestión de salidas.

### 1.2 Objetivos

| ID | Objetivo |
| --- | --- |
| O1 | Ver en un mapa offline la última posición conocida de cada animal, con su antigüedad siempre visible. |
| O2 | Avisar de forma proactiva cuando un animal se aleja, deja de reportar o tiene la batería baja. |
| O3 | Guiar al usuario hasta un animal perdido: distancia, rumbo, desnivel, rastro, intensidad de señal y petición de posición bajo demanda. |
| O4 | Funcionar al 100 % sin red una vez preparados los mapas, incluido el arranque en frío en modo avión. |
| O5 | Servir a cualquier usuario con hardware Meshtastic compatible, sin recompilar: todo es configurable desde la app. |
| O6 | Calidad profesional: fiabilidad de conexión, cero pérdida de datos recibidos, pruebas automatizadas, accesibilidad e internacionalización. |

### 1.3 Métricas de éxito

Los valores son objetivos de diseño; se validan en las pruebas de campo de la sección 16.

| Métrica | Objetivo |
| --- | --- |
| Latencia desde que la app recibe un paquete de posición hasta que se actualiza el marcador | < 1 s (p95) |
| Reconexión automática al gateway tras volver a estar en rango | < 30 s (p95) |
| Posiciones recibidas por la app que no se persisten | 0 |
| Sesiones sin cierre inesperado | ≥ 99,5 % |
| Consumo de batería del móvil atribuible a la app en una salida de 8 h con pantalla mayormente apagada | ≤ 15 % (a validar en campo) |
| Tiempo de configuración inicial con hardware ya preparado | < 10 min |
| Cobertura de pruebas en módulos de dominio y protocolo | ≥ 80 % de líneas |
| Arranque en frío hasta mapa visible, sin red | < 3 s en un móvil de gama media |

## 2. Alcance, supuestos y principios de diseño

La versión 1.0 es una app Android nativa sin backend propio: todo ocurre en el móvil, y la red solo se usa para descargar mapas y catálogos de fuentes.

### 2.1 Dentro del alcance (v1.0)

- Conexión a un gateway Meshtastic por Bluetooth LE, TCP/IP y USB serie, con varios gateways guardados y reconexión automática.
- Número ilimitado de animales, cada uno con perfil propio (nombre, especie, color, icono, foto, notas) asignado a un nodo rastreador.
- Mapa en vivo con posiciones, antigüedad, rastros, tu propia posición y orientación.
- Salidas (sesiones de seguimiento) con historial, exportación a GPX, GeoJSON y CSV, y registro de actividad por animal al estilo de las apps deportivas: rutas, distancia, velocidad, desnivel, totales y récords.
- Mapas offline: catálogo configurable de fuentes, descarga de regiones desde la propia app, importación de archivos y capa de relieve.
- Motor de alertas configurable por animal y por salida.
- Búsqueda guiada: distancia, rumbo, desnivel, rastro e intensidad de señal.
- Acciones remotas: pedir posición ahora, hacer sonar el collar y cambiar el intervalo de envío (modo búsqueda) mediante administración remota PKC.
- Asistente de provisión para configurar collares y gateway desde la app.
- Compartir la configuración del grupo (canal y perfiles de animales) con otro acompañante mediante QR o archivo.
- Simulador de malla integrado, para modo demostración y pruebas sin hardware.
- Interfaz en español e inglés, preparada para más idiomas; accesibilidad completa.

### 2.2 Fuera del alcance (v1.0)

| Función | Motivo | Horizonte |
| --- | --- | --- |
| iOS | Foco en Android; el dominio se escribe en Kotlin puro para facilitar un port a Kotlin Multiplatform | v2 |
| Backend, cuentas y sincronización en la nube | Contradice el principio offline-first y de privacidad | No previsto |
| Pasarela MQTT de Meshtastic | Requiere internet; útil para seguimiento remoto desde casa | v2, opcional |
| Chat general de Meshtastic | Ya lo cubre la app oficial | No previsto |
| Actualización de firmware de los nodos | Riesgo de inutilizar el hardware; existen herramientas oficiales | No previsto |
| Navegación por senderos (cálculo de rutas) | Complejidad alta; la guía por rumbo cubre el caso principal | v2 |
| App para reloj (Wear OS) | Valor alto pero no esencial | v2 |

### 2.3 Supuestos

- Rastreadores y gateway usan firmware Meshtastic 2.5 o superior, necesario para la administración remota PKC. La versión mínima es configurable y la app avisa si un nodo está por debajo.
- Los rastreadores tienen GPS propio y envían su posición periódicamente.
- El usuario descarga los mapas con conexión antes de salir.
- El móvil tiene Android 8.0 (API 26) o superior, Bluetooth LE y GPS.

### 2.4 Restricciones

- **Licencia:** las definiciones de protocolo (protobufs) y el SDK oficial de Meshtastic son GPL-3.0, así que la app se publica bajo GPL-3.0.
- **Marca:** "Meshtastic®" es marca registrada de Meshtastic LLC. La app es no oficial y solo usa el nombre de forma nominativa para indicar compatibilidad.
- **Radio:** la app nunca permite parámetros fuera de lo que admite la región configurada en el firmware. Advierte del límite de ciclo de trabajo de la banda (por ejemplo, EU 868) al elegir intervalos agresivos.
- **Proveedores de mapas:** cada fuente se descarga solo si sus condiciones lo permiten (sección 12).
- **Bluetooth:** un nodo Meshtastic acepta un único cliente BLE a la vez. Mientras PawTrace está conectado, la app oficial no puede estarlo.

### 2.5 Principios de diseño

| ID | Principio | Consecuencia práctica |
| --- | --- | --- |
| P1 | Configuración sobre código | Todo valor variable vive en configuración con un valor por defecto documentado (apéndice A). Las constantes del protocolo forman un perfil de protocolo editable en modo avanzado. Ningún número de animales, nombre, color o UUID aparece en el código de negocio. |
| P2 | Offline-first | Ninguna función necesaria durante una salida requiere red. La app arranca en modo avión con el mapa visible. |
| P3 | Nunca perder un dato | Toda posición recibida se persiste antes de notificarse a la interfaz. |
| P4 | La antigüedad siempre visible | Nunca se muestra una posición sin su edad; una posición vieja se distingue visualmente de una reciente. |
| P5 | Fallar de forma segura y visible | Cada error tiene un mensaje comprensible y una acción sugerida. Si falla un componente (mapa, GPS del móvil), el resto sigue funcionando. |
| P6 | Privacidad por defecto | Sin analítica, sin cuentas, sin envío de datos. Los datos salen del móvil solo por una acción explícita del usuario. |
| P7 | Arquitectura hexagonal | El dominio no conoce Android, Bluetooth ni MapLibre. Los adaptadores son intercambiables y probables por separado. |
| P8 | Diseñado para exterior | Alto contraste, zonas táctiles grandes, uso con guantes y con una mano, modo nocturno y bajo consumo. |
| P9 | Agnóstico de especie y de hardware | El "animal" es genérico (perro, caballo, oveja...) y la especie es configurable. Cualquier nodo Meshtastic con GPS sirve como rastreador. |

## 3. Glosario

| Término | Definición |
| --- | --- |
| Animal | Entidad seguida por la app: tiene un perfil (nombre, especie, color, icono, foto) y un rastreador asignado. En el código se llama `Subject`, para no limitarse a animales. |
| Rastreador (collar) | Nodo Meshtastic con GPS que lleva el animal, por ejemplo un SenseCAP T1000-E. Suele usar el rol `TRACKER`. |
| Gateway | Nodo Meshtastic del usuario al que se conecta la app (por BLE, TCP o USB). Recibe los paquetes de la malla y los entrega al móvil. |
| Repetidor | Nodo opcional colocado en un punto alto para ampliar la cobertura. Rol `ROUTER` o `REPEATER`. |
| Nodo | Cualquier dispositivo Meshtastic que la app ha oído. Se identifica por su número de nodo (`nodeNum`, entero de 32 bits) o su ID textual (`!a1b2c3d4`). |
| Malla (mesh) | Red LoRa en la que los nodos retransmiten paquetes ajenos hasta un número máximo de saltos (`hop_limit`). |
| Canal | Agrupación lógica de Meshtastic con nombre y clave de cifrado. Los paquetes de un canal solo los descifra quien tiene su clave. |
| PSK | Pre-shared key: clave simétrica del canal (AES). Es un secreto del usuario. |
| PKC | Public Key Cryptography: claves pública y privada por nodo (firmware 2.5+). Se usa para mensajes directos y administración remota. |
| Admin key | Clave pública de un nodo autorizado para administrar otro nodo en remoto. Cada nodo admite hasta tres. |
| Preset de modulación | Combinación predefinida de parámetros LoRa (por ejemplo `LONG_FAST`). Todos los nodos que se comunican deben usar el mismo. |
| Región | Banda de frecuencias y límites legales del firmware (por ejemplo `EU_868`, `US`). |
| Ciclo de trabajo (duty cycle) | Porcentaje máximo de tiempo que un nodo puede transmitir en la banda, fijado por la normativa de cada región. |
| Fix GPS | Posición calculada por el receptor GPS, con su hora y calidad (satélites, PDOP). |
| Antigüedad | Tiempo transcurrido desde el fix GPS de una posición (o desde su recepción, si el fix no trae hora fiable). |
| Frescura | Estado derivado de la antigüedad: en vivo, retrasado, caducado o perdido (sección 11). |
| Salida | Sesión de seguimiento con inicio y fin. Agrupa posiciones, alertas y eventos para el historial. |
| Rastro (track) | Secuencia de posiciones de un animal durante una salida, dibujada en el mapa. |
| Región offline | Zona de mapa descargada en el móvil, con su fuente, límites y rango de zoom. |
| Fuente de mapa | Origen de datos cartográficos (vectorial, raster o de elevación) con su URL, licencia y política de descarga. |
| PMTiles | Formato de archivo único para teselas de mapa, legible por MapLibre desde el almacenamiento local. |
| Perfil de protocolo | Conjunto de constantes del protocolo Meshtastic (UUID, tamaños, tiempos de espera, marcos de serie). Tiene valores por defecto y es editable en modo avanzado. |
| Simulador de malla | Transporte falso integrado que genera nodos y posiciones sintéticas para demostración y pruebas. |
| Paquete de grupo | Archivo o QR que contiene la configuración del canal y los perfiles de los animales para compartirla con otro acompañante. |

## 4. Actores, personas y contexto de uso

La app sirve a cuatro perfiles con necesidades distintas. Por eso el número de animales, los intervalos y las reglas de alerta son configurables y no hay un único flujo rígido.

### 4.1 Actores del sistema

| Actor | Tipo | Interacción con la app |
| --- | --- | --- |
| Usuario | Persona | Configura, observa el mapa, recibe alertas, busca animales. |
| Gateway | Hardware | Entrega paquetes de la malla y acepta comandos por BLE, TCP o USB. |
| Rastreador | Hardware | Emite posición y telemetría; acepta comandos remotos si está autorizado. |
| Repetidor | Hardware | Retransmite paquetes; transparente para la app. |
| Nodos ajenos | Hardware de terceros | Pueden retransmitir paquetes cifrados del usuario; la app los ignora salvo para diagnóstico. |
| Proveedor de mapas | Servicio externo | Sirve archivos o teselas para descargar con conexión. |
| Sistema Android | Plataforma | Concede permisos, gestiona servicios en primer plano, notificaciones y ahorro de energía. |

### 4.2 Personas

**Laura, senderista con dos perras.** Sale los fines de semana a montaña, entre 4 y 10 horas. Sus perras corren libres y a veces persiguen fauna. Conocimiento técnico medio. Quiere ver de un vistazo dónde están y que el móvil le avise si se alejan. Necesita: pocos pasos, alertas fiables y buena autonomía.

**Andrés, ganadero en extensivo.** Tiene 25 vacas en pastos de montaña, cada una con un rastreador. Revisa su posición una o dos veces al día. Necesita: muchos animales en el mapa sin saturarlo, intervalos largos para que las baterías duren semanas, geovallas por polígono y alertas cuando un animal sale de la zona.

**Marta, guía de un grupo de rescate canino.** Trabaja con otros dos guías en el mismo operativo. Necesita: varios usuarios viendo los mismos perros, intervalos cortos, compartir la configuración del grupo en segundos y exportar los rastros para el informe.

**Pablo, maker e integrador.** Monta nodos propios y prueba configuraciones. Necesita: conexión TCP y USB, acceso a parámetros avanzados del protocolo, diagnóstico de paquetes y registros exportables.

### 4.3 Contexto de uso en montaña

Estas condiciones son requisitos de diseño, no anécdotas:

- **Sin cobertura ni internet** durante horas.
- **Sol directo**, que reduce la legibilidad de la pantalla, y **noche**, que exige un modo oscuro sin deslumbrar.
- **Guantes y una sola mano**: zonas táctiles grandes y acciones críticas a un toque.
- **Frío**, que reduce la batería del móvil y de los nodos.
- **Móvil en el bolsillo con la pantalla apagada** la mayor parte del tiempo: las alertas deben llegar por sonido y vibración.
- **Estrés** cuando un animal se pierde: la información crítica (última posición, antigüedad, distancia, rumbo) debe entenderse en menos de 2 segundos.
- **Orografía**: las crestas bloquean la señal LoRa; la app debe enseñar a subir a puntos altos y no dar falsas certezas.

## 5. User journeys

Ocho recorridos cubren el ciclo completo: preparar el equipo en casa, salir al monte, reaccionar cuando un animal se pierde y revisar después. Cada uno indica su criterio de éxito, que se convierte en prueba de aceptación.

| ID | Journey | Persona principal | Criterio de éxito |
| --- | --- | --- | --- |
| UJ-01 | Primera configuración | Laura | Mapa en vivo con sus animales en menos de 10 min, sin leer documentación externa |
| UJ-02 | Añadir y provisionar un collar | Laura, Andrés | Collar configurado y visible en la malla sin usar otra app |
| UJ-03 | Preparar el mapa de una zona | Todos | Región descargada, verificada y visible en modo avión |
| UJ-04 | Salida a la montaña | Laura, Marta | Seguimiento continuo durante horas con la pantalla apagada y alertas fiables |
| UJ-05 | Animal perdido: búsqueda guiada | Laura, Marta | El usuario sabe en menos de 2 s dónde estaba el animal, cuándo y hacia dónde ir |
| UJ-06 | Compartir el grupo con otro acompañante | Marta | El segundo móvil ve los mismos animales en menos de 2 min |
| UJ-07 | Revisar el historial y exportar | Marta, Andrés | Rastro de una salida exportado en GPX y abierto en otra herramienta |
| UJ-08 | Revisar la actividad de cada perra | Laura | Distancia, velocidad y desnivel de cada perra en una salida, y su total del mes, en menos de 3 toques |

### UJ-01 Primera configuración

El modo demostración permite probar la app sin hardware. Si el gateway tiene una configuración incompatible, la app ofrece corregirla en lugar de fallar en silencio.

```mermaid
flowchart TD
    A[Primer arranque] --> B[Bienvenida: qué hace la app y qué hardware necesita]
    B --> C{¿Probar en modo demo?}
    C -- Sí --> D[Activar simulador de malla] --> Z1[Mapa con animales simulados]
    C -- No --> E[Pedir permisos: Bluetooth, ubicación, notificaciones]
    E --> F{¿Permisos concedidos?}
    F -- No --> F1[Explicar qué deja de funcionar y abrir ajustes] --> E
    F -- Sí --> G[Elegir transporte: BLE, TCP o USB]
    G --> H[Buscar gateways cercanos]
    H --> I[Elegir gateway e introducir PIN de emparejamiento]
    I --> J[Handshake y descarga de configuración del nodo]
    J --> K{¿Región, firmware y canal válidos?}
    K -- No --> K1[Asistente de corrección con cambios propuestos] --> J
    K -- Sí --> L[Lista de nodos oídos en la malla]
    L --> M[Crear animales y asignar un rastreador a cada uno]
    M --> N[Descargar mapa de la zona habitual]
    N --> Z2[Mapa en vivo]
```

### UJ-02 Añadir y provisionar un collar

Si el collar ya emite en la malla, basta con asignarlo. Si es nuevo, la app se conecta directamente a él por Bluetooth y le aplica la plantilla de rastreador, mostrando antes cada cambio.

```mermaid
flowchart TD
    A[Añadir collar] --> B{¿El collar ya aparece en la malla?}
    B -- Sí --> C[Elegirlo en la lista de nodos sin asignar]
    B -- No --> D[Desconectar temporalmente el gateway]
    D --> E[Conectar por BLE al collar]
    E --> F[Leer su configuración actual]
    F --> G[Aplicar plantilla de rastreador: rol, región, preset, canal, intervalo, precisión, nombre, admin key del gateway, zumbador]
    G --> H[Mostrar diferencias antes de escribir]
    H --> I{¿Confirma el usuario?}
    I -- No --> X[Cancelar sin cambios] --> R
    I -- Sí --> J[Escribir configuración en una transacción y reiniciar el collar]
    J --> R[Reconectar al gateway]
    R --> K{¿Llega una posición del collar en el plazo configurado?}
    K -- No --> K1[Diagnóstico guiado: GPS sin fix, canal distinto, fuera de alcance]
    K -- Sí --> C
    C --> L[Asignar a un animal nuevo o existente]
```

### UJ-03 Preparar el mapa de una zona

```mermaid
flowchart TD
    A[Mapas offline] --> B[Elegir fuente del catálogo]
    B --> C{¿La fuente permite descarga offline?}
    C -- No --> C1[Mostrar motivo y ofrecer otra fuente o importar archivo]
    C -- Sí --> D[Seleccionar zona: rectángulo, vista actual o radio alrededor de un punto]
    D --> E[Elegir zoom máximo y capas extra: relieve]
    E --> F[Estimar tamaño y comprobar espacio libre y límites de la fuente]
    F --> G{¿Dentro de límites?}
    G -- No --> E
    G -- Sí --> H[Descarga en segundo plano, reanudable, con progreso]
    H --> I[Verificar integridad del archivo]
    I --> J[Región disponible offline]
```

### UJ-04 Salida a la montaña

1. **Antes de salir**, la app muestra una lista de comprobación: gateway conectado, cada animal con posición reciente, batería de cada collar por encima del umbral, mapa de la zona descargado y permisos correctos. Un elemento en rojo no bloquea la salida, pero se explica.
2. **Iniciar salida**: se activa el servicio en primer plano, se aplican las reglas de alerta de la salida y se empieza a grabar el rastro.
3. **Durante la salida**, el usuario consulta el mapa de vez en cuando. Con la pantalla apagada, la app sigue recibiendo posiciones y evaluando alertas.
4. **Finalizar salida**: resumen con distancia recorrida por cada animal, alejamiento máximo, alertas disparadas y opción de exportar.

### UJ-05 Animal perdido: búsqueda guiada

Es el journey más crítico. La app nunca presenta una posición caducada como si fuera actual, y propone acciones concretas en cada punto.

```mermaid
flowchart TD
    A[Alerta: animal alejado o sin señal] --> B[Ficha del animal: última posición, antigüedad, distancia, rumbo, desnivel]
    B --> C{¿Posición reciente?}
    C -- Sí --> D[Modo navegar: flecha, distancia y rastro de movimiento]
    C -- No --> E[Pedir posición ahora]
    E --> F{¿Responde el collar?}
    F -- Sí --> D
    F -- No --> G[Sugerencias: subir a un punto alto, ir hacia la última posición, seguir la dirección del rastro]
    G --> H[Activar modo búsqueda remoto: intervalo corto]
    H --> E
    D --> I{¿Menos de 100 m o señal fuerte?}
    I -- No --> D
    I -- Sí --> J[Medidor de señal frío-caliente y hacer sonar el collar]
    J --> K{¿Encontrado?}
    K -- Sí --> L[Marcar como encontrado y restaurar intervalo normal]
    K -- No --> G
    G -.-> M[Compartir última posición en coordenadas geográficas y UTM cuando haya cobertura]
```

### UJ-06 Compartir el grupo con otro acompañante

1. Marta abre **Grupo > Compartir** y la app genera un QR con el paquete de grupo: canal, clave, preset y perfiles de animales (nombre, color, icono, nodo asignado).
2. Un aviso indica que el QR contiene la clave del canal y que solo debe compartirse en persona.
3. El segundo guía escanea el QR, revisa lo que se importa y confirma.
4. Su app configura su propio gateway con el mismo canal (si lo autoriza) y crea los perfiles de animales.

### UJ-07 Revisar el historial y exportar

1. El usuario abre **Historial**, elige una salida y ve el rastro de cada animal reproducible en el tiempo.
2. Puede filtrar por animal y por intervalo de tiempo.
3. Exporta a GPX, GeoJSON o CSV mediante el selector de archivos del sistema, sin que la app necesite permisos de almacenamiento.

### UJ-08 Revisar la actividad de cada perra

Funciona como una app deportiva, pero con una ficha por animal. Las cifras de este ejemplo son ilustrativas.

1. Al finalizar una salida, la app abre su resumen: un mapa con la ruta de cada perra en su color y la de Laura en gris, y una tarjeta por perra con distancia, tiempo en movimiento, velocidad media y máxima, desnivel y alejamiento máximo.
2. Laura compara de un vistazo: ella anduvo 9 km; Luna, 21 km; Nala, 17 km.
3. Toca la tarjeta de Luna y ve su perfil de altitud, la gráfica de velocidad a lo largo de la salida y un indicador de calidad de los datos.
4. Desde la ficha de Luna, la pestaña **Actividad** muestra todas sus salidas, los totales de la semana, el mes y el año, y sus récords.
5. Si olvidó finalizar la salida al volver al coche, recorta el final; la app recalcula todas las cifras.
6. Exporta la ruta de cada perra en GPX o comparte una tarjeta resumen como imagen.

## 6. Requisitos funcionales

Hay 101 requisitos en 15 áreas. Prioridad MoSCoW: **M** (imprescindible para v1.0), **S** (debería estar en v1.0), **C** (podría, si hay tiempo). Cada criterio de aceptación es verificable y se traduce en al menos una prueba automatizada o de campo. Todo valor numérico citado como "configurable" tiene su valor por defecto en el apéndice A.

### 6.1 Conexión y transportes (CON)

| ID | Requisito | Prio | Criterio de aceptación |
| --- | --- | --- | --- |
| RF-CON-01 | Descubrir gateways por BLE filtrando por el UUID de servicio del perfil de protocolo | M | La lista muestra nombre, dirección y RSSI, se refresca cada ≤ 2 s y el escaneo se detiene tras el tiempo configurado |
| RF-CON-02 | Conectar por BLE con emparejamiento por PIN y negociación de MTU | M | Un PIN erróneo produce un mensaje específico y permite reintentar; el MTU negociado se registra |
| RF-CON-03 | Conectar por TCP a host y puerto configurables | S | Conecta a un nodo con Wi-Fi en la misma red local, sin internet |
| RF-CON-04 | Conectar por USB serie con velocidad configurable | C | Conecta a un nodo por USB-OTG y pide el permiso USB del sistema |
| RF-CON-05 | Guardar varios gateways, con uno predeterminado y conexión automática al abrir | M | Al abrir la app conecta al predeterminado sin interacción |
| RF-CON-06 | Reconexión automática con espera exponencial configurable (mínimo, máximo, variación aleatoria) | M | Sin límite de intentos durante una salida activa; reconecta en < 30 s (p95) al volver a estar en rango |
| RF-CON-07 | Estado de conexión visible en todo momento | M | La barra superior muestra conectado, conectando, reconectando (intento N), desconectado o error, con acción asociada |
| RF-CON-08 | Handshake completo con tiempo límite y validación de la configuración del gateway | M | Si la región no está definida o el firmware es inferior al mínimo, se informa y se ofrece el asistente |
| RF-CON-09 | Mantener la conexión en segundo plano mediante un servicio en primer plano | M | Con la pantalla apagada 8 h, todas las posiciones recibidas por el gateway llegan a la base de datos |
| RF-CON-10 | Ayuda contextual ante fallos típicos | S | Si la conexión BLE se rechaza, la app sugiere cerrar otras apps conectadas al nodo y reiniciar el Bluetooth |

### 6.2 Nodos de la malla (NOD)

| ID | Requisito | Prio | Criterio de aceptación |
| --- | --- | --- | --- |
| RF-NOD-01 | Base de datos de nodos oídos: ID, nombres, modelo, rol, última escucha, SNR, RSSI, saltos, batería y última posición | M | Se actualiza con cada NodeInfo, Position y Telemetry recibido y sobrevive a reinicios |
| RF-NOD-02 | Lista de nodos filtrable y ordenable | M | Filtros: asignados, sin asignar, con GPS, oídos en los últimos N minutos |
| RF-NOD-03 | Ocultar nodos ajenos | S | Un nodo oculto no aparece en mapa ni listas salvo en diagnóstico |
| RF-NOD-04 | Ficha técnica del nodo | C | Muestra hardware, firmware, rol, canal y métricas de radio |

### 6.3 Animales (ANI)

| ID | Requisito | Prio | Criterio de aceptación |
| --- | --- | --- | --- |
| RF-ANI-01 | Crear, editar y borrar un número ilimitado de animales: nombre, especie, color, icono, foto, notas y datos de identificación | M | Probado con 100 animales sin degradar el mapa; la especie sale de un catálogo editable |
| RF-ANI-02 | Asignar y reasignar un rastreador a un animal | M | Un nodo solo puede estar asignado a un animal activo; se conserva el historial de asignaciones |
| RF-ANI-03 | Parámetros por animal que heredan de los globales: intervalo esperado, umbral de caducidad, distancia de alerta, batería baja | M | Un valor vacío usa el global; la interfaz muestra de dónde viene cada valor |
| RF-ANI-04 | Grupos de animales para filtrar y aplicar reglas | S | Un animal puede estar en varios grupos; las reglas aceptan grupo como destino |
| RF-ANI-05 | Archivar un animal sin borrar su historial | S | Un animal archivado no aparece en el mapa pero sí en el historial |
| RF-ANI-06 | Validación de color accesible | S | Si el color elegido no contrasta ≥ 3:1 con el mapa, se avisa y se propone uno cercano |

### 6.4 Mapa en vivo (MAP)

| ID | Requisito | Prio | Criterio de aceptación |
| --- | --- | --- | --- |
| RF-MAP-01 | Marcador por animal con su color, icono, nombre opcional y antigüedad | M | El marcador se actualiza < 1 s (p95) tras recibir la posición |
| RF-MAP-02 | Estilo del marcador según frescura, no solo por color | M | Vivo, retrasado, caducado y perdido se distinguen también por opacidad, contorno e insignia |
| RF-MAP-03 | Posición y orientación del usuario | M | Usa GPS y brújula del móvil; funciona sin red |
| RF-MAP-04 | Rastro de cada animal con duración configurable y simplificación de puntos | M | 60 fps con 20 animales y 2 h de rastro en un móvil de gama media |
| RF-MAP-05 | Círculo de incertidumbre de la posición | M | Se calcula con la precisión declarada del paquete o el PDOP; se oculta si no hay datos |
| RF-MAP-06 | Panel inferior con la lista de animales: distancia, rumbo, antigüedad y batería | M | Ordenable por distancia, antigüedad o nombre; un toque centra el animal |
| RF-MAP-07 | Controles de cámara: centrar en mí, encuadrar todos, seguir a un animal | M | Cada control funciona con un solo toque y con lector de pantalla |
| RF-MAP-08 | Capas conmutables: base, relieve, rastros, geovallas, nodos sin asignar | S | La selección persiste entre sesiones |
| RF-MAP-09 | Formato de coordenadas configurable: decimal, grados-minutos-segundos y UTM | S | Las coordenadas copiadas coinciden con una herramienta de referencia en ≤ 1 m |
| RF-MAP-10 | Medir distancia entre dos puntos | S | Distancia geodésica con error < 0,5 % frente a la referencia |
| RF-MAP-11 | Marcadores del usuario: coche, punto de encuentro, refugio | C | Se guardan, se exportan y pueden usarse como centro de geovalla |
| RF-MAP-12 | Mapa usable sin regiones descargadas | M | Sin mapa base se muestra un fondo neutro con cuadrícula y escala, y todas las posiciones |

### 6.5 Mapas offline (OFF)

| ID | Requisito | Prio | Criterio de aceptación |
| --- | --- | --- | --- |
| RF-OFF-01 | Catálogo de fuentes en JSON: incluido en la app, actualizable desde una URL configurable y ampliable por el usuario | M | Un catálogo inválido se rechaza con un mensaje y se conserva el anterior |
| RF-OFF-02 | Descargar una región: selección de área, zoom máximo, estimación de tamaño y comprobación de espacio y de política de la fuente | M | La estimación se desvía < 25 % del tamaño final; nunca se supera el límite declarado por la fuente |
| RF-OFF-03 | Dos estrategias de descarga según la fuente: extracción PMTiles por rangos HTTP y paquete de teselas | M | Ambas producen una región visible en modo avión |
| RF-OFF-04 | Descargas en segundo plano, reanudables, con pausa, cancelación y reintentos | M | Tras perder la red o cerrar la app, la descarga continúa donde se quedó |
| RF-OFF-05 | Importar archivos `.pmtiles` desde el selector de archivos del sistema | M | Se validan cabecera y tipo de teselas antes de aceptar |
| RF-OFF-06 | Gestionar regiones: listar, renombrar, ver tamaño, actualizar y borrar | M | Se muestra el espacio total usado y el libre |
| RF-OFF-07 | Capa de relieve a partir de una fuente de elevación descargable | S | El sombreado se renderiza offline sobre el mapa base |
| RF-OFF-08 | Atribución visible de cada fuente activa | M | Cumple la licencia de cada fuente, incluida ODbL para datos OSM |
| RF-OFF-09 | Estilos incluidos (claro, oscuro, alto contraste) con fuentes tipográficas e iconos empaquetados | S | Ningún estilo hace peticiones de red al renderizar |
| RF-OFF-10 | Sugerir descarga al iniciar una salida en una zona sin mapa | C | Se detecta comparando la posición del usuario con las regiones guardadas |

### 6.6 Alertas (ALR)

| ID | Requisito | Prio | Criterio de aceptación |
| --- | --- | --- | --- |
| RF-ALR-01 | Regla de distancia máxima respecto al usuario (correa virtual) por animal o grupo | M | Se dispara una sola vez al cruzar el umbral, con histéresis |
| RF-ALR-02 | Regla de posición caducada: sin posición durante X minutos | M | Se evalúa aunque no lleguen paquetes (temporizador) |
| RF-ALR-03 | Regla de batería baja del collar | M | Usa la telemetría del dispositivo; umbral configurable |
| RF-ALR-04 | Regla de pérdida de conexión con el gateway durante una salida | M | Se dispara tras N segundos sin conexión |
| RF-ALR-05 | Geovalla fija, circular o poligonal: salir o entrar | S | El polígono se dibuja en el mapa o se importa en GeoJSON |
| RF-ALR-06 | Velocidad anómala sostenida | C | Detecta persecuciones (por ejemplo, > 15 km/h durante 60 s) |
| RF-ALR-07 | Notificaciones con canales Android por severidad, sonido y vibración configurables | M | Las críticas usan notificación de alta prioridad con pantalla completa si el usuario lo permite |
| RF-ALR-08 | Histéresis y antirrebote configurables | M | Una posición que oscila en el umbral no genera más de una alerta por ventana |
| RF-ALR-09 | Reconocer y posponer alertas, con registro en la salida | M | Cada alerta guarda hora de disparo, reconocimiento y resolución |
| RF-ALR-10 | Repetir las alertas críticas hasta que se reconozcan | S | Intervalo de repetición configurable |

### 6.7 Búsqueda guiada (GUI)

| ID | Requisito | Prio | Criterio de aceptación |
| --- | --- | --- | --- |
| RF-GUI-01 | Pantalla de navegación: flecha de rumbo relativa a la orientación del móvil, distancia, desnivel y antigüedad | M | Legible en 2 s a pleno sol; la flecha se congela y lo indica si la brújula está descalibrada |
| RF-GUI-02 | Vector de movimiento estimado a partir del rastro | M | Muestra dirección y velocidad solo si hay al menos 3 posiciones recientes |
| RF-GUI-03 | Medidor de señal (SNR y RSSI) con tendencia para la búsqueda cercana | S | Indica "te acercas" o "te alejas" con la media móvil de los últimos N paquetes |
| RF-GUI-04 | Sugerencias contextuales de búsqueda | S | Ejemplo: sin señal durante 5 min, sugiere subir a un punto alto |
| RF-GUI-05 | Compartir la última posición como texto | S | Incluye nombre, hora, coordenadas en decimal y UTM, y enlace `geo:` |

### 6.8 Acciones remotas (ACT)

| ID | Requisito | Prio | Criterio de aceptación |
| --- | --- | --- | --- |
| RF-ACT-01 | Pedir posición ahora | M | Muestra enviado, confirmado, respondido o sin respuesta tras el tiempo límite |
| RF-ACT-02 | Hacer sonar el collar | S | Activa la notificación externa del rastreador; funciona si este tiene zumbador y el módulo activado |
| RF-ACT-03 | Modo búsqueda remoto: cambiar el intervalo de posición del collar por administración PKC, con restauración automática | S | Al marcar "encontrado" o tras el tiempo máximo, se restaura el intervalo original |
| RF-ACT-04 | Presupuesto de transmisión | M | La app limita sus envíos por minuto (configurable) y explica por qué cuando bloquea uno |
| RF-ACT-05 | Activar y desactivar el modo búsqueda con un toque, por animal o para todos, con temporizador visible | M | Botón en la ficha, en la pantalla de navegar y en la notificación de alerta; muestra el intervalo activo, el tiempo restante y si el collar ha confirmado el cambio |
| RF-ACT-06 | Activación automática del modo búsqueda ante una alerta crítica | S | Configurable: nunca, preguntar (por defecto) o siempre |
| RF-ACT-07 | Modo salida: intervalo intermedio durante las salidas para mejorar las estadísticas, restaurado al finalizar | S | Desactivado por defecto; antes de activarlo la app muestra el impacto estimado en batería del collar y en tiempo de aire |

### 6.9 Provisión de nodos (PRV)

| ID | Requisito | Prio | Criterio de aceptación |
| --- | --- | --- | --- |
| RF-PRV-01 | Plantillas de configuración editables: rastreador, gateway y repetidor | S | Cada plantilla define solo los campos que cambia; el resto se respeta |
| RF-PRV-02 | Aplicar una plantilla a un nodo conectado, con vista de diferencias y escritura transaccional | S | Si la escritura falla a medias, se informa y se puede reintentar sin dejar el nodo inconsistente |
| RF-PRV-03 | Registrar la clave pública del gateway como admin key del collar | S | Tras provisionar, una petición de administración remota de prueba tiene éxito |
| RF-PRV-04 | Generar un canal privado con clave aleatoria de 256 bits | S | La clave se genera con un generador criptográfico seguro y nunca se registra en los logs |
| RF-PRV-05 | Validar la compatibilidad entre gateway y rastreadores: región, preset y canal | M | Si no coinciden, se señala el nodo afectado y la diferencia exacta |

### 6.10 Salidas e historial (SAL)

| ID | Requisito | Prio | Criterio de aceptación |
| --- | --- | --- | --- |
| RF-SAL-01 | Iniciar y finalizar salidas, con lista de comprobación previa | M | La lista refleja el estado real de conexión, frescura, batería, mapa y permisos |
| RF-SAL-02 | Persistir todas las posiciones recibidas, haya salida o no, con retención configurable | M | Cero posiciones perdidas en la prueba de estrés de 10.000 paquetes |
| RF-SAL-03 | Resumen de salida | M | Distancia por animal, alejamiento máximo, duración y alertas |
| RF-SAL-04 | Reproducción temporal del historial | S | Barra de tiempo con velocidad ajustable |
| RF-SAL-05 | Recuperación tras cierre inesperado | M | Si la app muere durante una salida, al reabrir la salida sigue activa y el servicio se restablece |

### 6.11 Exportar y compartir (EXP)

| ID | Requisito | Prio | Criterio de aceptación |
| --- | --- | --- | --- |
| RF-EXP-01 | Exportar una salida o un animal a GPX 1.1, GeoJSON y CSV | M | Los archivos validan contra sus esquemas y abren en herramientas de referencia |
| RF-EXP-02 | Paquete de grupo por QR o archivo, con cifrado opcional por contraseña | S | Se avisa de que contiene la clave del canal |
| RF-EXP-03 | Copia de seguridad y restauración de la configuración, con o sin historial | M | Una restauración en otro móvil reproduce animales, gateways, reglas y fuentes |
| RF-EXP-04 | Importar un paquete de grupo con revisión previa | S | El usuario ve qué se crea o sobrescribe antes de confirmar |

### 6.12 Configuración (CFG)

| ID | Requisito | Prio | Criterio de aceptación |
| --- | --- | --- | --- |
| RF-CFG-01 | Todos los parámetros del apéndice A editables, con valor por defecto visible y opción de restablecer | M | Ningún parámetro del apéndice A está fijado en el código |
| RF-CFG-02 | Unidades (métrico o imperial), formato de coordenadas y de hora | M | Se aplican en toda la app, incluidas notificaciones y exportaciones de texto |
| RF-CFG-03 | Temas: sistema, claro, oscuro, alto contraste exterior y nocturno | M | El tema nocturno no supera la luminancia configurada |
| RF-CFG-04 | Idioma de la app independiente del sistema | M | Español e inglés completos; añadir un idioma solo requiere traducir recursos |
| RF-CFG-05 | Modo avanzado con el perfil de protocolo editable | S | Cada valor se valida (formato UUID, rangos) y se puede restablecer |
| RF-CFG-06 | Mantener la pantalla encendida en el mapa | S | Opción desactivada por defecto |

### 6.13 Simulador (SIM)

| ID | Requisito | Prio | Criterio de aceptación |
| --- | --- | --- | --- |
| RF-SIM-01 | Transporte simulado que implementa la misma interfaz que BLE, TCP y USB | M | Todas las pruebas de integración pasan con él, sin hardware |
| RF-SIM-02 | Escenarios en JSON: número de animales, trayectorias, cortes de señal, batería y respuesta a comandos | M | Incluye escenarios de serie: paseo, animal perdido, batería agotándose y 100 animales |
| RF-SIM-03 | Modo demo desde el onboarding y los ajustes, claramente señalizado | M | Una franja visible indica "Datos simulados" en todas las pantallas |

### 6.14 Diagnóstico (DIA)

| ID | Requisito | Prio | Criterio de aceptación |
| --- | --- | --- | --- |
| RF-DIA-01 | Registro de paquetes recibidos y enviados con filtros | S | Muestra puerto, origen, destino, tamaño, SNR y RSSI |
| RF-DIA-02 | Registro de eventos y errores exportable | S | Las claves se enmascaran por defecto; las coordenadas solo se incluyen si el usuario lo elige |
| RF-DIA-03 | Prueba de alcance asistida | C | Registra SNR y RSSI frente a la distancia y los dibuja en el mapa |

### 6.15 Actividad y estadísticas (EST)

Cada salida genera un registro de actividad por animal, con las métricas de una app deportiva. Las métricas se calculan solo con las posiciones recibidas por radio, así que la app muestra siempre su calidad y nunca presenta una estimación como medida exacta (algoritmo en la sección 10.6).

| ID | Requisito | Prio | Criterio de aceptación |
| --- | --- | --- | --- |
| RF-EST-01 | Métricas por animal y salida: distancia, duración, tiempo en movimiento, velocidad media (total y en movimiento), velocidad máxima, desnivel positivo y negativo, altitud mínima y máxima, alejamiento máximo del usuario | M | Con trayectorias sintéticas de referencia, error < 2 % en distancia y < 5 % en desnivel frente al valor teórico |
| RF-EST-02 | Filtrado de calidad: incertidumbre excesiva, saltos imposibles, oscilación con el animal parado | M | Una posición errónea a 5 km no altera la distancia; un animal quieto 30 min no acumula distancia |
| RF-EST-03 | Indicador de calidad y tratamiento de huecos | M | Cada métrica muestra el intervalo de muestreo mediano y el porcentaje de tiempo cubierto; los huecos se dibujan discontinuos y no suman distancia |
| RF-EST-04 | Rastro propio del usuario grabado con el GPS del móvil durante la salida, con las mismas métricas | M | Funciona con la pantalla apagada dentro del servicio en primer plano |
| RF-EST-05 | Estadísticas en vivo durante la salida | S | El panel del mapa muestra distancia y alejamiento actual de cada animal, actualizados con cada posición |
| RF-EST-06 | Detalle de salida: mapa con rutas por color, tarjeta por animal, comparativa y gráficas de altitud y velocidad | M | Abre en < 1 s una salida de 10 h con 5 animales |
| RF-EST-07 | Parciales por kilómetro | C | Tabla de tiempos por kilómetro para cada animal |
| RF-EST-08 | Actividad por animal: lista de salidas y totales por semana, mes y año | M | Los totales coinciden con la suma de sus salidas |
| RF-EST-09 | Récords por animal: salida más larga, mayor desnivel, mayor velocidad máxima, mayor alejamiento | S | Un récord se recalcula si se edita o borra la salida que lo tenía |
| RF-EST-10 | Editar salida: nombre, notas, recortar inicio y final, excluir un animal | S | Toda edición recalcula las métricas y los récords afectados |
| RF-EST-11 | Tarjeta resumen compartible como imagen | C | Imagen con mapa y cifras, sin coordenadas exactas si el usuario lo elige |

## 7. Requisitos no funcionales

Los requisitos no funcionales fijan el nivel "profesional": fiabilidad medible, consumo acotado, accesibilidad y mantenibilidad. Las cifras de rendimiento se miden en un móvil de referencia de gama media (4 GB de RAM, Android 12 o superior).

| ID | Categoría | Requisito | Medida o verificación |
| --- | --- | --- | --- |
| RNF-REL-01 | Fiabilidad | Cero pérdida de posiciones recibidas | Se persiste en una transacción antes de emitir a la interfaz; prueba de estrés de 10.000 paquetes |
| RNF-REL-02 | Fiabilidad | Recuperación tras la muerte del proceso durante una salida | El servicio se restablece y reanuda en < 10 s |
| RNF-REL-03 | Fiabilidad | Tolerancia a datos malformados | Fuzzing del decodificador con 100.000 entradas aleatorias sin excepciones no controladas |
| RNF-REL-04 | Fiabilidad | Estabilidad | ≥ 99,5 % de sesiones sin cierre inesperado en la beta |
| RNF-PERF-01 | Rendimiento | Arranque en frío hasta el mapa visible, sin red | < 3 s |
| RNF-PERF-02 | Rendimiento | Latencia de actualización del marcador | < 1 s (p95) desde la recepción |
| RNF-PERF-03 | Rendimiento | Fluidez del mapa | 60 fps objetivo; nunca < 30 fps con 100 animales y rastros activos |
| RNF-PERF-04 | Rendimiento | Consultas a base de datos | < 50 ms para las consultas del mapa con 1 millón de posiciones almacenadas |
| RNF-PERF-05 | Rendimiento | Memoria | < 300 MB en uso típico |
| RNF-BAT-01 | Batería | Consumo durante una salida | ≤ 15 % en 8 h con la pantalla mayormente apagada (a validar en campo) |
| RNF-BAT-02 | Batería | GPS del móvil adaptativo | Precisión equilibrada con la pantalla apagada; alta precisión solo en navegación |
| RNF-BAT-03 | Batería | Sensores bajo demanda | La brújula solo funciona con el mapa o la navegación en pantalla; sin wakelocks permanentes |
| RNF-SEC-01 | Seguridad | Secretos cifrados en reposo | Claves de canal y contraseñas cifradas con una clave guardada en Android Keystore |
| RNF-SEC-02 | Seguridad | Ningún secreto en registros | Prueba automatizada que busca claves conocidas en los logs exportados |
| RNF-SEC-03 | Seguridad | Descargas seguras | Solo HTTPS para fuentes remotas; verificación de hash si la fuente lo publica |
| RNF-SEC-04 | Seguridad | Paquete de grupo protegido | Cifrado opcional con contraseña (AES-GCM y clave derivada con un KDF lento) |
| RNF-SEC-05 | Seguridad | Superficie mínima | Solo se exportan los componentes Android imprescindibles; los intents externos se validan |
| RNF-PRIV-01 | Privacidad | Sin rastreo | Sin analítica ni SDK de terceros que envíen datos; sin dependencia de Google Play Services |
| RNF-PRIV-02 | Privacidad | Datos locales | Las posiciones quedan en el almacenamiento interno; las copias en la nube de Android excluyen secretos y, por defecto, el historial |
| RNF-A11Y-01 | Accesibilidad | Contraste y lector de pantalla | WCAG 2.2 AA; todos los controles etiquetados para TalkBack |
| RNF-A11Y-02 | Accesibilidad | Zonas táctiles | ≥ 48 dp en general y ≥ 56 dp en acciones críticas, aptas para guantes |
| RNF-A11Y-03 | Accesibilidad | Texto ampliado | Funcional con la fuente del sistema al 200 % |
| RNF-A11Y-04 | Accesibilidad | No depender del color | Todo estado tiene una señal adicional: forma, icono, texto o patrón |
| RNF-I18N-01 | Internacionalización | Textos externalizados | Cero textos visibles en el código; plurales y formatos locales; preparado para escritura de derecha a izquierda |
| RNF-I18N-02 | Internacionalización | Idiomas | Español e inglés al 100 %; pseudolocalización en las pruebas |
| RNF-MAINT-01 | Mantenibilidad | Modularidad y cobertura | Dominio sin dependencias de Android; cobertura ≥ 80 % en dominio y protocolo, ≥ 60 % global |
| RNF-MAINT-02 | Mantenibilidad | Análisis estático | Detekt, Android Lint y formato sin errores en integración continua |
| RNF-MAINT-03 | Mantenibilidad | Documentación | KDoc en la API pública de los módulos core; cada decisión relevante en un ADR |
| RNF-COMP-01 | Compatibilidad | Versiones de Android | Desde Android 8.0 (API 26); `targetSdk` el exigido por Google Play en la fecha de publicación |
| RNF-COMP-02 | Compatibilidad | Hardware probado | SenseCAP T1000-E, LilyGO T-Beam Supreme, Heltec V3 y RAK4631 con firmware ≥ 2.5 |
| RNF-COMP-03 | Compatibilidad | Sin servicios de Google | Funciona completo en un Android sin Google Play Services |
| RNF-PORT-01 | Portabilidad | Base para iOS | Dominio y protocolo en Kotlin puro (JVM), sin APIs de Android |
| RNF-LEGAL-01 | Legal | Licencias y marca | GPL-3.0; pantalla de licencias de terceros; atribución de mapas; aviso de marca no oficial |
| RNF-OBS-01 | Observabilidad | Registro local | Logs estructurados con niveles en un búfer circular local, exportable por el usuario |
| RNF-UX-01 | Usabilidad | Lectura en exterior | La información crítica de un animal se entiende en 2 s en la prueba con usuarios a pleno sol |

## 8. Arquitectura

La app sigue una arquitectura hexagonal en módulos Gradle. El dominio es Kotlin puro y define puertos (interfaces); los adaptadores (Meshtastic, Room, MapLibre, GPS del móvil, notificaciones) los implementan. La interfaz usa Jetpack Compose con flujo de datos unidireccional. Un único servicio en primer plano es dueño de la conexión con la malla, y la base de datos es la fuente de verdad: todo lo que ve la interfaz sale de ella.

### 8.1 Vista de capas

```mermaid
flowchart TB
    subgraph UI["Presentación (Android)"]
        S["Pantallas Compose"] --> VM["ViewModels: estado, eventos, efectos"]
    end
    subgraph DOM["Dominio (Kotlin puro)"]
        UC["Casos de uso"]
        RULES["Reglas: frescura, alertas, geodesia"]
        PORTS["Puertos: MeshGateway, Repositorios, LocationSource, MapStore, Notifier, Clock"]
    end
    subgraph ADP["Adaptadores (Android / JVM)"]
        MESH["Malla: SDK Meshtastic tras adaptador, simulador"]
        DB["Room + DataStore + Keystore"]
        MAP["MapLibre + motor de descargas"]
        LOC["GPS y brújula del móvil"]
        NOTI["Notificaciones y servicio en primer plano"]
    end
    VM --> UC
    UC --> RULES
    UC --> PORTS
    MESH -. implementa .-> PORTS
    DB -. implementa .-> PORTS
    MAP -. implementa .-> PORTS
    LOC -. implementa .-> PORTS
    NOTI -. implementa .-> PORTS
```

Regla de dependencias: las flechas de código apuntan siempre hacia el dominio. El dominio no importa nada de Android, del SDK de Meshtastic ni de MapLibre.

### 8.2 Módulos Gradle

| Módulo | Responsabilidad | Tipo |
| --- | --- | --- |
| `:app` | `Application`, actividad única, navegación, inyección de dependencias, declaración del servicio | Android app |
| `:build-logic` | Plugins de convención de Gradle (Android, Compose, Kotlin JVM, pruebas, calidad) | Gradle |
| `:core:common` | `AppResult`, `AppError`, `Clock`, dispatchers, interfaz de logging | Kotlin JVM |
| `:core:model` | Entidades y value objects del dominio | Kotlin JVM |
| `:core:geo` | Distancia, rumbo, UTM, punto en polígono, simplificación de rastros | Kotlin JVM |
| `:core:domain` | Casos de uso, puertos, reglas de frescura y motor de alertas | Kotlin JVM |
| `:core:mesh` | Adaptador de malla: transportes, perfil de protocolo, mapeo de paquetes a eventos de dominio | Android library |
| `:core:mesh-simulator` | Gateway simulado y motor de escenarios | Kotlin JVM |
| `:core:database` | Room: entidades, DAOs, migraciones | Android library |
| `:core:datastore` | Ajustes (DataStore) y secretos (Keystore) | Android library |
| `:core:maps` | Catálogo de fuentes, motores de descarga, almacenamiento de regiones, generador de estilos | Android library |
| `:core:location` | Adaptadores de GPS y brújula del móvil | Android library |
| `:core:notifications` | Canales de notificación y presentación de alertas | Android library |
| `:core:designsystem` | Tema, tipografía, colores, componentes base, iconos | Android library |
| `:core:map-ui` | Componente Compose del mapa y capas de animales, rastros y geovallas | Android library |
| `:core:testing` | Fakes de puertos, reglas de prueba, datos de ejemplo | Kotlin JVM + Android |
| `:feature:onboarding` | Bienvenida, permisos, modo demo | Android library |
| `:feature:gateways` | Buscar, emparejar y gestionar gateways | Android library |
| `:feature:map` | Mapa en vivo y panel de animales | Android library |
| `:feature:subjects` | Alta y edición de animales, grupos y asignación de nodos | Android library |
| `:feature:navigate` | Búsqueda guiada y acciones remotas | Android library |
| `:feature:outings` | Salidas, lista de comprobación, historial y reproducción | Android library |
| `:feature:offlinemaps` | Catálogo, descarga, importación y gestión de regiones | Android library |
| `:feature:alerts` | Reglas, registro y reconocimiento de alertas | Android library |
| `:feature:provisioning` | Plantillas y asistente de configuración de nodos | Android library |
| `:feature:share` | Paquete de grupo, QR, copia de seguridad, exportaciones | Android library |
| `:feature:settings` | Preferencias, modo avanzado, licencias, acerca de | Android library |
| `:feature:diagnostics` | Registro de paquetes y eventos, prueba de alcance | Android library |

```mermaid
flowchart LR
    app[":app"] --> features[":feature:* (12)"]
    app --> adapters["Adaptadores core: mesh, database, datastore, maps, location, notifications"]
    features --> domain[":core:domain"]
    features --> ui[":core:designsystem + :core:map-ui"]
    adapters --> domain
    domain --> model[":core:model"]
    domain --> geo[":core:geo"]
    domain --> common[":core:common"]
    sim[":core:mesh-simulator"] --> domain
    app --> sim
```

Reglas: un módulo `feature` nunca depende de otro `feature`; la navegación entre ellos se resuelve en `:app` con rutas tipadas. Los adaptadores solo los conoce `:app`, que los inyecta.

### 8.3 Componentes en tiempo de ejecución

```mermaid
flowchart LR
    subgraph SVC["MeshForegroundService"]
        CM["ConnectionManager: máquina de estados"] --> TR["Transporte: BLE, TCP, USB o simulado"]
        TR --> DEC["Decodificador y deduplicador"]
        DEC --> RT["PacketRouter por puerto"]
        RT --> POS["PositionHandler"]
        RT --> NI["NodeInfoHandler"]
        RT --> TEL["TelemetryHandler"]
        RT --> RTG["RoutingHandler: ACK y errores"]
        AE["AlertEngine"]
        TICK["Temporizador de frescura"] --> AE
    end
    POS --> DB[("Room")]
    NI --> DB
    TEL --> DB
    RTG --> CMD["CommandTracker"]
    DB --> AE
    LOCS["Posición del usuario"] --> AE
    AE --> DB
    AE --> NOT["Notifier"]
    DB --> VMS["ViewModels"]
    VMS --> UIS["Pantallas"]
    UIS --> CMDS["Comandos del usuario"] --> CM
```

El servicio vive mientras haya una salida activa o el usuario pida mantener la conexión. Fuera de una salida, la conexión se mantiene solo con la app en primer plano, para ahorrar batería (configurable).

### 8.4 Stack tecnológico

Las versiones exactas se fijan en el catálogo de versiones (`gradle/libs.versions.toml`) al empezar el proyecto, siempre en la última estable compatible.

| Ámbito | Elección | Motivo |
| --- | --- | --- |
| Lenguaje | Kotlin 2.x, corrutinas y Flow | Estándar de Android; base para Kotlin Multiplatform |
| Interfaz | Jetpack Compose con Material 3 | Declarativa, accesible, temas dinámicos |
| Navegación | Navigation Compose con rutas tipadas (kotlinx.serialization) | Seguridad de tipos entre módulos |
| Inyección de dependencias | Hilt con KSP | Integración con ViewModel, WorkManager y servicios |
| Persistencia | Room (con WAL) y DataStore | Consultas reactivas, migraciones probadas |
| Secretos | Android Keystore con cifrado AES-GCM | Claves no extraíbles del dispositivo |
| Malla | SDK oficial `org.meshtastic:sdk-*` (GPL-3.0) tras un adaptador propio; alternativa: protobufs oficiales con Wire y transporte propio | Ver ADR-001 en la sección 18 |
| Mapa | MapLibre Native Android 11.7 o superior | Libre, vectorial, lee PMTiles locales con `pmtiles://file://` |
| Descargas | WorkManager + OkHttp | Reanudables, con restricciones de red y batería |
| Serialización | kotlinx.serialization (JSON) | Catálogos, escenarios, copias de seguridad, paquete de grupo |
| Fechas | kotlinx-datetime | Dominio sin APIs de Android |
| QR | ZXing (generación) y CameraX con ZXing (lectura) | Sin dependencias de Google Play Services |
| Imágenes | Coil | Fotos de los animales |
| Pruebas | JUnit 5 (módulos JVM), JUnit 4 + Robolectric, Compose UI Test, Turbine, MockK, Roborazzi (capturas) | Pirámide completa sin hardware |
| Calidad | Detekt, Android Lint, Spotless con ktlint, Kover (cobertura) | Bloquean la integración continua si fallan |

### 8.5 Convenciones de código

- **Flujo unidireccional:** cada pantalla expone un `UiState` inmutable, recibe `UiEvent` y emite `UiEffect` de un solo uso (navegación, mensajes).
- **Errores como valores:** los casos de uso devuelven `AppResult<T>`; `AppError` es una jerarquía sellada con código estable, mensaje localizable y acción sugerida. Las excepciones no cruzan capas.
- **Tiempo inyectado:** todo cálculo dependiente del tiempo usa el puerto `Clock`, para poder probarlo.
- **Identificadores tipados:** `SubjectId`, `NodeNum`, `OutingId` son value classes; nunca enteros sueltos.
- **Sin valores mágicos:** los parámetros salen de `SettingsRepository` o del perfil de protocolo; los textos, de los recursos.

## 9. Integración con Meshtastic

Todo acceso a la malla pasa por un único puerto de dominio, `MeshGateway`. Su implementación usa los modelos de protocolo oficiales de Meshtastic y transportes propios parametrizados por un perfil de protocolo, de modo que ningún UUID, tamaño de marco ni tiempo de espera queda fijado en el código. La decisión de apoyarse en el SDK oficial está en el ADR-001 (sección 18).

El protocolo con el dispositivo es sencillo: un flujo de mensajes `ToRadio` (del móvil al nodo) y `FromRadio` (del nodo al móvil), con toda la variedad de contenido en Protocol Buffers ([API de clientes de Meshtastic](https://meshtastic.org/docs/development/device/client-api/)).

### 9.1 Puerto de dominio

```kotlin
interface MeshGateway {
    val connectionState: StateFlow<ConnectionState>
    val events: Flow<MeshEvent> // PositionReceived, NodeUpdated, TelemetryReceived, CommandResult, ...

    suspend fun connect(target: GatewayTarget, profile: ProtocolProfile): AppResult<GatewayInfo>
    suspend fun disconnect()

    suspend fun requestPosition(node: NodeNum): AppResult<CommandHandle>
    suspend fun sendText(node: NodeNum, text: String): AppResult<CommandHandle>
    suspend fun readLocalConfig(): AppResult<NodeConfiguration>
    suspend fun writeConfig(target: AdminTarget, changes: ConfigChangeSet): AppResult<Unit>
}

sealed interface GatewayTarget {
    data class Ble(val address: String) : GatewayTarget
    data class Tcp(val host: String, val port: Int) : GatewayTarget
    data class Usb(val deviceId: String, val baudRate: Int) : GatewayTarget
    data class Simulated(val scenarioId: String) : GatewayTarget
}
```

El dominio solo ve `MeshEvent` y `NodeConfiguration`, que son tipos propios. Los tipos generados del protocolo nunca salen de `:core:mesh`.

### 9.2 Transportes

| Transporte | Cómo funciona | Parámetros del perfil |
| --- | --- | --- |
| Bluetooth LE | Un servicio GATT con tres características: `ToRadio` (escritura), `FromRadio` (lectura) y `FromNum` (notificación de datos nuevos). Se negocia MTU 512; ante cada notificación se lee `FromRadio` en bucle hasta recibir un valor vacío | UUID de servicio y características, MTU, tiempo límite de cada operación GATT |
| TCP/IP | Socket con marcos: 2 bytes de inicio, 2 bytes de longitud y el protobuf | Puerto, bytes de inicio, tamaño máximo de marco, tiempo límite |
| USB serie | Mismo formato de marco que TCP; latido periódico para mantener viva la sesión | Velocidad, intervalo de latido |
| Simulado | Implementa la misma interfaz y genera eventos desde un escenario JSON | Escenario, factor de velocidad del tiempo |

Reglas del transporte BLE, por las particularidades de Android:

- Una sola operación GATT a la vez, con cola serializada y tiempo límite por operación.
- Tratamiento explícito de errores genéricos de la pila (por ejemplo, el estado 133): cerrar el GATT, esperar y reintentar con espera exponencial.
- Emparejamiento (bonding) gestionado por la app, con mensajes claros si el PIN es erróneo o el sistema guarda un emparejamiento antiguo.

### 9.3 Handshake

```mermaid
sequenceDiagram
    autonumber
    participant App as PawTrace
    participant GW as Gateway
    App->>GW: Conectar (BLE, TCP o USB) y emparejar si hace falta
    App->>GW: Negociar MTU y activar notificaciones de FromNum (solo BLE)
    App->>GW: ToRadio.want_config_id = nonce aleatorio
    loop Hasta config_complete_id == nonce
        GW-->>App: FromRadio: my_info, metadata, node_info x N, config, module_config, channel
    end
    App->>App: Validar región, firmware mínimo y canales
    App->>App: Volcar la base de nodos a Room en una transacción
    App-->>App: Estado = Ready
    loop Funcionamiento normal
        GW-->>App: Notificación FromNum
        App->>GW: Leer FromRadio en bucle hasta vacío
    end
```

El nonce evita mezclar respuestas de un handshake anterior incompleto. Si no llega `config_complete_id` en el tiempo límite configurado, la conexión pasa a error y se reintenta.

### 9.4 Recepción y decodificación

| Contenido recibido | Puerto | Tratamiento |
| --- | --- | --- |
| `my_info`, `metadata` | — | Identidad y firmware del gateway |
| `node_info` | — | Alta o actualización de nodos; incluye la última posición conocida por el gateway |
| `config`, `module_config`, `channel` | — | Configuración del gateway, para validar compatibilidad y para provisión |
| `packet` con `POSITION_APP` | 3 | Posición: validar, normalizar y persistir |
| `packet` con `NODEINFO_APP` | 4 | Nombre largo, nombre corto, hardware, rol y clave pública |
| `packet` con `TELEMETRY_APP` | 67 | Batería, voltaje y uso del canal |
| `packet` con `ROUTING_APP` | 5 | Confirmaciones y errores de los comandos enviados |
| `packet` con `ADMIN_APP` | 6 | Respuestas de administración remota (incluida la clave de sesión) |
| `packet` con `TEXT_MESSAGE_APP` | 1 | Solo diagnóstico |
| `queueStatus` | — | Huecos libres en la cola de envío del gateway, para el planificador de comandos |
| Paquetes cifrados de otros canales u otros puertos | — | Se cuentan en diagnóstico y se descartan |

Normalización de posiciones:

1. **Coordenadas:** `latitude_i` y `longitude_i` son enteros en unidades de 1e-7 grados. Se descartan (0, 0) y los valores fuera de rango.
2. **Hora:** se usa la hora del fix GPS del paquete. Si falta o se desvía de la hora de recepción más de la tolerancia configurada, se usa la hora de recepción y se marca la posición como "hora aproximada".
3. **Precisión:** el campo de bits de precisión determina el radio de incertidumbre; el PDOP y el número de satélites se guardan como calidad.
4. **Deduplicación:** por pareja (origen, ID de paquete) dentro de una ventana configurable, porque un mismo paquete puede llegar por varios caminos de la malla.
5. **Metadatos de radio:** se guardan SNR, RSSI, saltos recorridos y la hora de recepción, que alimentan el medidor de señal.
6. **Persistencia primero:** la posición se escribe en Room antes de emitirse; la interfaz la recibe desde la consulta reactiva.

### 9.5 Envío de comandos

| Comando | Implementación | Requisitos |
| --- | --- | --- |
| Pedir posición ahora | Paquete al nodo con puerto `POSITION_APP` y `want_response`; se sigue por su ID de paquete | Ninguno especial |
| Hacer sonar el collar | Mensaje de texto directo con el carácter de campana; el collar tiene activado el aviso por campana con zumbador en su módulo de notificación externa | Collar con zumbador y módulo configurado (lo hace la plantilla de provisión) |
| Modo búsqueda remoto | `AdminMessage`: primero se lee la configuración de posición para obtener la clave de sesión; después se escribe el nuevo intervalo con esa clave | Firmware 2.5+ y clave pública del gateway registrada como admin key del collar ([administración remota](https://meshtastic.org/docs/configuration/remote-admin/)) |
| Configuración local | `AdminMessage` al propio nodo conectado, dentro de una transacción de edición que se confirma al final | Conexión directa con el nodo |

Todos los comandos pasan por un `CommandScheduler`:

- **Cubo de fichas:** un máximo de envíos por minuto (configurable) para respetar el ciclo de trabajo y no saturar el canal compartido.
- **Prioridades:** pedir posición en modo búsqueda tiene prioridad sobre tareas de configuración.
- **Cola del dispositivo:** no se envía si el gateway informa de que su cola está llena.
- **Seguimiento:** cada comando tiene un estado observable (en cola, enviado, confirmado, respondido, fallido o expirado) con tiempo límite configurable.

### 9.6 Perfil de protocolo

Las constantes del protocolo se agrupan en `ProtocolProfile`, serializable en JSON. La app trae un perfil por defecto con los valores publicados por Meshtastic; el modo avanzado permite editarlo, validarlo, exportarlo y restablecerlo. Esto sirve para firmwares derivados, pruebas y futuras versiones del protocolo sin publicar una actualización.

| Campo | Valor por defecto |
| --- | --- |
| UUID del servicio BLE | `6ba1b218-15a8-461f-9fa8-5dcae273eafd` |
| UUID de `ToRadio` | `f75c76d2-129e-4dad-a1dd-7866124401e7` |
| UUID de `FromRadio` | `2c55e69e-4993-11ed-b878-0242ac120002` |
| UUID de `FromNum` | `ed9da18c-a800-4f66-a670-aa7547e34453` |
| MTU solicitado | 512 |
| Bytes de inicio de marco (TCP y serie) | `0x94`, `0xC3` |
| Tamaño máximo de marco | 512 bytes |
| Puerto TCP | 4403 |
| Velocidad serie | 115200 baudios |
| Tiempo límite del handshake | 30 s |
| Tiempo límite por operación GATT | 10 s |
| Intervalo de latido (serie) | 60 s |
| Firmware mínimo | 2.5.0 |
| Escala de coordenadas | 1e-7 |
| Dirección de difusión | `0xFFFFFFFF` |

Los UUID se han contrastado con la [documentación de la API de clientes](https://meshtastic.org/docs/development/device/client-api/). Los valores marcados como tiempos son decisiones de diseño, ajustables tras las pruebas de campo.

### 9.7 Compatibilidad y evolución del protocolo

- La versión de los modelos de protocolo se fija en el catálogo de versiones y se actualiza de forma deliberada, nunca automática.
- Pruebas de contrato con paquetes reales capturados de cada modelo de hardware (archivos de referencia en `:core:mesh`), que deben seguir decodificándose tras cada actualización.
- Campos desconocidos o nuevos se ignoran sin error; un cambio incompatible se detecta por la versión de firmware y se avisa al usuario.

### 9.8 Perfiles de intervalo del collar

Cada collar funciona con uno de tres perfiles de intervalo: normal, salida y búsqueda. La app cambia de perfil por administración remota y siempre restaura el anterior. Cada perfil fija a la vez el intervalo de envío y el de lectura del GPS: si el GPS se lee con menos frecuencia que el envío, el collar repite la misma posición y el intervalo corto no sirve de nada.

| Perfil | Envío de posición | Lectura del GPS | Cuándo se usa |
| --- | --- | --- | --- |
| De fábrica (sin provisionar) | Envío inteligente: al moverse al menos 100 m y con un mínimo de 30 s entre envíos; parado, cada 15 min | Cada 2 min | Collar recién comprado ([valores por defecto de Meshtastic](https://meshtastic.org/docs/configuration/radio/position/)) |
| Normal | Cada 60 s, fijo | Cada 30 s | Uso diario (plantilla de provisión) |
| Salida | Cada 30 s | Cada 15 s | Durante una salida, si el usuario activa el modo salida para ese animal |
| Búsqueda | Cada 15 s | Cada 5 s | Animal perdido: botón o alerta crítica |

Los intervalos de los perfiles normal, salida y búsqueda son valores por defecto configurables (apéndice A).

```mermaid
stateDiagram-v2
    [*] --> Normal
    Normal --> Salida: iniciar salida con modo salida
    Salida --> Normal: finalizar salida
    Normal --> Busqueda: activar búsqueda
    Salida --> Busqueda: activar búsqueda
    Busqueda --> Restaurando: encontrado, desactivar o tiempo máximo
    Restaurando --> Normal: confirmado y sin salida activa
    Restaurando --> Salida: confirmado y con salida activa
    Restaurando --> Desincronizado: sin confirmación tras los reintentos
    Desincronizado --> Restaurando: el collar vuelve a oírse
```

Reglas:

- **Antes de cambiar, leer.** La app guarda el intervalo que el collar tiene realmente, no el de la plantilla, y restaura ese valor.
- **Confirmación real.** Un cambio se da por aplicado cuando llega la respuesta de administración o cuando las posiciones empiezan a llegar al nuevo ritmo. Hasta entonces la interfaz muestra "pendiente".
- **El comando necesita alcance.** Si el collar está fuera de cobertura, el cambio queda en cola y se reenvía en cuanto se oye cualquier paquete suyo, directamente o a través de la malla. Por eso, en salidas de riesgo conviene activar el modo salida desde el principio.
- **Receptor encendido.** El collar debe mantener la radio escuchando entre envíos para recibir comandos. La plantilla de provisión no activa modos de ahorro que apaguen la radio; se verifica en la primera prueba de campo para cada modelo de collar.
- **Coste visible.** Antes de activar un perfil más rápido, la app muestra el tiempo de aire estimado por paquete (calculado con los parámetros del preset LoRa activo), el porcentaje del ciclo de trabajo resultante y la autonomía estimada del collar a partir de la tendencia de su batería.
- **Nunca olvidado.** El modo búsqueda tiene un tiempo máximo; si la restauración falla, el animal queda marcado como "desincronizado" en la lista hasta que se resuelva.

## 10. Modelo de dominio y datos

El modelo separa el **animal** (lo que le importa al usuario) del **nodo** (el hardware que emite). La asignación entre ambos tiene historia, así que cambiar el collar de un animal no rompe su historial. Las preferencias viven en DataStore, los secretos cifrados con Keystore, y todo lo demás en Room.

### 10.1 Diagrama entidad-relación

```mermaid
erDiagram
    SUBJECT ||--o{ NODE_ASSIGNMENT : tiene
    NODE ||--o{ NODE_ASSIGNMENT : asignado_en
    SPECIES ||--o{ SUBJECT : clasifica
    SUBJECT_GROUP ||--o{ GROUP_MEMBER : agrupa
    SUBJECT ||--o{ GROUP_MEMBER : pertenece
    NODE ||--o{ POSITION_FIX : emite
    SUBJECT ||--o{ POSITION_FIX : localiza
    NODE ||--o{ TELEMETRY : emite
    OUTING ||--o{ POSITION_FIX : agrupa
    OUTING ||--o{ OUTING_SUBJECT : incluye
    SUBJECT ||--o{ OUTING_SUBJECT : participa
    ALERT_RULE ||--o{ ALERT_EVENT : dispara
    SUBJECT ||--o{ ALERT_EVENT : afecta
    OUTING ||--o{ ALERT_EVENT : registra
    GEOFENCE ||--o{ ALERT_RULE : usada_por
    GATEWAY }o--|| PROTOCOL_PROFILE : usa
    MAP_SOURCE ||--o{ OFFLINE_REGION : origina
    NODE ||--o{ COMMAND_LOG : recibe

    SUBJECT {
        uuid id PK
        string name
        uuid speciesId FK
        int colorArgb
        string iconKey
        string photoUri
        string notes
        string identification
        int expectedIntervalSec "nullable, hereda global"
        int staleAfterSec "nullable, hereda global"
        int leashDistanceM "nullable, hereda global"
        int lowBatteryPct "nullable, hereda global"
        bool archived
    }
    NODE {
        long nodeNum PK
        string userId
        string longName
        string shortName
        string hwModel
        string role
        bytes publicKey
        string firmware
        instant lastHeardAt
        float lastSnr
        int lastRssi
        int hopsAway
        int batteryLevel
        bool hidden
    }
    NODE_ASSIGNMENT {
        uuid id PK
        uuid subjectId FK
        long nodeNum FK
        instant assignedAt
        instant unassignedAt "nullable"
    }
    POSITION_FIX {
        long id PK
        long nodeNum FK
        uuid subjectId FK "nullable"
        uuid outingId FK "nullable"
        int latE7
        int lonE7
        int altitudeM
        instant fixTime
        instant rxTime
        bool timeApproximate
        int precisionBits
        int pdop
        int satsInView
        float snr
        int rssi
        int hopsAway
        long packetId
        uuid gatewayId
    }
    TELEMETRY {
        long id PK
        long nodeNum FK
        instant rxTime
        int batteryLevel
        float voltage
        float channelUtil
        float airUtilTx
    }
    OUTING {
        uuid id PK
        string name
        instant startedAt
        instant endedAt "nullable"
        string notes
    }
    ALERT_RULE {
        uuid id PK
        string type
        string scope
        string paramsJson
        string severity
        int cooldownSec
        bool enabled
        bool outingOnly
    }
    ALERT_EVENT {
        uuid id PK
        uuid ruleId FK
        uuid subjectId FK
        uuid outingId FK
        instant triggeredAt
        instant acknowledgedAt
        instant resolvedAt
        string payloadJson
    }
    GATEWAY {
        uuid id PK
        string displayName
        string transportType
        string address
        uuid profileId FK
        bool isDefault
        long nodeNum
    }
    MAP_SOURCE {
        string id PK
        string kind
        string strategy
        string urlTemplate
        string attribution
        string policyJson
        string origin
    }
    OFFLINE_REGION {
        uuid id PK
        string sourceId FK
        string name
        string bboxWsen
        int minZoom
        int maxZoom
        string filePath
        long sizeBytes
        string status
    }
```

Entidades auxiliares no dibujadas: `SPECIES` (catálogo editable), `SUBJECT_GROUP` y `GROUP_MEMBER`, `OUTING_SUBJECT`, `GEOFENCE` (geometría GeoJSON), `USER_MARKER`, `PROTOCOL_PROFILE` (JSON), `COMMAND_LOG` y `PACKET_LOG` (diagnóstico).

### 10.2 Decisiones de modelado

- **`subjectId` desnormalizado en `POSITION_FIX`:** se resuelve al recibir la posición a partir de la asignación activa. Así las consultas del mapa no necesitan uniones, y reasignar un collar no reescribe el pasado.
- **Coordenadas en enteros (1e-7):** se guardan tal como llegan, sin pérdida por coma flotante; la conversión a grados se hace en el dominio.
- **Dos horas por posición:** `fixTime` (cuándo se calculó) y `rxTime` (cuándo llegó). La antigüedad se calcula con `fixTime`, salvo que esté marcada como aproximada.
- **Reglas con parámetros en JSON:** cada tipo de regla define su esquema versionado; añadir un tipo nuevo no exige migrar la tabla.
- **Secretos fuera de Room:** las claves de canal, las claves de API de mapas y las contraseñas se guardan cifradas aparte; Room solo guarda una referencia.

### 10.3 Índices

| Tabla | Índice | Consulta que acelera |
| --- | --- | --- |
| `POSITION_FIX` | (`subjectId`, `fixTime`) | Última posición y rastro de cada animal |
| `POSITION_FIX` | (`outingId`, `subjectId`, `fixTime`) | Historial y exportación de una salida |
| `POSITION_FIX` | Único (`nodeNum`, `packetId`, `fixTime`) | Deduplicación persistente |
| `TELEMETRY` | (`nodeNum`, `rxTime`) | Última batería de cada collar |
| `NODE_ASSIGNMENT` | (`nodeNum`, `unassignedAt`) | Resolver el animal de una posición entrante |
| `ALERT_EVENT` | (`outingId`, `triggeredAt`) | Registro de alertas de una salida |

### 10.4 Retención de datos

| Dato | Política por defecto (configurable) |
| --- | --- |
| Posiciones de una salida | Se conservan hasta que el usuario borra la salida |
| Posiciones fuera de salidas | 30 días |
| Telemetría | 30 días |
| Registro de paquetes (diagnóstico) | Búfer circular de 10.000 entradas |
| Registro de comandos | 30 días |
| Alertas | Con su salida; fuera de salidas, 90 días |

Una tarea periódica de WorkManager aplica la retención en lotes, fuera de las salidas activas.

### 10.5 Migraciones

- Cada cambio de esquema incrementa la versión de Room y lleva una migración escrita y probada con `MigrationTestHelper`.
- Se exporta el esquema JSON de cada versión al repositorio.
- Está prohibida la migración destructiva en compilaciones de publicación.

### 10.6 Actividad: métricas derivadas

Las métricas de actividad son datos derivados: se calculan a partir de las posiciones guardadas, se almacenan con la versión del algoritmo que las produjo y se recalculan si cambia el algoritmo o se edita la salida. Las posiciones originales nunca se modifican.

**Limitación que la app explica al usuario.** La distancia se mide en línea recta entre posiciones consecutivas. Un perro que zigzaguea entre dos envíos recorre más de lo que se mide, así que la distancia es un mínimo y depende del intervalo de muestreo. Por eso cada métrica muestra el intervalo mediano con el que se calculó, y el modo salida (sección 9.8) existe para mejorar la precisión cuando el usuario lo quiere.

#### Algoritmo por animal y salida

1. **Selección:** posiciones del animal dentro de la salida (respetando el recorte), ordenadas por hora del fix.
2. **Calidad:** se descartan las posiciones con radio de incertidumbre mayor que `stats.maxUncertaintyM`.
3. **Saltos imposibles:** se descarta una posición si la velocidad necesaria desde la última válida supera `stats.maxSpeedKmh` de la especie.
4. **Huecos:** si entre dos posiciones pasa más de `stats.gapFactor` × el intervalo esperado, el tramo es un hueco: no suma distancia ni tiempo en movimiento y se dibuja discontinuo.
5. **Oscilación en parado:** desplazamientos menores que `stats.stationaryJitterM` no suman distancia.
6. **Distancia:** suma geodésica de los tramos válidos.
7. **Tiempo en movimiento:** suma de la duración de los tramos con velocidad ≥ `stats.movingSpeedKmh`.
8. **Velocidades:** media total (distancia entre duración), media en movimiento y máxima. La máxima se toma sobre la media móvil de `stats.speedSmoothingFixes` tramos, para que un error de GPS no la dispare.
9. **Desnivel:** altitud suavizada con una mediana móvil y acumulada con histéresis `stats.elevationHysteresisM`. Según `stats.elevationSource`, se usa la altitud del GPS o la del modelo de elevación descargado, que es más estable.
10. **Alejamiento máximo:** distancia al usuario en cada fix, con la posición del usuario interpolada en su rastro propio a la hora del fix.
11. **Calidad de los datos:** intervalo mediano, porcentaje del tiempo de la salida cubierto por tramos válidos y número de huecos, resumidos como alta, media o baja.

El mismo código se usa en dos modos: incremental (`ActivityAccumulator`, una posición cada vez, para las estadísticas en vivo) y completo (al finalizar o editar la salida). Una prueba garantiza que ambos dan el mismo resultado. El rastro propio del usuario pasa por el mismo algoritmo.

#### Tablas nuevas

```mermaid
erDiagram
    OUTING ||--o{ ACTIVITY_STATS : resume
    SUBJECT ||--o{ ACTIVITY_STATS : tiene
    OUTING ||--o{ USER_TRACK_POINT : graba
    NODE ||--o| TRACKER_INTERVAL_STATE : controla

    ACTIVITY_STATS {
        uuid outingId PK
        uuid subjectId PK "nulo = el usuario"
        int algorithmVersion
        double distanceM
        long durationSec
        long movingTimeSec
        double avgSpeedMps
        double avgMovingSpeedMps
        double maxSpeedMps
        double elevGainM
        double elevLossM
        double altMinM
        double altMaxM
        double maxDistanceFromUserM
        int fixCount
        int gapCount
        long gapTimeSec
        int medianIntervalSec
        double coveragePct
        instant computedAt
    }
    USER_TRACK_POINT {
        long id PK
        uuid outingId FK
        instant time
        int latE7
        int lonE7
        double altitudeM
        double accuracyM
    }
    TRACKER_INTERVAL_STATE {
        long nodeNum PK
        string profile "NORMAL, OUTING, SEARCH"
        string status "PENDING, CONFIRMED, RESTORING, DESYNCED"
        int originalPositionSecs
        int originalGpsSecs
        instant requestedAt
        instant confirmedAt
        instant expiresAt
    }
```

Cambios en tablas existentes: `OUTING` añade `trimStart` y `trimEnd` (opcionales); `OUTING_SUBJECT` añade `excluded`. Los totales por periodo y los récords se obtienen con consultas agregadas sobre `ACTIVITY_STATS` (con índice por `subjectId` y fecha de inicio de la salida), sin tablas propias.

## 11. Máquinas de estado y flujos

Cinco máquinas de estado gobiernan el comportamiento de la app: conexión, frescura del animal, salida, descarga de mapas y comando remoto. Cada una se implementa como una clase pura del dominio con transiciones explícitas y pruebas que cubren todas las transiciones, incluidas las inválidas.

### 11.1 Conexión con el gateway

```mermaid
stateDiagram-v2
    [*] --> Idle
    Idle --> Scanning: buscar
    Scanning --> Idle: tiempo agotado o cancelar
    Idle --> Connecting: conectar(destino)
    Scanning --> Connecting: conectar(destino)
    Connecting --> Bonding: requiere PIN
    Bonding --> Connecting: emparejado
    Bonding --> Failed: PIN incorrecto
    Connecting --> Handshaking: enlace establecido
    Handshaking --> Ready: config completa y validada
    Handshaking --> Incompatible: validación fallida
    Incompatible --> Handshaking: configuración corregida
    Incompatible --> Idle: el usuario descarta
    Handshaking --> Reconnecting: tiempo agotado
    Ready --> Reconnecting: enlace perdido
    Connecting --> Reconnecting: error recuperable
    Reconnecting --> Connecting: espera cumplida
    Reconnecting --> Idle: cancelar o política de fondo
    Ready --> Disconnecting: desconectar
    Disconnecting --> Idle
    Failed --> Idle: causa resuelta
    Idle --> Failed: Bluetooth apagado o permiso revocado
```

- **Reconnecting** aplica espera exponencial con variación aleatoria: mínimo, máximo y factor configurables. Con una salida activa no hay límite de intentos.
- **Failed** solo se usa para causas que el usuario debe resolver (Bluetooth apagado, permiso revocado, PIN erróneo). Cada causa tiene su mensaje y su acción.
- Los eventos del sistema (Bluetooth encendido o apagado, permiso concedido) se convierten en entradas de la máquina, no en lógica dispersa.

### 11.2 Frescura de la posición de un animal

La frescura se calcula a partir de la antigüedad de la última posición y del intervalo esperado `E` del animal (heredado del global si no tiene valor propio).

```mermaid
stateDiagram-v2
    [*] --> SinDatos
    SinDatos --> EnVivo: primera posición
    EnVivo --> Retrasado: antigüedad > factor x E
    Retrasado --> Caducado: antigüedad > umbral de caducidad
    Retrasado --> EnVivo: posición nueva
    Caducado --> EnVivo: posición nueva
    Caducado --> Perdido: alerta crítica sin resolver
    EnVivo --> Perdido: correa virtual superada
    Perdido --> EnVivo: encontrado o vuelve dentro del radio
```

| Estado | Condición | Presentación |
| --- | --- | --- |
| Sin datos | Nunca se ha recibido posición | Solo en la lista, con aviso "esperando primera posición" |
| En vivo | Antigüedad ≤ factor × E (factor por defecto 1,5) | Marcador sólido con el color del animal |
| Retrasado | Entre el límite anterior y el umbral de caducidad | Marcador con contorno discontinuo e insignia de reloj |
| Caducado | Antigüedad > umbral de caducidad | Marcador semitransparente, insignia de interrogación y la antigüedad destacada |
| Perdido | Alerta crítica activa o marcado por el usuario | Marcador con anillo pulsante e insignia de alerta; aparece primero en la lista |

Un temporizador del dominio (`FreshnessTicker`, intervalo configurable) reevalúa la frescura aunque no lleguen paquetes: la ausencia de datos también es información.

### 11.3 Ingesta de paquetes

```mermaid
flowchart TD
    A[Bytes de FromRadio] --> B{¿Decodifica?}
    B -- No --> B1[Registro de diagnóstico y descarte]
    B -- Sí --> C{¿Qué contenido?}
    C -- configuración o nodos --> C1[Actualizar gateway y nodos]
    C -- packet --> D{¿Descifrado por el gateway?}
    D -- No --> D1[Contar como tráfico ajeno]
    D -- Sí --> E{¿Duplicado en la ventana?}
    E -- Sí --> E1[Actualizar métricas de ruta y descartar]
    E -- No --> F{¿Puerto?}
    F -- Posición --> G{¿Posición válida?}
    G -- No --> B1
    G -- Sí --> H[Normalizar hora y precisión]
    H --> I[Resolver animal por la asignación activa]
    I --> J[Transacción: insertar posición y actualizar nodo]
    J --> K[Evaluar alertas del animal]
    F -- NodeInfo --> L[Actualizar nodo]
    F -- Telemetría --> M[Insertar telemetría y evaluar batería]
    F -- Routing o Admin --> N[Resolver el comando pendiente]
    F -- otro --> B1
```

La ingesta se ejecuta en un único consumidor secuencial por gateway, lo que garantiza el orden y evita condiciones de carrera en la deduplicación.

### 11.4 Ciclo de vida de una salida

```mermaid
stateDiagram-v2
    [*] --> Preparando: nueva salida
    Preparando --> Activa: iniciar
    Preparando --> [*]: cancelar
    Activa --> Recuperando: el proceso muere
    Recuperando --> Activa: servicio restablecido
    Activa --> Finalizada: finalizar
    Finalizada --> [*]
```

El estado "Activa" se guarda en Room. Al arrancar, la app busca salidas activas y, si existe una, reinicia el servicio en primer plano antes de mostrar la interfaz.

### 11.5 Descarga de una región de mapa

```mermaid
stateDiagram-v2
    [*] --> EnCola
    EnCola --> Descargando: hay red y espacio
    Descargando --> Pausada: pausar o sin red
    Pausada --> EnCola: reanudar o vuelve la red
    Descargando --> Verificando: todos los bloques recibidos
    Verificando --> Completada: integridad correcta
    Verificando --> EnCola: integridad fallida, reintento
    Descargando --> ErrorReintentable: error de red o servidor
    ErrorReintentable --> EnCola: espera exponencial
    Descargando --> ErrorFatal: sin espacio o política de la fuente
    Completada --> Desactualizada: nueva versión de la fuente
    Desactualizada --> EnCola: actualizar
    EnCola --> Cancelada: cancelar
    Descargando --> Cancelada: cancelar
```

Los bloques descargados se escriben en un archivo temporal con un registro de progreso; solo tras verificar se mueve atómicamente a su ubicación final. Una región a medias nunca llega al mapa.

### 11.6 Comando remoto

```mermaid
stateDiagram-v2
    [*] --> EnCola
    EnCola --> Enviado: presupuesto disponible y cola del gateway libre
    EnCola --> Expirado: tiempo límite en cola
    Enviado --> Confirmado: ACK de la malla
    Enviado --> Fallido: NAK o error de routing
    Confirmado --> Respondido: llega la respuesta esperada
    Enviado --> Respondido: llega la respuesta sin ACK previo
    Confirmado --> Expirado: sin respuesta en el tiempo límite
    Enviado --> Expirado: sin ACK ni respuesta
```

El estado de cada comando se muestra en la interfaz con texto, no solo con un icono, y se registra en `COMMAND_LOG`.

## 12. Mapas offline

Toda región descargada o importada termina como un archivo PMTiles local, y MapLibre lo lee directamente desde el almacenamiento con el prefijo `pmtiles://file://`, disponible desde MapLibre Android 11.7 ([documentación de MapLibre](https://maplibre.org/maplibre-native/android/examples/data/PMTiles/)). Un único camino de renderizado simplifica el código y las pruebas. Las fuentes PMTiles no admiten los paquetes offline nativos de MapLibre, por eso la app construye ella misma el archivo local.

### 12.1 Arquitectura del subsistema de mapas

```mermaid
flowchart LR
    subgraph CAT["Catálogo de fuentes"]
        B1["Incluido en la app"]
        B2["Remoto, URL configurable"]
        B3["Fuentes del usuario"]
    end
    CAT --> REG["SourceRegistry: valida esquema y política"]
    REG --> ENG{"Estrategia"}
    ENG --> PX["PmtilesExtractor: rangos HTTP sobre un archivo remoto"]
    ENG --> XYZ["XyzTileDownloader: teselas z/x/y"]
    ENG --> IMP["FileImporter: archivo del usuario"]
    PX --> W["PmtilesWriter"]
    XYZ --> W
    IMP --> V["Validador de cabecera"]
    W --> V
    V --> STORE["RegionStore: archivos y registro en Room"]
    STORE --> STY["StyleComposer: estilo JSON con fuentes locales, glifos y sprites empaquetados"]
    STY --> ML["MapLibre"]
```

### 12.2 Estrategias de obtención

| Estrategia | Para qué fuentes | Cómo funciona | Estimación de tamaño |
| --- | --- | --- | --- |
| `PMTILES_EXTRACT` | Archivos PMTiles remotos: vectorial, raster o elevación | Lee la cabecera y los directorios por rangos HTTP, calcula las teselas que cubren el área en cada zoom, agrupa rangos contiguos en bloques y los descarga en paralelo. Es el mismo algoritmo que `pmtiles extract` | Exacta antes de descargar: los directorios indican el tamaño de cada tesela |
| `XYZ_TILES` | Servidores de teselas z/x/y cuyas condiciones permiten uso offline | Descarga tesela a tesela con concurrencia limitada, identificación en `User-Agent` y respeto de los límites declarados; escribe un PMTiles local | Aproximada, con el tamaño medio por zoom declarado en el catálogo |
| `FILE_IMPORT` | Archivos `.pmtiles` del usuario, generados por ejemplo con Planetiler | Selector de archivos del sistema, validación de cabecera y tipo de tesela, copia al almacenamiento de la app | Tamaño del archivo |

El extractor PMTiles se escribe en Kotlin puro (sin Android) en `:core:maps`, con pruebas contra archivos de referencia pequeños incluidos en el repositorio.

### 12.3 Esquema del catálogo de fuentes

```json
{
  "schemaVersion": 1,
  "sources": [
    {
      "id": "protomaps-basemap",
      "name": { "es": "Mapa base OSM (Protomaps)", "en": "OSM basemap (Protomaps)" },
      "kind": "VECTOR",
      "strategy": "PMTILES_EXTRACT",
      "url": "https://build.protomaps.com/{date}.pmtiles",
      "versionResolver": { "type": "DATE_TEMPLATE", "format": "yyyyMMdd", "lookbackDays": 7 },
      "styleFamily": "protomaps-v4",
      "attribution": "© OpenStreetMap contributors, Protomaps",
      "license": "ODbL-1.0",
      "policy": {
        "offlineAllowed": true,
        "maxZoomOffline": 15,
        "maxBytesPerRegion": 2000000000,
        "requiresApiKey": false,
        "termsUrl": "https://docs.protomaps.com/basemaps/downloads"
      }
    }
  ]
}
```

- `versionResolver` resuelve la URL real. Las compilaciones diarias de Protomaps cambian de nombre y solo se conservan durante un tiempo ([descargas de Protomaps](https://docs.protomaps.com/basemaps/downloads)), así que la app prueba fechas hacia atrás hasta encontrar una disponible.
- `policy` es obligatoria: sin ella, la fuente no se puede descargar. La app nunca supera `maxZoomOffline` ni `maxBytesPerRegion`.
- Las fuentes del usuario requieren aceptar explícitamente que ha revisado las condiciones del proveedor.
- Las claves de API de los proveedores se guardan como secretos (sección 15) y se insertan en la URL solo al descargar.

### 12.4 Catálogo inicial propuesto

| Fuente | Tipo | ¿Descarga offline? | Estado |
| --- | --- | --- | --- |
| Protomaps (OSM) | Vectorial | Sí, por extracción de la compilación diaria | Verificado: la documentación ofrece descargas parciales con `pmtiles extract` |
| Teselas estándar de openstreetmap.org | Raster | **No**: su política prohíbe descargar más de 250 teselas a zoom 13 o superior para uso offline | Excluida del catálogo |
| Thunderforest (Outdoors, Landscape) | Raster | Solo con un plan de pago que lo permita y clave del usuario ([condiciones](https://www.thunderforest.com/terms/)) | Opcional, desactivada por defecto |
| Modelos de elevación (formato Terrarium) | Elevación | Depende de la fuente | Pendiente de verificar condiciones antes de incluir |
| Mapas topográficos nacionales (por ejemplo, IGN en España) | Raster | Depende de la licencia de cada organismo | Pendiente de verificar; vía recomendada: importar un PMTiles generado por el usuario |

### 12.5 Selección de área y límites

1. El usuario elige el área de tres formas: rectángulo dibujado, vista actual del mapa o radio alrededor de un punto.
2. Elige el zoom máximo; cada nivel adicional aproximadamente duplica el tamaño.
3. La app calcula teselas y tamaño, y comprueba tres límites: la política de la fuente, una cuota global de almacenamiento configurable y el espacio libre del móvil con un margen de seguridad.
4. Si un límite se supera, la app propone reducir el zoom o el área en lugar de fallar.

### 12.6 Estilos y renderizado offline

- `StyleComposer` genera en tiempo de ejecución el estilo JSON de MapLibre: una fuente por región activa, con la URL `pmtiles://file://<ruta absoluta>`.
- Los glifos (fuentes tipográficas) y los sprites (iconos del mapa) se empaquetan en la app y se referencian con `asset://`, para que ningún estilo haga peticiones de red.
- Se incluyen cuatro variantes de estilo: claro, oscuro, alto contraste exterior y nocturno.
- Solo se activan las regiones que intersecan la vista actual, para limitar el número de fuentes simultáneas.
- El relieve se añade como fuente `raster-dem` con capa de sombreado. Debe declararse en el estilo JSON, porque la API programática de Android no permite indicar la codificación del modelo de elevación.

### 12.7 Almacenamiento y atribución

- Las regiones se guardan en el directorio de archivos específicos de la app, porque MapLibre necesita una ruta de archivo con lectura por rangos. Se borran al desinstalar, y la app lo advierte.
- La pantalla de mapas offline muestra el espacio usado por región y el total.
- La atribución de cada fuente activa es siempre visible en el mapa y se puede ampliar con un toque. Los datos de OpenStreetMap exigen atribución según la licencia ODbL.

## 13. Motor de alertas

Las alertas se definen como reglas declarativas y las evalúa una función pura del dominio, sin Android. Cada evaluación recibe el estado actual (posiciones, telemetría, posición del usuario, conexión, hora) y devuelve transiciones de alerta. Eso permite probar todos los casos con un reloj simulado y sin hardware.

### 13.1 Tipos de regla

| Tipo | Parámetros | Cuándo se evalúa | Severidad por defecto |
| --- | --- | --- | --- |
| `LEASH_DISTANCE` (correa virtual) | Distancia máxima, histéresis, número de posiciones consecutivas para confirmar, punto de referencia (usuario o marcador) | Nueva posición del animal o del usuario | Aviso; crítica al superar un multiplicador configurable |
| `STALE_POSITION` (sin señal) | Umbral de caducidad y umbral de pérdida (heredados del animal) | Temporizador de frescura | Aviso; crítica al superar el umbral de pérdida |
| `LOW_BATTERY` | Porcentaje umbral e histéresis | Nueva telemetría | Informativa |
| `GATEWAY_DISCONNECTED` | Segundos sin conexión | Cambio de estado de conexión y temporizador | Aviso |
| `GEOFENCE` | Geovalla, modo (salir o entrar), confirmación | Nueva posición del animal | Aviso |
| `SPEED` | Velocidad umbral y duración sostenida | Nueva posición del animal | Informativa |

Cada regla tiene un **alcance**: todos los animales, uno o varios grupos, o animales concretos. Puede aplicarse siempre o solo durante salidas.

### 13.2 Ciclo de vida de una alerta

El estado se lleva por pareja (regla, animal).

```mermaid
stateDiagram-v2
    [*] --> Inactiva
    Inactiva --> Pendiente: condición cumplida
    Pendiente --> Inactiva: condición deja de cumplirse antes de confirmar
    Pendiente --> Activa: confirmada por N posiciones o T segundos
    Activa --> Reconocida: el usuario la reconoce
    Activa --> Activa: repetición si es crítica
    Activa --> Resuelta: condición falsa más allá de la histéresis
    Reconocida --> Resuelta: condición falsa más allá de la histéresis
    Resuelta --> Enfriamiento
    Enfriamiento --> Inactiva: fin del periodo de enfriamiento
```

- **Pendiente** evita falsas alarmas por una posición aislada con mala precisión.
- **Histéresis:** una correa de 300 m con histéresis de 30 m se activa por encima de 300 m y se resuelve por debajo de 270 m.
- **Enfriamiento:** impide que la misma regla vuelva a dispararse para el mismo animal durante el periodo configurado.
- **Escalado:** una alerta puede subir de severidad (por ejemplo, de aviso a crítica) sin crear un evento nuevo; el cambio queda registrado.

### 13.3 Flujo de evaluación

```mermaid
sequenceDiagram
    participant SRC as Fuente: posición, telemetría, conexión o temporizador
    participant AE as AlertEngine
    participant RS as AlertStateStore
    participant DB as Room
    participant NT as Notifier
    SRC->>AE: evento de entrada
    AE->>RS: leer reglas aplicables y estado actual
    AE->>AE: evaluar (función pura, reloj inyectado)
    AE->>DB: persistir transiciones y eventos de alerta
    alt nueva alerta activa o escalada
        AE->>NT: presentar según severidad
    else alerta resuelta
        AE->>NT: actualizar o retirar la notificación
    end
```

### 13.4 Severidad y notificaciones

| Severidad | Canal Android | Presentación por defecto |
| --- | --- | --- |
| Informativa | `alerts_info` | Notificación silenciosa y aviso dentro de la app |
| Aviso | `alerts_warning` | Sonido y vibración una vez |
| Crítica | `alerts_critical` | Prioridad alta, pantalla completa si el usuario lo concede, repetición cada N segundos hasta reconocerla |
| Servicio | `service_status` | Notificación persistente del servicio con el resumen: animales en vivo y estado de conexión |

El usuario ajusta sonido, vibración y la excepción del modo No molestar desde los ajustes del sistema para cada canal; la app enlaza directamente a ellos. Cada notificación de alerta incluye acciones rápidas: **Reconocer**, **Ver en el mapa** y **Pedir posición**.

### 13.5 Datos de entrada degradados

- **Sin posición del usuario:** la correa virtual usa la última posición propia si tiene menos de la antigüedad máxima configurada. Si no, usa el marcador de referencia elegido (por ejemplo, el coche). Si tampoco existe, la regla queda en pausa y el mapa muestra "Correa virtual inactiva: sin posición propia".
- **Posición con hora aproximada:** se evalúa, pero la alerta lo indica.
- **Precisión baja:** si el radio de incertidumbre supera el umbral configurado, la posición no confirma una alerta por sí sola.

## 14. Interfaz y experiencia de usuario

El mapa es la pantalla principal y todo lo crítico está a un toque de él. La navegación inferior tiene cuatro destinos; las funciones de preparación (mapas offline, gateways, provisión) viven en "Más", porque se usan en casa y no en el monte.

### 14.1 Mapa de navegación

```mermaid
flowchart TD
    START[Arranque] --> OB{¿Onboarding completado?}
    OB -- No --> ONB[Onboarding: bienvenida, permisos, gateway, animales, mapa]
    ONB --> MAP
    OB -- Sí --> MAP[Mapa]
    subgraph NAV[Navegación inferior]
        MAP
        SUBJ[Animales]
        OUT[Salidas]
        MORE[Más]
    end
    MAP --> DET[Ficha del animal]
    SUBJ --> DET
    DET --> NAVI[Navegar hacia el animal]
    DET --> EDIT[Editar animal y asignar collar]
    OUT --> CHK[Lista de comprobación] --> LIVE[Salida activa en el mapa]
    OUT --> HIST[Historial y reproducción] --> EXPO[Exportar]
    MORE --> OFF[Mapas offline] --> DL[Descargar región]
    MORE --> GW[Gateways]
    MORE --> ALR[Reglas y registro de alertas]
    MORE --> PROV[Provisión de nodos]
    MORE --> SHARE[Compartir grupo y copias de seguridad]
    MORE --> SET[Ajustes y modo avanzado]
    MORE --> DIAG[Diagnóstico]
```

### 14.2 Catálogo de pantallas

| Pantalla | Contenido principal | Acciones clave | Requisitos |
| --- | --- | --- | --- |
| Mapa | Mapa con animales, usuario y rastros; barra de estado; panel inferior con la lista de animales | Centrar, encuadrar todos, seguir, capas, iniciar o finalizar salida | RF-MAP-*, RF-CON-07 |
| Ficha del animal | Foto, estado de frescura, antigüedad, distancia, rumbo, batería, señal, mini rastro | Navegar, pedir posición, hacer sonar, modo búsqueda, compartir posición | RF-GUI-*, RF-ACT-* |
| Navegar | Flecha grande, distancia, desnivel, antigüedad, vector de movimiento, medidor de señal | Pedir posición, hacer sonar, marcar como encontrado | RF-GUI-01 a 03 |
| Animales | Lista con estado de cada animal y grupos | Crear, editar, archivar, agrupar | RF-ANI-* |
| Editar animal | Formulario: nombre, especie, color, icono, foto, notas, parámetros heredados | Asignar collar desde la lista de nodos | RF-ANI-01 a 03 |
| Salidas | Salida activa y lista de salidas anteriores | Nueva salida, ver resumen | RF-SAL-* |
| Lista de comprobación | Conexión, frescura, batería, mapa y permisos con semáforo | Corregir cada punto, iniciar igualmente | RF-SAL-01 |
| Historial | Rastros por animal con barra de tiempo | Reproducir, filtrar, exportar | RF-SAL-04, RF-EXP-01 |
| Mapas offline | Regiones con tamaño y estado; espacio usado | Descargar, importar, actualizar, borrar | RF-OFF-* |
| Descargar región | Mapa con selector de área, fuente, zoom, tamaño estimado | Iniciar descarga | RF-OFF-02 |
| Gateways | Gateways guardados y búsqueda | Conectar, predeterminado, olvidar, añadir TCP o USB | RF-CON-* |
| Alertas | Reglas por tipo y alcance; registro | Crear, editar, activar, reconocer | RF-ALR-* |
| Provisión | Plantillas y asistente con vista de diferencias | Aplicar plantilla, generar canal | RF-PRV-* |
| Compartir | QR del grupo, importar, copias de seguridad | Generar, escanear, restaurar | RF-EXP-02 a 04 |
| Ajustes | Preferencias agrupadas con valor por defecto visible | Restablecer, modo avanzado | RF-CFG-* |
| Diagnóstico | Registro de paquetes y eventos, estado de la conexión | Filtrar, exportar, prueba de alcance | RF-DIA-* |
| Resumen de salida | Mapa con rutas por color, tarjeta por animal y del usuario, comparativa, gráficas de altitud y velocidad | Editar y recortar, exportar GPX, compartir imagen | RF-EST-01 a 07, 10, 11 |
| Actividad del animal | Totales por semana, mes y año, gráfico por periodo, lista de salidas y récords | Cambiar periodo, abrir salida | RF-EST-08, RF-EST-09 |

### 14.3 Pantalla de mapa

- **Barra superior:** chip de conexión (color, icono y texto), chip de salida activa con su duración y, en modo demo, la franja "Datos simulados".
- **Panel inferior desplegable:** en reposo muestra el animal en peor estado. Cada fila tiene color e icono del animal, nombre, antigüedad, distancia con flecha de rumbo y batería.
- **Botones flotantes:** centrar en mí, encuadrar todos y capas, en el lado de la mano dominante (configurable).
- **Toque en un marcador:** abre una tarjeta con lo esencial y el botón Navegar; un segundo toque abre la ficha.
- **Posiciones superpuestas:** cuando varios marcadores coinciden, se agrupan con un contador y se despliegan al tocarlos.

### 14.4 Diseño para exterior

- **Temas:** claro, oscuro, alto contraste exterior (fondo claro, bordes gruesos, contraste ≥ 7:1 en textos críticos) y nocturno (tonos rojos atenuados para no perder la visión nocturna).
- **Números grandes:** distancia, rumbo y antigüedad en cifras tabulares de al menos 20 sp en la ficha y 48 sp en la pantalla de navegar.
- **Zonas táctiles:** al menos 48 dp, y 56 dp en acciones críticas, para uso con guantes.
- **Respuesta háptica** en acciones remotas y al confirmar comandos.
- **Tiempo relativo y absoluto:** "hace 2 min" siempre visible; la hora exacta al mantener pulsado.
- **Lenguaje claro:** los mensajes explican qué pasa y qué hacer ("Sin señal de Luna desde hace 6 min. Prueba a subir a un punto alto"), sin jerga de radio salvo en diagnóstico.

### 14.5 Estados de cada pantalla

Toda pantalla define cuatro estados: cargando (esqueleto, nunca un spinner en blanco), vacío (explicación y acción principal), error (mensaje de `AppError` con acción sugerida) y contenido. Las pruebas de captura cubren los cuatro estados en los temas claro, oscuro y alto contraste, y con la fuente al 200 %.

### 14.6 Modo búsqueda y pantallas de actividad

**Modo búsqueda.** Es la acción más importante cuando un animal se pierde, así que está a un toque desde tres sitios:

- **Ficha y pantalla de navegar:** botón grande "Activar búsqueda" (56 dp) para ese animal.
- **Mapa:** menú de la barra superior con "Buscar a todos".
- **Notificación de alerta crítica:** acción rápida "Activar búsqueda"; con `cmd.searchMode.autoOnCritical` en "preguntar", la propia alerta lo propone.

La primera vez, una hoja inferior explica el coste: intervalo nuevo, tiempo de aire estimado, porcentaje del ciclo de trabajo y autonomía estimada del collar. Mientras está activo, la fila del animal muestra una franja con el intervalo, el tiempo restante, el estado (pendiente, confirmado o desincronizado) y el botón "Desactivar".

**Resumen de salida** (se abre al finalizar y desde Salidas):

- Mapa con la ruta de cada animal en su color y la del usuario en gris; los huecos, discontinuos.
- Una tarjeta por animal: distancia, tiempo en movimiento, velocidad media y máxima, desnivel, alejamiento máximo e insignia de calidad de datos.
- Vista comparativa en tabla (animales en columnas, métricas en filas), incluido el usuario.
- Al tocar una tarjeta: perfil de altitud y velocidad frente al tiempo, con un cursor sincronizado que marca el punto en el mapa; parciales por kilómetro (C).
- Acciones: editar (nombre, notas, recorte con una barra de tiempo, excluir animal), exportar GPX por animal, compartir tarjeta como imagen.

**Pestaña Actividad en la ficha del animal:**

- Selector de periodo (semana, mes, año) con totales: distancia, tiempo en movimiento, desnivel y número de salidas.
- Gráfico de barras de distancia por semana o por mes.
- Lista de salidas con minimapa y cifras clave.
- Récords con enlace a la salida que los tiene.

Las gráficas usan Vico, biblioteca de gráficos para Compose con licencia Apache-2.0, compatible con GPL-3.0.

## 15. Seguridad, privacidad, permisos y licencias

La app maneja dos datos sensibles: la ubicación (del usuario y de sus animales) y la clave del canal, que da acceso a esa ubicación a cualquiera que la tenga. Ambos se protegen por defecto, y la app pide solo los permisos imprescindibles, en el momento en que se necesitan y explicando para qué.

### 15.1 Permisos de Android

| Permiso | Cuándo se pide | Para qué | Si se deniega |
| --- | --- | --- | --- |
| `BLUETOOTH_SCAN` (con `neverForLocation`) y `BLUETOOTH_CONNECT` (Android 12+) | Al buscar o conectar un gateway | Descubrir y conectar nodos por BLE | Solo TCP, USB o modo demo |
| `BLUETOOTH` y `BLUETOOTH_ADMIN` (hasta Android 11) | Igual | Igual en versiones antiguas | Igual |
| `ACCESS_FINE_LOCATION` | Al mostrar el mapa por primera vez | Posición propia, distancias y correa virtual; en Android 11 o anterior, también para escanear BLE | Sin posición propia; la correa virtual usa un marcador de referencia |
| `POST_NOTIFICATIONS` (Android 13+) | Al crear la primera regla de alerta o iniciar una salida | Alertas y notificación del servicio | Solo alertas dentro de la app, con aviso permanente |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE` y `FOREGROUND_SERVICE_LOCATION` (Android 14+) | Declarados | Mantener la conexión y la posición propia durante una salida | No aplica |
| `USE_FULL_SCREEN_INTENT` | Al activar alertas críticas a pantalla completa | Alertas críticas visibles con la pantalla bloqueada | Notificación de alta prioridad normal |
| `CAMERA` | Al escanear un QR de grupo | Leer el QR | Importar el grupo desde archivo |
| `INTERNET` y `ACCESS_NETWORK_STATE` | Declarados | Descargar mapas y catálogos | No aplica |

No se pide `ACCESS_BACKGROUND_LOCATION`: la posición propia en segundo plano se obtiene dentro del servicio en primer plano de tipo ubicación, iniciado por el usuario. Tampoco se pide la exención de optimización de batería: la app explica cómo configurarla y enlaza a los ajustes, porque algunos fabricantes cierran servicios de forma agresiva.

### 15.2 Amenazas y mitigaciones

| Amenaza | Mitigación |
| --- | --- |
| Fuga de la clave del canal por QR, captura de pantalla o copia de seguridad | Avisos al compartir; la pantalla del QR bloquea capturas; cifrado opcional del paquete con contraseña; secretos excluidos de las copias en la nube |
| Suplantación de un collar (otro nodo con el mismo nombre) | Los animales se vinculan por número de nodo y clave pública; si la clave pública de un nodo asignado cambia, la app lo marca y pide confirmación |
| Catálogo de fuentes remoto malicioso | Solo HTTPS, validación de esquema, límites de tamaño, ningún código ejecutable, esquemas de URL permitidos (`https`) |
| Archivo PMTiles o paquete malformado | Lector con comprobación de límites en cada desplazamiento y tamaño, probado con fuzzing |
| Intents de otras apps | Solo se exportan la actividad principal y los receptores imprescindibles, con validación de entradas |
| Acceso físico al móvil desbloqueado | Ver o exportar la clave del canal exige reautenticación del sistema (huella o PIN) |
| Secretos en los registros | Enmascarado automático y prueba que lo verifica (RNF-SEC-02) |

### 15.3 Privacidad

- **Sin analítica, sin cuentas, sin servidores propios.** La única comunicación con internet es la descarga de mapas y del catálogo, hacia URLs visibles para el usuario.
- **Nodos ajenos:** de los nodos no asignados solo se guarda la última posición conocida, con una retención corta configurable, por respeto a terceros.
- **Exportaciones:** siempre por acción explícita del usuario y mediante el selector de archivos del sistema.
- **Copias de seguridad de Android:** las reglas de copia excluyen los secretos y, por defecto, el historial de posiciones.
- **Pantalla de privacidad** en la app que explica qué se guarda, dónde y cómo borrarlo, con un botón de borrado completo.

### 15.4 Licencias y avisos legales

- **App:** GPL-3.0, por depender de los modelos de protocolo y del SDK de Meshtastic, publicados bajo esa licencia. El código fuente es público.
- **Dependencias:** pantalla de licencias de terceros generada automáticamente en la compilación.
- **Marca:** aviso visible de que la app no es oficial ni está afiliada a Meshtastic LLC, titular de la marca registrada "Meshtastic®". El nombre de la app no incluye "Meshtastic".
- **Mapas:** atribución de cada fuente activa, incluida la de OpenStreetMap según ODbL.
- **Descargo de responsabilidad:** la app es una ayuda y no garantiza localizar a un animal; depende del hardware, la cobertura de radio y el GPS. Se muestra en el onboarding y en "Acerca de".

## 16. Estrategia de pruebas y calidad

La app se puede probar casi entera sin hardware gracias al simulador de malla, que implementa el mismo puerto que los transportes reales. El hardware y el monte se reservan para lo que solo ellos validan: radio, GPS, batería y comportamiento de Android con la pantalla apagada.

### 16.1 Pirámide de pruebas

| Nivel | Herramientas | Alcance | Objetivo |
| --- | --- | --- | --- |
| Unitarias (JVM) | JUnit 5, Turbine, pruebas basadas en propiedades | Dominio, geodesia, máquinas de estado, motor de alertas, decodificador, lector y escritor PMTiles, catálogo | Cobertura ≥ 80 % en dominio y protocolo |
| Contrato | Archivos de referencia | Decodificar paquetes reales capturados de cada modelo de hardware; archivos PMTiles de prueba | Ninguna regresión al actualizar dependencias |
| Fuzzing | Generadores aleatorios o Jazzer | Decodificador de paquetes, lector PMTiles, importación de paquetes de grupo | 100.000 entradas sin excepciones no controladas |
| Integración | Robolectric, Room en memoria, MockWebServer | Repositorios, adaptador de malla con el simulador, descargas con peticiones por rangos | Flujos completos de datos sin Android real |
| Interfaz | Compose UI Test, Roborazzi | Flujos de pantalla y capturas de los cuatro estados en todos los temas y con fuente al 200 % | Sin diferencias de captura no aprobadas |
| Extremo a extremo | Emulador con el simulador | Onboarding demo, mapa, alerta, navegar, finalizar salida, exportar | Pasa en cada fusión a la rama principal |
| Hardware | T1000-E, T-Beam Supreme, Heltec V3 | Emparejamiento, handshake, comandos, provisión, reconexión | Lista de comprobación antes de cada versión |
| Campo | Salidas reales | Alcance, latencia, batería, alertas con pantalla apagada | Métricas de la sección 1.3 |

### 16.2 Simulador de malla

El simulador es un producto en sí: lo usan las pruebas, el modo demo y el desarrollo diario. Es determinista (semilla fija) para que un fallo se pueda reproducir.

```json
{
  "id": "lost-dog",
  "seed": 42,
  "timeScale": 1.0,
  "gateway": { "nodeNum": 1, "longName": "Mi gateway", "firmware": "2.7.0" },
  "user": { "start": [42.6955, 0.8520], "movement": "stationary" },
  "nodes": [
    {
      "nodeNum": 1001,
      "longName": "Collar A",
      "role": "TRACKER",
      "positionIntervalSec": 60,
      "trajectory": { "type": "random_walk", "maxRadiusM": 400, "speedMps": 1.5 },
      "battery": { "startPct": 90, "drainPctPerHour": 4 },
      "events": [ { "atSec": 900, "type": "signal_loss", "durationSec": 600 } ]
    }
  ],
  "commandResponses": { "requestPosition": { "probability": 0.8, "delaySec": [5, 20] } }
}
```

Escenarios incluidos: paseo tranquilo, animal perdido, batería agotándose, desconexiones del gateway, 100 animales, posiciones con hora errónea y paquetes duplicados por varios caminos. Admite tipos de trayectoria aleatoria, ruta GeoJSON y estática, y eventos de pérdida de señal, reinicio de nodo y cambio de clave pública.

### 16.3 Plan de pruebas de campo

| Prueba | Procedimiento | Criterio de aceptación |
| --- | --- | --- |
| Autonomía del móvil | Salida de 8 h con dos collares a 60 s y la pantalla apagada salvo consultas | Consumo atribuible ≤ 15 % |
| Continuidad | Comparar las posiciones registradas por los collares con las recibidas en la app | Ninguna posición recibida por el gateway falta en la base de datos |
| Reconexión | Alejar el móvil del gateway y volver | Reconexión < 30 s sin intervención |
| Alertas con pantalla apagada | Provocar correa virtual y sin señal | Notificación en < 2 intervalos esperados, también en fabricantes con ahorro agresivo |
| Búsqueda guiada | Un ayudante esconde un collar a 300 m | Se localiza con la guía y el zumbador |
| Alcance | Prueba de alcance asistida en un valle y una cresta | Informe de SNR y RSSI frente a distancia |

### 16.4 Matriz de dispositivos

- **Android:** 8.0, 10, 12, 14 y la última versión disponible.
- **Fabricantes:** Google Pixel, Samsung y Xiaomi (este último por su gestión agresiva de procesos en segundo plano).
- **Nodos:** SenseCAP T1000-E (rastreador), LilyGO T-Beam Supreme (gateway), Heltec V3 (repetidor) y RAK4631.

### 16.5 Puertas de calidad en integración continua

Una petición de fusión no entra si falla cualquiera de estas comprobaciones:

1. Compilación de depuración y publicación.
2. Formato (Spotless con ktlint), Detekt y Android Lint sin errores.
3. Pruebas unitarias, de integración y de captura.
4. Umbrales de cobertura de Kover por módulo.
5. Reglas propias de Detekt: textos visibles fuera de recursos, UUID o literales de protocolo fuera del perfil por defecto, y uso de `System.currentTimeMillis` o `Instant.now` fuera del adaptador de `Clock`.
6. Comprobación de licencias de dependencias compatibles con GPL-3.0.
7. Prueba extremo a extremo en emulador con el simulador (en la rama principal y antes de cada versión).

## 17. Entrega, integración continua y operación

El proyecto se desarrolla en un repositorio público con desarrollo basado en la rama principal, ramas cortas y fusiones solo con las puertas de calidad en verde. Las versiones se publican en GitHub Releases y F-Droid; Google Play es opcional.

### 17.1 Repositorio y flujo de trabajo

- **Ramas:** `main` siempre publicable; ramas de trabajo cortas por tarea (`feat/`, `fix/`, `chore/`).
- **Commits:** Conventional Commits (`feat(map): ...`), que alimentan el registro de cambios automático.
- **Peticiones de fusión:** plantilla con el requisito o la tarea que cubre, capturas si cambia la interfaz y lista de comprobación de la definición de terminado.
- **Documentación viva:** este SDD en `docs/SDD.md`, las decisiones en `docs/adr/` y el plan en `docs/SPRINTS.md`.

### 17.2 Flujos de integración continua (GitHub Actions)

| Flujo | Cuándo | Qué hace |
| --- | --- | --- |
| `pr.yml` | Cada petición de fusión | Compilación, formato, Detekt, Lint, pruebas unitarias e integración, capturas, cobertura y licencias |
| `main.yml` | Cada fusión a `main` | Lo anterior más la prueba extremo a extremo en emulador y un APK de desarrollo como artefacto |
| `release.yml` | Etiqueta `v*` | APK y AAB firmados, sumas SHA-256, registro de cambios y publicación en GitHub Releases |

### 17.3 Versionado y firma

- **SemVer:** `MAJOR.MINOR.PATCH`; `versionCode` = MAJOR × 10.000 + MINOR × 100 + PATCH.
- **Firma:** el almacén de claves de publicación vive en los secretos del repositorio, nunca en el código.
- **Compilaciones reproducibles** como objetivo, para facilitar la publicación en F-Droid.

### 17.4 Distribución

| Canal | Requisitos |
| --- | --- |
| GitHub Releases | APK firmado con sumas de comprobación |
| F-Droid | Sin dependencias propietarias (cumplido por diseño: sin Google Play Services) |
| Google Play (opcional) | Declaración de servicios en primer plano de tipo dispositivo conectado y ubicación, justificación de la notificación a pantalla completa y formulario de seguridad de datos |

### 17.5 Observabilidad sin telemetría

- Registro estructurado con niveles en un búfer circular local.
- Ante un cierre inesperado, se guarda un informe local. En el siguiente arranque, la app ofrece revisarlo y compartirlo manualmente; nunca se envía solo.
- La pantalla de diagnóstico exporta un paquete (registros, versión, modelo de móvil, firmware de los nodos) con los secretos enmascarados, listo para adjuntar a una incidencia.

### 17.6 Hitos de entrega

| Hito | Sprints | Criterio de salida |
| --- | --- | --- |
| v0.1 Alfa interna | 0 a 4 | Mapa en vivo con el simulador y con un gateway real por BLE; animales configurables; persistencia completa |
| v0.5 Beta cerrada | 5 a 8 | Mapas offline, alertas, salidas, búsqueda guiada y acciones remotas; primera prueba de campo superada |
| v1.0 Publicación | 9 a 11 | Provisión, compartir grupo, accesibilidad e idiomas completos; todos los requisitos M y S verificados; métricas de la sección 1.3 cumplidas en campo |

El detalle de cada sprint, con tareas y criterios de aceptación, está en `docs/SPRINTS.md`.

## 18. Riesgos, decisiones y preguntas abiertas

El riesgo mayor no es técnico sino de confianza: que el usuario crea que ve la posición actual de un animal cuando ve una antigua. Por eso la antigüedad es un principio de diseño (P4) y no un detalle de interfaz. Los riesgos técnicos principales son la gestión agresiva de procesos de algunos fabricantes y la inestabilidad del Bluetooth en Android.

### 18.1 Riesgos

| Riesgo | Prob. | Impacto | Mitigación |
| --- | --- | --- | --- |
| El usuario confía en una posición antigua | Media | Alto | Antigüedad siempre visible, estados de frescura, descargo de responsabilidad |
| El fabricante del móvil cierra el servicio en segundo plano | Alta | Alto | Servicio en primer plano con el tipo correcto, guía de ajustes por fabricante, detección de huecos y aviso al usuario |
| Inestabilidad del Bluetooth (errores genéricos de GATT) | Alta | Medio | Cola de operaciones, reintentos con espera, pruebas en la matriz de dispositivos |
| El SDK oficial (versión 0.x) cambia su API | Media | Medio | Adaptador aislado, versión fijada, alternativa propia con los modelos de protocolo (ADR-001) |
| Cambian las condiciones o las URLs de los proveedores de mapas | Media | Medio | Catálogo actualizable, política por fuente, resolución de versiones, importación de archivos |
| Congestión del canal o límite de ciclo de trabajo en zonas con muchos nodos | Media | Medio | Presupuesto de transmisión, valores por defecto conservadores, avisos |
| Precisión GPS baja en bosque o barranco | Alta | Medio | Círculo de incertidumbre, calidad del fix, confirmación de alertas con varias posiciones |
| Rendimiento con millones de posiciones | Baja | Medio | Índices, simplificación de rastros, consultas por ventana de tiempo, retención |
| Crecimiento del alcance | Media | Medio | Prioridades MoSCoW e hitos con criterios de salida |

### 18.2 Registro de decisiones de arquitectura

Cada decisión tiene su archivo en `docs/adr/` con contexto, opciones, decisión y consecuencias.

| ADR | Decisión | Alternativas descartadas | Consecuencias |
| --- | --- | --- | --- |
| ADR-001 | Usar los modelos de protocolo oficiales y evaluar el [SDK oficial en Kotlin](https://github.com/meshtastic/meshtastic-sdk) (BLE, TCP y serie; GPL-3.0) tras el puerto `MeshGateway`. Un spike en el sprint 0 comprueba si el SDK admite transportes propios, necesarios para el perfil de protocolo configurable. Si los admite, se usa su motor con transportes propios; si no, motor propio sobre los modelos oficiales | Reimplementar los modelos a mano; usar la app oficial como servicio intermedio | Licencia GPL-3.0; versión fijada y actualizaciones deliberadas |
| ADR-002 | MapLibre Native Android 11.7 o superior | osmdroid (solo raster), Mapsforge (formato propio, estilos limitados), Google Maps (propietario, incompatible con F-Droid) | Vectorial, estilos propios, PMTiles locales, sin dependencias propietarias |
| ADR-003 | Toda región offline termina como archivo PMTiles local | Base de datos de paquetes offline de MapLibre | Un único camino de renderizado; hay que escribir el extractor y el escritor PMTiles |
| ADR-004 | Room como fuente de verdad; persistir antes de mostrar | Estado en memoria con persistencia diferida | Cero pérdida de datos; ligera latencia añadida, dentro del objetivo de 1 s |
| ADR-005 | Servicio en primer plano solo durante salidas, o si el usuario lo activa | Servicio siempre activo | Menos consumo; fuera de salidas la conexión depende de la app en primer plano |
| ADR-006 | Hilt para la inyección de dependencias | Koin, inyección manual | Comprobación en compilación; integración con WorkManager y servicios |
| ADR-007 | Sin Google Play Services | Ubicación fusionada de Google, ML Kit para QR | Compatible con F-Droid y móviles sin servicios de Google; se usa el `LocationManager` del sistema |
| ADR-008 | Licencia GPL-3.0 | Licencias permisivas | Obligada por las dependencias de Meshtastic; código público |

### 18.3 Preguntas abiertas

- [ ] ¿Admite el SDK oficial inyectar un transporte propio? Se resuelve en el spike del sprint 0 (ADR-001).
- [ ] ¿Qué fuente de elevación se incluye por defecto y con qué licencia?
- [ ] ¿Debe el paquete de grupo poder importar también las URLs de canal de la app oficial de Meshtastic? Sería deseable para la interoperabilidad.
- [ ] Nombre definitivo de la app e identificador del paquete Android.
- [ ] ¿Se publica en Google Play? Implica revisar permisos y declaraciones.
- [ ] Valores por defecto definitivos de intervalos y umbrales, tras las pruebas de campo.
- [ ] Varios gateways conectados a la vez (por ejemplo, un repetidor portátil por TCP y el gateway por BLE): ¿v1.0 o v2?

## 19. Apéndices

### Apéndice A. Parámetros configurables y valores por defecto

Son valores iniciales de diseño: se ajustan tras las pruebas de campo. Ninguno puede aparecer como literal en el código de negocio; todos se leen de `SettingsRepository` (o del perfil de protocolo, sección 9.6). Los marcados con "por animal" admiten un valor propio en cada animal.

| Ámbito | Clave | Por defecto | Rango |
| --- | --- | --- | --- |
| General | `ui.units` | Métrico | Métrico, imperial |
| General | `ui.coordinateFormat` | Decimal | Decimal, GMS, UTM |
| General | `ui.theme` | Sistema | Sistema, claro, oscuro, alto contraste, nocturno |
| General | `ui.language` | Sistema | es, en |
| General | `ui.keepScreenOn` | No | Sí, no |
| General | `ui.dominantHand` | Derecha | Derecha, izquierda |
| Conexión | `conn.scanTimeoutSec` | 15 | 5–60 |
| Conexión | `conn.reconnect.minDelayMs` | 1.000 | 250–10.000 |
| Conexión | `conn.reconnect.maxDelayMs` | 60.000 | 5.000–600.000 |
| Conexión | `conn.reconnect.factor` | 2,0 | 1,1–4,0 |
| Conexión | `conn.reconnect.jitter` | 0,2 | 0–0,5 |
| Conexión | `conn.keepServiceOutsideOutings` | No | Sí, no |
| Frescura | `fresh.expectedIntervalSec` (por animal) | 60 | 10–86.400 |
| Frescura | `fresh.liveFactor` | 1,5 | 1,0–5,0 |
| Frescura | `fresh.staleAfterSec` (por animal) | 300 | 60–604.800 |
| Frescura | `fresh.lostAfterSec` (por animal) | 900 | 120–604.800 |
| Frescura | `fresh.tickSec` | 10 | 1–60 |
| Posiciones | `pos.timeSkewToleranceSec` | 600 | 30–3.600 |
| Posiciones | `pos.dedupWindowSec` | 300 | 30–3.600 |
| Posiciones | `pos.trackDurationMin` | 30 | 0–720 |
| Posiciones | `pos.trackSimplifyToleranceM` | 5 | 0–50 |
| Alertas | `alert.leash.distanceM` (por animal) | 300 | 20–20.000 |
| Alertas | `alert.leash.hysteresisPct` | 10 | 0–50 |
| Alertas | `alert.leash.criticalMultiplier` | 1,5 | 1,1–5,0 |
| Alertas | `alert.confirmFixes` | 2 | 1–10 |
| Alertas | `alert.maxUncertaintyM` | 100 | 10–1.000 |
| Alertas | `alert.lowBatteryPct` (por animal) | 20 | 5–50 |
| Alertas | `alert.gatewayDisconnectedSec` | 120 | 10–3.600 |
| Alertas | `alert.criticalRepeatSec` | 60 | 15–600 |
| Alertas | `alert.cooldownSec` | 300 | 0–3.600 |
| Alertas | `alert.userPositionMaxAgeSec` | 120 | 10–3.600 |
| Comandos | `cmd.maxPerMinute` | 6 | 1–30 |
| Comandos | `cmd.timeoutSec` | 60 | 10–600 |
| Comandos | `cmd.searchMode.intervalSec` | 15 | 5–120 |
| Comandos | `cmd.searchMode.maxDurationMin` | 30 | 5–240 |
| Mapas | `maps.catalogUrl` | URL del catálogo en el repositorio del proyecto | HTTPS |
| Mapas | `maps.maxStorageMb` | 4.096 | 256–262.144 |
| Mapas | `maps.freeSpaceMarginMb` | 500 | 100–5.000 |
| Mapas | `maps.downloadConcurrency` | 4 | 1–8 |
| Mapas | `maps.defaultMaxZoom` | 14 | 8–16 |
| Retención | `retention.positionsOutsideOutingsDays` | 30 | 1–3.650 |
| Retención | `retention.telemetryDays` | 30 | 1–3.650 |
| Retención | `retention.packetLogMax` | 10.000 | 1.000–100.000 |
| Retención | `retention.unassignedNodesHours` | 24 | 1–720 |
| Plantilla rastreador | `tpl.tracker.role` | `TRACKER` | Roles de Meshtastic |
| Plantilla rastreador | `tpl.tracker.positionBroadcastSecs` | 60 | 15–86.400 |
| Plantilla rastreador | `tpl.tracker.smartBroadcast` | No | Sí, no |
| Plantilla rastreador | `tpl.tracker.deviceTelemetrySecs` | 900 | 60–86.400 |
| Plantilla rastreador | `tpl.tracker.externalNotificationBell` | Sí, con zumbador | Sí, no |
| Plantilla rastreador | `tpl.tracker.positionPrecisionBits` | 32 (completa) | 10–32 |
| Comandos | `cmd.searchMode.autoOnCritical` | Preguntar | Nunca, preguntar, siempre |
| Comandos | `cmd.outingMode.enabled` (por animal) | No | Sí, no |
| Comandos | `cmd.outingMode.intervalSec` | 30 | 10–300 |
| Comandos | `cmd.intervalRestoreRetrySec` | 60 | 10–600 |
| Actividad | `stats.maxSpeedKmh` (por especie) | 50 | 5–120 |
| Actividad | `stats.maxUncertaintyM` | 50 | 5–500 |
| Actividad | `stats.stationaryJitterM` | 10 | 0–100 |
| Actividad | `stats.movingSpeedKmh` | 1,0 | 0,1–10 |
| Actividad | `stats.gapFactor` | 3 | 1,5–20 |
| Actividad | `stats.speedSmoothingFixes` | 3 | 1–10 |
| Actividad | `stats.elevationHysteresisM` | 5 | 0–50 |
| Actividad | `stats.userTrack.intervalSec` | 5 | 1–60 |
| Actividad | `stats.userTrack.minDistanceM` | 5 | 0–100 |
| Actividad | `stats.weekStartsOn` | Lunes | Lunes, domingo |
| Plantilla rastreador | `tpl.tracker.gpsUpdateIntervalSecs` | 30 | 5–3.600 |
| Comandos | `cmd.outingMode.gpsUpdateIntervalSec` | 15 | 5–300 |
| Comandos | `cmd.searchMode.gpsUpdateIntervalSec` | 5 | 1–120 |
| Actividad | `stats.elevationSource` | Automático (modelo de elevación si está descargado; si no, GPS) | GPS, modelo de elevación, automático |

### Apéndice B. Referencias

- [Meshtastic: API de clientes (BLE, TCP, serie)](https://meshtastic.org/docs/development/device/client-api/)
- [Meshtastic: administración remota de nodos](https://meshtastic.org/docs/configuration/remote-admin/)
- [Meshtastic: configuración del dispositivo y roles](https://meshtastic.org/docs/configuration/radio/device/)
- [Meshtastic: configuración de posición](https://meshtastic.org/docs/configuration/radio/position/)
- [Meshtastic: cifrado y PKC](https://meshtastic.org/docs/overview/encryption)
- [SDK oficial de Meshtastic en Kotlin Multiplatform](https://github.com/meshtastic/meshtastic-sdk)
- [Modelos de protocolo de Meshtastic para JVM (GPL-3.0)](https://mvnrepository.com/artifact/org.meshtastic/protobufs-jvm)
- [MapLibre Native Android: fuentes PMTiles](https://maplibre.org/maplibre-native/android/examples/data/PMTiles/)
- [Protomaps: descargas y compilaciones diarias](https://docs.protomaps.com/basemaps/downloads)
- [Protomaps: generar un mapa base propio con Planetiler](https://docs.protomaps.com/basemaps/build)
- [OpenStreetMap: política de uso de teselas](https://wiki.openstreetmap.org/wiki/Tile_usage_policy)
- [Thunderforest: condiciones de uso](https://www.thunderforest.com/terms/)

## 20. Revisión de diseño v1.1 y decisiones

La revisión encuentra 23 problemas (5 críticos, 8 altos y 10 medios) y propone 15 funcionalidades nuevas. Los tres hallazgos más graves son: la especificación confunde la precisión de privacidad de Meshtastic con la precisión del GPS; los collares no envían altitud ni calidad del GPS salvo que se configure explícitamente; y los umbrales de frescura no se adaptan a los perfiles de intervalo, lo que generaría falsas alarmas. La decisión sobre cada punto está en la sección 20.8, que prevalece sobre las secciones 1 a 19.

### 20.1 Errores y contradicciones

| ID | Gravedad | Sección | Problema | Corrección propuesta |
| --- | --- | --- | --- | --- |
| REV-01 | Crítica | §9.4, RF-MAP-05 | `precision_bits` no mide el error del GPS: es un truncado deliberado de privacidad que se configura por canal. Con precisión completa no aporta nada sobre el error real | Incertidumbre = DOP × error base configurable (`pos.uereM`) cuando el collar envía DOP; si `precision_bits` < 32, sumar el radio del truncado; sin datos, mostrar "precisión desconocida" |
| REV-02 | Crítica | §9.4, §10.6, plantilla | Altitud, DOP, satélites, velocidad y rumbo solo viajan si el collar los incluye en `position.flags`, que por defecto está vacío. Sin ellos no hay desnivel, incertidumbre ni calidad | La plantilla de rastreador fija los flags ALTITUDE, DOP, SATINVIEW, SPEED, HEADING y TIMESTAMP; el cálculo de tiempo de aire incluye el tamaño extra; RF-PRV-05 avisa si faltan |
| REV-03 | Crítica | §11.2, §13.1, Apéndice A | Los umbrales de frescura y caducidad son absolutos o dependen de un intervalo estático. Con perfiles de intervalo (§9.8) o collares de fábrica que, parados, envían cada 15 min, habría falsas alarmas; en modo búsqueda, umbrales demasiado laxos | Intervalo esperado efectivo = el del perfil confirmado o, si el collar no está provisionado, la mediana observada; umbrales como múltiplos de ese intervalo con mínimo absoluto; validación que impida un umbral de caducidad menor que 2 intervalos |
| REV-04 | Alta | §9.4, §10.3 | Las posiciones que llegan en `node_info` durante el handshake son antiguas y no tienen ID de paquete; tratadas como recién recibidas, marcarían "en vivo" a un animal perdido. Además, el índice único con `packetId` nulo no deduplica en SQLite | Campo `source` (radio, base de nodos, simulado); las de la base de nodos usan la hora del fix, no disparan ni resuelven alertas; deduplicación por nodo, hora y coordenadas cuando no hay ID |
| REV-05 | Alta | RNF-BAT-02, ADR-007, RF-EST-04 | "Precisión equilibrada" no existe sin Google Play Services, y el proveedor de red no funciona sin conexión. Grabar el rastro propio cada 5 s choca con el presupuesto de batería | Proveedor fusionado del sistema en Android 12+ y GPS en versiones anteriores; rastro propio por defecto cada 10 s o 10 m; posición GPS del gateway como alternativa de bajo consumo; revalidar RNF-BAT-01 con el rastro activo |
| REV-06 | Alta | §11.2 | El diagrama pasa a "Perdido" al superar la correa virtual, pero la correa es un aviso, no una alerta crítica | "Perdido" solo con alerta crítica (correa × multiplicador o sin señal más allá del umbral de pérdida) o marca manual |
| REV-07 | Media | §9.6 | El tiempo límite del handshake es absoluto; con cientos de nodos en la zona, la descarga de la base de nodos puede superarlo | Tiempo límite por inactividad (sin recibir datos) más un máximo amplio |
| REV-08 | Media | RF-GUI-01 | La flecha no corrige la declinación magnética | Corregir con el modelo geomagnético de Android, disponible sin conexión, y mostrar la calidad de la brújula |
| REV-09 | Media | §10, salidas | No se define si puede haber varias salidas activas ni qué pasa con las posiciones previas al inicio | Una sola salida activa; opción de incluir los últimos minutos previos al iniciar |

### 20.2 Falta de concreción

| ID | Gravedad | Problema | Propuesta |
| --- | --- | --- | --- |
| REV-10 | Crítica (seguridad) | Si el collar conserva el PIN Bluetooth por defecto, cualquiera a pocos metros del perro puede conectarse, leer la clave del canal y reconfigurarlo | La plantilla fija un PIN aleatorio guardado en `SecretStore`, o desactiva el Bluetooth del rastreador tras provisionarlo (administración solo remota); lo mismo en el gateway |
| REV-11 | Alta | Varios usuarios pueden cambiar el intervalo del mismo collar: dos apps restaurando "su" valor original dejan el collar incoherente. Cada collar admite solo 3 admin keys | Rol de propietario del collar en el paquete de grupo; restauración condicional (solo si el valor actual es el que puso esta app); gestión explícita de las tres ranuras de admin key |
| REV-12 | Alta | El firmware puede limitar la frecuencia con que un nodo responde a peticiones de posición | Verificarlo en el spike de hardware; reflejar el límite en la interfaz y en el planificador |
| REV-13 | Alta | Si el canal privado usa el mismo preset y frecuencia que la malla pública, comparte tiempo de aire con todo el tráfico de la zona; si no, pierde sus repetidores | Decisión explícita en la provisión ("aprovechar la malla pública" o "red aislada"), con explicación y opción recomendada |
| REV-14 | Media | Incluir los glifos de todos los alfabetos en el APK pesa decenas de MB | Incluir latino, griego y cirílico; el resto se descarga con el mapa |
| REV-15 | Media | La fuente de elevación sigue sin decidir y bloquea RF-OFF-07 y el desnivel por modelo | Decidir fuente y licencia en el sprint 0; mientras, importación de PMTiles de elevación del usuario |
| REV-16 | Media | El paquete de grupo no fija qué canal usan las posiciones; con varios canales, la app podría leer el equivocado | El grupo guarda nombre y hash del canal; la ingesta filtra por canal |
| REV-17 | Media | Más de 50 parámetros configurables sin agrupar abruman al usuario | Perfiles de uso (senderismo con perros, ganadería, rescate, caza) que ajustan intervalos, umbrales y alertas de una vez; el detalle, en modo avanzado |

### 20.3 Riesgos futuros

| ID | Gravedad | Riesgo | Mitigación |
| --- | --- | --- | --- |
| REV-18 | Crítica | Dependencia del almacenamiento gratuito de Protomaps: si miles de usuarios extraen regiones de su compilación diaria, pueden limitarlo o cambiar la URL | Espejo propio del proyecto con compilación mensual (almacenamiento de objetos sin coste de salida o patrocinado); varias URLs por fuente en orden de preferencia; importación siempre disponible |
| REV-19 | Alta | Android 12+ restringe iniciar servicios en primer plano desde segundo plano: la recuperación tras muerte del proceso, reinicio o actualización automática de la app en plena salida puede fallar | Verificar en Android 12, 14 y 15+; si no está permitido, notificación "Toca para reanudar el seguimiento"; recomendar pausar actualizaciones automáticas; registrar los huecos |
| REV-20 | Alta | El firmware de Meshtastic evoluciona con frecuencia (roles, flags, límites) | Matriz de compatibilidad publicada; pruebas nocturnas contra la última versión con el demonio Linux de Meshtastic en modo simulado (a verificar); avisos por versión en la app |
| REV-21 | Media | Uso indebido para seguir a personas sin consentimiento | Términos de uso; ninguna función de ocultación; documentación clara del propósito |
| REV-22 | Media | El comportamiento real del collar (zumbador, recepción de comandos entre envíos, administración remota, autonomía) se verifica en el sprint 8; si falla, invalida trabajo previo | Spike de hardware en el sprint 0 |
| REV-23 | Media | Los sprints 6 (mapas) y 10 (actividad, diagnóstico y ajustes) concentran demasiado trabajo | Dividirlos (sección 20.6) |

### 20.4 Funcionalidades nuevas propuestas

| ID | Funcionalidad | Valor | Prioridad |
| --- | --- | --- | --- |
| NF-01 | Modo "perdido" comunitario: el collar pasa al rol de objetos perdidos de Meshtastic o envía su posición, con precisión reducida, por el canal público. Cualquier usuario de Meshtastic de la zona ve que hay un animal perdido | Muy alto en pérdidas de horas o días | S, con aviso de privacidad |
| NF-02 | Alerta de inmovilidad prolongada lejos del usuario: collar caído, animal herido o atrapado | Alto | M |
| NF-03 | Curvas de nivel y aviso de terreno: la flecha indica línea recta, no un camino seguro | Seguridad del usuario | M |
| NF-04 | Importar una ruta GPX planificada y descargar el mapa a lo largo de su corredor | Alto | S |
| NF-05 | Regiones predefinidas (macizos y parques) para descargar con un toque | Medio | C |
| NF-06 | Estado del gateway en la barra: batería, uso del canal y su GPS como respaldo del móvil | Alto | M |
| NF-07 | Avisos por voz con auriculares ("Luna a 350 metros, al norte") | Alto, manos libres | S |
| NF-08 | App para reloj Wear OS con flecha y vibración (adelantar de v2 a v1.1) | Alto | S |
| NF-09 | Kit de animal perdido: cartel con foto, chip y teléfono, y mapa de la última posición y el rastro para voluntarios o servicios de emergencia | Alto | S |
| NF-10 | Copia de la configuración de cada collar para restaurarla tras un reseteo | Medio | S |
| NF-11 | Registro de hardware en datos (JSON): capacidades de cada modelo de collar (zumbador, GPS, curva de batería) para adaptar plantillas y estimaciones sin publicar versión | Medio | S |
| NF-12 | Widget de pantalla de inicio y acceso rápido para iniciar salida o modo búsqueda | Medio | C |
| NF-13 | Diseño adaptable a tabletas y plegables | Bajo | C |
| NF-14 | Ayuda integrada sin conexión y guía de hardware (montaje en arnés, alcance, batería) | Alto | M |
| NF-15 | Comprobación de fix GPS en cada collar en la lista previa a la salida | Alto | M |

### 20.5 Calidad, proceso y proyecto de código abierto

- **Gobierno del proyecto:** `CONTRIBUTING.md`, código de conducta, `SECURITY.md` con proceso de divulgación de vulnerabilidades, plantillas de incidencias y política de versiones y soporte.
- **Cadena de suministro:** verificación de dependencias de Gradle, actualizaciones automáticas con Renovate, SBOM en formato CycloneDX por versión, compilaciones reproducibles y custodia documentada de la clave de firma.
- **Traducciones** con Weblate (gratuito para proyectos libres): catalán, euskera, gallego, francés, alemán, italiano y portugués.
- **Banco de hardware** con un runner autoalojado y dos nodos por USB para pruebas nocturnas.
- **Pruebas de mutación** en el dominio, para medir la calidad de las pruebas y no solo su cobertura.
- **Documentación de usuario** en una web estática y **política de privacidad pública**, exigida por las tiendas aunque no se recojan datos.
- **Canal beta** con probadores de campo antes de cada versión.
- **Informes de fallo opcionales**, con consentimiento explícito y a un servidor del proyecto; nunca activados por defecto.

### 20.6 Cambios propuestos al plan de sprints

- **Sprint 0:** spike de hardware `[HUMANO]` con T1000-E y T-Beam (zumbador por campana, recepción de comandos entre envíos en rol de rastreador, límite de respuestas de posición, flags de posición, autonomía por perfil); decidir fuente de elevación y espejo de mapas; gobierno del proyecto.
- **Sprint 6:** dividir en 6a (lector, escritor y extractor PMTiles) y 6b (catálogo, estilos e interfaz).
- **Sprint 10:** dividir en actividad, y diagnóstico más ajustes.
- **Sprint nuevo de seguridad y multiusuario:** REV-10, REV-11 y NF-10.
- **Documentación de usuario** repartida desde el sprint 3.

### 20.7 Orden recomendado

1. Antes de escribir código: REV-01, REV-02, REV-03, REV-10 y REV-18, porque cambian el modelo de datos, la plantilla de los collares y la operación de los mapas.
2. Los hallazgos de gravedad alta, en el sprint donde se implementa la parte afectada.
3. Las funcionalidades M, en v1.0; las S, en v1.1; las C, según demanda.

### 20.8 Decisiones aprobadas (2 de noviembre de 2026)

Se aprueban todas las correcciones REV salvo el espejo propio de mapas, y 5 de las 15 funcionalidades nuevas: NF-02, NF-06, NF-10, NF-11 y NF-15. **Lo aprobado en esta sección prevalece sobre las secciones 1 a 19 que modifica.** El plan de trabajo que lo implementa está en `docs/SPRINTS.md`.

#### Estado de cada propuesta

| Propuesta | Decisión | Nota |
| --- | --- | --- |
| REV-01 a REV-17, REV-19 a REV-23 | Aprobadas | Tal como se describen en 20.1 a 20.3 |
| REV-18 | Aprobada con otra mitigación | Sin espejo propio. Cada fuente del catálogo admite varias URLs en orden de preferencia; el catálogo se puede actualizar sin publicar versión; la importación de archivos siempre está disponible y la documentación explica cómo generar un PMTiles propio. El riesgo residual se acepta |
| NF-02, NF-06, NF-10, NF-11, NF-15 | Aprobadas | Requisitos nuevos en la tabla siguiente |
| NF-01 (modo perdido comunitario), NF-09 (kit de animal perdido) | Descartadas | — |
| NF-03, NF-04, NF-05, NF-07, NF-08, NF-12, NF-13, NF-14 | No aprobadas | Fuera de la hoja de ruta actual |
| 20.5 Calidad y proyecto de código abierto | Aprobado con un cambio | Sin servidor de informes de fallo: el informe opcional se comparte manualmente (correo o incidencia), coherente con "sin servidores propios" |
| 20.6 Cambios al plan | Aprobados | Plan reorganizado en 15 sprints (S0 a S14) |

**Sin Google Play Services (ADR-007, reafirmado).** La corrección REV-05 usa el proveedor de ubicación fusionado del propio Android (`LocationManager.FUSED_PROVIDER`, disponible en Android 12 y posteriores), que forma parte del sistema y no de Google Play Services; en versiones anteriores se usa el GPS directamente.

#### Requisitos nuevos

| ID | Requisito | Prio | Criterio de aceptación | Origen |
| --- | --- | --- | --- | --- |
| RF-ALR-11 | Alerta de inmovilidad prolongada: el animal no se mueve más de un radio durante un tiempo y está lejos del usuario | M | Detecta un collar caído en el escenario simulado; un animal tumbado junto al usuario no la dispara | NF-02 |
| RF-CON-11 | Estado del gateway visible: batería, uso del canal y su GPS como respaldo de la posición del usuario | M | La barra muestra batería y uso del canal; sin GPS en el móvil, la correa virtual usa el del gateway si lo tiene | NF-06 |
| RF-PRV-06 | Copia de la configuración de cada collar y restauración tras un reseteo | S | Un collar reseteado recupera su configuración completa desde la app | NF-10 |
| RF-PRV-07 | Registro de hardware en datos: capacidades de cada modelo (zumbador, GPS, radio en reposo, curva de batería) | S | Añadir un modelo nuevo solo requiere editar el JSON del registro | NF-11 |
| RF-SAL-06 | Comprobación de fix GPS de cada collar en la lista previa a la salida | M | Un collar sin fix aparece en rojo con el tiempo desde su último fix válido | NF-15 |
| RF-PRV-08 | Seguridad Bluetooth de los nodos: PIN aleatorio guardado como secreto o Bluetooth desactivado tras provisionar | M | Ningún nodo provisionado conserva el PIN por defecto | REV-10 |
| RF-PRV-09 | Modo de red elegido en la provisión: malla pública compartida o red aislada | S | La elección se explica y se aplica a todos los nodos del grupo | REV-13 |
| RF-EXP-05 | Propietario de cada collar, restauración condicional y gestión de las tres ranuras de admin key | S | Dos apps que activan y desactivan el modo búsqueda en cualquier orden dejan el collar en el intervalo correcto | REV-11 |
| RF-CFG-07 | Perfiles de uso (senderismo con perros, ganadería, rescate, caza) que ajustan parámetros de una vez | S | Elegir un perfil cambia los parámetros listados en él y se puede deshacer | REV-17 |

Con estos, el SDD tiene 110 requisitos funcionales.

#### Parámetros nuevos o cambiados

| Clave | Por defecto | Rango | Cambio |
| --- | --- | --- | --- |
| `pos.uereM` | 5 | 1–50 | Nuevo (REV-01): error base del GPS que multiplica el DOP |
| `fresh.staleAfterIntervals` (por animal) | 5 | 2–50 | Nuevo (REV-03): sustituye a `fresh.staleAfterSec` |
| `fresh.lostAfterIntervals` (por animal) | 15 | 3–200 | Nuevo (REV-03): sustituye a `fresh.lostAfterSec` |
| `fresh.minStaleAfterSec` | 60 | 15–3.600 | Nuevo (REV-03): mínimo absoluto |
| `fresh.minLostAfterSec` | 180 | 60–86.400 | Nuevo (REV-03): mínimo absoluto |
| `fresh.observedIntervalFixes` | 10 | 3–100 | Nuevo (REV-03): posiciones para la mediana en collares sin provisionar |
| `stats.userTrack.intervalSec` | 10 | 1–60 | Cambia de 5 a 10 (REV-05) |
| `stats.userTrack.minDistanceM` | 10 | 0–100 | Cambia de 5 a 10 (REV-05) |
| `loc.useGatewayGps` | Automático | Nunca, automático, siempre | Nuevo (REV-05, NF-06) |
| `alert.immobile.radiusM` | 15 | 5–200 | Nuevo (NF-02) |
| `alert.immobile.durationMin` | 20 | 5–720 | Nuevo (NF-02) |
| `alert.immobile.minDistanceFromUserM` | 200 | 0–10.000 | Nuevo (NF-02) |
| `outing.includePreviousMin` | 0 | 0–60 | Nuevo (REV-09) |
| `prv.nodeBluetooth` | PIN aleatorio | PIN aleatorio, desactivado | Nuevo (REV-10) |
| `prv.networkMode` | Malla pública compartida | Compartida, aislada | Nuevo (REV-13) |
| `ui.usageProfile` | Personalizado | Senderismo con perros, ganadería, rescate, caza, personalizado | Nuevo (REV-17) |
| `tpl.tracker.positionFlags` | ALTITUDE, DOP, SATINVIEW, SPEED, HEADING, TIMESTAMP | Flags de posición de Meshtastic | Nuevo (REV-02) |
| Perfil de protocolo: tiempo límite del handshake | 15 s sin datos y 180 s como máximo | 5–600 s | Sustituye al límite absoluto de 30 s (REV-07) |

#### Hitos redefinidos

| Hito | Sprints | Criterio de salida |
| --- | --- | --- |
| v0.1 Alfa interna | S0 a S4 | Como en 17.6, más el spike de hardware cerrado y el estado del gateway visible |
| v0.5 Beta cerrada | S5 a S9 | Como en 17.6, más inmovilidad y comprobación de fix GPS |
| v1.0 Publicación | S10 a S14 | Como en 17.6, más seguridad Bluetooth, multiusuario, actividad, perfiles de uso y gobierno del proyecto |
