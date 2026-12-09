package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.AppRepository
import com.example.data.AppSettings
import com.example.data.TargetApp
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class WellbeingViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getDatabase(application)
    private val repository = AppRepository(application, database.appDao())
    
    // UI Search query
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    // Base settings flow
    val settingsState: StateFlow<AppSettings> = flow {
        emit(repository.getSettings())
    }.flatMapLatest {
        repository.settingsFlow.map { it ?: AppSettings() }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppSettings()
    )

    // Base target apps list flow
    private val _targetApps = repository.targetAppsFlow

    // Filtered target apps list based on search query
    val targetAppsState: StateFlow<List<TargetApp>> = combine(_targetApps, _searchQuery) { apps, query ->
        if (query.isBlank()) {
            apps
        } else {
            apps.filter { it.appName.contains(query, ignoreCase = true) }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // Weekly usage statistics flow
    val weeklyUsageState: StateFlow<List<com.example.data.DailyUsage>> = repository.weeklyUsageFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _internetRange = MutableStateFlow("TODAY")
    val internetRange: StateFlow<String> = _internetRange.asStateFlow()

    private val _internetStats = MutableStateFlow<com.example.data.InternetStatsSummary?>(null)
    val internetStatsState: StateFlow<com.example.data.InternetStatsSummary?> = _internetStats.asStateFlow()

    init {
        // Sync apps when ViewModel is initialized
        viewModelScope.launch {
            repository.syncInstalledApps()
            // Pull real system usage history from Android
            repository.syncRealUsageFromSystem()
            // Initial load of internet stats
            loadInternetStats()
        }
    }

    fun loadInternetStats() {
        viewModelScope.launch {
            _internetStats.value = repository.getInternetStatsSummary(_internetRange.value)
        }
    }

    fun setInternetRange(range: String) {
        _internetRange.value = range
        loadInternetStats()
    }

    fun resetInternetStats() {
        viewModelScope.launch {
            val current = settingsState.value
            val updated = current.copy(internetResetTimestamp = System.currentTimeMillis())
            repository.saveSettings(updated)
            loadInternetStats()
        }
    }

    fun syncRealUsage() {
        viewModelScope.launch {
            repository.syncRealUsageFromSystem()
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleTargetApp(packageName: String, isSelected: Boolean) {
        viewModelScope.launch {
            repository.updateTargetAppSelection(packageName, isSelected)
            // Immediately sync real system usage for the newly selected apps
            repository.syncRealUsageFromSystem()
        }
    }

    fun updateSettings(settings: AppSettings) {
        viewModelScope.launch {
            repository.saveSettings(settings)
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            val current = settingsState.value
            repository.saveSettings(current.copy(onboardingCompleted = true))
        }
    }
    
    fun resetOnboarding() {
        viewModelScope.launch {
            val current = settingsState.value
            repository.saveSettings(current.copy(onboardingCompleted = false))
        }
    }
}
