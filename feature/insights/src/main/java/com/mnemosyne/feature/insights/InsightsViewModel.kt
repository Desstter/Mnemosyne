package com.mnemosyne.feature.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mnemosyne.core.domain.model.Hypothesis
import com.mnemosyne.core.domain.model.Insight
import com.mnemosyne.core.domain.model.InsightStatus
import com.mnemosyne.core.domain.model.MemoryCluster
import com.mnemosyne.core.domain.model.Observation
import com.mnemosyne.core.domain.model.Prediction
import com.mnemosyne.core.domain.model.PredictionStatus
import com.mnemosyne.core.domain.usecase.ObserveInsightsUseCase
import com.mnemosyne.core.domain.usecase.ObserveMemoryClustersUseCase
import com.mnemosyne.core.domain.usecase.ObserveSelfModelUseCase
import com.mnemosyne.core.domain.usecase.ObserveWorldModelUseCase
import com.mnemosyne.core.domain.usecase.SelfModelSnapshot
import com.mnemosyne.core.domain.usecase.SetInsightStatusUseCase
import com.mnemosyne.core.domain.usecase.SubmitHypothesisFeedbackUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface InsightsUiState {
    data object Loading : InsightsUiState
    data class Content(
        val selfModel: SelfModelSnapshot,
        val insights: List<Insight>,
        val clusters: List<MemoryCluster>,
        val hypotheses: List<Hypothesis>,
        val pendingPredictions: List<Prediction>,
        val verifiedPredictions: List<Prediction>,
        val observations: List<Observation>,
        /** Calibration: fraction of verified predictions that hit, null until any resolves. */
        val predictionHitRate: Float?,
    ) : InsightsUiState
}

@HiltViewModel
class InsightsViewModel @Inject constructor(
    observeInsights: ObserveInsightsUseCase,
    observeMemoryClusters: ObserveMemoryClustersUseCase,
    observeWorldModel: ObserveWorldModelUseCase,
    observeSelfModel: ObserveSelfModelUseCase,
    private val submitHypothesisFeedback: SubmitHypothesisFeedbackUseCase,
    private val setInsightStatus: SetInsightStatusUseCase,
) : ViewModel() {

    /** 👍/👎 on a hypothesis: recalibrates its confidence as user evidence. */
    fun onHypothesisFeedback(hypothesisId: String, positive: Boolean) {
        viewModelScope.launch { submitHypothesisFeedback(hypothesisId, positive) }
    }

    /** 👎 hides the insight (REJECTED); 👍 keeps it active. */
    fun onInsightFeedback(insightId: String, positive: Boolean) {
        viewModelScope.launch {
            setInsightStatus(insightId, if (positive) InsightStatus.ACTIVE else InsightStatus.REJECTED)
        }
    }

    val uiState: StateFlow<InsightsUiState> =
        combine(
            observeInsights(),
            observeMemoryClusters(),
            observeWorldModel(),
            observeSelfModel(),
        ) { insights, clusters, world, selfModel ->
            val (pending, resolved) = world.predictions.partition { it.status == PredictionStatus.PENDING }
            val judged = resolved.filter {
                it.status == PredictionStatus.HIT || it.status == PredictionStatus.MISS
            }
            InsightsUiState.Content(
                selfModel = selfModel,
                insights = insights,
                clusters = clusters,
                hypotheses = world.hypotheses,
                pendingPredictions = pending,
                verifiedPredictions = resolved,
                observations = world.observations,
                predictionHitRate = judged
                    .takeIf { it.isNotEmpty() }
                    ?.let { list -> list.count { it.status == PredictionStatus.HIT }.toFloat() / list.size },
            ) as InsightsUiState
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = InsightsUiState.Loading,
        )
}
