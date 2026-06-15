# MNEMOSYNE

**Sistema personal de memoria, observabilidad humana y conocimiento personal — AI-first.**

Mnemosyne no es una app de hábitos, tareas, notas ni productividad. Es un sistema que captura
experiencias humanas en lenguaje libre, las convierte en conocimiento estructurado, las conecta
mediante relaciones semánticas y construye un mapa vivo (grafo de identidad) de la vida de una
persona, diseñado para crecer durante décadas sin rediseños fundamentales.

**AI-first por diseño.** El conocimiento del grafo lo escribe **un LLM frontera leyendo cada
entrada como lo haría un confidente** — no heurísticas. No hay extractores de respaldo: si el
modelo no está disponible, la entrada conserva su texto y *espera*, porque un grafo de memoria
solo es fiable si nada por debajo de calidad de modelo frontera escribe en él. La captura es
local-first y siempre funciona; la *comprensión* es responsabilidad de la IA.

---

## 1. Arquitectura

- **Android nativo · Kotlin · Jetpack Compose · Material Design 3** (cero XML de UI)
- **Clean Architecture + MVVM**: Domain (puro JVM) ← Data ← Presentation
- **Hilt** para inyección de dependencias
- **Room** (29 tablas + FTS4) como persistencia local-first
- **WorkManager** para el pipeline de enriquecimiento y el digest nocturno en segundo plano
- **Coroutines / Flow / StateFlow** de extremo a extremo
- **DataStore (Preferences)** para ajustes, con cifrado Keystore disponible vía `CryptoManager`

### Principios

1. **La Timeline es la fuente de verdad.** Todo lo derivado (resúmenes, entidades, eventos,
   relaciones, métricas, insights) es reconstruible desde las `life_entries`.
2. **Nunca se pierde el dato original.** Audio, texto crudo y transcripción se conservan; el
   borrado de una entrada es *soft delete*; solo "Eliminar todos mis datos" destruye físicamente.
3. **Categorías abiertas.** Tipos de entidad, evento, relación y métrica son strings envueltos en
   value classes (`EntityType`, `EventType`, `RelationType`, `MetricKey`): añadir tipos nuevos
   jamás requiere migración.
4. **Todo es un grafo.** Cada entidad/relación es convertible a Node/Edge de Neo4j desde el día 1.
5. **Privacidad por diseño.** Local-first por defecto: toda llamada de red (sync Neo4j, IA en
   la nube) es **opt-in**, deshabilitada por defecto y con credenciales/API keys cifradas vía
   `CryptoManager`. Backup deshabilitado, bloqueo biométrico, exportación y destrucción total
   bajo control del usuario.
6. **Calidad de modelo frontera o nada.** El grafo lo escribe únicamente el LLM; no hay
   extracción heurística que lo contamine. Ante un fallo del proveedor la entrada se reintenta
   (el grafo no se degrada); con la IA desactivada la captura sobrevive con texto + embedding y
   un resumen plano, pero no se deriva conocimiento.

## 2. Diagrama de módulos

```
                                  ┌───────────┐
                                  │    app    │  (NavHost, DI raíz, gate biométrico)
                                  └─────┬─────┘
        ┌───────────┬───────────┬───────┼────────┬───────────┬──────────┐
        ▼           ▼           ▼       ▼        ▼           ▼          ▼
  feature:capture timeline   entry  dashboard  graph     insights  search/settings/auth
        │           │           │       │        │           │          │
        └───────────┴───────────┴───┬───┴────────┴───────────┴──────────┘
                                    ▼
                              ┌──────────┐     ┌──────────────────┐
                              │ core:ui  │────▶│ core:designsystem │
                              └────┬─────┘     └──────────────────┘
                                   ▼
   ┌──────────┐   ┌────────────────────────┐   ┌───────────────┐
   │navigation│   │      core:domain        │◀──│     sync       │ (WorkManager, Neo4j)
   └──────────┘   │ modelos · contratos IA  │   └───────────────┘
                  │ repositorios · use cases│
                  └───────────┬────────────┘
                              ▲ implementa
                  ┌───────────┴────────────┐
                  │       core:data          │──▶ core:database (Room) · core:common
                  │ repos · mappers · LLM·STT │──▶ core:security (Keystore, biometría)
                  └─────────────────────────┘
```

