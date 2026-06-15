package com.mnemosyne.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mnemosyne.core.domain.ai.LlmProvider
import com.mnemosyne.core.domain.ai.LlmSettings
import com.mnemosyne.core.domain.ai.LlmSettingsRepository
import com.mnemosyne.core.domain.ai.SttProvider
import com.mnemosyne.core.domain.ai.SttSettings
import com.mnemosyne.core.domain.ai.SttSettingsRepository
import com.mnemosyne.core.domain.agent.ProactiveAgentScheduler
import com.mnemosyne.core.domain.agent.ProactiveAgentSettings
import com.mnemosyne.core.domain.agent.ProactiveAgentSettingsRepository
import com.mnemosyne.core.domain.sync.GraphSyncPlanner
import com.mnemosyne.core.domain.sync.GraphSyncSettings
import com.mnemosyne.core.domain.sync.GraphSyncSettingsRepository
import com.mnemosyne.core.domain.telemetry.DeviceUsageCollectionStatus
import com.mnemosyne.core.domain.telemetry.DeviceUsageScheduler
import com.mnemosyne.core.domain.telemetry.DeviceUsageSettings
import com.mnemosyne.core.domain.telemetry.DeviceUsageSettingsRepository
import com.mnemosyne.core.domain.usecase.DeleteAccountDataUseCase
import com.mnemosyne.core.domain.usecase.ExportDataUseCase
import com.mnemosyne.core.domain.usecase.RebuildKnowledgeGraphUseCase
import com.mnemosyne.core.domain.usecase.RetryPendingTranscriptionsUseCase
import com.mnemosyne.core.domain.usecase.SyncGraphUseCase
import com.mnemosyne.core.domain.usecase.TestLlmConnectionUseCase
import com.mnemosyne.core.security.BiometricAvailability
import com.mnemosyne.core.security.BiometricStatus
import com.mnemosyne.core.security.SecuritySettingsRepository
import com.mnemosyne.core.security.UsageAccessChecker
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val biometricLockEnabled: Boolean = false,
    val biometricStatus: BiometricStatus = BiometricStatus.UNAVAILABLE,
    val graphSync: GraphSyncSettings = GraphSyncSettings(),
    val llm: LlmSettings = LlmSettings(),
    val stt: SttSettings = SttSettings(),
    val deviceUsage: DeviceUsageSettings = DeviceUsageSettings(),
    val deviceUsageStatus: DeviceUsageCollectionStatus = DeviceUsageCollectionStatus.IDLE,
    val hasUsageAccess: Boolean = false,
    val proactiveAgent: ProactiveAgentSettings = ProactiveAgentSettings(),
    val isWorking: Boolean = false,
    val message: String? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val securitySettings: SecuritySettingsRepository,
    private val biometricAvailability: BiometricAvailability,
    private val exportData: ExportDataUseCase,
    private val deleteAccountData: DeleteAccountDataUseCase,
    private val graphSyncSettings: GraphSyncSettingsRepository,
    private val syncGraph: SyncGraphUseCase,
    private val graphSyncPlanner: GraphSyncPlanner,
    private val llmSettings: LlmSettingsRepository,
    private val testLlmConnection: TestLlmConnectionUseCase,
    private val sttSettings: SttSettingsRepository,
    private val retryPendingTranscriptions: RetryPendingTranscriptionsUseCase,
    private val rebuildKnowledgeGraphUseCase: RebuildKnowledgeGraphUseCase,
    private val deviceUsageSettings: DeviceUsageSettingsRepository,
    private val deviceUsageScheduler: DeviceUsageScheduler,
    private val usageAccessChecker: UsageAccessChecker,
    private val proactiveAgentSettings: ProactiveAgentSettingsRepository,
    private val proactiveAgentScheduler: ProactiveAgentScheduler,
) : ViewModel() {

    private val operationState = MutableStateFlow(SettingsUiState())

    /** LLM and STT preferences travel together: both are "cloud AI" knobs. */
    private val cloudAi = combine(llmSettings.settings, sttSettings.settings, ::Pair)

    /** Both passive on-device agents (usage telemetry + proactive nudges) travel together,
     *  alongside the live status of the one-shot usage collection for real UI feedback. */
    private val passiveAgents = combine(
        deviceUsageSettings.settings,
        proactiveAgentSettings.settings,
        deviceUsageScheduler.observeImmediateStatus(),
    ) { deviceUsage, proactiveAgent, usageStatus -> Triple(deviceUsage, proactiveAgent, usageStatus) }

    val uiState: StateFlow<SettingsUiState> = combine(
        securitySettings.settings,
        graphSyncSettings.settings,
        cloudAi,
        passiveAgents,
        operationState,
    ) { settings, graphSync, (llm, stt), (deviceUsage, proactiveAgent, usageStatus), operation ->
        operation.copy(
            biometricLockEnabled = settings.biometricLockEnabled,
            biometricStatus = biometricAvailability.status(),
            graphSync = graphSync,
            llm = llm,
            stt = stt,
            deviceUsage = deviceUsage,
            deviceUsageStatus = usageStatus,
            hasUsageAccess = usageAccessChecker.hasAccess(),
            proactiveAgent = proactiveAgent,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
    )

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch {
            securitySettings.setBiometricLockEnabled(enabled)
        }
    }

    fun export() {
        viewModelScope.launch {
            operationState.update { it.copy(isWorking = true) }
            runCatching { exportData() }
                .onSuccess { result ->
                    operationState.update {
                        it.copy(
                            isWorking = false,
                            message = "Exportadas ${result.entryCount} experiencias a:\n${result.path}",
                        )
                    }
                }
                .onFailure { error ->
                    operationState.update {
                        it.copy(isWorking = false, message = "Error al exportar: ${error.message}")
                    }
                }
        }
    }

    fun wipeAllData() {
        viewModelScope.launch {
            operationState.update { it.copy(isWorking = true) }
            runCatching { deleteAccountData() }
                .onSuccess {
                    operationState.update {
                        it.copy(isWorking = false, message = "Todos los datos fueron eliminados")
                    }
                }
                .onFailure { error ->
                    operationState.update {
                        it.copy(isWorking = false, message = "Error al eliminar: ${error.message}")
                    }
                }
        }
    }

    // region Grafo Neo4j (Fase 3)

    fun setGraphSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            graphSyncSettings.setEnabled(enabled)
        }
    }

    fun saveGraphSyncConnection(uri: String, database: String, username: String, password: String) {
        viewModelScope.launch {
            graphSyncSettings.saveConnection(uri, database, username, password)
            operationState.update { it.copy(message = "Conexión con Neo4j guardada") }
        }
    }

    /** Incremental by default; [full] re-pushes the whole graph. */
    fun syncGraphNow(full: Boolean = false) {
        viewModelScope.launch {
            operationState.update { it.copy(isWorking = true) }
            runCatching { syncGraph(full) }
                .onSuccess { result ->
                    operationState.update {
                        it.copy(
                            isWorking = false,
                            message = "Grafo sincronizado: ${result.nodeCount} nodos y " +
                                "${result.edgeCount} relaciones (${result.statementCount} sentencias).",
                        )
                    }
                }
                .onFailure { error ->
                    operationState.update {
                        it.copy(isWorking = false, message = "Error al sincronizar: ${error.message}")
                    }
                }
        }
    }

    fun exportCypher() {
        viewModelScope.launch {
            operationState.update { it.copy(isWorking = true) }
            runCatching { graphSyncPlanner.exportPlanToFile() }
                .onSuccess { path ->
                    operationState.update {
                        it.copy(isWorking = false, message = "Script Cypher exportado a:\n$path")
                    }
                }
                .onFailure { error ->
                    operationState.update {
                        it.copy(isWorking = false, message = "Error al exportar: ${error.message}")
                    }
                }
        }
    }

    // endregion

    // region IA en la nube (Fase 4)

    fun setLlmEnabled(enabled: Boolean) {
        viewModelScope.launch {
            llmSettings.setEnabled(enabled)
        }
    }

    fun saveLlmConfiguration(provider: LlmProvider, model: String, apiKey: String) {
        viewModelScope.launch {
            llmSettings.saveConfiguration(provider, model, apiKey)
            operationState.update { it.copy(message = "Configuración de IA guardada") }
        }
    }

    /** Re-derives the whole knowledge graph from the original entries. */
    fun rebuildKnowledgeGraph() {
        viewModelScope.launch {
            operationState.update { it.copy(isWorking = true) }
            runCatching { rebuildKnowledgeGraphUseCase() }
                .onSuccess { count ->
                    operationState.update {
                        it.copy(
                            isWorking = false,
                            message = "$count experiencias en cola para re-analizar con IA. " +
                                "El grafo se irá actualizando en segundo plano.",
                        )
                    }
                }
                .onFailure { error ->
                    operationState.update {
                        it.copy(isWorking = false, message = "Error al reconstruir: ${error.message}")
                    }
                }
        }
    }

    fun testLlm() {
        viewModelScope.launch {
            operationState.update { it.copy(isWorking = true) }
            runCatching { testLlmConnection() }
                .onSuccess { reply ->
                    operationState.update {
                        it.copy(isWorking = false, message = "Conexión correcta. Respuesta: $reply")
                    }
                }
                .onFailure { error ->
                    operationState.update {
                        it.copy(isWorking = false, message = "Error de conexión: ${error.message}")
                    }
                }
        }
    }

    // endregion

    // region Transcripción de audio (Fase 5)

    fun setSttEnabled(enabled: Boolean) {
        viewModelScope.launch {
            sttSettings.setEnabled(enabled)
            if (enabled) retryBacklog()
        }
    }

    fun saveSttConfiguration(provider: SttProvider, model: String, apiKey: String) {
        viewModelScope.launch {
            sttSettings.saveConfiguration(provider, model, apiKey)
            operationState.update { it.copy(message = "Configuración de transcripción guardada") }
            retryBacklog()
        }
    }

    /** Sends every voice note still without transcript back through the pipeline. */
    private suspend fun retryBacklog() {
        runCatching { retryPendingTranscriptions() }
            .onSuccess { count ->
                if (count > 0) {
                    operationState.update {
                        it.copy(message = "$count notas de voz en cola para transcribir")
                    }
                }
            }
    }

    // endregion

    // region Telemetría de uso del dispositivo (Fase 4)

    fun setDeviceUsageEnabled(enabled: Boolean) {
        viewModelScope.launch {
            deviceUsageSettings.setEnabled(enabled)
            if (enabled) {
                deviceUsageScheduler.schedulePeriodicCollection()
                deviceUsageScheduler.requestImmediateCollection()
            }
        }
    }

    /** Forces a one-shot collection now, e.g. to retry after a stuck "Recolectando…". */
    fun collectUsageNow() {
        deviceUsageScheduler.requestImmediateCollection()
        operationState.update {
            it.copy(message = "Recolectando el uso del teléfono… puede tardar un momento en aparecer.")
        }
    }

    /** Re-checks PACKAGE_USAGE_STATS after the user returns from system settings. */
    fun refreshUsageAccess() {
        val hasAccess = usageAccessChecker.hasAccess()
        val hadAccess = operationState.value.hasUsageAccess
        operationState.update { it.copy(hasUsageAccess = hasAccess) }
        // The permission just landed: collect right away instead of making the
        // user wait for the next 6-hour periodic run with an empty dashboard.
        if (hasAccess && !hadAccess) {
            viewModelScope.launch {
                if (deviceUsageSettings.settings.first().enabled) {
                    deviceUsageScheduler.requestImmediateCollection()
                }
            }
        }
    }

    // endregion

    // region Agente proactivo (Fase 5)

    fun setProactiveAgentEnabled(enabled: Boolean) {
        viewModelScope.launch {
            proactiveAgentSettings.setEnabled(enabled)
            if (enabled) proactiveAgentScheduler.schedulePeriodicCheck()
        }
    }

    // endregion

    fun consumeMessage() {
        operationState.update { it.copy(message = null) }
    }
}
