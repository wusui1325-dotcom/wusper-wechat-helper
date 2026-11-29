package com.wusper.wechathelper

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.wusper.wechathelper.ai.ByokAiClient
import com.wusper.wechathelper.collector.CollectorForegroundService
import com.wusper.wechathelper.collector.HiddenWeChatEngine
import com.wusper.wechathelper.collector.WeChatNotificationCollectorService
import com.wusper.wechathelper.model.AiReport
import com.wusper.wechathelper.model.ChatMessage
import com.wusper.wechathelper.model.ChatSource
import com.wusper.wechathelper.model.CollectorChannel
import com.wusper.wechathelper.model.ProviderCatalog
import com.wusper.wechathelper.model.SourceType
import com.wusper.wechathelper.ui.components.StreamlinedCardShape
import com.wusper.wechathelper.ui.components.StreamlinedOutlineButton
import com.wusper.wechathelper.ui.screens.BriefingTab
import com.wusper.wechathelper.ui.screens.ReportsTab
import com.wusper.wechathelper.ui.screens.SettingsTab
import com.wusper.wechathelper.ui.screens.SourcesTab
import com.wusper.wechathelper.ui.theme.WusperMonochromeTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class NavTab(val label: String, val icon: ImageVector) {
    BRIEFING("總覽", Icons.Outlined.AutoAwesome),
    SOURCES("來源", Icons.Outlined.Forum),
    REPORTS("歷史", Icons.Outlined.History),
    SETTINGS("設定", Icons.Outlined.Tune)
}

class MainActivity : ComponentActivity() {

    private var notificationGrantedState = mutableStateOf(false)