Módulos: `app`, `core:common`, `core:domain`, `core:database`, `core:data`, `core:security`,
`core:designsystem`, `core:ui`, `navigation`, `sync`, `feature:capture`, `feature:timeline`,
`feature:entry`, `feature:dashboard`, `feature:graph`, `feature:insights`, `feature:search`,
`feature:settings`, `feature:auth`.

## 3. Estructura de carpetas (resumen)

```
core/domain/src/main/kotlin/com/mnemosyne/core/domain/
  model/        LifeEntry, KnowledgeEntity, EntityAlias, Relationship, Event, Insight, Metric,
                CheckIn, DailySummary, Graph*, Tag, Attachment, EmbeddingReference, IdentityProfile,
                Belief, LifeTheme, Pattern, Hypothesis, Observation, MemoryCluster, Concept,
                References (Person/Location/Activity/Mood/Goal/Dream), TimelineEntry, ...
  ai/           SpeechToTextEngine, TextEmbedder, ComprehensionEngine (+ EntityContext,
                Extracted*), GraphConsolidator, SelfModelGenerator, MemoryClusterer,
                PatternDetector, InsightGenerator, GraphGenerator, ChatMemorySystem,
                EnrichmentPipeline, RelationOntology (esquema tipado del grafo),
                LlmClient + LlmRequest(reasoning) + LlmSettings(Repository) (IA frontera opt-in)
  telemetry/    DeviceUsageSettings(Repository), DeviceUsageScheduler (uso del dispositivo)
  repository/   15 interfaces (LifeEntry, Entity, Relationship, Event, Insight, Metrics,
                CheckIn, Summary, Graph, Search, Privacy, Identity, Cluster, User, Embedding)
  usecase/      22 casos de uso (CreateLifeEntry, CreateAudioEntry, CreateTextEntry,
                CreateCheckIn, Update/Delete, Get/ObserveTimeline, SearchEntries,
                GetDailySummary, Get/ObserveMetrics, Get/ObserveInsights,
                ObserveMemoryClusters, GetGraph, ExportData, DeleteAccountData,
                GetLifeEntryDetails, RunNightlyDigest, ResolveEntityAliases, SyncGraph)
  media/ sync/  AudioRecorder, EnrichmentScheduler, MaintenanceScheduler, GraphSyncPlanner,
                GraphSyncClient, GraphSyncSettingsRepository

core/database/  entidades Room + DAOs + Converters + MnemosyneDatabase + DatabaseModule
core/data/      mappers, 15 repositorios Default*, capa semántica local (HashedProjectionTextEmbedder,
                EmbeddingMemoryClusterer, FileVectorStore), motores LLM (LlmComprehensionEngine,
                LlmInsightGenerator, LlmChatMemorySystem, LlmSelfModelGenerator,
                LlmGraphConsolidator), LlmPrompts (prompts compartidos + versión + temperaturas),
                llm/ (GeminiLlmClient, DeepSeekLlmClient, LlmGateway con semáforo de concurrencia,
                LlmHttp con retry tipado, DataStoreLlmSettingsRepository), stt/ (WhisperSpeechToTextEngine),
                DefaultEnrichmentPipeline, MediaRecorderAudioRecorder, export JSON, módulos Hilt
core/security/  CryptoManager (Keystore AES/GCM), SecuritySettingsRepository,
                BiometricAvailability, UsageAccessChecker (PACKAGE_USAGE_STATS)
sync/           EntryEnrichmentWorker + NightlyDigestWorker + DeviceUsageWorker (@HiltWorker),
                WorkManagerEnrichmentScheduler, WorkManagerMaintenanceScheduler,
                telemetry/ (WorkManagerDeviceUsageScheduler, DataStoreDeviceUsageSettingsRepository),
                neo4j/ (GraphProjectionMapper, CypherSerializer, DefaultGraphSyncPlanner,
                Neo4jHttpGraphSyncClient, DataStoreGraphSyncSettingsRepository)
feature:<x>/    <X>ViewModel + <X>Screen (Compose puro, callbacks de navegación)
app/            MnemosyneApplication, MainActivity (FragmentActivity), MnemosyneApp (NavHost)
```

