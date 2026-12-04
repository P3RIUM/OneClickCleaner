package com.oneclick.cleaner.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.oneclick.cleaner.data.UserPreferences
import com.oneclick.cleaner.service.CacheCleanerService
import com.oneclick.cleaner.service.CleaningProgress
import com.oneclick.cleaner.service.TargetApp
import com.oneclick.cleaner.ui.theme.ThemeMode
import com.oneclick.cleaner.util.AppCacheItem
import com.oneclick.cleaner.util.PermissionAndStorageHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CleanerUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val hasUsageStatsPermission: Boolean = false,
    val hasAccessibilityPermission: Boolean = false,
    val isLoadingApps: Boolean = true,
    val apps: List<AppCacheItem> = emptyList(),
    val selectedPackages: Set<String> = emptySet(),
    val cleaningProgress: CleaningProgress = CleaningProgress()
) {
    val totalCacheBytes: Long
        get() = apps.sumOf { it.cacheBytes }

    val selectedCacheBytes: Long
        get() = apps.asSequence()
            .filter { it.packageName in selectedPackages }
            .sumOf { it.cacheBytes }

    val allPermissionsGranted: Boolean
        get() = hasUsageStatsPermission && hasAccessibilityPermission

    val hasSelectableCacheApps: Boolean
        get() = apps.any { it.cacheBytes > 0L }

    val areAllCacheAppsSelected: Boolean
        get() = if (hasSelectableCacheApps) {
            apps.asSequence()
                .filter { it.cacheBytes > 0L }
                .all { it.packageName in selectedPackages }
        } else {
            selectedPackages.isNotEmpty()
        }
}

class CleanerViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val userPreferences = UserPreferences(appContext)

    private data class InternalState(
        val hasUsageStatsPermission: Boolean = false,
        val hasAccessibilityPermission: Boolean = false,
        val isLoadingApps: Boolean = true,
        val apps: List<AppCacheItem> = emptyList(),
        val selectedPackages: Set<String> = emptySet()
    )

    private val internalState = MutableStateFlow(
        InternalState(
            hasUsageStatsPermission = PermissionAndStorageHelper.hasUsageStatsPermission(appContext),
            hasAccessibilityPermission = PermissionAndStorageHelper.isAccessibilityServiceEnabled(appContext)
        )
    )

    val uiState: StateFlow<CleanerUiState> = combine(
        userPreferences.themeModeFlow,
        internalState,
        CacheCleanerService.progressFlow
    ) { themeMode, state, progress ->
        CleanerUiState(
            themeMode = themeMode,
            hasUsageStatsPermission = state.hasUsageStatsPermission,
            hasAccessibilityPermission = state.hasAccessibilityPermission,
            isLoadingApps = state.isLoadingApps,
            apps = state.apps,
            selectedPackages = state.selectedPackages,
            cleaningProgress = progress
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CleanerUiState(
            hasUsageStatsPermission = PermissionAndStorageHelper.hasUsageStatsPermission(appContext),
            hasAccessibilityPermission = PermissionAndStorageHelper.isAccessibilityServiceEnabled(appContext)
        )
    )

    private var lastScannedFinishId: Long = 0L
    private var scanJob: Job? = null

    init {
        refreshPermissionsAndScan()

        // 자동 캐시 정리가 끝날 때마다 최신 캐시 용량으로 자동 재스캔합니다.
        viewModelScope.launch {
            CacheCleanerService.progressFlow
                .map { it.finishedEventId }
                .distinctUntilChanged()
                .collect { finishedEventId ->
                    scanIfNeededForFinishEvent(finishedEventId)
                }
        }
    }

    private fun scanIfNeededForFinishEvent(eventId: Long) {
        if ((eventId > 0L) && (eventId != lastScannedFinishId)) {
            lastScannedFinishId = eventId
            scanApps()
        }
    }

    fun consumeCleaningFinishedEvent(eventId: Long) {
        scanIfNeededForFinishEvent(eventId)
        CacheCleanerService.consumeFinishedEvent(eventId)
    }

    fun onResumeCheck() {
        val prevUsage = internalState.value.hasUsageStatsPermission
        val nowUsage = PermissionAndStorageHelper.hasUsageStatsPermission(appContext)
        val nowAccessibility = PermissionAndStorageHelper.isAccessibilityServiceEnabled(appContext)

        internalState.update {
            it.copy(
                hasUsageStatsPermission = nowUsage,
                hasAccessibilityPermission = nowAccessibility
            )
        }

        // 권한이 새로 허용되었거나, 현재 스캔 중이 아닌데 목록이 비어 있으면 스캔
        val usagePermissionJustGranted = !prevUsage && nowUsage
        val needsInitialScan = internalState.value.apps.isEmpty() && (scanJob?.isActive != true)
        if (usagePermissionJustGranted || needsInitialScan) {
            scanApps()
        }
    }

    fun refreshPermissionsAndScan() {
        val nowUsage = PermissionAndStorageHelper.hasUsageStatsPermission(appContext)
        val nowAccessibility = PermissionAndStorageHelper.isAccessibilityServiceEnabled(appContext)
        internalState.update {
            it.copy(
                hasUsageStatsPermission = nowUsage,
                hasAccessibilityPermission = nowAccessibility
            )
        }
        scanApps()
    }

    fun scanApps() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            internalState.update { it.copy(isLoadingApps = true) }
            val scannedApps = PermissionAndStorageHelper.scanUserAppsCache(appContext)

            // 기본적으로 실질적인 캐시(> 64KB, 빈 파일시스템 블록 제외)가 있는 앱들을 자동 체크합니다.
            val defaultSelected = scannedApps
                .asSequence()
                .filter { it.cacheBytes >= MIN_AUTO_SELECT_CACHE_BYTES }
                .map { it.packageName }
                .toSet()
                .ifEmpty {
                    scannedApps
                        .asSequence()
                        .filter { it.cacheBytes > 0L }
                        .map { it.packageName }
                        .toSet()
                }

            internalState.update {
                it.copy(
                    isLoadingApps = false,
                    apps = scannedApps,
                    selectedPackages = defaultSelected
                )
            }
        }
    }

    fun toggleAppSelection(packageName: String) {
        internalState.update { current ->
            val targetApp = current.apps.firstOrNull { it.packageName == packageName }
            val updated = if (packageName in current.selectedPackages) {
                current.selectedPackages - packageName
            } else if ((targetApp != null) && (targetApp.cacheBytes > 0L)) {
                current.selectedPackages + packageName
            } else {
                current.selectedPackages
            }
            current.copy(selectedPackages = updated)
        }
    }

    /**
     * 캐시가 존재하는(> 0B) 앱만 전체 선택합니다. 캐시가 0인 앱은 선택되지 않습니다.
     */
    fun selectAllApps() {
        internalState.update { current ->
            val selectablePackages = current.apps
                .asSequence()
                .filter { it.cacheBytes > 0L }
                .map { it.packageName }
                .toSet()
            current.copy(selectedPackages = selectablePackages)
        }
    }

    fun deselectAllApps() {
        internalState.update { current ->
            current.copy(selectedPackages = emptySet())
        }
    }

    /**
     * 현재 선택 상태와 무관하게 캐시 용량이 1MB 초과인 앱만 선택하고,
     * 1MB 이하인 앱은 모두 선택 해제합니다.
     */
    fun selectLargeCacheApps() {
        internalState.update { current ->
            val largeCachePackages = current.apps
                .asSequence()
                .filter { it.cacheBytes > LARGE_CACHE_THRESHOLD_BYTES }
                .map { it.packageName }
                .toSet()
            current.copy(selectedPackages = largeCachePackages)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            userPreferences.setThemeMode(mode)
        }
    }

    fun startAutoCleaning(): StartCleaningResult {
        val nowUsage = PermissionAndStorageHelper.hasUsageStatsPermission(appContext)
        val nowAccessibility = PermissionAndStorageHelper.isAccessibilityServiceEnabled(appContext)
        internalState.update {
            it.copy(
                hasUsageStatsPermission = nowUsage,
                hasAccessibilityPermission = nowAccessibility
            )
        }

        if (!nowAccessibility) {
            return StartCleaningResult.MissingAccessibilityPermission
        }

        if (CacheCleanerService.progressFlow.value.isRunning) {
            return StartCleaningResult.Started
        }

        val state = internalState.value
        val targets = state.apps
            .asSequence()
            .filter { (it.cacheBytes > 0L) && (it.packageName in state.selectedPackages) }
            .map { TargetApp(packageName = it.packageName, appName = it.appName) }
            .toList()

        if (targets.isEmpty()) {
            return StartCleaningResult.NoAppsSelected
        }

        val started = CacheCleanerService.startCleaning(targets)
        return if (started) {
            StartCleaningResult.Started
        } else {
            StartCleaningResult.MissingAccessibilityPermission
        }
    }

    fun stopAutoCleaning() {
        CacheCleanerService.stopCleaning()
    }

    sealed interface StartCleaningResult {
        data object Started : StartCleaningResult
        data object NoAppsSelected : StartCleaningResult
        data object MissingAccessibilityPermission : StartCleaningResult
    }

    companion object {
        // Android 파일시스템 빈 캐시 디렉토리 기본 블록(12~32KB)을 제외하고 실질적 캐시가 있는 앱 자동 선택 기준
        private const val MIN_AUTO_SELECT_CACHE_BYTES = 64L * 1024L

        // '캐시 용량이 큰 앱 선택' 기준: 1MB 초과 (1 * 1024 * 1024 bytes)
        const val LARGE_CACHE_THRESHOLD_BYTES = 1L * 1024L * 1024L
    }
}