    private val postNotifLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            CollectorForegroundService.start(applicationContext)
        } else {
            Toast.makeText(this, "未授予通知權限，背景保活通知可能無法顯示", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        notificationGrantedState.value = WeChatNotificationCollectorService.isPermissionGranted(this)

        if (WusperWeChatApp.instance.configStore.hiddenEngineEnabled.value) {
            HiddenWeChatEngine.startHidden(applicationContext)
        }
        if (WusperWeChatApp.instance.configStore.foregroundKeepAlive.value) {
            startKeepAliveSafely()
        }

        setContent {
            val darkTheme by WusperWeChatApp.instance.configStore.darkTheme.collectAsState()
            WusperMonochromeTheme(darkTheme = darkTheme) {
                val bgColor = MaterialTheme.colorScheme.background.toArgb()
                SideEffect {
                    window.statusBarColor = bgColor
                    window.navigationBarColor = bgColor
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    controller.isAppearanceLightStatusBars = !darkTheme
                    controller.isAppearanceLightNavigationBars = !darkTheme
                }
                WusperMainApp(
                    notificationGranted = notificationGrantedState.value,
                    onOpenNotificationSettings = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    onStartKeepAlive = { startKeepAliveSafely() },
                    onStopKeepAlive = { CollectorForegroundService.stop(applicationContext) }
                )
            }
        }
    }

    private fun startKeepAliveSafely() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                postNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        CollectorForegroundService.start(applicationContext)
    }

    override fun onResume() {
        super.onResume()
        notificationGrantedState.value = WeChatNotificationCollectorService.isPermissionGranted(this)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WusperMainApp(
    notificationGranted: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onStartKeepAlive: () -> Unit,
    onStopKeepAlive: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = WusperWeChatApp.instance.database
    val store = WusperWeChatApp.instance.configStore

    val changeTick by db.changeTick.collectAsState()
    val aiConfig by store.aiConfig.collectAsState()
    val darkTheme by store.darkTheme.collectAsState()
    val hiddenEnabled by store.hiddenEngineEnabled.collectAsState()
    val keepAliveEnabled by store.foregroundKeepAlive.collectAsState()
    val hiddenState by HiddenWeChatEngine.state.collectAsState()
    val hiddenDetail by HiddenWeChatEngine.statusDetail.collectAsState()

    var currentTab by remember { mutableIntStateOf(0) }
    var selectedSourceId by remember { mutableStateOf<String?>(null) }
    var includeReadContext by remember { mutableStateOf(false) }
    var showQrModal by remember { mutableStateOf(false) }

    var activeAiJob by remember { mutableStateOf<Job?>(null) }
    val isGenerating = activeAiJob != null
    var errorBanner by remember { mutableStateOf<String?>(null) }
    var cachedModels by remember(aiConfig.providerId) {
        mutableStateOf(store.getCachedModels(aiConfig.providerId))
    }
    var isFetchingModels by remember { mutableStateOf(false) }
    var isTestingConnection by remember { mutableStateOf(false) }
    var settingsStatus by remember { mutableStateOf<String?>(null) }

    // Offload all SQLite queries to Dispatchers.IO so UI stays 100% jank-free
    val sources by produceState(initialValue = emptyList<ChatSource>(), changeTick) {
        value = withContext(Dispatchers.IO) { db.getSources() }
    }
    val totalUnread by produceState(initialValue = 0, changeTick) {
        value = withContext(Dispatchers.IO) { db.getTotalUnreadCount(excludeMuted = true) }
    }
    val reports by produceState(initialValue = emptyList<AiReport>(), changeTick) {
        value = withContext(Dispatchers.IO) { db.getReports() }
    }

    val latestGlobalReport = remember(reports) {
        reports.firstOrNull { it.scopeType == "ALL_UNREAD" || it.scopeType == "FOLLOW_UP" }
            ?: reports.firstOrNull()
    }
    val selectedSource: ChatSource? = remember(sources, selectedSourceId) {
        selectedSourceId?.let { id -> sources.firstOrNull { it.id == id } }
    }
    val selectedSourceMessages by produceState(
        initialValue = emptyList<ChatMessage>(),
        changeTick,
        selectedSourceId,
        includeReadContext
    ) {
        value = selectedSourceId?.let { id ->
            withContext(Dispatchers.IO) {
                db.getMessagesForSource(id, unreadOnly = !includeReadContext)
            }
        } ?: emptyList()
    }
    val selectedSourceReport: AiReport? = remember(reports, selectedSourceId) {
        selectedSourceId?.let { id -> reports.firstOrNull { it.sourceId == id } }
    }

    fun cancelActiveAi() {
        activeAiJob?.cancel()
        activeAiJob = null
        Toast.makeText(context, "已停止 AI 生成", Toast.LENGTH_SHORT).show()
    }

    fun openSourceSmart(src: ChatSource?) {
        errorBanner = null
        selectedSourceId = src?.id
        // If user opens a source with 0 unread messages, automatically include read history so screen isn't empty
        if (src != null) {
            includeReadContext = (src.unreadCount == 0)
        }
    }

    LaunchedEffect(hiddenEnabled) {
        if (hiddenEnabled) {
            HiddenWeChatEngine.startHidden(context)
        }
    }

    if (showQrModal) {
        HiddenWeChatQrModal(
            onDismiss = { showQrModal = false },
            onReload = { HiddenWeChatEngine.reload(context) }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Invisible 1dp background host keeps HiddenWeChatEngine WebView attached to the window
        // so Chromium never freezes JS timers or webwxsync while hidden from the user.
        if (hiddenEnabled && !showQrModal) {
            val hiddenWebView = remember { HiddenWeChatEngine.ensureInitialized(context) }
            AndroidView(
                modifier = Modifier
                    .size(1.dp)
                    .alpha(0f),
                factory = { ctx ->
                    (hiddenWebView.parent as? ViewGroup)?.removeView(hiddenWebView)
                    FrameLayout(ctx).apply {
                        addView(
                            hiddenWebView,
                            FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                }
            )
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = NavTab.entries[currentTab].icon,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Wusper 微信助手",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.background,
                        tonalElevation = 0.dp
                    ) {
                        NavTab.entries.forEachIndexed { idx, tab ->
                            NavigationBarItem(
                                selected = currentTab == idx,
                                onClick = {
                                    currentTab = idx
                                    if (idx != 1) selectedSourceId = null
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label, modifier = Modifier.size(20.dp)) },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (NavTab.entries[currentTab]) {
                    NavTab.BRIEFING -> BriefingTab(
                        sources = sources,
                        totalUnread = totalUnread,
                        hiddenState = hiddenState,
                        notificationGranted = notificationGranted,
                        aiConfig = aiConfig,
                        latestReport = latestGlobalReport,
                        isGenerating = isGenerating,
                        errorBanner = errorBanner,
                        onSummarizeAllUnread = {
                            activeAiJob?.cancel()
                            activeAiJob = scope.launch {
                                try {
                                    errorBanner = null
                                    val unreadMsgs = withContext(Dispatchers.IO) {
                                        db.getAllUnreadMessages(excludeMuted = true)
                                    }
                                    if (unreadMsgs.isEmpty()) {
                                        errorBanner = "目前沒有未讀訊息可總結。"
                                        return@launch
                                    }
                                    val (sys, usr) = ByokAiClient.buildGlobalBriefingPrompts(unreadMsgs)
                                    val res = ByokAiClient.generate(aiConfig, sys, usr)
                                    res.onSuccess { out ->
                                        withContext(Dispatchers.IO) {
                                            db.saveReport(
                                                scopeType = "ALL_UNREAD",
                                                sourceId = null,
                                                sourceName = "全部未讀匯報（${unreadMsgs.groupBy { it.sourceId }.size} 個來源）",
                                                modelName = out.modelUsed,
                                                promptSummary = "全局未讀摘要",
                                                markdownContent = out.content,
                                                thinkingContent = out.thinking,
                                                messageCount = unreadMsgs.size,
                                                durationMs = out.durationMs
                                            )
                                        }
                                    }.onFailure { err ->
                                        errorBanner = err.message ?: "AI 生成失敗"
                                    }
                                } catch (_: CancellationException) {
                                    // User cancelled
                                } finally {
                                    activeAiJob = null
                                }
                            }
                        },
                        onCancelGeneration = { cancelActiveAi() },
                        onMarkAllRead = {
                            scope.launch(Dispatchers.IO) { db.markAllRead() }
                            Toast.makeText(context, "已全部標記為已讀", Toast.LENGTH_SHORT).show()
                        },
                        onOpenSourceDeepDive = { src ->
                            openSourceSmart(src)
                            currentTab = 1
                        },
                        onAskFollowUp = { question ->
                            activeAiJob?.cancel()
                            activeAiJob = scope.launch {
                                try {
                                    errorBanner = null
                                    val unreadMsgs = withContext(Dispatchers.IO) {
                                        db.getAllUnreadMessages(excludeMuted = true)
                                    }
                                    val (sys, usr) = ByokAiClient.buildFollowUpPrompts(
                                        contextTitle = "全部未讀訊息",
                                        messages = unreadMsgs,
                                        previousReport = latestGlobalReport?.markdownContent.orEmpty(),
                                        question = question
                                    )
                                    val res = ByokAiClient.generate(aiConfig, sys, usr)
                                    res.onSuccess { out ->
                                        withContext(Dispatchers.IO) {
                                            db.saveReport(
                                                scopeType = "FOLLOW_UP",
                                                sourceId = null,
                                                sourceName = "追問：${question.take(24)}",
                                                modelName = out.modelUsed,
                                                promptSummary = question,
                                                markdownContent = out.content,
                                                thinkingContent = out.thinking,
                                                messageCount = unreadMsgs.size,
                                                durationMs = out.durationMs
                                            )
                                        }
                                    }.onFailure { err ->
                                        errorBanner = err.message ?: "追問失敗"
                                    }
                                } catch (_: CancellationException) {
                                } finally {
                                    activeAiJob = null
                                }
                            }
                        },
                        onOpenQrLogin = { showQrModal = true },
                        onOpenSettings = { currentTab = 3 },
                        onSeedDemo = {
                            scope.launch(Dispatchers.IO) { db.seedDemoUnreadMessages() }
                            Toast.makeText(context, "已載入示範未讀訊息", Toast.LENGTH_SHORT).show()
                        }
                    )

                    NavTab.SOURCES -> SourcesTab(
                        sources = sources,
                        selectedSource = selectedSource,
                        selectedSourceMessages = selectedSourceMessages,
                        selectedSourceReport = selectedSourceReport,
                        includeReadContext = includeReadContext,
                        isGenerating = isGenerating,
                        errorBanner = errorBanner,
                        onSelectSource = { src -> openSourceSmart(src) },
                        onToggleIncludeRead = { includeReadContext = it },
                        onAnalyzeSource = { src, includeRead ->
                            activeAiJob?.cancel()
                            activeAiJob = scope.launch {
                                try {
                                    errorBanner = null
                                    val msgs = withContext(Dispatchers.IO) {
                                        db.getMessagesForSource(src.id, unreadOnly = !includeRead)
                                    }
                                    if (msgs.isEmpty()) {
                                        errorBanner = "此來源沒有可分析的訊息。"
                                        return@launch
                                    }
                                    val (sys, usr) = ByokAiClient.buildGroupDeepDivePrompts(src, msgs, includeRead)
                                    val res = ByokAiClient.generate(aiConfig, sys, usr)
                                    res.onSuccess { out ->
                                        withContext(Dispatchers.IO) {
                                            db.saveReport(
                                                scopeType = "SINGLE_SOURCE",
                                                sourceId = src.id,
                                                sourceName = "${src.name} · 群組詳解",
                                                modelName = out.modelUsed,
                                                promptSummary = if (includeRead) "含歷史詳解" else "未讀詳解",
                                                markdownContent = out.content,
                                                thinkingContent = out.thinking,
                                                messageCount = msgs.size,
                                                durationMs = out.durationMs
                                            )
                                        }
                                    }.onFailure { err ->
                                        errorBanner = err.message ?: "詳解失敗"
                                    }
                                } catch (_: CancellationException) {
                                } finally {
                                    activeAiJob = null
                                }
                            }
                        },
                        onCancelGeneration = { cancelActiveAi() },
                        onAskSourceFollowUp = { src, question ->
                            activeAiJob?.cancel()
                            activeAiJob = scope.launch {
                                try {
                                    errorBanner = null
                                    val msgs = withContext(Dispatchers.IO) {
                                        db.getMessagesForSource(src.id, unreadOnly = !includeReadContext)
                                    }
                                    val (sys, usr) = ByokAiClient.buildFollowUpPrompts(
                                        contextTitle = src.name,
                                        messages = msgs,
                                        previousReport = selectedSourceReport?.markdownContent.orEmpty(),
                                        question = question
                                    )
                                    val res = ByokAiClient.generate(aiConfig, sys, usr)
                                    res.onSuccess { out ->
                                        withContext(Dispatchers.IO) {
                                            db.saveReport(
                                                scopeType = "SINGLE_SOURCE",
                                                sourceId = src.id,
                                                sourceName = "${src.name} · 追問：${question.take(18)}",
                                                modelName = out.modelUsed,
                                                promptSummary = question,
                                                markdownContent = out.content,
                                                thinkingContent = out.thinking,
                                                messageCount = msgs.size,
                                                durationMs = out.durationMs
                                            )
                                        }
                                    }.onFailure { err ->
                                        errorBanner = err.message ?: "追問失敗"
                                    }
                                } catch (_: CancellationException) {
                                } finally {
                                    activeAiJob = null
                                }
                            }
                        },
                        onMarkSourceRead = { id ->
                            scope.launch(Dispatchers.IO) { db.markSourceRead(id) }
                            Toast.makeText(context, "已標記此來源為已讀", Toast.LENGTH_SHORT).show()
                        },
                        onToggleMute = { id ->
                            scope.launch(Dispatchers.IO) { db.toggleSourceMute(id) }
                        },
                        onDeleteSource = { id ->
                            scope.launch(Dispatchers.IO) { db.deleteSource(id) }
                            Toast.makeText(context, "已刪除此來源紀錄", Toast.LENGTH_SHORT).show()
                        },
                        onImportManualChat = { sourceName, isGroup, raw ->
                            scope.launch {
                                val count = withContext(Dispatchers.IO) {
                                    val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
                                    var c = 0
                                    val now = System.currentTimeMillis()
                                    lines.forEachIndexed { idx, line ->
                                        val match = Regex("^([^:：]{1,28})[:：]\\s*(.+)$").find(line)
                                        val sender = if (match != null) match.groupValues[1].trim() else sourceName
                                        val body = if (match != null) match.groupValues[2].trim() else line
                                        val ok = db.ingestMessage(
                                            sourceId = "",
                                            sourceName = sourceName,
                                            sourceType = if (isGroup) SourceType.GROUP else SourceType.DIRECT,
                                            senderName = sender,
                                            content = body,
                                            timestamp = now - (lines.size - idx) * 1000L,
                                            channel = CollectorChannel.MANUAL_IMPORT
                                        )
                                        if (ok) c++
                                    }
                                    c
                                }
                                Toast.makeText(context, "已匯入 $count 條訊息至 $sourceName", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onSeedDemo = {
                            scope.launch(Dispatchers.IO) { db.seedDemoUnreadMessages() }
                            Toast.makeText(context, "已載入示範未讀訊息", Toast.LENGTH_SHORT).show()
                        }
                    )

                    NavTab.REPORTS -> ReportsTab(
                        reports = reports,
                        onDeleteReport = { id ->
                            scope.launch(Dispatchers.IO) { db.deleteReport(id) }
                        },
                        onClearAllReports = {
                            scope.launch(Dispatchers.IO) { db.clearAllReports() }
                            Toast.makeText(context, "已清空歷史報告", Toast.LENGTH_SHORT).show()
                        }
                    )

                    NavTab.SETTINGS -> SettingsTab(
                        config = aiConfig,
                        cachedModels = cachedModels,
                        isFetchingModels = isFetchingModels,
                        isTestingConnection = isTestingConnection,
                        statusMessage = settingsStatus,
                        hiddenState = hiddenState,
                        hiddenDetail = hiddenDetail,
                        hiddenEnabled = hiddenEnabled,
                        keepAliveEnabled = keepAliveEnabled,
                        notificationGranted = notificationGranted,
                        darkTheme = darkTheme,
                        onSelectProvider = { providerId ->
                            val preset = ProviderCatalog.findById(providerId)
                            val savedKey = store.getSavedKeyForProvider(providerId)
                            val updated = aiConfig.copy(
                                providerId = preset.id,
                                baseUrl = preset.baseUrl,
                                apiStyle = preset.apiStyle,
                                apiKey = savedKey,
                                modelId = preset.defaultModel.ifBlank { aiConfig.modelId },
                                maxTokens = maxOf(aiConfig.maxTokens, preset.defaultMaxTokens)
                            )
                            store.saveAiConfig(updated)
                            cachedModels = store.getCachedModels(providerId)
                            settingsStatus = "已切換至 ${preset.displayName}"
                        },
                        onUpdateConfig = { store.saveAiConfig(it) },
                        onFetchModels = {
                            scope.launch {
                                isFetchingModels = true
                                settingsStatus = "正在從 ${aiConfig.baseUrl} 拉取模型清單…"
                                val res = ByokAiClient.fetchModels(aiConfig)
                                isFetchingModels = false
                                res.onSuccess { list ->
                                    store.saveCachedModels(aiConfig.providerId, list)
                                    cachedModels = list
                                    if (aiConfig.modelId.isBlank() && list.isNotEmpty()) {
                                        store.saveAiConfig(aiConfig.copy(modelId = list.first()))
                                    }
                                    settingsStatus = "成功拉取 ${list.size} 個模型！可點右側「選模型」挑選。"
                                }.onFailure { err ->
                                    settingsStatus = err.message ?: "模型拉取失敗"
                                }
                            }
                        },
                        onTestConnection = {
                            scope.launch {
                                isTestingConnection = true
                                settingsStatus = "正在測試模型連線…"
                                val res = ByokAiClient.generate(
                                    config = aiConfig,
                                    systemPrompt = "請只回覆 OK。",
                                    userPrompt = "連線測試"
                                )
                                isTestingConnection = false
                                res.onSuccess { out ->
                                    settingsStatus = "連線成功（${"%.1f".format(out.durationMs / 1000.0)}s）！模型 ${out.modelUsed} 回應：${out.content.take(40)}"
                                }.onFailure { err ->
                                    settingsStatus = "連線失敗：${err.message}"
                                }
                            }
                        },
                        onToggleHiddenEngine = { enabled ->
                            store.setHiddenEngineEnabled(enabled)
                            if (enabled) HiddenWeChatEngine.startHidden(context)
                        },
                        onOpenQrLogin = { showQrModal = true },
                        onReloadHiddenEngine = { HiddenWeChatEngine.reload(context) },
                        onClearHiddenSession = {
                            HiddenWeChatEngine.clearSession(context)
                            Toast.makeText(context, "已清除隱形引擎工作階段", Toast.LENGTH_SHORT).show()
                        },
                        onOpenNotificationSettings = onOpenNotificationSettings,
                        onToggleKeepAlive = { enabled ->
                            store.setForegroundKeepAlive(enabled)
                            if (enabled) onStartKeepAlive() else onStopKeepAlive()
                        },
                        onToggleDarkTheme = { store.setDarkTheme(it) },
                        onExportJson = { db.exportAllAsJson() },
                        onSeedDemo = {
                            scope.launch(Dispatchers.IO) { db.seedDemoUnreadMessages() }
                            Toast.makeText(context, "已載入示範未讀訊息", Toast.LENGTH_SHORT).show()
                        },
                        onClearAllMessages = {
                            scope.launch(Dispatchers.IO) { db.clearAllMessages() }
                            Toast.makeText(context, "已清空本機訊息庫", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun HiddenWeChatQrModal(
    onDismiss: () -> Unit,
    onReload: () -> Unit
) {
    val context = LocalContext.current
    val webView = remember { HiddenWeChatEngine.ensureInitialized(context) }

    DisposableEffect(Unit) {
        HiddenWeChatEngine.startHidden(context)
        onDispose {
            (webView.parent as? ViewGroup)?.removeView(webView)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            shape = StreamlinedCardShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("隱形桌面版微信登入", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StreamlinedOutlineButton(
                            text = "重整",
                            icon = Icons.Outlined.Refresh,
                            onClick = onReload
                        )
                        StreamlinedOutlineButton(
                            text = "隱藏",
                            icon = Icons.Outlined.Close,
                            onClick = onDismiss
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "掃碼完成後點右上角「隱藏」，引擎即退回 1dp 透明背景常駐運行。若帳號受騰訊網頁版限制，請同時開啟「系統通知層收集」無縫替代。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    shape = StreamlinedCardShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            (webView.parent as? ViewGroup)?.removeView(webView)
                            FrameLayout(ctx).apply {
                                addView(
                                    webView,
                                    FrameLayout.LayoutParams(
                                        FrameLayout.LayoutParams.MATCH_PARENT,
                                        FrameLayout.LayoutParams.MATCH_PARENT
                                    )
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}