## 4. Convenciones de nombres

| Capa | Convención | Ejemplo |
|---|---|---|
| Entidad Room | `XxxEntity`, tabla snake_case | `LifeEntryEntity` → `life_entries` |
| DAO | `XxxDao` | `LifeEntryDao` |
| Repositorio dominio | interfaz `XxxRepository` | `LifeEntryRepository` |
| Implementación | `DefaultXxxRepository` | `DefaultLifeEntryRepository` |
| Caso de uso | `VerbNounUseCase`, `operator fun invoke` | `CreateLifeEntryUseCase` |
| Contrato IA | sustantivo de capacidad | `ComprehensionEngine` |
| Impl IA (LLM) | prefijo `Llm*` | `LlmComprehensionEngine`, `LlmInsightGenerator` |
| UI state | `XxxUiState` (sealed/data) | `TimelineUiState` |
| Rutas | `MnemosyneDestination` (módulo `navigation`) | `entry/{entryId}` |

## 5. Esquema Room (v2)

Tablas: `users`, `life_entries` (+ `life_entries_fts` FTS4), `entry_assets`, `transcripts`,
`attachments`, `check_ins`, `knowledge_entities`, `entity_aliases`, `relationships`, `events`,
`entry_entity_cross_ref`, `tags`, `entry_tag_cross_ref`, `insights`, `insight_entry_cross_ref`,
`patterns`, `hypotheses`, `observations`, `metrics`, `daily_summaries`, `graph_nodes`,
`graph_edges`, `embedding_references`, `identity_profiles`, `beliefs`, `life_themes`,
`memory_clusters`, `concepts`.

Decisiones clave:

- **`knowledge_entities`** dedup por `canonicalKey` único (`tipo:nombre normalizado`);
  `mentionCount/firstSeenAt/lastSeenAt` se acumulan en cada mención.
- **`relationships`** únicas por `(source, target, type)`; cada observación refuerza
  `strength` y `observationCount` (grafo temporal agregado).
- **Property bags JSON** (`Map<String,String>`) en entidades, relaciones, eventos y métricas:
  extensión sin migraciones y export directo a propiedades Neo4j.
- **FTS4** sobre `rawText` + `summary` con sincronización automática por triggers de Room;
  transcripciones buscadas por LIKE y unidas en el repositorio.
- Cross-refs explícitas para procedencia: entrada↔entidad, entrada↔tag, insight↔entrada.
- **`entity_aliases`** (v2, `MIGRATION_1_2`): nombres alternativos de una `knowledge_entity`
  (`aliasKey` único); `EntityRepository.mergeEntities` fusiona duplicados moviendo relaciones,
  cross-refs y contadores al destino y deja un alias en su lugar.

## 6. Pipeline de enriquecimiento (IA holística)

`CreateLifeEntryUseCase` persiste y encola `EntryEnrichmentWorker` (WorkManager + Hilt). Un
**único `ComprehensionEngine`** lee la entrada completa como un confidente y devuelve todo lo
que se persiste, desde un solo entendimiento de la narrativa — en lugar de cuatro extractores
ciegos que nunca se ponían de acuerdo sobre la historia:

