package com.oneclick.cleaner

import android.content.Intent
import android.os.Bundle
import android.text.format.Formatter
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.oneclick.cleaner.service.CacheCleanerService
import com.oneclick.cleaner.service.CleaningProgress
import com.oneclick.cleaner.ui.CleanerUiState
import com.oneclick.cleaner.ui.CleanerViewModel
import com.oneclick.cleaner.ui.theme.OneClickCleanerTheme
import com.oneclick.cleaner.ui.theme.ThemeMode
import com.oneclick.cleaner.util.AppCacheItem
import com.oneclick.cleaner.util.PermissionAndStorageHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class MainTab {
    HOME,
    SETTINGS,
}

enum class AppLanguageOption(val languageTag: String) {
    SYSTEM(""),
    KOREAN("ko"),
    ENGLISH("en"),
}

class MainActivity : AppCompatActivity() {

    private var showSplash by mutableStateOf(true)
    private var splashSessionId by mutableIntStateOf(0)
    private var wasStopped: Boolean = false
    private var skipNextStartSplash: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val skipFromIntent = intent?.getBooleanExtra(EXTRA_SKIP_SPLASH, false) == true
        showSplash = savedInstanceState?.getBoolean(STATE_SHOW_SPLASH, false) ?: !skipFromIntent

        if (showSplash) {
            CacheCleanerService.clearPendingFinishedEvent()
        }

        setContent {
            val cleanerViewModel: CleanerViewModel = viewModel()
            val uiState by cleanerViewModel.uiState.collectAsStateWithLifecycle()

            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                cleanerViewModel.onResumeCheck()
            }

            OneClickCleanerTheme(themeMode = uiState.themeMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    OneClickCleanerApp(
                        uiState = uiState,
                        onRefresh = cleanerViewModel::refreshPermissionsAndScan,
                        onToggleApp = cleanerViewModel::toggleAppSelection,
                        onSelectAll = cleanerViewModel::selectAllApps,
                        onDeselectAll = cleanerViewModel::deselectAllApps,
                        onSelectLargeCache = cleanerViewModel::selectLargeCacheApps,
                        onStartCleaning = {
                            val result = cleanerViewModel.startAutoCleaning()
                            if (result == CleanerViewModel.StartCleaningResult.Started) {
                                skipNextStartSplash = true
                            }
                            result
                        },
                        onStopCleaning = cleanerViewModel::stopAutoCleaning,
                        onConsumeCleaningFinished = cleanerViewModel::consumeCleaningFinishedEvent,
                        onThemeModeChange = cleanerViewModel::setThemeMode,
                        onLaunchExternalScreen = {
                            skipNextStartSplash = true
                        },
                    )

                    AnimatedVisibility(
                        visible = showSplash,
                        enter = EnterTransition.None,
                        exit = fadeOut(animationSpec = tween(durationMillis = 350)),
                    ) {
                        SplashScreen(sessionId = splashSessionId) {
                            showSplash = false
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_SKIP_SPLASH, false)) {
            skipNextStartSplash = true
            showSplash = false
        } else if ((intent.action == Intent.ACTION_MAIN) && intent.hasCategory(Intent.CATEGORY_LAUNCHER)) {
            skipNextStartSplash = false
        }
    }

