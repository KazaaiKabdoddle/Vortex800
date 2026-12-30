package com.vortex800.dash.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewModelScope
import com.vortex800.dash.model.PidType
import com.vortex800.dash.repository.ObdRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

internal enum class GraphTimeWindow(val label: String, val durationMillis: Long) {
    SECONDS_30("30s", 30_000L),
    SECONDS_60("60s", 60_000L),
    MINUTES_3("3m", 180_000L),
    MINUTES_5("5m", 300_000L),
    FULL_LOG("Full Log", Long.MAX_VALUE / 4),
}

internal enum class GraphDisplayMode(val label: String) {
    STACKED("Stacked"),
    OVERLAY("Overlay"),
}

internal class TelemetryGraphViewModel(
    private val repository: ObdRepository,
) : ViewModel() {
    private val history = TelemetryGraphHistory()
    private val mutableSelectedPids = MutableStateFlow(DEFAULT_GRAPH_PIDS)
    val selectedPids: StateFlow<List<PidType>> = mutableSelectedPids.asStateFlow()

    private val mutablePoints = MutableStateFlow<List<TelemetryGraphPoint>>(emptyList())
    val points: StateFlow<List<TelemetryGraphPoint>> = mutablePoints.asStateFlow()

    private val mutablePaused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = mutablePaused.asStateFlow()

    private val mutableTimeWindow = MutableStateFlow(GraphTimeWindow.SECONDS_60)
    val timeWindow: StateFlow<GraphTimeWindow> = mutableTimeWindow.asStateFlow()

    private val mutableDisplayMode = MutableStateFlow(GraphDisplayMode.STACKED)
    val displayMode: StateFlow<GraphDisplayMode> = mutableDisplayMode.asStateFlow()

    init {
        DEFAULT_GRAPH_PIDS.forEach { pid -> history.baseline(pid, repository.sensorFlow(pid).value) }
        viewModelScope.launch {
            mutableSelectedPids.collectLatest { pids ->
                if (pids.isEmpty()) return@collectLatest
                combine(pids.map(repository::sensorFlow)) { readings ->
                    pids.mapIndexedNotNull { index, pid ->
                        (readings.getOrNull(index))?.let { pid to it }
                    }.toMap()
                }.collect { readings ->
                    if (!mutablePaused.value && !repository.replayState.value.isReplayActive) {
                        mutablePoints.value = history.append(readings, System.currentTimeMillis())
                    }
                }
            }
        }
        viewModelScope.launch {
            repository.replayFrames.collect { frames ->
                if (repository.replayState.value.isReplayActive) {
                    val pids = mutableSelectedPids.value.toSet()
                    mutablePoints.value = frames.flatMap { frame ->
                        frame.readings.filterKeys { it in pids }.mapNotNull { (pid, reading) ->
                            val value = reading.value
                            if (reading.status == com.vortex800.dash.model.SensorStatus.VALID && value != null && value.isFinite())
                                TelemetryGraphPoint(pid, frame.timestampEpochMillis, value, reading.source) else null
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            mutableSelectedPids.collect { pids ->
                if (repository.replayState.value.isReplayActive) {
                    val selected = pids.toSet()
                    mutablePoints.value = repository.replayFrames.value.flatMap { frame ->
                        frame.readings.filterKeys { it in selected }.mapNotNull { (pid, reading) ->
                            val value = reading.value
                            if (reading.status == com.vortex800.dash.model.SensorStatus.VALID && value != null && value.isFinite())
                                TelemetryGraphPoint(pid, frame.timestampEpochMillis, value, reading.source) else null
                        }
                    }
                }
            }
        }
    }

    fun setSelectedPids(pids: List<PidType>) {
        val normalized = pids.distinct().take(MAX_SELECTED_SENSORS)
        val newlySelected = normalized - mutableSelectedPids.value.toSet()
        newlySelected.forEach { pid -> history.baseline(pid, repository.sensorFlow(pid).value) }
        if (normalized.isNotEmpty() && normalized != mutableSelectedPids.value) {
            mutableSelectedPids.value = normalized
        }
    }

    fun setPaused(paused: Boolean) {
        val wasPaused = mutablePaused.value
        if (wasPaused && !paused) {
            // Do not back-fill readings acquired while the user had the chart frozen.
            mutableSelectedPids.value.forEach { pid -> history.baseline(pid, repository.sensorFlow(pid).value) }
        }
        mutablePaused.value = paused
    }

    fun clearHistory() {
        val current = mutableSelectedPids.value.associateWith { repository.sensorFlow(it).value }
        history.clear(System.currentTimeMillis(), current)
        mutablePoints.value = emptyList()
    }

    fun setTimeWindow(window: GraphTimeWindow) {
        mutableTimeWindow.value = window
    }

    fun setDisplayMode(mode: GraphDisplayMode) {
        mutableDisplayMode.value = mode
    }

    companion object {
        const val MAX_SELECTED_SENSORS = 4
        val DEFAULT_GRAPH_PIDS = listOf(PidType.RPM, PidType.SPEED, PidType.COOLANT_TEMP, PidType.VOLTAGE)
    }
}

internal class TelemetryGraphViewModelFactory(
    private val repository: ObdRepository,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T = createGraphViewModel(modelClass)

    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
        createGraphViewModel(modelClass)

    @Suppress("UNCHECKED_CAST")
    private fun <T : ViewModel> createGraphViewModel(modelClass: Class<T>): T {
        require(TelemetryGraphViewModel::class.java.isAssignableFrom(modelClass))
        return TelemetryGraphViewModel(repository) as T
    }
}
