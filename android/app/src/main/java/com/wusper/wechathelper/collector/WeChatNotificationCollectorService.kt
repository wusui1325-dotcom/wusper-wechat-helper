package com.wusper.wechathelper.collector

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.Build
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
 * 零封號風險，支援群組與私訊自動解析與去重，與隱形桌面版引擎雙軌互補。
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
        val timestamp = if (sbn.postTime > 0) sbn.postTime else System.currentTimeMillis()

        // 1. Prefer Android MessagingStyle if available
        val messagingStyle = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        if (messagingStyle != null && messagingStyle.messages.isNotEmpty()) {
            val convTitle = messagingStyle.conversationTitle?.toString()?.trim().orEmpty()
            val isGroup = messagingStyle.isGroupConversation || convTitle.isNotEmpty()
            val lastMsg = messagingStyle.messages.last()
            val sender = lastMsg.person?.name?.toString()?.trim().orEmpty()
            val text = lastMsg.text?.toString()?.trim().orEmpty()
            if (text.isNotEmpty() && !isSystemNoise(text)) {
                val sourceName = convTitle.ifEmpty { sender.ifEmpty { "微信聯絡人" } }
                val finalSender = sender.ifEmpty { sourceName }
                saveCaptured(sourceName, isGroup, finalSender, text, lastMsg.timestamp.takeIf { it > 0 } ?: timestamp)
                return
            }
        }

        // 2. Fallback to standard title + text parsing
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val rawText = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()

        if (rawTitle.isEmpty() || rawText.isEmpty()) return
        if (isSystemNoise(rawTitle) || isSystemNoise(rawText)) return

        // Strip leading "[3條] " or "[3条] " count prefixes WeChat adds
        val cleanText = rawText.replace(Regex("^\\[\\d+[條条]\\]\\s*"), "").trim()
        val cleanTitle = rawTitle.replace(Regex("\\s*\\(\\d+\\)$"), "").trim()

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

        saveCaptured(cleanTitle, isGroup, senderName, content, timestamp)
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

    private fun isSystemNoise(text: String): Boolean {
        val lowered = text.lowercase()
        return lowered.contains("正在運行") ||
            lowered.contains("正在运行") ||
            lowered.contains("收到一條新消息") ||
            lowered.contains("收到一条新消息") ||
            lowered.contains("wechat is running") ||
            lowered.contains("語音通話") ||
            lowered.contains("语音通话")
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