    override fun onStart() {
        super.onStart()
        if (wasStopped) {
            wasStopped = false
            val progress = CacheCleanerService.progressFlow.value
            val isJustFinished = (progress.finishedEventId > 0L) &&
                ((System.currentTimeMillis() - progress.finishedEventId) < RECENT_FINISH_WINDOW_MS)
            val shouldSkip = skipNextStartSplash || progress.isRunning || isJustFinished
            skipNextStartSplash = false
            if (!shouldSkip) {
                CacheCleanerService.clearPendingFinishedEvent()
                splashSessionId++
                showSplash = true
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 외부 화면 이동이 onStop 없이 끝난 경우에도 다음 재진입 스플래시에 영향을 주지 않도록 초기화
        skipNextStartSplash = false
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            wasStopped = true
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_SHOW_SPLASH, showSplash)
    }

    companion object {
        const val EXTRA_SKIP_SPLASH = "com.oneclick.cleaner.EXTRA_SKIP_SPLASH"
        private const val STATE_SHOW_SPLASH = "state_show_splash"
        private const val RECENT_FINISH_WINDOW_MS = 10_000L
    }
}

@Composable
private fun SplashScreen(
    sessionId: Int,
    onSplashFinished: () -> Unit,
) {
    val fullTitle = stringResource(R.string.app_name)
    var visibleCount by remember(sessionId) { mutableIntStateOf(0) }

    LaunchedEffect(sessionId, fullTitle) {
        visibleCount = 0
        for (i in 1..fullTitle.length) {
            delay(65L)
            visibleCount = i
        }
        delay(600L)
        onSplashFinished()
    }

    val titleGradientBrush = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.secondary,
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.tertiary,
        ),
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = fullTitle.take(visibleCount),
            style = TextStyle(
                brush = titleGradientBrush,
                fontSize = 36.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OneClickCleanerApp(
    uiState: CleanerUiState,
    onRefresh: () -> Unit,
    onToggleApp: (String) -> Unit,
    onSelectAll: () -> Unit,
    onDeselectAll: () -> Unit,
    onSelectLargeCache: () -> Unit,
    onStartCleaning: () -> CleanerViewModel.StartCleaningResult,
    onStopCleaning: () -> Unit,
    onConsumeCleaningFinished: (Long) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onLaunchExternalScreen: () -> Unit,
) {
    val context = LocalContext.current
    val appVersionName = remember(context) {
        PermissionAndStorageHelper.getAppVersionName(context)
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var currentTab by rememberSaveable { mutableStateOf(MainTab.HOME) }

    // 정리 완료/중지 스낵바 알림 (1회 소비하여 재실행 시 이전 완료 메시지 중복 표시 방지)
    val completedMsgFormat = pluralStringResource(
        R.plurals.msg_cleaning_completed,
        uiState.cleaningProgress.completedCount,
        uiState.cleaningProgress.completedCount,
    )
    val stoppedMsg = stringResource(R.string.msg_cleaning_stopped)
    val selectOneMsg = stringResource(R.string.msg_select_at_least_one)

    LaunchedEffect(uiState.cleaningProgress.finishedEventId) {
        val eventId = uiState.cleaningProgress.finishedEventId
        if (eventId > 0L) {
            val message = if (uiState.cleaningProgress.wasStoppedByUser) {
                stoppedMsg
            } else {
                completedMsgFormat
            }
            onConsumeCleaningFinished(eventId)
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    if (uiState.cleaningProgress.isRunning) {
        CleaningProgressDialog(
            progress = uiState.cleaningProgress,
            onStop = onStopCleaning,
        )
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                expandedHeight = 68.dp,
                title = {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = when (currentTab) {
                                MainTab.HOME -> stringResource(R.string.home_title)
                                MainTab.SETTINGS -> stringResource(R.string.settings_title)
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.branding_with_version, appVersionName),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                letterSpacing = 0.25.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    if (currentTab == MainTab.HOME) {
                        IconButton(
                            onClick = onRefresh,
                            enabled = !uiState.isLoadingApps,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.btn_refresh_apps),
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                NavigationBarItem(
                    selected = currentTab == MainTab.HOME,
                    onClick = { currentTab = MainTab.HOME },
                    icon = {
                        Icon(
                            imageVector = if (currentTab == MainTab.HOME) Icons.Filled.Home else Icons.Outlined.Home,
                            contentDescription = stringResource(R.string.nav_home),
                        )
                    },
                    label = { Text(text = stringResource(R.string.nav_home)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                )
                NavigationBarItem(
                    selected = currentTab == MainTab.SETTINGS,
                    onClick = { currentTab = MainTab.SETTINGS },
                    icon = {
                        Icon(
                            imageVector = if (currentTab == MainTab.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.nav_settings),
                        )
                    },
                    label = { Text(text = stringResource(R.string.nav_settings)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                )
            }
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        when (currentTab) {
            MainTab.HOME -> HomeScreen(
                uiState = uiState,
                contentPadding = innerPadding,
                onOpenUsageSettings = {
                    onLaunchExternalScreen()
                    PermissionAndStorageHelper.openUsageAccessSettings(context)
                },
                onOpenAccessibilitySettings = {
                    onLaunchExternalScreen()
                    PermissionAndStorageHelper.openAccessibilitySettings(context)
                },
                onToggleApp = onToggleApp,
                onSelectAll = onSelectAll,
                onDeselectAll = onDeselectAll,
                onSelectLargeCache = onSelectLargeCache,
            ) {
                when (onStartCleaning()) {
                    CleanerViewModel.StartCleaningResult.Started -> Unit
                    CleanerViewModel.StartCleaningResult.NoAppsSelected -> {
                        coroutineScope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar(selectOneMsg)
                        }
                    }
                    CleanerViewModel.StartCleaningResult.MissingAccessibilityPermission -> {
                        onLaunchExternalScreen()
                        PermissionAndStorageHelper.openAccessibilitySettings(context)
                    }
                }
            }

            MainTab.SETTINGS -> SettingsScreen(
                uiState = uiState,
                contentPadding = innerPadding,
                onThemeModeChange = onThemeModeChange,
                onOpenUsageSettings = {
                    onLaunchExternalScreen()
                    PermissionAndStorageHelper.openUsageAccessSettings(context)
                },
                onOpenAccessibilitySettings = {
                    onLaunchExternalScreen()
                    PermissionAndStorageHelper.openAccessibilitySettings(context)
                },
                onLaunchExternalScreen = onLaunchExternalScreen,
            )
        }
    }
}

@Composable
private fun HomeScreen(
    uiState: CleanerUiState,
    contentPadding: PaddingValues,
    onOpenUsageSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onToggleApp: (String) -> Unit,
    onSelectAll: () -> Unit,
    onDeselectAll: () -> Unit,
    onSelectLargeCache: () -> Unit,
    onStartCleaningClick: () -> Unit,
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. 권한 미허용 시 원터치 이동 카드 배너 표시
        if (!uiState.allPermissionsGranted) {
            item(key = "permission_banner") {
                PermissionWarningBanner(
                    hasUsagePermission = uiState.hasUsageStatsPermission,
                    hasAccessibilityPermission = uiState.hasAccessibilityPermission,
                    onGrantUsageClick = onOpenUsageSettings,
                    onGrantAccessibilityClick = onOpenAccessibilitySettings,
                )
            }
        }

        // 2. 총 삭제 가능한 캐시 용량 요약 카드 및 '캐시 정리 시작' 버튼
        item(key = "summary_card") {
            CacheSummaryHeroCard(
                totalCacheFormatted = Formatter.formatFileSize(context, uiState.totalCacheBytes),
                selectedCount = uiState.selectedPackages.size,
                selectedCacheFormatted = Formatter.formatFileSize(context, uiState.selectedCacheBytes),
                hasUsagePermission = uiState.hasUsageStatsPermission,
                isCleaningEnabled = uiState.selectedPackages.isNotEmpty() && !uiState.isLoadingApps,
                onStartCleaningClick = onStartCleaningClick,
            )
        }

        // 3. 앱 목록 헤더 + '캐시 용량이 큰 앱 선택(>1MB)' + 전체 선택/해제 버튼
        if (uiState.apps.isNotEmpty()) {
            item(key = "list_header") {
                val allSelected = uiState.areAllCacheAppsSelected
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.section_app_list_title, uiState.apps.size),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = if (allSelected) onDeselectAll else onSelectAll,
                            enabled = uiState.hasSelectableCacheApps || uiState.selectedPackages.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    if (allSelected) R.string.action_deselect_all else R.string.action_select_all,
                                ),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalButton(
                            onClick = onSelectLargeCache,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Default.FilterList,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_select_large_cache),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }

        // 4. 로딩 / 빈 상태 / 앱 목록 아이템
        when {
            uiState.isLoadingApps -> {
                item(key = "loading_state") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Text(
                                text = stringResource(R.string.loading_apps),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            uiState.apps.isEmpty() -> {
                item(key = "empty_state") {
                    EmptyAppsCard()
                }
            }

            else -> {
                items(
                    items = uiState.apps,
                    key = { appItem -> appItem.packageName },
                ) { appItem ->
                    AppCacheRowCard(
                        item = appItem,
                        isSelected = appItem.packageName in uiState.selectedPackages,
                        formattedCache = Formatter.formatFileSize(context, appItem.cacheBytes),
                    ) {
                        onToggleApp(appItem.packageName)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionWarningBanner(
    hasUsagePermission: Boolean,
    hasAccessibilityPermission: Boolean,
    onGrantUsageClick: () -> Unit,
    onGrantAccessibilityClick: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column {
                    Text(
                        text = stringResource(R.string.perm_banner_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.perm_banner_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (!hasUsagePermission) {
                PermissionQuickActionRow(
                    icon = Icons.Default.DataUsage,
                    title = stringResource(R.string.perm_usage_title),
                    description = stringResource(R.string.perm_usage_desc),
                    isGranted = false,
                    buttonLabel = stringResource(R.string.btn_grant),
                    onClick = onGrantUsageClick,
                )
            }

            if (!hasAccessibilityPermission) {
                PermissionQuickActionRow(
                    icon = Icons.Default.AccessibilityNew,
                    title = stringResource(R.string.perm_accessibility_title),
                    description = stringResource(R.string.perm_accessibility_desc),
                    isGranted = false,
                    buttonLabel = stringResource(R.string.btn_grant),
                    onClick = onGrantAccessibilityClick,
                )
            }
        }
    }
}

@Composable
private fun PermissionQuickActionRow(
    icon: ImageVector,
    title: String,
    description: String,
    isGranted: Boolean,
    buttonLabel: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 상단 행: 아이콘 + 권한 이름(Modifier.weight(1f)) + 우측 상태 배지(한 줄 고정)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                PermissionStatusChip(isGranted = isGranted)
            }

            // 하단 행: 권한 설명(Modifier.weight(1f)) + 액션 버튼
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 46.dp),
                )

                if (isGranted) {
                    OutlinedButton(
                        onClick = onClick,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = buttonLabel,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                } else {
                    FilledTonalButton(
                        onClick = onClick,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Text(
                            text = buttonLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusChip(isGranted: Boolean) {
    val bgColor = if (isGranted) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = if (isGranted) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = bgColor,
    ) {
        Text(
            text = stringResource(
                if (isGranted) R.string.perm_status_granted else R.string.perm_status_denied,
            ),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = contentColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun CacheSummaryHeroCard(
    totalCacheFormatted: String,
    selectedCount: Int,
    selectedCacheFormatted: String,
    hasUsagePermission: Boolean,
    isCleaningEnabled: Boolean,
    onStartCleaningClick: () -> Unit,
) {
    val gradientBrush = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    )

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradientBrush)
                .padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.summary_total_cache_label),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = totalCacheFormatted,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (hasUsagePermission) {
                    pluralStringResource(
                        R.plurals.summary_selected_info,
                        selectedCount,
                        selectedCount,
                        selectedCacheFormatted,
                    )
                } else {
                    stringResource(R.string.usage_permission_required_hint)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = onStartCleaningClick,
                enabled = isCleaningEnabled,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                contentPadding = PaddingValues(vertical = 14.dp, horizontal = 24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Default.CleaningServices,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.btn_start_cleaning),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun AppCacheRowCard(
    item: AppCacheItem,
    isSelected: Boolean,
    formattedCache: String,
    onToggle: () -> Unit,
) {
    val isSelectable = item.cacheBytes > 0L

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = isSelectable, onClick = onToggle),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (item.icon != null) {
                Image(
                    bitmap = item.icon,
                    contentDescription = item.appName,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Android,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.appName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = formattedCache,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (item.cacheBytes > 0L) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false,
            )

            Spacer(modifier = Modifier.width(4.dp))

            Checkbox(
                checked = isSelected && isSelectable,
                onCheckedChange = { onToggle() },
                enabled = isSelectable,
            )
        }
    }
}

@Composable
private fun EmptyAppsCard() {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 36.dp, horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(42.dp),
            )
            Text(
                text = stringResource(R.string.empty_cache_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.empty_cache_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CleaningProgressDialog(
    progress: CleaningProgress,
    onStop: () -> Unit,
) {
    val fraction = if (progress.totalCount > 0) {
        (progress.currentIndex.toFloat() / progress.totalCount.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    AlertDialog(
        onDismissRequest = { /* 자동 진행 중 실수로 닫힘 방지 */ },
        title = {
            Text(
                text = stringResource(R.string.cleaning_in_progress_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.cleaning_current_app, progress.currentAppName),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50)),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text(
                        text = stringResource(
                            R.string.cleaning_progress_count,
                            progress.currentIndex,
                            progress.totalCount,
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = stringResource(R.string.cleaning_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onStop) {
                Text(
                    text = stringResource(R.string.btn_stop_cleaning),
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

@Composable
private fun SettingsScreen(
    uiState: CleanerUiState,
    contentPadding: PaddingValues,
    onThemeModeChange: (ThemeMode) -> Unit,
    onOpenUsageSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onLaunchExternalScreen: () -> Unit,
) {
    var currentLanguageOption by remember { mutableStateOf(resolveCurrentLanguageOption()) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        currentLanguageOption = resolveCurrentLanguageOption()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. 테마 설정 카드
        SettingsSectionCard(
            icon = Icons.Default.DarkMode,
            title = stringResource(R.string.settings_section_theme),
            subtitle = stringResource(R.string.settings_theme_desc),
        ) {
            SettingsRadioRow(
                label = stringResource(R.string.theme_system),
                selected = uiState.themeMode == ThemeMode.SYSTEM,
                onClick = { onThemeModeChange(ThemeMode.SYSTEM) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsRadioRow(
                label = stringResource(R.string.theme_light),
                selected = uiState.themeMode == ThemeMode.LIGHT,
                onClick = { onThemeModeChange(ThemeMode.LIGHT) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsRadioRow(
                label = stringResource(R.string.theme_dark),
                selected = uiState.themeMode == ThemeMode.DARK,
                onClick = { onThemeModeChange(ThemeMode.DARK) },
            )
        }

        // 2. 언어 설정 카드 (AppCompatDelegate.setApplicationLocales 사용)
        SettingsSectionCard(
            icon = Icons.Default.Language,
            title = stringResource(R.string.settings_section_language),
            subtitle = stringResource(R.string.settings_language_desc),
        ) {
            SettingsRadioRow(
                label = stringResource(R.string.lang_system),
                selected = currentLanguageOption == AppLanguageOption.SYSTEM,
                onClick = {
                    if (currentLanguageOption != AppLanguageOption.SYSTEM) {
                        currentLanguageOption = AppLanguageOption.SYSTEM
                        applyApplicationLanguage(AppLanguageOption.SYSTEM)
                    }
                },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsRadioRow(
                label = stringResource(R.string.lang_korean),
                selected = currentLanguageOption == AppLanguageOption.KOREAN,
                onClick = {
                    if (currentLanguageOption != AppLanguageOption.KOREAN) {
                        currentLanguageOption = AppLanguageOption.KOREAN
                        applyApplicationLanguage(AppLanguageOption.KOREAN)
                    }
                },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsRadioRow(
                label = stringResource(R.string.lang_english),
                selected = currentLanguageOption == AppLanguageOption.ENGLISH,
                onClick = {
                    if (currentLanguageOption != AppLanguageOption.ENGLISH) {
                        currentLanguageOption = AppLanguageOption.ENGLISH
                        applyApplicationLanguage(AppLanguageOption.ENGLISH)
                    }
                },
            )
        }

        // 3. 권한 관리 카드
        SettingsSectionCard(
            icon = Icons.Default.Security,
            title = stringResource(R.string.settings_section_permissions),
            subtitle = stringResource(R.string.settings_permissions_desc),
        ) {
            Column(
                modifier = Modifier.padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PermissionQuickActionRow(
                    icon = Icons.Default.DataUsage,
                    title = stringResource(R.string.perm_usage_title),
                    description = stringResource(R.string.perm_usage_desc),
                    isGranted = uiState.hasUsageStatsPermission,
                    buttonLabel = stringResource(
                        if (uiState.hasUsageStatsPermission) R.string.btn_open_settings else R.string.btn_grant,
                    ),
                    onClick = onOpenUsageSettings,
                )
                PermissionQuickActionRow(
                    icon = Icons.Default.AccessibilityNew,
                    title = stringResource(R.string.perm_accessibility_title),
                    description = stringResource(R.string.perm_accessibility_desc),
                    isGranted = uiState.hasAccessibilityPermission,
                    buttonLabel = stringResource(
                        if (uiState.hasAccessibilityPermission) R.string.btn_open_settings else R.string.btn_grant,
                    ),
                    onClick = onOpenAccessibilitySettings,
                )
            }
        }

        // 4. GitHub 저장소 링크 카드
        val uriHandler = LocalUriHandler.current
        val githubUrl = stringResource(R.string.github_repo_url)
        GitHubLinkCard(
            onOpenGitHub = {
                onLaunchExternalScreen()
                runCatching { uriHandler.openUri(githubUrl) }
            },
        )
    }
}

@Composable
private fun GitHubLinkCard(
    onOpenGitHub: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onOpenGitHub),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_github),
                    contentDescription = stringResource(R.string.settings_section_github),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_section_github),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.settings_github_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            FilledTonalButton(
                onClick = onOpenGitHub,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
            ) {
                Text(
                    text = stringResource(R.string.btn_open_github),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingsRadioRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton,
            )
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
        RadioButton(
            selected = selected,
            onClick = null,
        )
    }
}

private fun resolveCurrentLanguageOption(): AppLanguageOption {
    val locales = AppCompatDelegate.getApplicationLocales()
    if (locales.isEmpty) return AppLanguageOption.SYSTEM
    val primaryLang = locales[0]?.language.orEmpty()
    return when {
        primaryLang.startsWith("ko", ignoreCase = true) -> AppLanguageOption.KOREAN
        primaryLang.startsWith("en", ignoreCase = true) -> AppLanguageOption.ENGLISH
        else -> AppLanguageOption.SYSTEM
    }
}

private fun applyApplicationLanguage(option: AppLanguageOption) {
    val targetLocales = if (option == AppLanguageOption.SYSTEM) {
        LocaleListCompat.getEmptyLocaleList()
    } else {
        LocaleListCompat.forLanguageTags(option.languageTag)
    }
    AppCompatDelegate.setApplicationLocales(targetLocales)
}
