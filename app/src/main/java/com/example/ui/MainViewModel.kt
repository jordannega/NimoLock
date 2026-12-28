package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.IronlockApplication
import com.example.data.local.BlockEventEntity
import com.example.data.local.LockSessionEntity
import com.example.data.model.ActiveLockSnapshot
import com.example.data.model.InstalledAppItem
import com.example.data.model.PermissionStatusItem
import com.example.data.model.PermissionType
import com.example.service.LockdownForegroundService
import com.example.util.MotivationQuote
import com.example.util.MotivationQuotes
import com.example.util.PermissionArmorHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class AppTab {
    VAULT,
    APPS,
    ARMOR,
    LOG,
}

enum class AppFilter {
    ALL,
    SOCIAL,
    SELECTED,
    LOCKED,
}

data class MainUiState(
    val selectedTab: AppTab = AppTab.VAULT,
    val darkTheme: Boolean = true,
    val activeSnapshot: ActiveLockSnapshot? = null,
    val installedApps: List<InstalledAppItem> = emptyList(),
    val searchQuery: String = "",
    val appFilter: AppFilter = AppFilter.ALL,
    val permissions: List<PermissionStatusItem> = emptyList(),
    val armorScore: Int = 0,
    val sessions: List<LockSessionEntity> = emptyList(),
    val recentEvents: List<BlockEventEntity> = emptyList(),
    val isSyncingApps: Boolean = false,
    val showArmSheet: Boolean = false,
    val showExtendSheet: Boolean = false,
    val feedbackMessage: String? = null,
    val dailyQuote: MotivationQuote = MotivationQuotes.all.first(),
) {
    val selectedCount: Int
        get() = installedApps.count { it.isSelected }

    val selectedPackages: Set<String>
        get() = installedApps.filter { it.isSelected }.map { it.packageName }.toSet()

    val socialCount: Int
        get() = installedApps.count { it.isSocialMedia }

    val totalProtectedMs: Long
        get() = sessions.filter { it.isCompleted }.sumOf { it.durationMs }

    val totalBlockedAttempts: Int
        get() = sessions.sumOf { it.blockedAttemptsCount }

    val filteredApps: List<InstalledAppItem>
        get() {
            val q = searchQuery.trim().lowercase()
            return installedApps.filter { app ->
                val matchesFilter = when (appFilter) {
                    AppFilter.ALL -> true
                    AppFilter.SOCIAL -> app.isSocialMedia
                    AppFilter.SELECTED -> app.isSelected
                    AppFilter.LOCKED -> app.isLockedInActiveSession
                }
                val matchesQuery = q.isEmpty() ||
                    app.appName.lowercase().contains(q) ||
                    app.packageName.lowercase().contains(q)
                matchesFilter && matchesQuery
            }
        }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as IronlockApplication
    private val repository = app.container.repository
    private val cache = app.container.stateCache

    private val _selectedTab = MutableStateFlow(AppTab.VAULT)
    private val _darkTheme = MutableStateFlow(cache.isDarkThemePreferred())
    private val _activeSnapshot = MutableStateFlow<ActiveLockSnapshot?>(cache.getSnapshot())
    private val _searchQuery = MutableStateFlow("")
    private val _appFilter = MutableStateFlow(AppFilter.ALL)
    private val _permissions = MutableStateFlow(PermissionArmorHelper.checkAllPermissions(application))
    private val _isSyncingApps = MutableStateFlow(false)
    private val _showArmSheet = MutableStateFlow(false)
    private val _showExtendSheet = MutableStateFlow(false)
    private val _feedbackMessage = MutableStateFlow<String?>(null)
    private val _dailyQuote = MutableStateFlow(
        MotivationQuotes.byIndex(cache.getDailyQuoteIndex(MotivationQuotes.all.size))
    )

    private val _baseFlow = combine(
        _selectedTab,
        _darkTheme,
        _activeSnapshot,
        _searchQuery,
        _appFilter,
    ) { tab, dark, snapshot, query, filter ->
        BaseState(tab, dark, snapshot, query, filter)
    }

    private val _overlayFlow = combine(
        _permissions,
        _isSyncingApps,
        _showArmSheet,
        _showExtendSheet,
        _feedbackMessage,
    ) { perms, syncing, armSheet, extendSheet, feedback ->
        OverlayState(perms, syncing, armSheet, extendSheet, feedback)
    }

    val uiState: StateFlow<MainUiState> = combine(
        _baseFlow,
        _overlayFlow,
        _dailyQuote,
        repository.allRules,
        repository.allSessions,
        repository.recentEvents,
    ) { values ->
        val base = values[0] as BaseState
        val overlay = values[1] as OverlayState
        val quote = values[2] as MotivationQuote
        @Suppress("UNCHECKED_CAST")
        val rules = values[3] as List<com.example.data.local.LockedAppRuleEntity>
        @Suppress("UNCHECKED_CAST")
        val sessions = values[4] as List<LockSessionEntity>
        @Suppress("UNCHECKED_CAST")
        val events = values[5] as List<BlockEventEntity>

        MainUiState(
            selectedTab = base.tab,
            darkTheme = base.dark,
            activeSnapshot = base.snapshot,
            installedApps = repository.mergeRulesWithActive(rules, base.snapshot),
            searchQuery = base.query,
            appFilter = base.filter,
            permissions = overlay.perms,
            armorScore = PermissionArmorHelper.computeArmorScore(overlay.perms),
            sessions = sessions,
            recentEvents = events,
            isSyncingApps = overlay.syncing,
            showArmSheet = overlay.armSheet,
            showExtendSheet = overlay.extendSheet,
            feedbackMessage = overlay.feedback,
            dailyQuote = quote,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainUiState(
            darkTheme = cache.isDarkThemePreferred(),
            activeSnapshot = cache.getSnapshot(),
            permissions = _permissions.value,
            armorScore = PermissionArmorHelper.computeArmorScore(_permissions.value),
            dailyQuote = _dailyQuote.value,
        ),
    )

    init {
        refreshApps()
        startTicker()
    }

    private fun startTicker() {
        viewModelScope.launch {
            while (isActive) {
                val snapshot = cache.getSnapshot()
                if (snapshot != null && snapshot.remainingMs <= 0L) {
                    repository.completeActiveSessionIfExpired()
                    _activeSnapshot.value = null
                    _feedbackMessage.value = "Vault unlocked — lockdown complete."
                } else {
                    _activeSnapshot.value = snapshot
                }
                delay(500L)
            }
        }
    }

    fun refreshOnResume() {
        val perms = PermissionArmorHelper.checkAllPermissions(app)
        _permissions.value = perms
        val snapshot = cache.getSnapshot()
        _activeSnapshot.value = snapshot
        if (snapshot != null && snapshot.remainingMs > 0L) {
            LockdownForegroundService.start(app)
        }
        _dailyQuote.value = MotivationQuotes.byIndex(
            cache.getDailyQuoteIndex(MotivationQuotes.all.size)
        )
    }

    fun shuffleDailyQuote() {
        _dailyQuote.value = MotivationQuotes.byIndex(
            cache.advanceDailyQuoteIndex(MotivationQuotes.all.size)
        )
    }

    fun refreshApps() {
        viewModelScope.launch {
            _isSyncingApps.value = true
            runCatching { repository.syncInstalledApps() }
            _isSyncingApps.value = false
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun toggleDarkTheme() {
        val next = !_darkTheme.value
        _darkTheme.value = next
        cache.setDarkThemePreferred(next)
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectFilter(filter: AppFilter) {
        _appFilter.value = filter
    }

    fun openArmSheet() {
        _showArmSheet.value = true
    }

    fun dismissArmSheet() {
        _showArmSheet.value = false
    }

    fun openExtendSheet() {
        _showExtendSheet.value = true
    }

    fun dismissExtendSheet() {
        _showExtendSheet.value = false
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun toggleApp(item: InstalledAppItem) {
        viewModelScope.launch {
            val targetState = !item.isSelected
            val allowed = repository.toggleAppSelection(item.packageName, targetState)
            if (!allowed) {
                _feedbackMessage.value = "${item.appName} is sealed until the timer reaches zero."
            } else if (targetState && _activeSnapshot.value != null) {
                _activeSnapshot.value = cache.getSnapshot()
                _feedbackMessage.value = "${item.appName} added to active lockdown."
            }
        }
    }

    fun selectAllSocialMedia() {
        viewModelScope.launch {
            repository.selectAllSocialMedia()
            _activeSnapshot.value = cache.getSnapshot()
            _feedbackMessage.value = "All detected social apps selected."
        }
    }

    fun clearSelections() {
        viewModelScope.launch {
            if (_activeSnapshot.value != null) {
                _feedbackMessage.value = "Cannot clear apps while a lockdown is active."
                return@launch
            }
            repository.clearSelections()
            _feedbackMessage.value = "App selection cleared."
        }
    }

    fun requestPermission(type: PermissionType) {
        PermissionArmorHelper.launchPermissionSettingsSafely(app, type)
    }

    fun armStrictLockdown(
        label: String,
        durationMs: Long,
        antiBypassEnabled: Boolean,
        overlayEnabled: Boolean,
    ) {
        val packages = uiState.value.selectedPackages
        if (packages.isEmpty()) {
            _showArmSheet.value = false
            _selectedTab.value = AppTab.APPS
            _feedbackMessage.value = "Select at least one app to lock first."
            return
        }

        viewModelScope.launch {
            runCatching {
                repository.armStrictLockdown(
                    label = label,
                    packages = packages,
                    durationMs = durationMs,
                    antiBypassEnabled = antiBypassEnabled,
                    overlayEnabled = overlayEnabled,
                )
            }.onSuccess {
                _showArmSheet.value = false
                _activeSnapshot.value = cache.getSnapshot()
                _selectedTab.value = AppTab.VAULT
                _feedbackMessage.value = "NimoLock armed — ${packages.size} apps sealed."
            }.onFailure { err ->
                _feedbackMessage.value = err.message ?: "Could not arm lockdown."
            }
        }
    }

    fun quickLockFiveHours() {
        val state = uiState.value
        val socialOrSelected = state.selectedPackages.ifEmpty {
            state.installedApps.filter { it.isSocialMedia }.map { it.packageName }.toSet()
        }
        if (socialOrSelected.isEmpty()) {
            _selectedTab.value = AppTab.APPS
            _feedbackMessage.value = "Select the distracting apps you want locked first."
            return
        }
        _showArmSheet.value = true
    }

    fun extendActiveLock(extraMs: Long) {
        viewModelScope.launch {
            repository.extendActiveLock(extraMs)
            _showExtendSheet.value = false
            _activeSnapshot.value = cache.getSnapshot()
            _feedbackMessage.value = "Lockdown extended. Stay locked in."
        }
    }

    private data class BaseState(
        val tab: AppTab,
        val dark: Boolean,
        val snapshot: ActiveLockSnapshot?,
        val query: String,
        val filter: AppFilter,
    )

    private data class OverlayState(
        val perms: List<PermissionStatusItem>,
        val syncing: Boolean,
        val armSheet: Boolean,
        val extendSheet: Boolean,
        val feedback: String?,
    )
}