```
audio → WhisperSpeechToTextEngine (Groq/OpenAI, opt-in)
        · prompt sesgado con los nombres propios del grafo → "Madeline"/"Yumbo" bien transcritos
texto → ComprehensionEngine.comprehend(texto, contexto-del-grafo, thorough)
        Pasada 1 · razonamiento en prosa  → modelo de razonamiento (deepseek-reasoner)
                   coreferencia, causalidad, separar lo VIVIDO de lo IMAGINADO
        Pasada 2 · estructuración a JSON  → modelo rápido (deepseek-chat, json_object)
                   summary + entities + emotions + events + relationships
        Pasada 3 · auto-crítica (solo en reconstrucción) → depura aristas alucinadas,
                   reconecta entidades huérfanas, da causa a cada emoción
      → poda de incidentales por salience · emociones siempre ancladas a "Yo"
      → métricas derivadas (sleep_hours, mood_valence, *_minutes)
      → resumen + estado ENRICHED
      → TextEmbedder → embedding_references + vector en fichero (espacio semántico local)
      → InsightGenerator (2 pasadas: análisis razonado → insights estructurados)
```

Si la IA está desactivada, la captura sobrevive con texto + embedding + resumen plano (sin
grafo). Si el proveedor falla, la entrada se reintenta. **Nunca escribe nada por debajo de
calidad de modelo frontera en el grafo.**

### Routing por pasada (clave del "alto razonamiento")

Cada proveedor expone dos *tiers* (`LlmProvider.defaultModel` / `reasoningModel`) y
`LlmRequest.reasoning` enruta cada llamada al correcto:

- **Pasadas de prosa** (comprensión y análisis de insights) → `deepseek-reasoner`: razona en
  profundidad antes de responder. El reasoner **ignora la temperatura** y **no soporta
  `response_format`**, por eso nunca recibe `json_object`.
- **Pasadas de estructuración** (JSON) → `deepseek-chat`: el único tier que respeta
  `json_object` de forma fiable.

Temperaturas alineadas con la **guía oficial de DeepSeek** (extracción ≈ 1.0, conversación ≈ 1.3,
consolidación más conservadora) en `LlmPrompts.Temperature`, no valores cercanos a cero que hacen
repetir al modelo. La calidad la garantizan la verificación de evidencia y la ontología, no una
temperatura baja.

### Grafo de calidad: ontología, evidencia y enlazado semántico

- **Esquema tipado** (`RelationOntology`): cada relación tiene firmas origen→destino
  (`felt: person→emotion`, `participated_in: person→activity`, `located_at: *→location`, …). Se
  inyecta en el prompt y **el parser descarta toda arista que las viole** — mata una clase entera
  de alucinaciones sin depender solo de la confianza.
- **Procedencia con evidencia**: cada arista lleva la **cita textual** que la justifica, verificada
  contra el texto original antes de aceptarse y **persistida en `properties.evidence`**, para que
  el chat pueda explicar *por qué* existe una conexión.
- **Enlazado de entidades por embeddings**: el contexto del grafo que viaja con la comprensión se
  selecciona por **similitud coseno** del texto con los nodos existentes (no por menciones brutas),
  unido a los más mencionados y a "Yo", **con sus alias** — así el modelo reutiliza el nodo correcto
  aunque la entrada use otra forma de decirlo, y no acuña duplicados.
- **Auto-crítica (extract → critique → repair)**: en la reconstrucción completa, una tercera
  pasada audita el grafo extraído contra el texto y lo repara. Off del camino caliente de captura.

### Operación profesional

- **Concurrencia y rate-limit**: `LlmGateway` aplica un **semáforo global** de llamadas; cada
  cliente reintenta con **backoff tipado por status** (`LlmHttpException`: 429/5xx y red sí, 4xx
  no). Una reconstrucción del grafo (1 llamada/entrada) no tumba la API.
- **Caché y coste**: prefijo estable (system prompt primero) para el caché automático de DeepSeek,
  y registro de tokens/aciertos de caché por llamada (`usage`). El digest nocturno se programa en
  la **ventana off-peak de DeepSeek** (23:30 UTC).
