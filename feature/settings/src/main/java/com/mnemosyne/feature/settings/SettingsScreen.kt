package com.mnemosyne.feature.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mnemosyne.core.designsystem.component.ConfirmDialog
import com.mnemosyne.core.designsystem.component.MnemosyneCard
import com.mnemosyne.core.designsystem.component.SectionHeader
import com.mnemosyne.core.domain.ai.LlmProvider
import com.mnemosyne.core.domain.ai.SttProvider
import com.mnemosyne.core.domain.ai.SttSettings
import com.mnemosyne.core.domain.ai.LlmSettings
import com.mnemosyne.core.domain.sync.GraphSyncSettings
import com.mnemosyne.core.domain.telemetry.DeviceUsageCollectionStatus
import com.mnemosyne.core.security.BiometricStatus
import java.text.DateFormat
import java.util.Date

private const val NOTIFICATION_PERMISSION_REQUEST = 0x4201

/** Privacy-first settings: biometric lock, full export, full wipe. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showWipeDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    // Coming back from system settings re-checks the usage-access grant.
    LifecycleResumeEffect(Unit) {
        viewModel.refreshUsageAccess()
        onPauseOrDispose { }
    }

    LaunchedEffect(uiState.message) {
        uiState.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ajustes") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionHeader("Seguridad")
            MnemosyneCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Bloqueo biométrico", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = when (uiState.biometricStatus) {
                                BiometricStatus.AVAILABLE ->
                                    "Pide tu huella o rostro al abrir Mnemosyne."
                                BiometricStatus.NOT_ENROLLED ->
                                    "Configura una huella o rostro en los ajustes del sistema."
                                BiometricStatus.UNAVAILABLE ->
                                    "Este dispositivo no soporta autenticación biométrica."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = uiState.biometricLockEnabled,
                        onCheckedChange = viewModel::setBiometricLock,
                        enabled = uiState.biometricStatus == BiometricStatus.AVAILABLE,
                    )
                }
            }

            SectionHeader("Tus datos")
            MnemosyneCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Mnemosyne es local-first: todos tus datos viven únicamente en este " +
                            "dispositivo. Puedes exportarlos o destruirlos cuando quieras.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = viewModel::export,
                        enabled = !uiState.isWorking,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Exportar todos mis datos (JSON)")
                    }
                    OutlinedButton(
                        onClick = { showWipeDialog = true },
                        enabled = !uiState.isWorking,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Eliminar todos mis datos", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            SectionHeader("IA en la nube")
            LlmCard(
                settings = uiState.llm,
                isWorking = uiState.isWorking,
                onToggle = viewModel::setLlmEnabled,
                onSave = viewModel::saveLlmConfiguration,
                onTest = viewModel::testLlm,
                onRebuildGraph = viewModel::rebuildKnowledgeGraph,
            )

            SectionHeader("Transcripción de voz")
            SttCard(
                settings = uiState.stt,
                isWorking = uiState.isWorking,
                onToggle = viewModel::setSttEnabled,
                onSave = viewModel::saveSttConfiguration,
            )

            SectionHeader("Uso del dispositivo")
            DeviceUsageCard(
                enabled = uiState.deviceUsage.enabled,
                hasUsageAccess = uiState.hasUsageAccess,
                status = uiState.deviceUsageStatus,
                lastCollectedAtMillis = uiState.deviceUsage.lastCollectedAtMillis,
                onToggle = viewModel::setDeviceUsageEnabled,
                onOpenSystemSettings = {
                    context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                },
                onCollectNow = viewModel::collectUsageNow,
            )

            SectionHeader("Agente proactivo")
            ProactiveAgentCard(
                enabled = uiState.proactiveAgent.enabled,
                onToggle = { enabled ->
                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val activity = context as? android.app.Activity
                        if (activity != null &&
                            activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            activity.requestPermissions(
                                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                                NOTIFICATION_PERMISSION_REQUEST,
                            )
                        }
                    }
                    viewModel.setProactiveAgentEnabled(enabled)
                },
            )

            SectionHeader("Grafo Neo4j")
            GraphSyncCard(
                settings = uiState.graphSync,
                isWorking = uiState.isWorking,
                onToggle = viewModel::setGraphSyncEnabled,
                onSaveConnection = viewModel::saveGraphSyncConnection,
                onSyncNow = viewModel::syncGraphNow,
                onExportCypher = viewModel::exportCypher,
            )

            SectionHeader("Acerca de")
            Text(
                text = "Mnemosyne v1 — sistema personal de memoria y conocimiento.\n" +
                    "Privacidad por diseño · Local-first · Preparada para Neo4j e IA.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showWipeDialog) {
        ConfirmDialog(
            title = "Eliminar todos los datos",
            message = "Se destruirán de forma irreversible todas tus experiencias, audios, " +
                "entidades, métricas e insights de este dispositivo. Esta acción no se puede deshacer.",
            confirmLabel = "Eliminar todo",
            onConfirm = {
                showWipeDialog = false
                viewModel.wipeAllData()
            },
            onDismiss = { showWipeDialog = false },
        )
    }
}

/**
 * Opt-in frontier AI over the user's own API key (Gemini or DeepSeek). Off by
 * default: while disabled every engine stays on the local heuristics and no
 * text ever leaves the device.
 */
