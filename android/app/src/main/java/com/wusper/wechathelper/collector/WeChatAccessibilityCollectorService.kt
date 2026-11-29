package com.wusper.wechathelper.collector

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.wusper.wechathelper.WusperWeChatApp
import com.wusper.wechathelper.model.CollectorChannel
import com.wusper.wechathelper.model.SourceType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 選配：Android 原生無障礙輔助閱讀收集器（僅限 com.tencent.mm）。
 * 專為「免打擾 / 靜音群組」設計：系統通知不會觸發的靜音群組，只要用戶在微信聊天列表或群內滑過，
 * 即自動擷取可見訊息並去重寫入本機 SQLite 資料庫。零封號風險、不改動微信任何檔案。
 */
class WeChatAccessibilityCollectorService : AccessibilityService() {

    private var lastScanTime = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        _isConnected.value = true
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        _isConnected.value = false
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.packageName?.toString() != WECHAT_PACKAGE) return

        val now = System.currentTimeMillis()
        if (now - lastScanTime < SCAN_DEBOUNCE_MS) return
        lastScanTime = now

        val root = rootInActiveWindow ?: return
        try {
            scanChatListNodes(root, now)
        } catch (_: Exception) {
            // Safely ignore transient UI tree changes
        }
    }

    /**
     * 掃描微信首頁聊天列表容器（ListView / RecyclerView 內的每一列項目）。
     * 典型列結構包含：[對話名稱, 時間字串, 最新預覽訊息（可能含「[3條] 發送者: 內容」）]。
     */
    private fun scanChatListNodes(root: AccessibilityNodeInfo, now: Long) {
        val listNodes = mutableListOf<AccessibilityNodeInfo>()
        findScrollableLists(root, listNodes)
        if (listNodes.isEmpty()) return

        for (list in listNodes) {
            val count = list.childCount.coerceAtMost(30)
            for (i in 0 until count) {
                val row = list.getChild(i) ?: continue
                val texts = mutableListOf<String>()
                collectLeafTexts(row, texts, maxItems = 8)
                parseAndIngestRow(texts, now)
            }
        }
    }

    private fun findScrollableLists(node: AccessibilityNodeInfo, out: MutableList<AccessibilityNodeInfo>) {
        val cls = node.className?.toString().orEmpty()
        if (cls.contains("ListView") || cls.contains("RecyclerView")) {
            out.add(node)
            return
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            findScrollableLists(child, out)
        }
    }

    private fun collectLeafTexts(node: AccessibilityNodeInfo, out: MutableList<String>, maxItems: Int) {
        if (out.size >= maxItems) return
        val t = node.text?.toString()?.trim()
        if (!t.isNullOrEmpty()) {
            out.add(t)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectLeafTexts(child, out, maxItems)
        }
    }

    private fun parseAndIngestRow(texts: List<String>, now: Long) {
        if (texts.size < 2) return

        // Filter out pure badge counts ("3", "99+") and timestamps ("12:30", "昨天", "週一")
        val meaningful = texts.filter { s ->
            !s.matches(Regex("^\\d+\\+?$")) &&
                !s.matches(Regex("^(\\d{1,2}:\\d{2}|昨天|前天|星期[一二三四五六日天]|週[一二三四五六日天]|周[一二三四五六日天]|\\d{1,2}月\\d{1,2}日|上午\\d{1,2}:\\d{2}|下午\\d{1,2}:\\d{2})$"))
        }
        if (meaningful.size < 2) return

        val title = meaningful[0].trim()
        val previewRaw = meaningful[1].trim()
        if (title.length > 48 || previewRaw.length < 2) return
        if (isIgnoredSystemRow(title)) return

        val cleanPreview = previewRaw
            .replace(Regex("^\\[\\d+[條条]\\]\\s*"), "")
            .replace(Regex("^\\[有人@我\\]\\s*"), "@我 ")
            .replace(Regex("^\\[草稿\\].*$"), "")
            .trim()
        if (cleanPreview.isEmpty()) return

        val colonMatch = Regex("^([^:：\\n]{1,28})[:：]\\s*(.+)$").find(cleanPreview)
        val isGroup: Boolean
        val sender: String
        val content: String

        if (colonMatch != null && colonMatch.groupValues[1].trim() != title) {
            isGroup = true
            sender = colonMatch.groupValues[1].trim()
            content = colonMatch.groupValues[2].trim()
        } else {
            isGroup = false
            sender = title
            content = cleanPreview
        }

        val inserted = WusperWeChatApp.instance.database.ingestMessage(
            sourceId = "",
            sourceName = title,
            sourceType = if (isGroup) SourceType.GROUP else SourceType.DIRECT,
            senderName = sender,
            content = content,
            timestamp = now,
            channel = CollectorChannel.ACCESSIBILITY_READER
        )
        if (inserted) {
            _capturedCount.value = _capturedCount.value + 1
        }
    }

    private fun isIgnoredSystemRow(title: String): Boolean {
        val ignored = setOf(
            "微信", "通訊錄", "通讯录", "發現", "发现", "我",
            "訂閱號消息", "订阅号消息", "微信團隊", "微信团队",
            "微信支付", "服務通知", "服务通知", "摺疊的群聊", "折叠的群聊"
        )
        return title in ignored
    }

    companion object {
        private const val WECHAT_PACKAGE = "com.tencent.mm"
        private const val SCAN_DEBOUNCE_MS = 600L

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _capturedCount = MutableStateFlow(0)
        val capturedCount: StateFlow<Int> = _capturedCount.asStateFlow()

        fun isEnabled(context: Context): Boolean {
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val target = ComponentName(context, WeChatAccessibilityCollectorService::class.java).flattenToString()
            return enabledServices.split(":").any {
                it.equals(target, ignoreCase = true) || it.contains(WeChatAccessibilityCollectorService::class.java.simpleName)
            }
        }
    }
}