- **Prompts versionados**: `LlmPrompts.VERSION` y reglas compartidas (`NO_CENSURA`) centralizadas.

### Proveedores y configuración

- **`LlmClient`** (`core/domain/ai`): contrato prompt → texto/JSON, análogo a `GraphSyncClient`
  (los ajustes viajan con la llamada, el cliente no guarda credenciales). **`GeminiLlmClient`**
  (`generateContent`, `safetySettings: BLOCK_NONE` para no censurar el diario, `thinkingConfig`
  para no malgastar el presupuesto de tokens en las pasadas JSON) y **`DeepSeekLlmClient`**
  (`chat/completions` OpenAI-compatible) registrados como multibinding `@IntoSet`; **`LlmGateway`**
  resuelve el proveedor y aplica el opt-in.
- **`LlmSettingsRepository`** (`DataStoreLlmSettingsRepository`): proveedor, modelo y API key
  **cifrada con `CryptoManager`**. **Opt-in y deshabilitado por defecto**; configurable desde
  Ajustes (toggle, chips Gemini/DeepSeek, modelo, key, probar conexión).
- **Motores**: `LlmComprehensionEngine`, `LlmInsightGenerator` (insights `source=AI`, ids estables),
  `LlmChatMemorySystem` (chat fundamentado en la memoria **+ el self-model**, citando
  `supportingEntryIds`), `LlmSelfModelGenerator` y `LlmGraphConsolidator` (bibliotecario nocturno
  que fusiona duplicados y cuelga huérfanos de categorías).

### Capa semántica local (Fase 2)

- **`TextEmbedder`** (`HashedProjectionTextEmbedder`): embedding determinista 100 % local
  (hashing de unigramas, bigramas y trigramas de caracteres con stemming ligero en español,
  256 dims, L2-normalizado). Sin red ni assets; un encoder neuronal on-device lo sustituye por DI.
- **Vectores fuera de la base relacional**: `FileVectorStore` guarda cada vector como fichero
  binario privado; `embedding_references` (tabla existente, sin migración) apunta a él.
- **Búsqueda híbrida** (`DefaultSearchRepository`): coincidencias FTS primero, vecinos por
  similitud coseno después.
- **Clustering de memorias** (`EmbeddingMemoryClusterer`): clustering greedy por centroides
  sobre los embeddings, con etiquetas por palabras salientes; persiste en `memory_clusters`.
- **Job nocturno** (`NightlyDigestWorker`, 23:30 UTC / ventana off-peak DeepSeek):
  `RunNightlyDigestUseCase` resuelve alias de entidades, **consolida el grafo con el LLM**
  (fusiones + categorías), regenera resúmenes diarios (`daily_summaries`), re-clusteriza,
  refresca patrones e insights, regenera el **self-model** y hace backfill de embeddings.
  Derivado e idempotente.
- **Dictado por voz on-device**: `SpeechRecognizer` con `EXTRA_PREFER_OFFLINE` en la pantalla
  de captura; la voz se convierte en texto sin salir del dispositivo.

### Alias de entidades y exploración del grafo (Fase 3)

- **`ResolveEntityAliasesUseCase`** (parte del job nocturno): detecta personas que probablemente
  son la misma ("Mari"/"Marilyn", "José"/"Jose", "Juanito"/"Juan") con `AliasNameHeuristics`
  (igualdad sin acentos, prefijo significativo, diminutivos en español, distancia de Levenshtein
  ≤ 1 para nombres largos) y fusiona la menos mencionada en la canónica vía
  `EntityRepository.mergeEntities`: relaciones, cross-refs y contadores se mueven al destino y
  el nombre absorbido queda como `EntityAlias` (`source = HEURISTIC`). Conservador a propósito
  e idempotente (lo fusionado deja de existir como entidad). `addAlias`/`removeAlias`/`getAliases`
  ya están listos en el repositorio para una futura gestión manual desde la UI.
