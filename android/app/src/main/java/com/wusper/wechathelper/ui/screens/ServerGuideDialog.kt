package com.wusper.wechathelper.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wusper.wechathelper.ui.components.FlatStreamlinedCard
import com.wusper.wechathelper.ui.components.StreamlinedCardShape
import com.wusper.wechathelper.ui.components.StreamlinedFieldShape
import com.wusper.wechathelper.ui.components.StreamlinedOutlineButton
import com.wusper.wechathelper.ui.components.StreamlinedPrimaryButton

@Composable
fun ServerGuideDialog(
    onFillExampleConfig: (url: String, token: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            shape = StreamlinedCardShape,
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.MenuBook, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("自架伺服器一步步部署教學", style = MaterialTheme.typography.titleMedium)
                    }
                    StreamlinedOutlineButton(
                        text = "關閉",
                        icon = Icons.Outlined.Close,
                        onClick = onDismiss
                    )
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        GuideStepCard(
                            stepTitle = "第 1 步：連線你的 VPS（或 Coolify 伺服器）",
                            icon = Icons.Outlined.Terminal,
                            description = "透過 SSH 登入你的伺服器。若使用 Coolify，亦可直接從 GitHub 倉庫的 /server 目錄一鍵部署（Port 8787）。",
                            command = "ssh root@your-server-ip",
                            onCopy = { copyCmd(context, it) }
                        )
                    }
                    item {
                        GuideStepCard(
                            stepTitle = "第 2 步：拉取專案並設定同步密鑰",
                            icon = Icons.Outlined.CloudUpload,
                            description = "下載開源倉庫中的 Bridge 伺服器程式碼，並設定專屬的 BRIDGE_TOKEN 保護你的私人訊息流。",
                            command = "git clone https://github.com/wusui1325-dotcom/wusper-wechat-helper.git\ncd wusper-wechat-helper/server\necho 'BRIDGE_TOKEN=wusper-my-secret-token' > .env",
                            onCopy = { copyCmd(context, it) }
                        )
                    }
                    item {
                        GuideStepCard(
                            stepTitle = "第 3 步：啟動 Docker Bridge 服務",
                            icon = Icons.Outlined.PlayArrow,
                            description = "啟動後服務會監聽 8787 埠並自動持久化 SQLite。建議以 Cloudflare / Caddy / Coolify 反向代理加上 HTTPS。",
                            command = "docker compose up -d --build\ncurl http://127.0.0.1:8787/health",
                            onCopy = { copyCmd(context, it) }
                        )
                    }
                    item {
                        GuideStepCard(
                            stepTitle = "第 4 步：對接電腦/Linux 微信或任意機器人推送",
                            icon = Icons.Outlined.Dns,
                            description = "讓你的 PC/Linux 桌面版微信轉發器（如 WeChatFerry / PadLocal / 快捷指令）將收到的每條訊息 POST 至 /api/v1/ingest。可用以下指令先測試寫入一條：",
                            command = """curl -X POST http://your-server-ip:8787/api/v1/ingest \
  -H "Authorization: Bearer wusper-my-secret-token" \
  -H "Content-Type: application/json" \
  -d '{"source_name":"研發群","is_group":true,"sender_name":"Alex","content":"測試伺服器同步成功！"}'""",
                            onCopy = { copyCmd(context, it) }
                        )
                    }
                    item {
                        GuideStepCard(
                            stepTitle = "第 5 步：回到 App 填入網址與 Token 開始同步",
                            icon = Icons.Outlined.Sync,
                            description = "填入你的伺服器網址（例如 https://bridge.example.com 或你的 HTTPS 網域）與 BRIDGE_TOKEN，點「測試連線」與「立即同步」，即可在總覽頁讓 AI 總結全部未讀！",
                            command = null,
                            onCopy = {}
                        )
                    }
                    item {
                        StreamlinedPrimaryButton(
                            text = "自動填入範例 VPS 網址與 Token",
                            icon = Icons.Outlined.AutoFixHigh,
                            onClick = {
                                onFillExampleConfig("https://bridge.example.com", "wusper-my-secret-token")
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideStepCard(
    stepTitle: String,
    icon: ImageVector,
    description: String,
    command: String?,
    onCopy: (String) -> Unit
) {
    FlatStreamlinedCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stepTitle, style = MaterialTheme.typography.titleMedium)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!command.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = StreamlinedFieldShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Text(
                    text = command,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.padding(12.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            StreamlinedOutlineButton(
                text = "複製指令",
                icon = Icons.Outlined.ContentCopy,
                onClick = { onCopy(command) }
            )
        }
    }
}

private fun copyCmd(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Wusper Server Command", text))
    Toast.makeText(context, "已複製指令到剪貼簿", Toast.LENGTH_SHORT).show()
}
