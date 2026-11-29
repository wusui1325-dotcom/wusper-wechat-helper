package com.wusper.wechathelper.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.wusper.wechathelper.model.AiReport
import com.wusper.wechathelper.model.ChatMessage
import com.wusper.wechathelper.model.ChatSource
import com.wusper.wechathelper.model.CollectorChannel
import com.wusper.wechathelper.model.SourceType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

class MessageDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    private val _changeTick = MutableStateFlow(0L)
    val changeTick: StateFlow<Long> = _changeTick.asStateFlow()

    private fun notifyChanged() {
        _changeTick.value = System.nanoTime()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS sources (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                type TEXT NOT NULL,
                is_muted INTEGER NOT NULL DEFAULT 0,
                channel TEXT NOT NULL,
                last_preview TEXT NOT NULL DEFAULT '',
                last_timestamp INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                source_id TEXT NOT NULL,
                source_name TEXT NOT NULL,
                sender_name TEXT NOT NULL,
                content TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                is_read INTEGER NOT NULL DEFAULT 0,
                channel TEXT NOT NULL,
                msg_hash TEXT NOT NULL UNIQUE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_source_read ON messages(source_id, is_read, timestamp)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS reports (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                scope_type TEXT NOT NULL,
                source_id TEXT,
                source_name TEXT NOT NULL,
                model_name TEXT NOT NULL,
                prompt_summary TEXT NOT NULL,
                markdown_content TEXT NOT NULL,
                thinking_content TEXT NOT NULL DEFAULT '',
                message_count INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                duration_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            try {
                db.execSQL("ALTER TABLE reports ADD COLUMN duration_ms INTEGER NOT NULL DEFAULT 0")
            } catch (_: Exception) {
                // Column already exists
            }
        }
    }

    @Synchronized
    fun ingestMessage(
        sourceId: String,
        sourceName: String,
        sourceType: SourceType,
        senderName: String,
        content: String,
        timestamp: Long = System.currentTimeMillis(),
        channel: CollectorChannel,
        externalMsgId: String? = null
    ): Boolean {
        val cleanContent = content.trim()
        val cleanSourceName = sourceName.trim().ifEmpty { "未命名來源" }
        val cleanSender = senderName.trim().ifEmpty { cleanSourceName }
        if (cleanContent.isEmpty()) return false

        val normalizedSourceId = sourceId.trim().ifEmpty {
            "src_${sha256("${sourceType.code}:$cleanSourceName").take(16)}"
        }

        // Prefer exact WeChat MsgId when available; otherwise 15-second dedup window across channels
        val hash = if (!externalMsgId.isNullOrBlank()) {
            sha256("ext:$externalMsgId")
        } else {
            val bucket = timestamp / 15_000L
            sha256("$cleanSourceName|$cleanSender|$cleanContent|$bucket")
        }

        val db = writableDatabase
        db.beginTransaction()
        try {
            val msgValues = ContentValues().apply {
                put("source_id", normalizedSourceId)
                put("source_name", cleanSourceName)
                put("sender_name", cleanSender)
                put("content", cleanContent)
                put("timestamp", timestamp)
                put("is_read", 0)
                put("channel", channel.code)
                put("msg_hash", hash)
            }
            val rowId = db.insertWithOnConflict("messages", null, msgValues, SQLiteDatabase.CONFLICT_IGNORE)
            if (rowId == -1L) {
                return false
            }

            // Preserve existing mute flag and keep newest timestamp if out-of-order message arrives
            var existingMuted = 0
            var existingTs = 0L
            var existingPreview = ""
            db.rawQuery(
                "SELECT is_muted, last_timestamp, last_preview FROM sources WHERE id = ?",
                arrayOf(normalizedSourceId)
            ).use { c ->
                if (c.moveToFirst()) {
                    existingMuted = c.getInt(0)
                    existingTs = c.getLong(1)
                    existingPreview = c.getString(2)
                }
            }

            val newPreview = if (sourceType == SourceType.GROUP && cleanSender != cleanSourceName) {
                "$cleanSender: $cleanContent"
            } else {
                cleanContent
            }.take(120)

            val finalTs = maxOf(existingTs, timestamp)
            val finalPreview = if (timestamp >= existingTs || existingPreview.isBlank()) newPreview else existingPreview

            val srcValues = ContentValues().apply {
                put("id", normalizedSourceId)
                put("name", cleanSourceName)
                put("type", sourceType.code)
                put("is_muted", existingMuted)
                put("channel", channel.code)
                put("last_preview", finalPreview)
                put("last_timestamp", finalTs)
            }
            db.insertWithOnConflict("sources", null, srcValues, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
            notifyChanged()
            return true
        } finally {
            db.endTransaction()
        }
    }

    fun getSources(): List<ChatSource> {
        val list = mutableListOf<ChatSource>()
        val sql = """
            SELECT s.id, s.name, s.type, s.is_muted, s.channel, s.last_preview, s.last_timestamp,
                   COALESCE(SUM(CASE WHEN m.is_read = 0 THEN 1 ELSE 0 END), 0) AS unread_cnt,
                   COUNT(m.id) AS total_cnt
            FROM sources s
            LEFT JOIN messages m ON s.id = m.source_id
            GROUP BY s.id
            ORDER BY unread_cnt DESC, s.last_timestamp DESC
        """.trimIndent()
        readableDatabase.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                list.add(
                    ChatSource(
                        id = c.getString(0),
                        name = c.getString(1),
                        type = SourceType.fromCode(c.getString(2)),
                        isMuted = c.getInt(3) == 1,
                        channel = CollectorChannel.fromCode(c.getString(4)),
                        lastMessagePreview = c.getString(5),
                        lastTimestamp = c.getLong(6),
                        unreadCount = c.getInt(7),
                        totalCount = c.getInt(8)
                    )
                )
            }
        }
        return list
    }

    fun getTotalUnreadCount(excludeMuted: Boolean = true): Int {
        val sql = if (excludeMuted) {
            """
            SELECT COUNT(m.id) FROM messages m
            INNER JOIN sources s ON m.source_id = s.id
            WHERE m.is_read = 0 AND s.is_muted = 0
            """.trimIndent()
        } else {
            "SELECT COUNT(id) FROM messages WHERE is_read = 0"
        }
        readableDatabase.rawQuery(sql, null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun getAllUnreadMessages(excludeMuted: Boolean = true, limit: Int = 500): List<ChatMessage> {
        val sql = if (excludeMuted) {
            """
            SELECT m.id, m.source_id, m.source_name, m.sender_name, m.content, m.timestamp, m.is_read, m.channel, m.msg_hash
            FROM messages m
            INNER JOIN sources s ON m.source_id = s.id
            WHERE m.is_read = 0 AND s.is_muted = 0
            ORDER BY m.timestamp ASC
            LIMIT ?
            """.trimIndent()
        } else {
            """
            SELECT id, source_id, source_name, sender_name, content, timestamp, is_read, channel, msg_hash
            FROM messages
            WHERE is_read = 0
            ORDER BY timestamp ASC
            LIMIT ?
            """.trimIndent()
        }
        return queryMessages(sql, arrayOf(limit.toString()))
    }

    fun getMessagesForSource(sourceId: String, unreadOnly: Boolean, limit: Int = 300): List<ChatMessage> {
        val sql = if (unreadOnly) {
            """
            SELECT id, source_id, source_name, sender_name, content, timestamp, is_read, channel, msg_hash
            FROM messages
            WHERE source_id = ? AND is_read = 0
            ORDER BY timestamp ASC
            LIMIT ?
            """.trimIndent()
        } else {
            """
            SELECT id, source_id, source_name, sender_name, content, timestamp, is_read, channel, msg_hash
            FROM messages
            WHERE source_id = ?
            ORDER BY timestamp ASC
            LIMIT ?
            """.trimIndent()
        }
        return queryMessages(sql, arrayOf(sourceId, limit.toString()))
    }

    private fun queryMessages(sql: String, args: Array<String>): List<ChatMessage> {
        val result = mutableListOf<ChatMessage>()
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                result.add(
                    ChatMessage(
                        id = c.getLong(0),
                        sourceId = c.getString(1),
                        sourceName = c.getString(2),
                        senderName = c.getString(3),
                        content = c.getString(4),
                        timestamp = c.getLong(5),
                        isRead = c.getInt(6) == 1,
                        channel = CollectorChannel.fromCode(c.getString(7)),
                        msgHash = c.getString(8)
                    )
                )
            }
        }
        return result
    }

    @Synchronized
    fun markSourceRead(sourceId: String) {
        val cv = ContentValues().apply { put("is_read", 1) }
        writableDatabase.update("messages", cv, "source_id = ? AND is_read = 0", arrayOf(sourceId))
        notifyChanged()
    }

    @Synchronized
    fun markAllRead() {
        val cv = ContentValues().apply { put("is_read", 1) }
        writableDatabase.update("messages", cv, "is_read = 0", null)
        notifyChanged()
    }

    @Synchronized
    fun toggleSourceMute(sourceId: String) {
        writableDatabase.execSQL(
            "UPDATE sources SET is_muted = CASE WHEN is_muted = 1 THEN 0 ELSE 1 END WHERE id = ?",
            arrayOf(sourceId)
        )
        notifyChanged()
    }

    @Synchronized
    fun deleteSource(sourceId: String) {
        writableDatabase.delete("messages", "source_id = ?", arrayOf(sourceId))
        writableDatabase.delete("sources", "id = ?", arrayOf(sourceId))
        notifyChanged()
    }

    @Synchronized
    fun saveReport(
        scopeType: String,
        sourceId: String?,
        sourceName: String,
        modelName: String,
        promptSummary: String,
        markdownContent: String,
        thinkingContent: String,
        messageCount: Int,
        durationMs: Long = 0L
    ): Long {
        val cv = ContentValues().apply {
            put("scope_type", scopeType)
            put("source_id", sourceId)
            put("source_name", sourceName)
            put("model_name", modelName)
            put("prompt_summary", promptSummary)
            put("markdown_content", markdownContent)
            put("thinking_content", thinkingContent)
            put("message_count", messageCount)
            put("created_at", System.currentTimeMillis())
            put("duration_ms", durationMs)
        }
        val id = writableDatabase.insert("reports", null, cv)
        notifyChanged()
        return id
    }

    fun getReports(limit: Int = 80): List<AiReport> {
        val list = mutableListOf<AiReport>()
        readableDatabase.rawQuery(
            """
            SELECT id, scope_type, source_id, source_name, model_name, prompt_summary,
                   markdown_content, thinking_content, message_count, created_at, duration_ms
            FROM reports
            ORDER BY created_at DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    AiReport(
                        id = c.getLong(0),
                        scopeType = c.getString(1),
                        sourceId = c.getString(2),
                        sourceName = c.getString(3),
                        modelName = c.getString(4),
                        promptSummary = c.getString(5),
                        markdownContent = c.getString(6),
                        thinkingContent = c.getString(7),
                        messageCount = c.getInt(8),
                        createdAt = c.getLong(9),
                        durationMs = c.getLong(10)
                    )
                )
            }
        }
        return list
    }

    @Synchronized
    fun deleteReport(id: Long) {
        writableDatabase.delete("reports", "id = ?", arrayOf(id.toString()))
        notifyChanged()
    }

    @Synchronized
    fun clearAllReports() {
        writableDatabase.delete("reports", null, null)
        notifyChanged()
    }

    @Synchronized
    fun clearAllMessages() {
        writableDatabase.delete("messages", null, null)
        writableDatabase.delete("sources", null, null)
        notifyChanged()
    }

    fun exportAllAsJson(): String {
        val root = JSONObject()
        val sourcesArr = JSONArray()
        for (s in getSources()) {
            val sObj = JSONObject().apply {
                put("id", s.id)
                put("name", s.name)
                put("type", s.type.code)
                put("unreadCount", s.unreadCount)
                put("isMuted", s.isMuted)
                put("channel", s.channel.code)
            }
            val msgsArr = JSONArray()
            for (m in getMessagesForSource(s.id, unreadOnly = false, limit = 500)) {
                msgsArr.put(JSONObject().apply {
                    put("sender", m.senderName)
                    put("content", m.content)
                    put("timestamp", m.timestamp)
                    put("isRead", m.isRead)
                })
            }
            sObj.put("messages", msgsArr)
            sourcesArr.put(sObj)
        }
        root.put("exportedAt", System.currentTimeMillis())
        root.put("sources", sourcesArr)
        return root.toString(2)
    }

    @Synchronized
    fun seedDemoUnreadMessages() {
        val now = System.currentTimeMillis()
        val demo = listOf(
            Triple("產品研發核心群", "Kenji", "大家注意，v2.4 的發布窗口改到明天下午 3 點，今晚 10 點前必須凍結 main 分支。"),
            Triple("產品研發核心群", "Mina", "Android 端的 WebView 記憶體洩漏剛修完，已推 PR #148，需要 @你 幫忙 review 一下。"),
            Triple("產品研發核心群", "Alex", "剛測過 DeepSeek API 在高 max_tokens 下很穩定，記得預設把深度思考關掉不然等太久。"),
            Triple("產品研發核心群", "Mina", "另外設計稿更新了黑白極簡版的圖示，晚點同步到 Figma。"),
            Triple("週末行山吹水群", "阿明", "星期六早上去龍脊行山，朝早 9 點筲箕灣地鐵站 A3 出口集合！"),
            Triple("週末行山吹水群", "Chloe", "+1，我帶兩支水同能量棒，天氣預報話多雲涼爽。"),
            Triple("週末行山吹水群", "阿傑", "可能會遲 10 分鐘，大家唔使等我太耐，上到入口見。"),
            Triple("週末行山吹水群", "阿明", "好，順便問下 @你 今次來唔來？要報人數訂位食海鮮。"),
            Triple("家庭群", "媽咪", "今晚返唔返屋企食飯？煲咗老火湯，如果加班就留起俾你聽日飲。"),
            Triple("家庭群", "細佬", "我今晚 7 點半到家。")
        )
        demo.forEachIndexed { idx, (group, sender, text) ->
            ingestMessage(
                sourceId = "demo_group_${group.hashCode()}",
                sourceName = group,
                sourceType = SourceType.GROUP,
                senderName = sender,
                content = text,
                timestamp = now - (demo.size - idx) * 180_000L,
                channel = CollectorChannel.MANUAL_IMPORT
            )
        }
        ingestMessage(
            sourceId = "demo_dm_david",
            sourceName = "David（合作夥伴）",
            sourceType = SourceType.DIRECT,
            senderName = "David（合作夥伴）",
            content = "方便的話今天中午前把報價單 PDF 發我一下，客戶下午要過會。",
            timestamp = now - 60_000L,
            channel = CollectorChannel.MANUAL_IMPORT
        )
    }

    companion object {
        private const val DB_NAME = "wusper_wechat_helper.db"
        private const val DB_VERSION = 2

        private fun sha256(input: String): String {
            val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