- **Exploración por capas y vistas temporales** (`feature:graph`): `GraphViewModel` mantiene un
  *breadcrumb* ("Yo → Marilyn → alegría") que recentra `GetGraphUseCase.observe(centerEntityId,
  sinceMillis)` en el nodo tocado, filtros de tipo de entidad por chips, y un selector temporal
  (`GraphTimeWindow`: Todo / Año / Mes / Semana) que acota el grafo a lo que la vida tocó en ese
  periodo.

## 7. Estrategia Neo4j

- `GraphNode`/`GraphEdge` del dominio y las tablas `graph_nodes`/`graph_edges` son la proyección
  cacheada del grafo.
- `sync/neo4j`: `GraphProjectionMapper` (User→`:User`, entidad→`:Entity:Person…`,
  entrada→`:LifeEntry`, relación→tipo en mayúsculas) + `CypherSerializer` (MERGE idempotente)
  + `DefaultGraphSyncPlanner` (implementa `GraphSyncPlanner` del dominio; exporta `.cypher`).
- **Sync opt-in (Fase 3, implementado)**: `SyncGraphUseCase` empuja el `GraphSyncPlan` al Neo4j
  del usuario vía `Neo4jHttpGraphSyncClient` (API transaccional HTTP `/db/{db}/tx/commit`,
  válida para Neo4j 4/5 y Aura; sentencias MERGE en lotes de 200, autenticación Basic). Por
  defecto es **incremental** (`since = lastSyncedAt`: solo entidades vistas, relaciones
  observadas o entradas actualizadas tras esa marca; los extremos de cada relación viajan
  igual aunque no hayan cambiado); `full = true` reconstruye todo el grafo.
- `GraphSyncSettingsRepository` (`DataStoreGraphSyncSettingsRepository`) guarda URI, base de
  datos, usuario y `lastSyncedAt` en DataStore; la contraseña se cifra con `CryptoManager`
  (AES/GCM Keystore) y nunca toca disco en claro. Todo deshabilitado por defecto y configurable
  desde Ajustes (activar, guardar conexión, sincronizar incremental/completo, exportar `.cypher`).
- Camino futuro: cliente Bolt binario (la API HTTP cubre el mismo caso de uso hoy) y
  proyecciones temporales (Temporal Graph) en el propio Neo4j usando los timestamps ya
  presentes en cada nodo/arista.

## 8. Seguridad y privacidad

- **Local-first**: sin red por defecto (`allowBackup=false`); las únicas salidas posibles son
  los dos opt-in explícitos (sync Neo4j e IA en la nube), ambos deshabilitados de fábrica y
  con credenciales/API keys cifradas en Keystore.
- **CryptoManager**: AES-256/GCM con clave maestra en Android Keystore (no extraíble).
- **Bloqueo biométrico** (BiometricPrompt, BIOMETRIC_WEAK o credencial del dispositivo) con
  gate a nivel de aplicación.
- **Exportación** completa a JSON (descubrimiento automático de tablas vía `sqlite_master`).
- **Borrado total**: `clearAllTables()` + destrucción de audio y exports.
- Preparado para E2EE futuro: cifrado de campos sensibles con `CryptoManager` y SQLCipher como
  evolución de la base (ver riesgos/roadmap).

## 9. Compilar y ejecutar

```bash
./gradlew :app:assembleDebug      # APK debug
./gradlew :app:installDebug       # instalar en dispositivo
```

Requisitos: JDK 17, Android SDK 36 (la app corre en Android 8.0+, minSdk 26).

## 10. Riesgos técnicos

