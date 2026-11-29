package com.wusper.wechathelper.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.wusper.wechathelper.ui.components.ConfirmActionDialog
import com.wusper.wechathelper.ui.components.FlatStreamlinedCard
import com.wusper.wechathelper.ui.components.MonochromeMarkdownText
import com.wusper.wechathelper.ui.components.SectionHeaderRow
import com.wusper.wechathelper.ui.components.StatusBadgePill
import com.wusper.wechathelper.ui.components.StreamlinedFieldShape
import com.wusper.wechathelper.ui.components.StreamlinedOutlineButton
import com.wusper.wechathelper.ui.components.StreamlinedPillChip
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ReportsTab(
    reports: List<AiReport>,
    onDeleteReport: (Long) -> Unit,
    onClearAllReports: () -> Unit
) {
    val context = LocalContext.current
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    var searchQuery by remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }

    val filtered = remember(reports, searchQuery) {
        if (searchQuery.isBlank()) reports else reports.filter { r ->
            r.sourceName.contains(searchQuery, ignoreCase = true) ||
                r.markdownContent.contains(searchQuery, ignoreCase = true) ||
                r.modelName.contains(searchQuery, ignoreCase = true)
        }
    }

    if (showClearConfirm) {
        ConfirmActionDialog(
            title = "清空所有歷史報告",
            message = "確定要刪除全部 ${reports.size} 份 AI 歷史匯報嗎？此操作無法復原。",
            confirmLabel = "確定清空",
            onConfirm = {
                showClearConfirm = false
                onClearAllReports()
            },
            onDismiss = { showClearConfirm = false }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeaderRow(
                title = "歷史 AI 匯報紀錄 (${reports.size})",
                icon = Icons.Outlined.History,
                trailing = {
                    if (reports.isNotEmpty()) {
                        StreamlinedPillChip(
                            text = "清空",
                            icon = Icons.Outlined.DeleteSweep,
                            selected = false,
                            onClick = { showClearConfirm = true }
                        )
                    }
                }
            )
        }

        if (reports.isNotEmpty()) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("搜尋歷史報告內容或群組名稱…", style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = StreamlinedFieldShape
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                FlatStreamlinedCard {
                    Text(
                        text = if (reports.isEmpty()) "尚未有歷史報告。產生未讀總結或單群詳解後，系統會自動保存於本機。" else "沒有符合搜尋條件的報告。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { report ->
                var expanded by remember(report.id) { mutableStateOf(false) }
                val durLabel = if (report.durationMs > 0) " · ${"%.1f".format(report.durationMs / 1000.0)}s" else ""
                FlatStreamlinedCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = report.sourceName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${dateFmt.format(Date(report.createdAt))} · ${report.messageCount} 條$durLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusBadgePill(
                            text = report.modelName.take(18),
                            icon = Icons.Outlined.AutoAwesome,
                            active = false
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    MonochromeMarkdownText(
                        markdown = report.markdownContent,
                        maxLines = if (expanded) Int.MAX_VALUE else 6
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StreamlinedOutlineButton(
                            text = if (expanded) "收合" else "展開",
                            icon = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            onClick = { expanded = !expanded },
                            modifier = Modifier.weight(1f)
                        )
                        StreamlinedOutlineButton(
                            text = "複製",
                            icon = Icons.Outlined.ContentCopy,
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Wusper Report", report.markdownContent))
                                Toast.makeText(context, "已複製內容", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        StreamlinedOutlineButton(
                            text = "分享",
                            icon = Icons.Outlined.Share,
                            onClick = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, report.sourceName)
                                    putExtra(Intent.EXTRA_TEXT, report.markdownContent)
                                }
                                context.startActivity(Intent.createChooser(intent, "分享歷史報告"))
                            },
                            modifier = Modifier.weight(1f)
                        )
                        StreamlinedOutlineButton(
                            text = "刪除",
                            icon = Icons.Outlined.DeleteOutline,
                            onClick = { onDeleteReport(report.id) }
                        )
                    }
                }
            }
        }
    }
}
