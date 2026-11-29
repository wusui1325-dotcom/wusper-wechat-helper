package com.wusper.wechathelper.collector

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.wusper.wechathelper.WusperWeChatApp
import com.wusper.wechathelper.model.CollectorChannel
import com.wusper.wechathelper.model.SourceType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 系統通知層全自動微信收集服務（com.tencent.mm）。
 * - 完整遍歷 Android MessagingStyle 所有歷史未讀條目，避免群聊刷屏漏抓。
 * - 自動清理微信群名尾綴「(3條新消息) / (5)」，避免同一群組被拆成多個重複來源。
 */
class WeChatNotificationCollectorService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isConnected.value = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName != WECHAT_PACKAGE) return

        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return
        val postTs = if (sbn.postTime > 0) sbn.postTime else System.currentTimeMillis()

        // 1. Prefer Android MessagingStyle and iterate ALL messages so rapid bursts are never lost
        val messagingStyle = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        if (messagingStyle != null && messagingStyle.messages.isNotEmpty()) {
            val rawConvTitle = messagingStyle.conversationTitle?.toString()?.trim().orEmpty()
            val cleanConvTitle = normalizeWeChatTitle(rawConvTitle)
            val isGroup = messagingStyle.isGroupConversation || cleanConvTitle.isNotEmpty()
            var anySaved = false
            for (msg in messagingStyle.messages) {
                val sender = msg.person?.name?.toString()?.trim().orEmpty()
                val text = cleanLeadingCountPrefix(msg.text?.toString()?.trim().orEmpty())
                if (text.isEmpty() || isSystemNoise(text)) continue
                val sourceName = cleanConvTitle.ifEmpty { normalizeWeChatTitle(sender).ifEmpty { "微信聯絡人" } }
                val finalSender = sender.ifEmpty { sourceName }
                val ts = msg.timestamp.takeIf { it > 0 } ?: postTs
                saveCaptured(sourceName, isGroup, finalSender, text, ts)
                anySaved = true
            }
            if (anySaved) return
        }

        // 2. Fallback to standard EXTRA_TITLE + EXTRA_BIG_TEXT / EXTRA_TEXT
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val rawText = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()

        if (rawTitle.isEmpty() || rawText.isEmpty()) return
        if (isSystemNoise(rawTitle) || isSystemNoise(rawText)) return

        val cleanTitle = normalizeWeChatTitle(rawTitle)
        if (cleanTitle.isEmpty() || isSummaryAggregateTitle(cleanTitle)) return

        val cleanText = cleanLeadingCountPrefix(rawText)
        if (cleanText.isEmpty() || isSystemNoise(cleanText)) return

        // Detect "Sender: Message" pattern typical in WeChat group notifications
        val colonMatch = Regex("^([^:：\\n]{1,32})[:：]\\s*(.+)$", RegexOption.DOT_MATCHES_ALL).find(cleanText)
        val isGroup: Boolean
        val senderName: String
        val content: String

        if (colonMatch != null && colonMatch.groupValues[1].trim() != cleanTitle) {
            isGroup = true
            senderName = colonMatch.groupValues[1].trim()
            content = colonMatch.groupValues[2].trim()
        } else {
            isGroup = false
            senderName = cleanTitle
            content = cleanText
        }

        saveCaptured(cleanTitle, isGroup, senderName, content, postTs)
    }

    private fun saveCaptured(
        sourceName: String,
        isGroup: Boolean,
        senderName: String,
        content: String,
        timestamp: Long
    ) {
        val inserted = WusperWeChatApp.instance.database.ingestMessage(
            sourceId = "",
            sourceName = sourceName,
            sourceType = if (isGroup) SourceType.GROUP else SourceType.DIRECT,
            senderName = senderName,
            content = content,
            timestamp = timestamp,
            channel = CollectorChannel.NOTIFICATION_LISTENER
        )
        if (inserted) {
            _capturedCount.value = _capturedCount.value + 1
        }
    }

    /**
     * 清除微信通知標題中常見的計數尾綴，例如：
     * "研發群 (3)"、"研發群（12條新消息）"、"研發群 (5条)" -> "研發群"
     */
    private fun normalizeWeChatTitle(raw: String): String {
        return raw
            .replace(Regex("\\s*[（(]\\d+([條条](新)?(消|訊)息)?[）)]$"), "")
            .trim()
    }

    private fun cleanLeadingCountPrefix(raw: String): String {
        return raw
            .replace(Regex("^\\[\\d+[條条]\\]\\s*"), "")
            .replace(Regex("^\\[有人@我\\]\\s*"), "@我 ")
            .trim()
    }

    private fun isSummaryAggregateTitle(title: String): Boolean {
        val lowered = title.lowercase()
        return lowered == "微信" || lowered == "wechat"
    }

    private fun isSystemNoise(text: String): Boolean {
        val lowered = text.lowercase()
        return lowered.contains("正在運行") ||
            lowered.contains("正在运行") ||
            lowered.contains("收到一條新消息") ||
            lowered.contains("收到一条新消息") ||
            lowered.contains("收到1條消息") ||
            lowered.contains("wechat is running") ||
            lowered.contains("語音通話") ||
            lowered.contains("语音通话") ||
            lowered.contains("視訊通話") ||
            lowered.contains("视频通话")
    }

    companion object {
        private const val WECHAT_PACKAGE = "com.tencent.mm"

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _capturedCount = MutableStateFlow(0)
        val capturedCount: StateFlow<Int> = _capturedCount.asStateFlow()

        fun isPermissionGranted(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val target = ComponentName(context, WeChatNotificationCollectorService::class.java).flattenToString()
            return enabled.split(":").any { it.equals(target, ignoreCase = true) || it.contains(context.packageName) }
        }
    }
}