| Riesgo | Mitigación |
|---|---|
| Dependencia total del LLM (sin heurística de respaldo): coste, latencia y "calidad de grafo o nada" | Decisión de diseño AI-first; la captura sobrevive sin IA (texto + embedding + resumen), la entrada se reintenta ante fallo del proveedor, y nada por debajo de calidad frontera escribe en el grafo |
| Base de datos sin cifrar at-rest (Room estándar) | Datos en almacenamiento privado de app; plan: SQLCipher o cifrado por campo con `CryptoManager` |
| Crecimiento de años de datos (timeline sin paginar) | Esquema indexado listo para `PagingSource` de Room (cambio acotado al repositorio) |
| `observeDashboard` recalcula ventanas con `now` capturado al suscribirse | Aceptable v1; mover a ticker diario o invalidación por reloj |
| Dedup de entidades ("Marilyn" ≠ "Mari", o variantes morfológicas) | Triple defensa: enlazado por embeddings + alias en el contexto de comprensión, `ResolveEntityAliasesUseCase` (heurístico) y `LlmGraphConsolidator` (fusiones LLM) en el job nocturno; fusión vía `mergeEntities` mueve relaciones/cross-refs/contadores |
| Export JSON en memoria (no streaming) | Suficiente para volúmenes v1; migrar a JsonWriter en streaming |
| Embedding por hashing no captura sinonimia profunda | Espacio etiquetado por `modelId`; un encoder on-device convive o sustituye por DI y re-indexa vía backfill nocturno |
| Sync Neo4j por HTTP: credenciales viajan a la URI que configure el usuario | Opt-in y deshabilitado por defecto; Basic Auth solo si hay usuario; recomendar Aura/HTTPS o red local de confianza |
| IA frontera vía API (Gemini/DeepSeek): coste, latencia, disponibilidad, y el texto sale del dispositivo | Opt-in deshabilitado por defecto; sin fallback (la entrada se reintenta y el grafo no se degrada); semáforo de concurrencia + backoff por status; caché y ventana off-peak para coste; API key cifrada con `CryptoManager` |
| Gemini bloquea por defecto el contenido íntimo que el diario debe analizar | `safetySettings: BLOCK_NONE` en las cuatro categorías; el usuario ya hizo opt-in con su propia key |
| Telemetría de uso del dispositivo (apps, pantalla, desbloqueos) es dato sensible y requiere permiso especial (`PACKAGE_USAGE_STATS`) | Implementado como opt-in desde Ajustes con explicación y deep-link al permiso del sistema; mismo ciclo de export/wipe que el resto de las tablas; el worker no captura nada sin toggle + permiso |
| El LLM puede devolver JSON malformado o entidades/aristas inventadas | Parser tolerante a truncación, ontología tipada que descarta aristas imposibles, verificación de que la `evidence` aparece en el texto, poda por salience, auto-crítica en reconstrucción, `confidence` acotada [0,1] y validación de personas/pronombres |

## 11. Roadmap

**Fase 1 (este repo)** — captura audio/texto/check-in, timeline rica, detalle, dashboard,
grafo navegable, insights por reglas, búsqueda FTS, export/wipe, biometría.

**Fase 2 — IA real** ✅ (implementada en local-first): embeddings locales +
`embedding_references` activas, búsqueda semántica híbrida, clustering de memorias, resúmenes
diarios automáticos (job nocturno con `DailySummary`) y dictado por voz on-device.
Pendiente de esta fase: transcripción de ficheros de audio (Whisper/Vosk on-device requiere
empaquetar modelos; el contrato `SpeechToTextEngine` ya está listo) y NER neuronal multilingüe.

**Fase 3 — Grafo** ✅: alias de entidades por heurística en el job nocturno (`entity_aliases`,
`mergeEntities`), exploración por capas con breadcrumbs y filtros por tipo, vistas temporales
del grafo (Todo/Año/Mes/Semana), y sync opt-in con Neo4j vía API HTTP transaccional
(`SyncGraphUseCase` incremental/completo, conexión cifrada gestionada desde Ajustes,
exportación `.cypher`).
Pendiente de esta fase: gestión manual de alias desde la UI (`addAlias`/`removeAlias` ya
expuestos en el repositorio) y, si hace falta, cliente Bolt binario además del HTTP actual.

**Fase 4 — IA frontera + telemetría de uso** ✅ (núcleo implementado):

