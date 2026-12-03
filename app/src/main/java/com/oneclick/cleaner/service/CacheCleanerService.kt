package com.oneclick.cleaner.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.oneclick.cleaner.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class TargetApp(
    val packageName: String,
    val appName: String,
)

data class CleaningProgress(
    val isRunning: Boolean = false,
    val currentAppName: String = "",
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val completedCount: Int = 0,
    val finishedEventId: Long = 0L,
    val wasStoppedByUser: Boolean = false
)

class CacheCleanerService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var cleaningJob: Job? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // 실제 노드 탐색과 클릭 시퀀스는 cleaningJob 코루틴 루프에서
        // rootInActiveWindow를 주기적으로 검사하여 이벤트 누락 없이 안정적으로 제어합니다.
    }

    override fun onInterrupt() {
        stopCleaningInternal()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        stopCleaningInternal()
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun runSequentialCleaning(targets: List<TargetApp>) {
        if (targets.isEmpty()) return
        cleaningJob?.cancel()

        cleaningJob = serviceScope.launch {
            var processed = 0
            try {
                _progressFlow.value = CleaningProgress(
                    isRunning = true,
                    currentAppName = targets.first().appName,
                    currentIndex = 1,
                    totalCount = targets.size
                )

                for ((index, target) in targets.withIndex()) {
                    _progressFlow.update {
                        it.copy(
                            isRunning = true,
                            currentAppName = target.appName,
                            currentIndex = index + 1,
                            totalCount = targets.size
                        )
                    }

                    cleanSingleApp(target.packageName)
                    processed++
                    delay(280L)
                }

                returnToMainApp()
                _progressFlow.value = CleaningProgress(
                    isRunning = false,
                    completedCount = processed,
                    totalCount = targets.size,
                    finishedEventId = System.currentTimeMillis(),
                    wasStoppedByUser = false
                )
            } catch (e: CancellationException) {
                returnToMainApp()
                _progressFlow.value = CleaningProgress(
                    isRunning = false,
                    completedCount = processed,
                    totalCount = targets.size,
                    finishedEventId = System.currentTimeMillis(),
                    wasStoppedByUser = true
                )
                throw e
            }
        }
    }

    private suspend fun cleanSingleApp(targetPackage: String) {
        // 1. 대상 앱의 시스템 '앱 정보(App Info)' 화면 실행
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", targetPackage, null)
        ).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
        }
        startActivity(intent)
        delay(450L)

        var openedStorageSubScreen = false
        var alreadyOnStorageScreen = false
        var scrolledOnce = false

        // 2. "저장공간 / Storage / 저장공간 및 캐시" 항목 탐색 및 클릭 (최대 약 4.5초)
        for (attempt in 0 until 15) {
            val root = activeSettingsRoot()
            if (root != null) {
                // 이미 캐시 삭제 버튼이 보이는 화면이라면 바로 다음 단계로 진행
                if (findNodeMatching(root, ::isClearCacheText) != null) {
                    alreadyOnStorageScreen = true
                    break
                }

                val storageNode = findNodeMatching(root, ::isStorageMenuText)
                val clickableStorage = storageNode?.let(::findClickableAncestor)
                if (clickableStorage != null) {
                    clickableStorage.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    openedStorageSubScreen = true
                    break
                }

                // 작은 화면에서 저장공간 항목이 아래에 가려져 있을 경우 1회 스크롤
                if ((attempt == 5) && !scrolledOnce) {
                    findScrollableNode(root)?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                    scrolledOnce = true
                }
            }
            delay(300L)
        }

        // 3. "캐시 삭제 / Clear cache" 버튼 탐색 및 클릭 (최대 약 3.8초)
        if (openedStorageSubScreen || alreadyOnStorageScreen) {
            delay(350L)
            var scrolledClearCache = false
            for (attempt in 0 until 15) {
                val root = activeSettingsRoot()
                if (root != null) {
                    val clearCacheNode = findNodeMatching(root, ::isClearCacheText)
                    if (clearCacheNode != null) {
                        val buttonNode = findButtonOrClickableAncestor(clearCacheNode)
                        if (buttonNode.isEnabled && clearCacheNode.isEnabled) {
                            buttonNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                            delay(400L)
                        }
                        // 이미 비활성화(캐시 0B)된 경우에도 즉시 대기 종료
                        break
                    }

                    // 작은 화면에서 캐시 삭제 버튼이 스크롤 아래에 있을 경우 1회 스크롤
                    if ((attempt == 5) && !scrolledClearCache) {
                        findScrollableNode(root)?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                        scrolledClearCache = true
                    }
                }
                delay(250L)
            }
        }

        // 4. 뒤로가기로 설정 화면 정리 후 복귀
        if (openedStorageSubScreen) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            delay(300L)
        }
        performGlobalAction(GLOBAL_ACTION_BACK)
    }

    private fun activeSettingsRoot(): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        val rootPkg = root.packageName?.toString().orEmpty()
        // 우리 앱 화면이 아닌 시스템 설정 화면만 탐색
        if (rootPkg == packageName) return null
        return root
    }

    private fun returnToMainApp() {
        runCatching {
            val mainIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
            }
            startActivity(mainIntent)
        }
    }

    private fun stopCleaningInternal() {
        cleaningJob?.cancel()
        cleaningJob = null
    }

    /**
     * 기기 시스템 언어가 한국어 또는 영어일 때 모두 인식하도록 유연하게 매칭합니다.
     */
    private fun isStorageMenuText(rawText: String): Boolean {
        val normalized = rawText.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty() || normalized.length > 40) return false

        // 데이터/캐시 삭제 버튼 텍스트와 혼동 방지
        if (normalized.contains("clear") || normalized.contains("삭제") || normalized.contains("지우기")) {
            return false
        }

        return normalized in STORAGE_EXACT_KEYWORDS ||
            STORAGE_PREFIX_KEYWORDS.any { normalized.startsWith(it) }
    }

    /**
     * "캐시 삭제 / Clear cache" 버튼만 정확히 인식하고,
     * "데이터 삭제 / 저장공간 지우기 / Clear data / Clear storage"는 절대 클릭하지 않습니다.
     */
    private fun isClearCacheText(rawText: String): Boolean {
        val normalized = rawText.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty() || normalized.length > 35) return false

        // 데이터 초기화 관련 키워드 원천 차단
        if (FORBIDDEN_DATA_KEYWORDS.any { normalized.contains(it) }) {
            return false
        }

        return CLEAR_CACHE_KEYWORDS.any { keyword ->
            normalized == keyword || normalized.contains(keyword)
        }
    }

    private fun findNodeMatching(
        node: AccessibilityNodeInfo?,
        predicate: (String) -> Boolean
    ): AccessibilityNodeInfo? {
        if (node == null) return null

        val text = node.text?.toString().orEmpty()
        val contentDesc = node.contentDescription?.toString().orEmpty()

        if ((text.isNotBlank() && predicate(text)) ||
            (contentDesc.isNotBlank() && predicate(contentDesc))
        ) {
            return node
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            findNodeMatching(child, predicate)?.let { return it }
        }
        return null
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 6) {
            if (current.isClickable && current.isEnabled) {
                return current
            }
            current = current.parent
            depth++
        }
        return null
    }

    private fun findButtonOrClickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 5) {
            if (current.isClickable) {
                return current
            }
            current = current.parent
            depth++
        }
        return node
    }

    private fun findScrollableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findScrollableNode(child)
            if (found != null) return found
        }
        return null
    }

    companion object {
        @Volatile
        private var instance: CacheCleanerService? = null

        private val _progressFlow = MutableStateFlow(CleaningProgress())
        val progressFlow: StateFlow<CleaningProgress> = _progressFlow.asStateFlow()

        private val STORAGE_EXACT_KEYWORDS = setOf(
            // 한국어
            "저장공간",
            "저장 공간",
            "저장공간 및 캐시",
            "저장 공간 및 캐시",
            "저장소",
            "스토리지",
            // 영어
            "storage",
            "storage & cache",
            "storage and cache",
            "storage usage"
        )

        private val STORAGE_PREFIX_KEYWORDS = listOf(
            "저장공간",
            "저장 공간",
            "storage & cache",
            "storage and cache",
            "storage usage"
        )

        private val CLEAR_CACHE_KEYWORDS = listOf(
            // 한국어
            "캐시 삭제",
            "캐시 지우기",
            "캐시 비우기",
            // 영어
            "clear cache"
        )

        private val FORBIDDEN_DATA_KEYWORDS = listOf(
            "데이터",
            "저장공간 지우기",
            "저장공간 관리",
            "data",
            "clear storage",
            "manage space",
            "manage storage"
        )

        fun startCleaning(targets: List<TargetApp>): Boolean {
            val service = instance ?: return false
            service.runSequentialCleaning(targets)
            return true
        }

        fun stopCleaning() {
            instance?.stopCleaningInternal()
        }
    }
}
