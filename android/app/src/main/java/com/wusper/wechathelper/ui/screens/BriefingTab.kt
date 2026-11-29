package com.wusper.wechathelper.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.MarkChatUnread
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wusper.wechathelper.model.AiConfig
import com.wusper.wechathelper.model.AiReport
import com.wusper.wechathelper.model.ChatSource
import com.wusper.wechathelper.model.ServerSyncConfig
import com.wusper.wechathelper.model.SourceType
import com.wusper.wechathelper.ui.components.FlatStreamlinedCard
import com.wusper.wechathelper.ui.components.MonochromeMarkdownText
import com.wusper.wechathelper.ui.components.SectionHeaderRow
import com.wusper.wechathelper.ui.components.StatusBadgePill
import com.wusper.wechathelper.ui.components.StreamlinedFieldShape
import com.wusper.wechathelper.ui.components.StreamlinedOutlineButton
import com.wusper.wechathelper.ui.components.StreamlinedPillChip
import com.wusper.wechathelper.ui.components.StreamlinedPrimaryButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BriefingTab(
    sources: List<ChatSource>,
    totalUnread: Int,
    notificationGranted: Boolean,
    accessibilityGranted: Boolean,
    serverConfig: ServerSyncConfig,
    isSyncingServer: Boolean,
    aiConfig: AiConfig,
    latestReport: AiReport?,
    isGenerating: Boolean,
    errorBanner: String?,
    onSummarizeAllUnread: () -> Unit,
    onCancelGeneration: () -> Unit,
    onMarkAllRead: () -> Unit,
    onOpenSourceDeepDive: (ChatSource) -> Unit,
    onAskFollowUp: (String) -> Unit,
    onSyncServerNow: () -> Unit,
    onOpenServerGuide: () -> Unit,
    onOpenSettings: () -> Unit,
    onSeedDemo: () -> Unit
) {
    val context = LocalContext.current
    var followUpInput by remember { mutableStateOf("") }
    var showThinking by remember { mutableStateOf(false) }
    val unreadSources = remember(sources) { sources.filter { it.unreadCount > 0 && !it.isMuted } }
    val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    val hasServer = serverConfig.baseUrl.isNotBlank()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (aiConfig.apiKey.isBlank()) {
            item {
                FlatStreamlinedCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("尚未設定 BYOK API Key", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "請先填入 DeepSeek / OpenAI / Gemini / Claude 等金鑰並拉取模型清單。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        StreamlinedPrimaryButton(
                            text = "去設定",
                            icon = Icons.Outlined.Key,
                            onClick = onOpenSettings
                        )
                    }
                }
            }
        }

        // 1. Live Collector Telemetry & Unread Hero Card
        item {
            FlatStreamlinedCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "未讀情報中樞",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "待匯報 $totalUnread 條 · ${unreadSources.size} 個活躍來源",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusBadgePill(
                        text = "$totalUnread 未讀",
                        icon = Icons.Outlined.MarkChatUnread,
                        active = totalUnread > 0
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusBadgePill(
                        text = if (notificationGranted) "通知收集：運行中" else "通知收集：未授權",
                        icon = Icons.Outlined.NotificationsActive,
                        active = notificationGranted
                    )
                    StatusBadgePill(
                        text = if (accessibilityGranted) "免打擾收集：運行中" else "免打擾收集：未開啟",
                        icon = Icons.Outlined.AccessibilityNew,
                        active = accessibilityGranted
                    )
                    StatusBadgePill(
                        text = if (hasServer) "自架伺服器：已設定" else "自架伺服器：未設定",
                        icon = Icons.Outlined.Dns,
                        active = hasServer
                    )
                    StatusBadgePill(
                        text = if (aiConfig.disableDeepThinking) "深度思考：關" else "深度思考：開",
                        icon = Icons.Outlined.Psychology,
                        active = false
                    )
                    StatusBadgePill(
                        text = "思考強度：${aiConfig.reasoningEffort.label}",
                        icon = Icons.Outlined.Speed,
                        active = false
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (isGenerating) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StreamlinedPrimaryButton(
                            text = "AI 正在整理未讀匯報…",
                            icon = Icons.Outlined.AutoAwesome,
                            onClick = {},
                            modifier = Modifier.weight(1.4f),
                            loading = true
                        )
                        StreamlinedOutlineButton(
                            text = "停止",
                            icon = Icons.Outlined.StopCircle,
                            onClick = onCancelGeneration,
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                } else {
                    StreamlinedPrimaryButton(
                        text = "一鍵 AI 總結全部未讀",
                        icon = Icons.Outlined.AutoAwesome,
                        onClick = onSummarizeAllUnread,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = totalUnread > 0
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StreamlinedOutlineButton(
                        text = "全部已讀",
                        icon = Icons.Outlined.DoneAll,
                        onClick = onMarkAllRead,
                        modifier = Modifier.weight(1f),
                        enabled = totalUnread > 0
                    )
                    if (hasServer) {
                        StreamlinedOutlineButton(
                            text = if (isSyncingServer) "同步中…" else "同步伺服器",
                            icon = Icons.Outlined.Sync,
                            onClick = onSyncServerNow,
                            enabled = !isSyncingServer,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        StreamlinedOutlineButton(
                            text = "自架教學",
                            icon = Icons.Outlined.MenuBook,
                            onClick = onOpenServerGuide,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    StreamlinedOutlineButton(
                        text = "模型設定",
                        icon = Icons.Outlined.Tune,
                        onClick = onOpenSettings,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (!errorBanner.isNullOrBlank()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = StreamlinedFieldShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Text(
                        text = errorBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        // 2. Quick-pick Unread Groups for Instant Deep-Dive
        item {
            SectionHeaderRow(
                title = "指定群組 / 來源詳解",
                icon = Icons.Outlined.Groups,
                trailing = {
                    if (sources.isEmpty()) {
                        StreamlinedPillChip(
                            text = "載入示範未讀",
                            icon = Icons.Outlined.Science,
                            selected = false,
                            onClick = onSeedDemo
                        )
                    }
                }
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (unreadSources.isEmpty()) {
                FlatStreamlinedCard {
                    Text(
                        text = "目前沒有未讀訊息。可透過「系統通知收集」、「無障礙免打擾收集」或「自架伺服器 Bridge」自動同步，也可以先載入示範資料測試。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StreamlinedOutlineButton(
                            text = "載入示範未讀",
                            icon = Icons.Outlined.Science,
                            onClick = onSeedDemo,
                            modifier = Modifier.weight(1f)
                        )
                        StreamlinedOutlineButton(
                            text = "自架部署教學",
                            icon = Icons.Outlined.MenuBook,
                            onClick = onOpenServerGuide,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    unreadSources.forEach { src ->
                        StreamlinedPillChip(
                            text = "${src.name} (${src.unreadCount})",
                            icon = if (src.type == SourceType.GROUP) Icons.Outlined.Groups else Icons.Outlined.Person,
                            selected = false,
                            onClick = { onOpenSourceDeepDive(src) }
                        )
                    }
                }
            }
        }

        // 3. Latest AI Briefing Output + Follow-Up Q&A
        item {
            SectionHeaderRow(
                title = "最新 AI 總結匯報",
                icon = Icons.Outlined.Forum
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (latestReport == null) {
                FlatStreamlinedCard {
                    Text(
                        text = "尚未產生匯報。點選上方「一鍵 AI 總結全部未讀」，或選擇任意群組進行單群詳解。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                FlatStreamlinedCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = latestReport.sourceName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val durLabel = if (latestReport.durationMs > 0) {
                            " · ${"%.1f".format(latestReport.durationMs / 1000.0)}s"
                        } else ""
                        Text(
                            text = "${latestReport.modelName} · ${latestReport.messageCount} 條$durLabel · ${dateFmt.format(Date(latestReport.createdAt))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StreamlinedOutlineButton(
                            text = "複製",
                            icon = Icons.Outlined.ContentCopy,
                            onClick = { copyText(context, latestReport.markdownContent) },
                            modifier = Modifier.weight(1f)
                        )
                        StreamlinedOutlineButton(
                            text = "分享",
                            icon = Icons.Outlined.Share,
                            onClick = { shareText(context, latestReport.sourceName, latestReport.markdownContent) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (latestReport.thinkingContent.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        StreamlinedPillChip(
                            text = if (showThinking) "隱藏思考過程" else "展開思考過程",
                            icon = if (showThinking) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            selected = showThinking,
                            onClick = { showThinking = !showThinking }
                        )
                        if (showThinking) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                shape = StreamlinedFieldShape,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Text(
                                    text = latestReport.thinkingContent,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    MonochromeMarkdownText(markdown = latestReport.markdownContent)

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = followUpInput,
                            onValueChange = { followUpInput = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("針對未讀訊息追問 AI…", style = MaterialTheme.typography.bodySmall) },
                            singleLine = true,
                            shape = StreamlinedFieldShape
                        )
                        StreamlinedPrimaryButton(
                            text = "提問",
                            icon = Icons.Outlined.Send,
                            onClick = {
                                val q = followUpInput.trim()
                                if (q.isNotEmpty()) {
                                    followUpInput = ""
                                    onAskFollowUp(q)
                                }
                            },
                            enabled = followUpInput.isNotBlank() && !isGenerating,
                            loading = isGenerating
                        )
                    }
                }
            }
        }
    }
}

private fun copyText(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Wusper AI Report", text))
    Toast.makeText(context, "已複製匯報內容", Toast.LENGTH_SHORT).show()
}

private fun shareText(context: Context, subject: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "分享 AI 匯報"))
}
