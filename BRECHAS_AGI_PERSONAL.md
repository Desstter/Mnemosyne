# Mnemosyne → "AGI personal de mi vida": brechas de captura y conexiones

Análisis profundo de lo que le falta a **Mnemosyne** (Fase 4 + motor de inferencia + consolidación
del grafo, a 2026-06-11) para ser un sistema que **observe la vida entera de forma automática** —
wearable, GPS, escritorio, celular completo y, sobre todo, las **conexiones** entre todas esas
fuentes.

> **El diagnóstico en una frase:** Mnemosyne ya tiene el **cerebro** (grafo temporal, extracción
> LLM, motor de inferencia causal con predicciones falsables) pero le faltan casi todos los
> **sentidos automáticos**. Hoy solo "ve" lo que tú le cuentas por voz/texto y el uso básico del
> teléfono. Un AGI de tu vida tiene que percibir **sin que le hables**: dónde estás, cómo dormiste
> de verdad, qué hace tu corazón, qué haces en el PC, con quién te comunicas — y **cruzar todo eso**.

---

## 0. Mapa de fuentes de datos: automático vs. manual

El prompt define 6 modalidades (texto, voz, imagen, sensores, apps, wearable, ubicación,
computadora). Esto es lo que entra **solo** y lo que aún depende de que tú lo escribas:

| Fuente | El prompt la quiere | Mnemosyne hoy | Automático |
|---|---|---|---|
| Voz (dictado en vivo) | ✅ | ✅ | tú hablas |
| Texto rápido | ✅ | ✅ | tú escribes |
| Check-in (ánimo/energía/estrés/libido/sueño) | ✅ | ✅ | tú reportas |
| **Uso del celular** (pantalla, desbloqueos, apps) | ✅ | ⚠️ parcial | **sí, ya** |
| **Imagen / foto + visión** | ✅ | ❌ | falta |
| **Transcripción de audio (ficheros)** | ✅ | ❌ | falta |
| **GPS / ubicación automática** | ✅ | ❌ | **falta — clave** |
| **Wearable / salud (sueño, HRV, FC, pasos)** | ✅ | ❌ | **falta — clave** |
| **Desktop agent (PC: ventana, navegador, foco)** | ✅ | ❌ | **falta — clave** |
| **Comunicaciones (con quién hablas: llamadas/mensajes/notifs)** | implícito en "social" | ❌ | falta |
| Sensores del teléfono (movimiento, luz, conectividad) | ✅ | ❌ | falta |

**Lo crítico:** de las 6 fuentes que se capturan *solas*, Mnemosyne solo tiene **una** (uso del
celular, y a medias). Las otras cinco —GPS, wearable, desktop, comunicaciones, sensores— no existen.
Por eso "se siente como una app de notas inteligente" y no como un observador de tu vida.

---

## 1. Lo que YA está bien resuelto (para no rehacerlo)

- **Modelo evento-primero + grafo temporal**: `LifeEntry` (crudo) → `Event` (derivado), categorías
  abiertas (`EventType`/`MetricKey` value classes), `relationships` con peso y evidencia.
