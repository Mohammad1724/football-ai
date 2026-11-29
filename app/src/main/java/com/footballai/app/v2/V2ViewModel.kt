package com.footballai.app.v2

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.footballai.app.v2.data.V2DataRepository
import com.footballai.app.v2.data.V2DataState
import com.footballai.app.v2.data.V2MatchAnalysis
import com.footballai.app.v2.data.V2PredictionEngine
import com.footballai.app.v2.data.V2Settings
import com.footballai.app.v2.data.V2SettingsRepository
import com.footballai.app.v2.data.V2ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * State holder of the rewritten shell. Owns the v2 settings and the mirror
 * data repository; the old app's repositories are not touched here.
 */
class V2ViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepository = V2SettingsRepository.create(application)

    private val dataRepository = V2DataRepository(
        context = application,
        settingsRepository = settingsRepository,
        scope = viewModelScope,
    )

    val settings: StateFlow<V2Settings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, V2Settings())

    val data: StateFlow<V2DataState> = dataRepository.state

    /**
     * Slice 3: pre-kickoff forecasts for every fixture in the window, keyed
     * by FotMob match id. Computed once per data load on a background thread
     * (spec step 5: predictions are computed at sync/load time and frozen —
     * the match page only ever reads the stored forecast, never recomputes).
     */
    private val predictionEngine = V2PredictionEngine()

    private val _analyses = MutableStateFlow<Map<Long, V2MatchAnalysis>>(emptyMap())
    val analyses: StateFlow<Map<Long, V2MatchAnalysis>> = _analyses.asStateFlow()

    /** Slice 3: the match whose page is open, by FotMob match id. Null = home. */
    private val _selectedMatchId = MutableStateFlow<Long?>(null)
    val selectedMatchId: StateFlow<Long?> = _selectedMatchId.asStateFlow()

    fun openMatch(matchId: Long) {
        _selectedMatchId.value = matchId
    }

    fun closeMatch() {
        _selectedMatchId.value = null
    }

    private var analysesForGeneratedAt: String? = null

    init {
        dataRepository.loadInitial()
        viewModelScope.launch {
            dataRepository.state.collect { state ->
                if (!state.loaded || state.bundles.isEmpty()) return@collect
                val generatedAt = state.bundles.values
                    .mapNotNull { it.generatedAt }
                    .maxOrNull() ?: return@collect
                if (generatedAt == analysesForGeneratedAt) return@collect
                analysesForGeneratedAt = generatedAt
                val computed = withContext(Dispatchers.Default) {
                    val all = LinkedHashMap<Long, V2MatchAnalysis>()
                    for ((slug, bundle) in state.bundles) {
                        val league = V2Leagues.bySlug(slug) ?: continue
                        val history = state.histories[slug] ?: continue
                        all += predictionEngine.analysesFor(
                            league = league,
                            bundle = bundle,
                            history = history,
                            nowEpochMs = System.currentTimeMillis(),
                        )
                    }
                    all
                }
                _analyses.update { computed }
            }
        }
    }

    /** Called from MainActivity.onStart: refresh only when the data is stale. */
    fun onAppStart() {
        dataRepository.refreshIfStale(settings.value.lastRefreshEpochMs)
    }

    fun refreshNow() = dataRepository.refresh()

    fun setThemeMode(mode: V2ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setLeagueVisible(slug: String, visible: Boolean) {
        viewModelScope.launch { settingsRepository.setLeagueVisible(slug, visible) }
    }

    fun setLeagueOrder(slugs: List<String>) {
        viewModelScope.launch { settingsRepository.setLeagueOrder(slugs) }
    }
}
