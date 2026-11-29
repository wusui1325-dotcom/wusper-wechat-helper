package com.wusper.wechathelper.sync

import com.wusper.wechathelper.data.MessageDatabase
import com.wusper.wechathelper.model.CollectorChannel
import com.wusper.wechathelper.model.ServerSyncConfig
import com.wusper.wechathelper.model.SourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class BridgeHealthResult(
    val version: String,
    val totalMessages: Int,
    val totalSources: Int,
    val authEnabled: Boolean
)

data class BridgeSyncResult(
    val fetchedCount: Int,
    val insertedCount: Int,
    val latestTimestamp: Long
)

object BridgeSyncClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun cleanUrl(raw: String): String = raw.trim().trimEnd('/')

    suspend fun checkHealth(config: ServerSyncConfig): Result<BridgeHealthResult> = withContext(Dispatchers.IO) {
        runCatching {
            val base = cleanUrl(config.baseUrl)
            require(base.startsWith("http")) { "請填寫有效的伺服器網址（http:// 或 https://）" }

            val reqBuilder = Request.Builder().url("$base/health").get()
            if (config.token.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer ${config.token.trim()}")
            }
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("伺服器回應 HTTP ${resp.code}：${body.take(160)}")
                }
                val obj = JSONObject(body)
                val service = obj.optString("service", "")
                val version = obj.optString("version", "")
                if (service != "wusper-wechat-bridge" && version.isBlank()) {
                    throw IllegalStateException("此網址不是 Wusper WeChat Bridge（請確認加上 :8787 埠號或反代至 8787）")
                }
                BridgeHealthResult(
                    version = version.ifBlank { "1.x" },
                    totalMessages = obj.optInt("total_messages", 0),
                    totalSources = obj.optInt("total_sources", 0),
                    authEnabled = obj.optBoolean("auth_enabled", false)
                )
            }
        }
    }

    suspend fun syncMessages(
        config: ServerSyncConfig,
        database: MessageDatabase
    ): Result<BridgeSyncResult> = withContext(Dispatchers.IO) {
        runCatching {
            val base = cleanUrl(config.baseUrl)
            require(base.startsWith("http")) { "請先於設定頁填寫自架伺服器網址" }

            val url = "$base/api/v1/messages?since=${config.lastSyncTimestamp}&limit=300"
            val reqBuilder = Request.Builder().url(url).get()
            if (config.token.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer ${config.token.trim()}")
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("同步失敗 (HTTP ${resp.code})：${body.take(180)}")
                }
                val root = JSONObject(body)
                val arr = root.optJSONArray("messages")
                var inserted = 0
                var fetched = 0
                var latestTs = config.lastSyncTimestamp

                if (arr != null) {
                    fetched = arr.length()
                    for (i in 0 until arr.length()) {
                        val m = arr.optJSONObject(i) ?: continue
                        val extId = m.optString("external_msg_id", "").ifBlank { null }
                        val sourceId = m.optString("source_id", "")
                        val sourceName = m.optString("source_name", "伺服器來源")
                        val isGroup = m.optBoolean("is_group", true)
                        val sender = m.optString("sender_name", sourceName)
                        val content = m.optString("content", "")
                        val ts = m.optLong("timestamp", System.currentTimeMillis())
                        if (ts > latestTs) latestTs = ts

                        val ok = database.ingestMessage(
                            sourceId = sourceId,
                            sourceName = sourceName,
                            sourceType = if (isGroup) SourceType.GROUP else SourceType.DIRECT,
                            senderName = sender,
                            content = content,
                            timestamp = ts,
                            channel = CollectorChannel.SERVER_BRIDGE,
                            externalMsgId = extId
                        )
                        if (ok) inserted++
                    }
                }
                val serverLatest = root.optLong("latest_timestamp", latestTs)
                BridgeSyncResult(
                    fetchedCount = fetched,
                    insertedCount = inserted,
                    latestTimestamp = maxOf(latestTs, serverLatest)
                )
            }
        }
    }
}