@Composable
private fun LlmCard(
    settings: LlmSettings,
    isWorking: Boolean,
    onToggle: (Boolean) -> Unit,
    onSave: (provider: LlmProvider, model: String, apiKey: String) -> Unit,
    onTest: () -> Unit,
    onRebuildGraph: () -> Unit,
) {
    var provider by remember(settings.provider) { mutableStateOf(settings.provider) }
    var model by remember(settings.model) { mutableStateOf(settings.model) }
    var apiKey by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }

    MnemosyneCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("IA con modelos frontera", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "El modelo frontera es quien comprende tus experiencias: construye " +
                            "el grafo, los insights y el chat con tu memoria usando tu propia " +
                            "API key. Sin él, las entradas se guardan pero no se analizan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = settings.enabled, onCheckedChange = onToggle)
            }

            if (settings.enabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LlmProvider.entries.forEach { candidate ->
                        FilterChip(
                            selected = provider == candidate,
                            onClick = { provider = candidate },
                            label = {
                                Text(
                                    when (candidate) {
                                        LlmProvider.GEMINI -> "Gemini"
                                        LlmProvider.DEEPSEEK -> "DeepSeek"
                                    },
                                )
                            },
                        )
                    }
                }
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Modelo (vacío = ${provider.defaultModel})") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = { onSave(provider, model, apiKey) },
                    enabled = !isWorking,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Guardar configuración")
                }
                Button(
                    onClick = onTest,
                    enabled = !isWorking && settings.apiKey.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Probar conexión")
                }
                OutlinedButton(
                    onClick = onRebuildGraph,
                    enabled = !isWorking && settings.isUsable,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Reconstruir grafo con IA")
                }
                Text(
                    text = "Reconstruir vuelve a analizar todas tus experiencias con el modelo " +
                        "actual: corrige entidades y conexiones mal extraídas en el pasado.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "La API key se guarda cifrada (Keystore) y el texto de tus experiencias " +
                        "solo se envía al proveedor elegido mientras esta opción esté activa.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Opt-in cloud transcription (Whisper). With a key configured, every voice
 * note — including the old backlog — gets transcribed and enters the
 * knowledge graph like any written experience.
 */
@Composable
private fun SttCard(
    settings: SttSettings,
    isWorking: Boolean,
    onToggle: (Boolean) -> Unit,
    onSave: (provider: SttProvider, model: String, apiKey: String) -> Unit,
) {
    var provider by remember(settings.provider) { mutableStateOf(settings.provider) }
    var model by remember(settings.model) { mutableStateOf(settings.model) }
    var apiKey by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }

    MnemosyneCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Transcribir notas de voz", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Convierte tus audios en texto con Whisper usando tu propia API key, " +
                            "para que también generen entidades, emociones y conexiones. Al " +
                            "activarlo se transcriben además las notas de voz pendientes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = settings.enabled, onCheckedChange = onToggle)
            }

            if (settings.enabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SttProvider.entries.forEach { candidate ->
                        FilterChip(
                            selected = provider == candidate,
                            onClick = { provider = candidate },
                            label = {
                                Text(
                                    when (candidate) {
                                        SttProvider.GROQ -> "Groq"
                                        SttProvider.OPENAI -> "OpenAI"
                                    },
                                )
                            },
                        )
                    }
                }
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Modelo (vacío = ${provider.defaultModel})") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = { onSave(provider, model, apiKey) },
                    enabled = !isWorking,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Guardar configuración")
                }
                Text(
                    text = "La API key se guarda cifrada (Keystore) y el audio solo se envía al " +
                        "proveedor elegido mientras esta opción esté activa.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Opt-in passive telemetry: screen time, unlocks and per-app sessions join
 * the same pipeline (and the same export/wipe) as manual entries.
 */
@Composable
private fun DeviceUsageCard(
    enabled: Boolean,
    hasUsageAccess: Boolean,
    status: DeviceUsageCollectionStatus,
    lastCollectedAtMillis: Long?,
    onToggle: (Boolean) -> Unit,
    onOpenSystemSettings: () -> Unit,
    onCollectNow: () -> Unit,
) {
    MnemosyneCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Capturar uso del dispositivo", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Registra tiempo de pantalla, desbloqueos y apps más usadas como " +
                            "métricas diarias para cruzarlas con tu sueño y tu ánimo. " +
                            "Los datos nunca salen del dispositivo.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enabled, onCheckedChange = onToggle)
            }

            if (enabled && !hasUsageAccess) {
                Text(
                    text = "Falta el permiso de acceso a datos de uso. Concédelo a Mnemosyne en " +
                        "los ajustes del sistema para empezar a capturar.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                Button(
                    onClick = onOpenSystemSettings,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Abrir ajustes del sistema")
                }
            }

            if (enabled && hasUsageAccess) {
                val collecting = status == DeviceUsageCollectionStatus.ENQUEUED ||
                    status == DeviceUsageCollectionStatus.RUNNING
                OutlinedButton(
                    onClick = onCollectNow,
                    enabled = !collecting,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (collecting) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(16.dp),
                            strokeWidth = 2.dp,
                        )
                        Text("Recolectando…")
                    } else {
                        Text("Recolectar ahora")
                    }
                }
                lastCollectedAtMillis?.let { millis ->
                    Text(
                        text = "Última recolección: " + DateFormat
                            .getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                            .format(Date(millis)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "Solo recolecta hasta el día de ayer (no el día en curso). En Xiaomi/MIUI, " +
                        "permite el autoarranque y desactiva el ahorro de batería para que se ejecute a tiempo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Opt-in proactive agent: lets Mnemosyne push a notification when something
 * salient happens in the world model (a supported hypothesis, a verified
 * prediction, a notable change). Off by default; on-device, no network.
 */
@Composable
private fun ProactiveAgentCard(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    MnemosyneCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Avisos del agente", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Deja que Mnemosyne te escriba cuando descubra algo importante: una " +
                        "hipótesis que se confirma, una predicción que se cumple o un cambio en tu " +
                        "vida. Como mucho un aviso al día y todo se decide en el dispositivo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = enabled, onCheckedChange = onToggle)
        }
    }
}

/**
 * Opt-in sync of the knowledge graph to the user's own Neo4j server. Off by
 * default; nothing leaves the device unless it is enabled and triggered here.
 */
@Composable
private fun GraphSyncCard(
    settings: GraphSyncSettings,
    isWorking: Boolean,
    onToggle: (Boolean) -> Unit,
    onSaveConnection: (uri: String, database: String, username: String, password: String) -> Unit,
    onSyncNow: (full: Boolean) -> Unit,
    onExportCypher: () -> Unit,
) {
    var uri by remember(settings.uri) { mutableStateOf(settings.uri) }
    var database by remember(settings.database) { mutableStateOf(settings.database) }
    var username by remember(settings.username) { mutableStateOf(settings.username) }
    var password by remember(settings.password) { mutableStateOf(settings.password) }

    MnemosyneCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Sincronizar con mi Neo4j", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Publica tu grafo de vida en tu propio servidor Neo4j. " +
                            "Desactivado, Mnemosyne nunca toca la red.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = settings.enabled, onCheckedChange = onToggle)
            }

            if (settings.enabled) {
                OutlinedTextField(
                    value = uri,
                    onValueChange = { uri = it },
                    label = { Text("URI (neo4j+s://… de Aura o http://host:7474)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = database,
                    onValueChange = { database = it },
                    label = { Text("Base de datos") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Usuario") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Contraseña") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = { onSaveConnection(uri, database, username, password) },
                    enabled = !isWorking,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Guardar conexión")
                }
                Button(
                    onClick = { onSyncNow(false) },
                    enabled = !isWorking && settings.uri.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (settings.lastSyncedAt == null) "Sincronizar ahora" else "Sincronizar cambios",
                    )
                }
                val lastSyncedAt = settings.lastSyncedAt
                if (lastSyncedAt != null) {
                    OutlinedButton(
                        onClick = { onSyncNow(true) },
                        enabled = !isWorking && settings.uri.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Sincronización completa")
                    }
                    Text(
                        text = "Última sincronización: " +
                            DateFormat.getDateTimeInstance().format(Date(lastSyncedAt)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedButton(
                onClick = onExportCypher,
                enabled = !isWorking,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Exportar script .cypher")
            }
        }
    }
}
