package com.wusper.wechathelper.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wusper.wechathelper.model.AiConfig
import com.wusper.wechathelper.model.HiddenEngineState
import com.wusper.wechathelper.model.ProviderCatalog
import com.wusper.wechathelper.model.ReasoningEffort
import com.wusper.wechathelper.ui.components.ConfirmActionDialog
import com.wusper.wechathelper.ui.components.FlatStreamlinedCard
import com.wusper.wechathelper.ui.components.SectionHeaderRow
import com.wusper.wechathelper.ui.components.StatusBadgePill
import com.wusper.wechathelper.ui.components.StreamlinedFieldShape
import com.wusper.wechathelper.ui.components.StreamlinedOutlineButton
import com.wusper.wechathelper.ui.components.StreamlinedPillChip
import com.wusper.wechathelper.ui.components.StreamlinedPrimaryButton

@Composable
fun SettingsTab(
    config: AiConfig,
    cachedModels: List<String>,
    isFetchingModels: Boolean,
    isTestingConnection: Boolean,
    statusMessage: String?,
    hiddenState: HiddenEngineState,
    hiddenDetail: String,
    hiddenEnabled: Boolean,
    keepAliveEnabled: Boolean,
    notificationGranted: Boolean,
    darkTheme: Boolean,
    onSelectProvider: (String) -> Unit,
    onUpdateConfig: (AiConfig) -> Unit,
    onFetchModels: () -> Unit,
    onTestConnection: () -> Unit,
    onToggleHiddenEngine: (Boolean) -> Unit,
    onOpenQrLogin: () -> Unit,
    onReloadHiddenEngine: () -> Unit,
    onClearHiddenSession: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onToggleKeepAlive: (Boolean) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onExportJson: () -> String,
    onSeedDemo: () -> Unit,
    onClearAllMessages: () -> Unit
) {
    val context = LocalContext.current
    var showApiKey by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var maxTokensText by remember(config.maxTokens) { mutableStateOf(config.maxTokens.toString()) }
    val currentPreset = remember(config.providerId) { ProviderCatalog.findById(config.providerId) }

    if (showModelPicker) {
        ModelPickerDialog(
            models = cachedModels,
            currentModel = config.modelId,
            onSelect = { selected ->
                onUpdateConfig(config.copy(modelId = selected))
                showModelPicker = false
            },
            onDismiss = { showModelPicker = false }
        )
    }

    if (showClearConfirm) {
        ConfirmActionDialog(
            title = "清空本機訊息庫",
            message = "確定要刪除所有已收集的來源與聊天訊息嗎？此操作無法復原。",
            confirmLabel = "確定清空",
            onConfirm = {
                showClearConfirm = false
                onClearAllMessages()
            },
            onDismiss = { showClearConfirm = false }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Background WeChat Collector Engine
        item {
            SectionHeaderRow(
                title = "背景微信收集引擎",
                icon = Icons.Outlined.DesktopWindows,
                trailing = {
                    StatusBadgePill(
                        text = hiddenState.label,
                        icon = Icons.Outlined.DesktopWindows,
                        active = hiddenState == HiddenEngineState.CONNECTED
                    )
                }
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlatStreamlinedCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("內置隱形電腦版微信引擎", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = hiddenDetail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = hiddenEnabled, onCheckedChange = onToggleHiddenEngine)
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StreamlinedPrimaryButton(
                        text = "掃碼登入",
                        icon = Icons.Outlined.QrCodeScanner,
                        onClick = onOpenQrLogin,
                        modifier = Modifier.weight(1.2f)
                    )
                    StreamlinedOutlineButton(
                        text = "重整",
                        icon = Icons.Outlined.Refresh,
                        onClick = onReloadHiddenEngine,
                        modifier = Modifier.weight(0.9f)
                    )
                    StreamlinedOutlineButton(
                        text = "登出",
                        icon = Icons.Outlined.Logout,
                        onClick = onClearHiddenSession,
                        modifier = Modifier.weight(0.9f)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("系統通知層全自動收集（零封號風險）", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (notificationGranted) "已授權讀取微信通知並自動去重寫入本機庫" else "建議同時開啟，與隱形引擎雙軌互補收集每條訊息",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusBadgePill(
                        text = if (notificationGranted) "已開啟" else "未開啟",
                        icon = Icons.Outlined.NotificationsActive,
                        active = notificationGranted
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                StreamlinedOutlineButton(
                    text = "前往系統設定開啟通知讀取權限",
                    icon = Icons.Outlined.Security,
                    onClick = onOpenNotificationSettings,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("背景常駐保活服務", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "以低干擾通知即時顯示未讀數並維持背景抓取",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(checked = keepAliveEnabled, onCheckedChange = onToggleKeepAlive)
                }
            }
        }

        // 2. BYOK Provider & Auto-Fetch Models
        item {
            SectionHeaderRow(
                title = "BYOK 模型與端點設定",
                icon = Icons.Outlined.Hub
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlatStreamlinedCard {
                Text("選擇模型供應商", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProviderCatalog.presets.forEach { preset ->
                        StreamlinedPillChip(
                            text = preset.shortName,
                            icon = Icons.Outlined.CloudQueue,
                            selected = config.providerId == preset.id,
                            onClick = { onSelectProvider(preset.id) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = currentPreset.note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = config.baseUrl,
                    onValueChange = { onUpdateConfig(config.copy(baseUrl = it)) },
                    label = { Text("API Base URL") },
                    leadingIcon = { Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = StreamlinedFieldShape,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = config.apiKey,
                    onValueChange = { onUpdateConfig(config.copy(apiKey = it)) },
                    label = { Text("API Key（僅儲存於本機）") },
                    leadingIcon = { Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    shape = StreamlinedFieldShape,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StreamlinedPrimaryButton(
                        text = if (isFetchingModels) "拉取中…" else "自動拉取模型清單",
                        icon = Icons.Outlined.CloudDownload,
                        onClick = onFetchModels,
                        loading = isFetchingModels,
                        modifier = Modifier.weight(1.3f)
                    )
                    StreamlinedOutlineButton(
                        text = "選模型 (${cachedModels.size})",
                        icon = Icons.Outlined.Search,
                        onClick = { showModelPicker = true },
                        enabled = cachedModels.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = config.modelId,
                    onValueChange = { onUpdateConfig(config.copy(modelId = it)) },
                    label = { Text("目前使用模型 ID") },
                    leadingIcon = { Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = StreamlinedFieldShape,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!statusMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // 3. High Max Tokens & Independent Deep Thinking vs Reasoning Effort
        item {
            SectionHeaderRow(
                title = "輸出上限與深度思考獨立控制",
                icon = Icons.Outlined.Tune
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlatStreamlinedCard {
                Text("Max Tokens（預設拉高，超限自動降級重試）", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(8192, 16384, 32768, 65536).forEach { presetVal ->
                        StreamlinedPillChip(
                            text = "${presetVal / 1024}K",
                            icon = Icons.Outlined.Memory,
                            selected = config.maxTokens == presetVal,
                            onClick = {
                                maxTokensText = presetVal.toString()
                                onUpdateConfig(config.copy(maxTokens = presetVal))
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = maxTokensText,
                    onValueChange = { v ->
                        maxTokensText = v.filter { it.isDigit() }
                        val parsed = maxTokensText.toIntOrNull()
                        if (parsed != null && parsed >= 1024) {
                            onUpdateConfig(config.copy(maxTokens = parsed.coerceAtMost(131072)))
                        }
                    },
                    label = { Text("自訂 Max Tokens (1024 - 131072)") },
                    leadingIcon = { Icon(Icons.Outlined.Memory, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = StreamlinedFieldShape,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(14.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = StreamlinedFieldShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("獨立關閉深度思考", style = MaterialTheme.typography.titleMedium)
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "與下方「思考強度」完全分開。開啟後依供應商原生協議關閉深度思考並自動過濾 <think> 標籤。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = config.disableDeepThinking,
                            onCheckedChange = { onUpdateConfig(config.copy(disableDeepThinking = it)) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (config.disableDeepThinking) "思考強度（已因深度思考關閉而停用）" else "思考強度（獨立控制 Reasoning Effort）",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (config.disableDeepThinking) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReasoningEffort.entries.forEach { eff ->
                        StreamlinedPillChip(
                            text = eff.label,
                            icon = Icons.Outlined.Speed,
                            selected = !config.disableDeepThinking && config.reasoningEffort == eff,
                            enabled = !config.disableDeepThinking,
                            onClick = { onUpdateConfig(config.copy(reasoningEffort = eff)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Temperature：${"%.2f".format(config.temperature)}",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = config.temperature,
                    onValueChange = { onUpdateConfig(config.copy(temperature = it)) },
                    valueRange = 0f..1.2f
                )

                OutlinedTextField(
                    value = config.customSystemPrompt,
                    onValueChange = { onUpdateConfig(config.copy(customSystemPrompt = it)) },
                    label = { Text("自訂附加系統提示詞（選填）") },
                    placeholder = { Text("例如：請用廣東話口語匯報、特別留意報價與開會時間") },
                    minLines = 2,
                    maxLines = 4,
                    shape = StreamlinedFieldShape,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))
                StreamlinedPrimaryButton(
                    text = if (isTestingConnection) "測試模型連線中…" else "測試 BYOK 連線",
                    icon = Icons.Outlined.Bolt,
                    onClick = onTestConnection,
                    loading = isTestingConnection,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 4. Appearance & Data Management
        item {
            SectionHeaderRow(
                title = "外觀與本機資料",
                icon = Icons.Outlined.Save
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlatStreamlinedCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.DarkMode, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("純黑深色模式", style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(checked = darkTheme, onCheckedChange = onToggleDarkTheme)
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StreamlinedOutlineButton(
                        text = "匯出 JSON",
                        icon = Icons.Outlined.Download,
                        onClick = {
                            val json = onExportJson()
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Wusper WeChat Backup", json))
                            Toast.makeText(context, "已將全部訊息 JSON 複製到剪貼簿", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    StreamlinedOutlineButton(
                        text = "示範資料",
                        icon = Icons.Outlined.Science,
                        onClick = onSeedDemo,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                StreamlinedOutlineButton(
                    text = "清空所有本機收集的訊息",
                    icon = Icons.Outlined.DeleteSweep,
                    onClick = { showClearConfirm = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ModelPickerDialog(
    models: List<String>,
    currentModel: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(models, query) {
        if (query.isBlank()) models else models.filter { it.contains(query, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("選擇已拉取的模型 (${filtered.size})", style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("篩選模型名稱…", style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = StreamlinedFieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered) { modelId ->
                        val selected = modelId == currentModel
                        Surface(
                            onClick = { onSelect(modelId) },
                            shape = StreamlinedFieldShape,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = modelId,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            StreamlinedOutlineButton(
                text = "關閉",
                icon = Icons.Outlined.Close,
                onClick = onDismiss
            )
        }
    )
}
