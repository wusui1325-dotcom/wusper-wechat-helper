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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AllInbox
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MarkChatUnread
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PostAdd
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wusper.wechathelper.model.AiReport
import com.wusper.wechathelper.model.ChatMessage
import com.wusper.wechathelper.model.ChatSource
import com.wusper.wechathelper.model.SourceType
import com.wusper.wechathelper.ui.components.ConfirmActionDialog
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

private enum class SourceFilter(val label: String) {
    ALL("全部"),
    UNREAD("僅未讀"),
    GROUPS("群組"),
    DIRECT("私訊"),
    MUTED("已屏蔽")
}

@Composable
fun SourcesTab(
    sources: List<ChatSource>,
    selectedSource: ChatSource?,
    selectedSourceMessages: List<ChatMessage>,
    selectedSourceReport: AiReport?,
    includeReadContext: Boolean,
    isGenerating: Boolean,
    errorBanner: String?,
    onSelectSource: (ChatSource?) -> Unit,
    onToggleIncludeRead: (Boolean) -> Unit,
    onAnalyzeSource: (ChatSource, Boolean) -> Unit,
    onCancelGeneration: () -> Unit,
    onAskSourceFollowUp: (ChatSource, String) -> Unit,
    onMarkSourceRead: (String) -> Unit,
    onToggleMute: (String) -> Unit,
    onDeleteSource: (String) -> Unit,
    onImportManualChat: (sourceName: String, isGroup: Boolean, rawLines: String) -> Unit,
    onSeedDemo: () -> Unit
) {
    if (selectedSource != null) {
        SourceDeepDiveView(
            source = selectedSource,
            messages = selectedSourceMessages,
            report = selectedSourceReport,
            includeReadContext = includeReadContext,
            isGenerating = isGenerating,
            errorBanner = errorBanner,
            onBack = { onSelectSource(null) },
            onToggleIncludeRead = onToggleIncludeRead,
            onAnalyze = { onAnalyzeSource(selectedSource, includeReadContext) },
            onCancelGeneration = onCancelGeneration,
            onAskFollowUp = { q -> onAskSourceFollowUp(selectedSource, q) },
            onMarkRead = { onMarkSourceRead(selectedSource.id) },
            onDeleteSource = {
                onDeleteSource(selectedSource.id)
                onSelectSource(null)
            }
        )
        return
    }

    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(SourceFilter.ALL) }
    var showImportDialog by remember { mutableStateOf(false) }
    val timeFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    val filtered = remember(sources, searchQuery, filter) {
        sources.filter { src ->
            val matchQuery = searchQuery.isBlank() ||
                src.name.contains(searchQuery, ignoreCase = true) ||
                src.lastMessagePreview.contains(searchQuery, ignoreCase = true)
            val matchFilter = when (filter) {
                SourceFilter.ALL -> !src.isMuted
                SourceFilter.UNREAD -> src.unreadCount > 0 && !src.isMuted
                SourceFilter.GROUPS -> src.type == SourceType.GROUP && !src.isMuted
                SourceFilter.DIRECT -> src.type == SourceType.DIRECT && !src.isMuted
                SourceFilter.MUTED -> src.isMuted
            }
            matchQuery && matchFilter
        }
    }

    if (showImportDialog) {
        ManualImportDialog(
            onDismiss = { showImportDialog = false },
            onConfirm = { name, isGroup, raw ->
                showImportDialog = false
                onImportManualChat(name, isGroup, raw)
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeaderRow(
                title = "訊息來源 (${sources.size})",
                icon = Icons.Outlined.Forum,
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StreamlinedPillChip(
                            text = "匯入",
                            icon = Icons.Outlined.PostAdd,
                            selected = false,
                            onClick = { showImportDialog = true }
                        )
                        StreamlinedPillChip(
                            text = "示範",
                            icon = Icons.Outlined.Science,
                            selected = false,
                            onClick = onSeedDemo
                        )
                    }
                }
            )
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("搜尋群組名稱或訊息內容…", style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = StreamlinedFieldShape
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SourceFilter.entries.forEach { f ->
                    val icon = when (f) {
                        SourceFilter.ALL -> Icons.Outlined.AllInbox
                        SourceFilter.UNREAD -> Icons.Outlined.MarkChatUnread
                        SourceFilter.GROUPS -> Icons.Outlined.Groups
                        SourceFilter.DIRECT -> Icons.Outlined.Person
                        SourceFilter.MUTED -> Icons.Outlined.NotificationsOff
                    }
                    StreamlinedPillChip(
                        text = f.label,
                        icon = icon,
                        selected = filter == f,
                        onClick = { filter = f }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                FlatStreamlinedCard {
                    Text(
                        text = "找不到符合條件的來源。你可以點右上角「匯入」手動貼上群組聊天紀錄，或開啟背景收集引擎自動抓取。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { src ->
                FlatStreamlinedCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (src.type == SourceType.GROUP) Icons.Outlined.Groups else Icons.Outlined.Person,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = src.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${src.channel.label} · ${timeFmt.format(Date(src.lastTimestamp))} · 共 ${src.totalCount} 條",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusBadgePill(
                            text = if (src.unreadCount > 0) "${src.unreadCount} 未讀" else "已讀",
                            icon = if (src.unreadCount > 0) Icons.Outlined.MarkChatUnread else Icons.Outlined.Check,
                            active = src.unreadCount > 0
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = src.lastMessagePreview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StreamlinedPrimaryButton(
                            text = "AI 詳解",
                            icon = Icons.Outlined.AutoAwesome,
                            onClick = { onSelectSource(src) },
                            modifier = Modifier.weight(1.3f)
                        )
                        StreamlinedOutlineButton(
                            text = "已讀",
                            icon = Icons.Outlined.DoneAll,
                            onClick = { onMarkSourceRead(src.id) },
                            enabled = src.unreadCount > 0,
                            modifier = Modifier.weight(0.9f)
                        )
                        StreamlinedOutlineButton(
                            text = if (src.isMuted) "取消" else "屏蔽",
                            icon = if (src.isMuted) Icons.Outlined.VolumeUp else Icons.Outlined.NotificationsOff,
                            onClick = { onToggleMute(src.id) },
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceDeepDiveView(
    source: ChatSource,
    messages: List<ChatMessage>,
    report: AiReport?,
    includeReadContext: Boolean,
    isGenerating: Boolean,
    errorBanner: String?,
    onBack: () -> Unit,
    onToggleIncludeRead: (Boolean) -> Unit,
    onAnalyze: () -> Unit,
    onCancelGeneration: () -> Unit,
    onAskFollowUp: (String) -> Unit,
    onMarkRead: () -> Unit,
    onDeleteSource: () -> Unit
) {
    val context = LocalContext.current
    var followUp by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val timeFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    if (showDeleteConfirm) {
        ConfirmActionDialog(
            title = "刪除此來源紀錄",
            message = "確定要刪除「${source.name}」及其所有本機訊息嗎？",
            confirmLabel = "確定刪除",
            onConfirm = {
                showDeleteConfirm = false
                onDeleteSource()
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StreamlinedOutlineButton(
                    text = "返回",
                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                    onClick = onBack,
                    modifier = Modifier.weight(1f)
                )
                StreamlinedOutlineButton(
                    text = "標記已讀",
                    icon = Icons.Outlined.DoneAll,
                    onClick = onMarkRead,
                    enabled = source.unreadCount > 0,
                    modifier = Modifier.weight(1.2f)
                )
                StreamlinedOutlineButton(
                    text = "刪除",
                    icon = Icons.Outlined.DeleteOutline,
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.weight(0.9f)
                )
            }
        }

        item {
            FlatStreamlinedCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (source.type == SourceType.GROUP) Icons.Outlined.Groups else Icons.Outlined.Person,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = source.name, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "未讀 ${source.unreadCount} 條 · 共 ${source.totalCount} 條 · ${source.channel.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("包含已讀歷史上下文", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = includeReadContext, onCheckedChange = onToggleIncludeRead)
                }

                Spacer(modifier = Modifier.height(10.dp))
                if (isGenerating) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StreamlinedPrimaryButton(
                            text = "AI 正在詳解此群…",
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
                        text = if (includeReadContext) "AI 詳解此來源（含歷史）" else "AI 詳解此來源未讀訊息",
                        icon = Icons.Outlined.AutoAwesome,
                        onClick = onAnalyze,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = messages.isNotEmpty()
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
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        if (report != null) {
            item {
                FlatStreamlinedCard {
                    SectionHeaderRow(title = "AI 單群詳解報告", icon = Icons.Outlined.AutoAwesome)
                    Spacer(modifier = Modifier.height(6.dp))
                    MonochromeMarkdownText(markdown = report.markdownContent)
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = followUp,
                            onValueChange = { followUp = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("針對此群繼續追問…", style = MaterialTheme.typography.bodySmall) },
                            singleLine = true,
                            shape = StreamlinedFieldShape
                        )
                        StreamlinedPrimaryButton(
                            text = "追問",
                            icon = Icons.Outlined.Send,
                            onClick = {
                                val q = followUp.trim()
                                if (q.isNotEmpty()) {
                                    followUp = ""
                                    onAskFollowUp(q)
                                }
                            },
                            enabled = followUp.isNotBlank() && !isGenerating,
                            loading = isGenerating
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StreamlinedOutlineButton(
                            text = "複製全文",
                            icon = Icons.Outlined.ContentCopy,
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Group Deep-Dive", report.markdownContent))
                                Toast.makeText(context, "已複製群組詳解", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        StreamlinedOutlineButton(
                            text = "分享報告",
                            icon = Icons.Outlined.Share,
                            onClick = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, report.sourceName)
                                    putExtra(Intent.EXTRA_TEXT, report.markdownContent)
                                }
                                context.startActivity(Intent.createChooser(intent, "分享群組詳解"))
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item {
            SectionHeaderRow(
                title = "收集到的原始訊息 (${messages.size})",
                icon = Icons.Outlined.Forum
            )
        }

        items(messages, key = { it.id }) { m ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = StreamlinedFieldShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = m.senderName,
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            text = "${if (m.isRead) "已讀" else "未讀"} · ${timeFmt.format(Date(m.timestamp))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    SelectionContainer {
                        Text(text = m.content, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualImportDialog(
    onDismiss: () -> Unit,
    onConfirm: (sourceName: String, isGroup: Boolean, rawLines: String) -> Unit
) {
    var sourceName by remember { mutableStateOf("") }
    var isGroup by remember { mutableStateOf(true) }
    var rawText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.EditNote, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("手動匯入聊天紀錄", style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = sourceName,
                    onValueChange = { sourceName = it },
                    label = { Text("群組或聯絡人名稱") },
                    singleLine = true,
                    shape = StreamlinedFieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StreamlinedPillChip(
                        text = "群組",
                        icon = Icons.Outlined.Groups,
                        selected = isGroup,
                        onClick = { isGroup = true }
                    )
                    StreamlinedPillChip(
                        text = "私訊",
                        icon = Icons.Outlined.Person,
                        selected = !isGroup,
                        onClick = { isGroup = false }
                    )
                }
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = { Text("貼上訊息（每行一條，支援「發送者: 內容」）") },
                    minLines = 4,
                    maxLines = 8,
                    shape = StreamlinedFieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            StreamlinedPrimaryButton(
                text = "匯入",
                icon = Icons.Outlined.Check,
                onClick = {
                    if (sourceName.isNotBlank() && rawText.isNotBlank()) {
                        onConfirm(sourceName.trim(), isGroup, rawText)
                    }
                },
                enabled = sourceName.isNotBlank() && rawText.isNotBlank()
            )
        },
        dismissButton = {
            StreamlinedOutlineButton(
                text = "取消",
                icon = Icons.Outlined.Close,
                onClick = onDismiss
            )
        }
    )
}