1. **IA real con modelos frontera vía API (Gemini / DeepSeek, intercambiables)** ✅:
   - `LlmClient` (prompt → JSON estructurado) en `core/domain/ai`, análogo a `GraphSyncClient`,
     con `GeminiLlmClient` / `DeepSeekLlmClient` intercambiables por DI (`@IntoSet` en
     `AiModule` + `LlmGateway` que resuelve el proveedor configurado).
   - `LlmSettingsRepository` (`DataStoreLlmSettingsRepository`, DataStore + `CryptoManager`):
     proveedor, modelo y API key cifrada, **opt-in y deshabilitado por defecto**, gestionado
     desde Ajustes (incluye "Probar conexión" vía `TestLlmConnectionUseCase`).
   - **Comprensión holística AI-first** (sin fallback heurístico): un único `ComprehensionEngine`
     de dos pasadas (razonamiento en prosa → estructuración JSON) con routing por tier de modelo,
     ontología tipada, evidencia verificada, enlazado por embeddings y auto-crítica en
     reconstrucción. Insights, chat (fundamentado + self-model), self-model y consolidación del
     grafo también vía LLM.

2. **Captura de uso del dispositivo** ✅ (apps, tiempo de pantalla, desbloqueos):
   - `DeviceUsageWorker` (WorkManager periódico cada 6 h + colección inmediata al activar):
     `UsageStatsManager`/`UsageEvents` por día completo con marca de agua
     (`lastCollectedEpochDay`) → idempotente; desbloqueos vía `KEYGUARD_HIDDEN` (API 28+).
   - Claves abiertas sin migración: `MetricKey.SCREEN_TIME_MINUTES`, `PHONE_UNLOCKS`,
     `APP_USAGE_MINUTES` y `EventType.APP_USAGE_SESSION`
     (`properties = {packageName, appName, durationMinutes}`).
   - **Opt-in desde Ajustes** (toggle off por defecto + deep-link a `PACKAGE_USAGE_STATS` con
     `UsageAccessChecker`); mismo export/wipe que el resto de los datos.
   - Integración: `RunNightlyDigestUseCase` suma el tiempo de pantalla a `daily_summaries`;
     `SimplePatternDetector` cruza pantalla↔sueño ("Más pantalla, menos sueño") y detecta uso
     intensivo; el dashboard muestra pantalla y desbloqueos de los últimos 7 días.

3. **Dictado de voz arreglado** ✅ (`DictationController`): `Locale.getDefault()` en vez de
   `es-ES` fijo, reintento automático sin `EXTRA_PREFER_OFFLINE` cuando falta el paquete de voz
   offline (`ERROR_LANGUAGE_*`), y mensaje accionable que indica dónde instalar el paquete.

4. **Transcripción de audio** ✅: `WhisperSpeechToTextEngine` (Groq/OpenAI, opt-in con su propia
   key), con el `prompt` sesgado por los nombres propios del grafo para acertar la ortografía.

**Fase 5 — IA holística + alta calidad de grafo** ✅ (núcleo implementado):
`LlmComprehensionEngine` de dos pasadas con **routing por tier** (`deepseek-reasoner` para razonar,
`deepseek-chat` para JSON), **ontología tipada** (`RelationOntology`) validada en el parser,
**procedencia con evidencia** persistida en las aristas, **enlazado de entidades por embeddings +
alias**, **auto-crítica** en la reconstrucción, **self-model por LLM** (`LlmSelfModelGenerator`),
chat fundamentado **con conciencia de identidad**, y operación profesional (semáforo de
concurrencia, retry tipado por status, caché + ventana off-peak, prompts versionados, safety
settings de Gemini).

**Siguiente**: pantalla de chat conversacional (el motor ya responde fundamentado; falta la UI),
hipótesis con seguimiento de evidencia, gestión manual de alias desde la UI, NER/encoder neuronal
on-device, cliente Bolt opcional para Neo4j, E2EE y sync multi-dispositivo.