- **Extracción 100% LLM sin censura** (Fase 4): sexualidad, deseo, tabúes con la misma fidelidad.
- **Capa semántica**: embeddings locales + búsqueda híbrida (FTS + coseno) + clustering de memorias.
- **Motor de inferencia (supera el prompt)**: `StatisticalInferenceEngine` cruza driver×outcome con
  lag 0–2 días (Cohen's d), hipótesis en log-odds y **predicciones falsables verificadas HIT/MISS**.
  → **Este motor es el que va a consumir todas las fuentes nuevas.** Está listo y hambriento de datos.
- **Uso del celular (base)**: `DeviceUsageWorker` ya produce `screen_time_minutes`,
  `night_screen_time_minutes`, `phone_unlocks`, `app_usage_minutes`, `app_opens`,
  `app_category_minutes` y eventos `app_usage_session` por app. Opt-in con `PACKAGE_USAGE_STATS`.
- **Privacidad**: local-first; toda red es opt-in cifrado (`CryptoManager` AES/GCM Keystore);
  biometría; export/wipe total.

---

## 2. Los sentidos que faltan (cada uno es un subsistema)

Cada conector sigue el mismo patrón ya probado en la app: **opt-in deshabilitado por defecto →
Worker periódico → produce `Event` + `Metric` + entidades en el grafo → marca de agua idempotente →
mismo export/wipe**. La arquitectura ya existe; falta construir los conectores.

### 2.1 🔴 Wearable / salud — Health Connect

**Qué falta:** integración con **Health Connect** (el hub de salud de Android; reemplaza a Google
Fit y unifica Samsung Health, Fitbit, Garmin, Oura, Mi Band, Whoop, etc.). Hoy el sueño es
**subjetivo** (un número del check-in); no hay un solo dato fisiológico real.

**Qué capturar (todo lo que el prompt pide y más):**
- Sueño **objetivo**: hora de dormir/despertar, duración, fases (REM/profundo/ligero), despertares.
- HRV, frecuencia cardíaca (reposo y a lo largo del día), FC máx en ejercicio.
- Pasos, distancia, calorías, pisos.
- Sesiones de ejercicio (tipo, duración, intensidad) → confirma/contrasta tus `workout` reportados.
- Saturación O₂, temperatura, peso, respiración (según el wearable).
- Puntuación de recuperación / "readiness" (Oura/Whoop) si está disponible.

**Cómo:** `androidx.health.connect:connect-client`. Permisos granulares por tipo de dato (opt-in,
uno por uno). Lectura por rango con marca de agua diaria, igual que `DeviceUsageWorker`.

**Qué produce en el grafo/métricas:**
- `MetricKey`: `sleep_hours_objective`, `sleep_deep_minutes`, `hrv_ms`, `resting_hr`, `steps`,
  `active_minutes`, `recovery_score`…
- `EventType`: `sleep` (con propiedades reales), `workout` (confirmado por sensor).

**Por qué es clave para el AGI:** cierra el lazo **cuerpo↔mente**. El motor de inferencia ya está
preparado para descubrir: *"HRV baja → al día siguiente tu ánimo baja"*, *"cuando duermes <6h de
REM, sube tu screen time"*, *"entrenar de mañana → mejor sueño esa noche"*. Hoy esas correlaciones
son **invisibles** porque no hay datos fisiológicos.

---

### 2.2 🔴 GPS / ubicación automática

**Qué falta:** captura de ubicación en segundo plano. `LocationReference` existe como modelo, pero
no hay `FusedLocationProvider`, ni geocercas, ni detección de lugares. **Cero** datos de dónde estás.

**Qué capturar y derivar (no son coordenadas crudas, es semántica de lugar):**
- **Lugares automáticos**: clustering de coordenadas → "Casa", "Trabajo", "Gimnasio", "Casa de
  Marilyn", "El río". Detección automática de casa (dónde duermes) y trabajo (dónde pasas el día).
  Estos lugares **entran al grafo como entidades `location`** y se conectan con eventos y personas.
- **`outdoor_time`**: tiempo fuera de casa (el prompt lo pide explícitamente y hoy es imposible).
- **`location_change` / `travel`**: llegadas/salidas, viajes, distancia recorrida, lugares nuevos.
- **Tiempo en cada lugar**: minutos en gimnasio, en el trabajo, fuera, etc.
- **Social por co-ubicación**: si estás en un sitio con gente conocida → señal de evento `social`
  (combinable con quién te comunicas, §2.4).
- **Contexto para la captura por voz**: una nota grabada lleva *dónde* la dijiste.

**Cómo:** `FusedLocationProviderClient` + Geofencing API. Muestreo de baja frecuencia + geocercas
de lugares conocidos (eficiente en batería). Place-clustering on-device (DBSCAN sobre las visitas).
Reverse-geocoding **opcional** y local cuando se pueda. Permiso `ACCESS_BACKGROUND_LOCATION` con
explicación clara — el dato de ubicación es de los más sensibles, opt-in estricto.

**Qué produce:** entidades `location`, eventos `location_change`/`travel`/`outdoor_time`, métricas
`outdoor_minutes`, `places_visited`, `distance_km`.

**Por qué es clave:** la ubicación es el **esqueleto temporal-espacial** de tu día. Desbloquea un
montón de métricas del prompt ("tiempo fuera de casa", "tiempo con amigos/familia") y da contexto
a todo lo demás: *"cuando paso >2h fuera de casa, mi ánimo sube"*, *"los días que no salgo, más ocio"*.

---

### 2.3 🔴 Desktop agent (PC)

**Qué falta:** **todo**. Mnemosyne es Android-only. Una parte enorme de tu vida (trabajo, estudio,
ocio en PC) es invisible.

**Qué capturar (el prompt lo detalla mucho):**
- **Ventana/app activa** y su duración → qué app usas y cuánto.
- **Navegador y pestañas** → qué sitios, cuánto tiempo (YouTube, anime, docs, GitHub…).
- **Tiempo de foco vs. dispersión** (`deep_work` real, que **no** se puede medir desde el móvil).
- **Sesiones**: bloques de trabajo, descansos, cambios de contexto.
- **Agregados de teclado/ratón** (nivel de actividad, sin keylogging) → señal de foco.
- **Resumen de sesión** → un `Event` por bloque significativo.

**Cómo:** agente nativo de escritorio (el prompt sugiere **Tauri + TS** o Electron). Corre local,
detecta ventana activa por OS API, agrega por app/dominio, y **envía eventos a un endpoint de
ingesta** (ver §3, sync). Privacidad: lista blanca/negra de apps, modo incógnito, todo opt-in.

**Qué produce:** `EventType.APP_USAGE_SESSION` (reusa el que ya existe, ahora con `source=desktop`),
`browser_session`, métricas `deep_work_minutes`, `youtube_minutes`, `anime_minutes`,
`coding_minutes`, etc.

**Por qué es clave:** sin esto, **"trabajo profundo" y todo el ocio/estudio en PC quedan ciegos**.
El prompt insiste en este agente precisamente porque el celular no ve el computador. Es lo que
permite *"los días que hago >3h de deep work, duermo mejor / peor ánimo"*.

**Dependencia:** necesita resolver §3 (a dónde manda los datos).

---

### 2.4 🟡 Comunicaciones / "con quién te conectas"

**Qué falta:** Mnemosyne sabe de personas **solo si las nombras** al hablar. No ve con quién te
comunicas de verdad. El grafo social está incompleto.

**Qué capturar (metadatos, no contenido):**
- **Llamadas**: con quién, cuándo, duración (metadatos del registro, no audio).
- **Notificaciones recibidas** (`NotificationListenerService`): de qué apps, cuántas, de quién
  (WhatsApp/Telegram/etc.) → frecuencia de contacto por persona.
- **Mensajería**: volumen y cadencia por contacto (metadatos), sin leer el contenido salvo opt-in.
- **Quién aparece/desaparece**: ya tienes `mentionTimestamps` para entidades; esto lo extiende con
  contacto **real**, no solo menciones.

**Cómo:** `NotificationListenerService` (opt-in, permiso especial) + `CallLog` (opt-in). Resolver
contactos contra el grafo de personas (vincular "Marilyn" la entidad con su número/cuenta).

**Qué produce:** refuerza entidades `person`, relaciones `social`/`communication` con peso por
frecuencia real, métricas `contacts_count`, `social_interactions`.

**Por qué importa:** convierte el grafo social de "a quién mencioné" a "con quién **vivo**". El
prompt quiere *"¿qué persona aparece más?"* — la respuesta verdadera mezcla menciones + contacto real
+ co-ubicación (§2.2). Esto las une.

---

### 2.5 🟡 Imagen / foto + visión

**Qué falta:** captura de fotos y **análisis** de imagen. `EntryAsset`/`attachments` modelan el
adjunto, pero no hay cámara ni modelo de visión que extraiga eventos/entidades de una foto.

**Qué capturar:** foto de comida → `meal` (qué comiste); de un lugar → `location`/`outdoor`; de
gente → `social`; captura de pantalla → contexto; recibos, paisajes, momentos.

**Cómo:** `LlmClient` con **entrada multimodal** (Gemini ya soporta imágenes) reutilizando el mismo
pipeline de extracción. La foto cruda se guarda (Principio A); la IA extrae estructura.

**Por qué importa:** "lo humano es multimodal" (Principio D). Una foto reemplaza describir con
palabras lo que viste/comiste/viviste.

---

### 2.6 🟡 Transcripción de audio (ficheros)

**Qué falta:** transcribir audio **grabado o importado** (notas de voz largas, audios de WhatsApp).
Hoy solo hay **dictado en vivo**. `PendingSpeechToTextEngine` es el placeholder; el contrato
`SpeechToTextEngine` ya está listo.

**Cómo:** Whisper/Vosk on-device, o `LlmClient` con audio. Un cambio de DI, sin tocar el pipeline.

---

### 2.7 🟢 Sensores ambientales del teléfono

**Qué falta (complementario):** acelerómetro/giroscopio (actividad/quietud, ¿en movimiento?),
luz ambiental (día/noche, interior/exterior), conectividad (WiFi de casa/trabajo como señal de
lugar barata sin GPS), batería/carga (rutina nocturna).

**Por qué:** señales casi gratis que afinan contexto (detección de sueño, de estar en casa) sin el
coste de batería del GPS continuo.

---

## 3. La pieza que habilita varias: ingesta + sync multi-dispositivo

**Qué falta:** hoy todo es local-first puro en el móvil. El **desktop agent (§2.3)** necesita a
dónde enviar eventos, y querrás ver la misma memoria en varios dispositivos.

**Dos caminos (decisión de arquitectura):**
1. **Backend de ingesta opt-in** (el prompt sugiere FastAPI + Postgres + cola): móvil y desktop
   sincronizan; la IA pesada puede vivir en la nube. Más potente, menos privado.
2. **Sync E2EE / P2P cifrado**: el desktop manda al móvil (o a un nodo personal) cifrado de extremo
   a extremo. Mantiene el local-first. Más fiel a los principios actuales de Mnemosyne.

**Recomendación:** empezar con un **endpoint de ingesta local opt-in** (el desktop manda al móvil
por la red local de casa, cifrado) para no romper el local-first, y dejar la nube como opción
explícita más adelante.

---

## 4. Las CONEXIONES: el motor de correlaciones cross-fuente

Esto es lo que de verdad pediste — no fuentes sueltas, sino que **todo se cruce**. La buena noticia:
**el motor ya existe** (`StatisticalInferenceEngine`), solo le faltan las fuentes de arriba para
tener qué cruzar. Hoy solo puede correlacionar pantalla↔sueño-subjetivo. Con los sentidos nuevos,
las conexiones posibles explotan:

**Ejemplos de conexiones que se vuelven posibles (driver → outcome, con lag y evidencia):**

| Driver (fuente) | → Outcome (fuente) | Habilitado por |
|---|---|---|
| HRV / sueño profundo (wearable) | → ánimo / energía del día siguiente | §2.1 |
| Tiempo fuera de casa (GPS) | → ánimo / variación emocional | §2.2 |
| Deep work en PC (desktop) | → calidad de sueño esa noche | §2.3 + §2.1 |
| Ver a Marilyn (GPS + comms) | → ilusión / ánimo (texto) | §2.2 + §2.4 |
| Pantalla nocturna (celular) | → HRV / despertares (wearable) | ✅ + §2.1 |
| Comida X (foto/texto) | → energía al día siguiente | §2.5 |
| Días sin salir (GPS) | → más ocio / más masturbación (reportado) | §2.2 |
| Frecuencia de contacto baja (comms) | → soledad / reflexión (texto) | §2.4 |

**Lo que hay que construir sobre el motor existente:**
- **Métricas derivadas multi-fuente**: el `StatisticalInferenceEngine` consume series diarias por
  `MetricKey`. Cada conector nuevo solo tiene que escribir su `MetricKey` → entra automáticamente al
  escaneo causal. **No hay que tocar el motor**, solo alimentarlo.
- **Conexiones de grafo, no solo de métricas**: hoy correlaciona números. Falta cruzar **entidades**
  (persona × lugar × emoción × actividad) — *"cuando estás en el río, apareces más relajado"*. El
  grafo ya tiene los nodos; falta el análisis de co-ocurrencia ponderada por tiempo/lugar.
- **Auto-detección de qué es driver y qué outcome** según la fuente (fisiológico = suele ser outcome
  del comportamiento; comportamiento/lugar = suele ser driver).

---

## 5. El bucle "vivo" (sin esto, aunque captures todo, sigue siendo pasivo)

Aún capturando todos los sentidos, falta lo que hace que se sienta un **agente**, no un registro:

- **5.1 Chat con la memoria (UI)** — el motor `LlmChatMemorySystem` ya responde fundamentado citando
  evidencia; falta la pantalla. Es la 3ª forma de consulta del Principio E.
- **5.2 Agente de fondo proactivo + notificaciones** — que **decida cuándo hablarte** (criterio de
  interrupción) y empuje conexiones, alertas y preguntas. Hoy todo es pull. Materia prima lista:
  hipótesis SUPPORTED, predicciones, baselines (mediana+MAD), desapariciones de entidades.
- **5.3 Feedback 👍/👎** — para recalibrar insights/predicciones. Las hipótesis ya se mueven en
  log-odds; un pulgar es otra evidencia.
- **5.4 Self-model vivo** — poblar con LLM `identity_profiles`/`beliefs`/`life_themes` (hoy vacías):
  el "yo" que el sistema cree que eres, actualizado cada noche. Es lo que separa "registro" de
  "modelo de una persona".

---

## 6. Roadmap por impacto

**Bloque 1 — Sentidos automáticos críticos (lo que más se nota como "AGI de mi vida"):**
1. **GPS / lugares** (§2.2) — esqueleto espacial, desbloquea muchas métricas del prompt.
2. **Wearable / Health Connect** (§2.1) — cierra el lazo cuerpo↔mente.
3. **Comunicaciones** (§2.4) — completa el grafo social real.

**Bloque 2 — Cerrar el bucle vivo (barato, on-device, alto impacto percibido):**
4. Chat UI (§5.1) · 5. Agente proactivo + notifs (§5.2) · 6. Feedback 👍/👎 (§5.3)

**Bloque 3 — Multimodalidad (reusa `LlmClient`):**
7. Imagen/visión (§2.5) · 8. Transcripción de audio (§2.6) · 9. Sensores ambientales (§2.7)

**Bloque 4 — Plataforma (decisión de arquitectura primero):**
10. Definir ingesta/sync (§3) → habilita **Desktop agent** (§2.3) → deep work y navegador.
11. Self-model vivo (§5.4) · embeddings neuronales reales.

**Bloque 5 — Conexiones:** a medida que entran fuentes (bloques 1–4), activar el cruce multi-fuente
y de grafo (§4) y las métricas derivadas. El motor ya está; cada fuente nueva se cruza sola.

---

## 7. Lo que NO hay que hacer
- **No** rediseñar el modelo de datos: ya es evento-primero, categorías abiertas, grafo desde el día 1.
  Cada fuente nueva solo escribe `Event`/`Metric`/entidades — **no necesita migraciones**.
- **No** romper el local-first: cada sentido (GPS, salud, comms, desktop, nube) entra como **opt-in
  deshabilitado por defecto** con permiso explicado y mismo export/wipe.
- **No** tocar el motor de inferencia para añadir correlaciones: basta con alimentarlo con nuevas
  `MetricKey`; el escaneo causal las recoge solo.
- **No** perder el dato crudo ni el fallback determinista de cada motor LLM.

---

*Generado el 2026-06-11. Base: README.md + estado de memoria del proyecto + verificación en código
(`DeviceUsageWorker`, `StatisticalInferenceEngine`, modelos `References`/`EntryAsset`).*
