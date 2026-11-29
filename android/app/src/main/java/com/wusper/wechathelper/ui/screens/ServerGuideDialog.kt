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
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.QrCodeScanner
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
                        Text("VPS 雲端桌面版微信 6 步部署教學", style = MaterialTheme.typography.titleMedium)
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
                            stepTitle = "第 1 步：登入 VPS 並檢查架構與記憶體",
                            icon = Icons.Outlined.Memory,
                            description = "透過 SSH 登入你的 Linux VPS，確認架構為 x86_64 且剩餘記憶體至少 2GB；並放行 8787（Bridge 同步埠）與 6080（一次性掃碼用 noVNC 埠）。",
                            command = "ssh root@your-server-ip\nuname -m && free -h\nufw allow 8787/tcp && ufw allow 6080/tcp",
                            onCopy = { copyCmd(context, it) }
                        )
                    }
                    item {
                        GuideStepCard(
                            stepTitle = "第 2 步：拉取倉庫並設定專屬同步密鑰",
                            icon = Icons.Outlined.CloudUpload,
                            description = "下載或更新開源倉庫內的 /server 目錄，將 BRIDGE_TOKEN 換成你自己的強密碼。",
                            command = "git clone https://github.com/wusui1325-dotcom/wusper-wechat-helper.git\ncd wusper-wechat-helper/server\necho 'BRIDGE_TOKEN=your-strong-secret-token' > .env",
                            onCopy = { copyCmd(context, it) }
                        )
                    }
                    item {
                        GuideStepCard(
                            stepTitle = "第 3 步：一鍵啟動 Bridge ＋ 雲端桌面版微信容器",
                            icon = Icons.Outlined.DesktopWindows,
                            description = "同時啟動 3 個服務：8787 埠 Bridge API、6080 埠無頭桌面版微信（noVNC）、8788 埠通用 Webhook 轉發適配器。",
                            command = "docker compose -f docker-compose.yml -f docker-compose.wechat.yml up -d --build\ncurl http://127.0.0.1:8787/health",
                            onCopy = { copyCmd(context, it) }
                        )
                    }
                    item {
                        GuideStepCard(
                            stepTitle = "第 4 步：瀏覽器開啟 noVNC 掃碼登入雲端微信",
                            icon = Icons.Outlined.QrCodeScanner,
                            description = "在手機或電腦瀏覽器打開下方網址，掃碼登入桌面版微信。登入後直接關閉瀏覽器分頁即可，容器會在 VPS 背景常駐（登入完建議在防火牆關閉 6080 埠以保安全）。",
                            command = "http://your-server-ip:6080",
                            onCopy = { copyCmd(context, it) }
                        )
                    }
                    item {
                        GuideStepCard(
                            stepTitle = "第 5 步：將微信回調指向 8788 轉發器並測試寫入",
                            icon = Icons.Outlined.Dns,
                            description = "將你的微信轉發插件（如 WeChatFerry / wxhelper / GeWeChat / Wechaty）回調網址設為 http://127.0.0.1:8788/webhook，即可自動清洗並寫入 8787 Bridge。也可先跑下方指令驗證：",
                            command = """curl -X POST http://127.0.0.1:8787/api/v1/ingest \
  -H "Authorization: Bearer your-strong-secret-token" \
  -H "Content-Type: application/json" \
  -d '{"source_name":"測試群","is_group":true,"sender_name":"Alex","content":"VPS 雲端同步成功！"}'""",
                            onCopy = { copyCmd(context, it) }
                        )
                    }
                    item {
                        GuideStepCard(
                            stepTitle = "第 6 步：回到 App 填入 :8787 網址與 Token",
                            icon = Icons.Outlined.Sync,
                            description = "務必填寫帶 :8787 埠號的網址（如 http://your-server-ip:8787），或已反代指向 8787 的獨立子域名（勿填主站網址，否則會 404）。點「測試連線」→「立即同步」並開啟自動輪詢即可完成！",
                            command = null,
                            onCopy = {}
                        )
                    }
                    item {
                        StreamlinedPrimaryButton(
                            text = "填入範本網址（請再替換為你的 IP 與 Token）",
                            icon = Icons.Outlined.AutoFixHigh,
                            onClick = {
                                onFillExampleConfig("http://your-server-ip:8787", "your-strong-secret-token")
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
