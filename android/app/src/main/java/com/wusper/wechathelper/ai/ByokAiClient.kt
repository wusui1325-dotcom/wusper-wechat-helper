package com.wusper.wechathelper.ai

import com.wusper.wechathelper.model.AiConfig
import com.wusper.wechathelper.model.ApiStyle
import com.wusper.wechathelper.model.ChatMessage
import com.wusper.wechathelper.model.ChatSource
import com.wusper.wechathelper.model.ReasoningEffort
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class AiCompletionResult(
    val content: String,
    val thinking: String,
    val modelUsed: String,
    val durationMs: Long
)

object ByokAiClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private const val MAX_PROMPT_CHARS = 80_000

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .build()

    private fun cleanBaseUrl(raw: String): String = raw.trim().trimEnd('/')

    private suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation {
            try {
                cancel()
            } catch (_: Exception) {
            }
        }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) {
                    cont.resume(response)
                } else {
                    response.close()
                }
            }
        })
    }

    /**
     * 自動拉取供應商可用模型清單（相容 OpenAI /v1/models 與 Anthropic /v1/models）。
     */
    suspend fun fetchModels(config: AiConfig): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            val base = cleanBaseUrl(config.baseUrl)
            require(base.startsWith("http")) { "請填寫有效的 API Base URL" }
            require(config.apiKey.isNotBlank()) { "請先填寫 API Key" }

            val url = "$base/models"
            val reqBuilder = Request.Builder().url(url).get()
            if (config.apiStyle == ApiStyle.ANTHROPIC) {
                reqBuilder.addHeader("x-api-key", config.apiKey.trim())
                reqBuilder.addHeader("anthropic-version", "2023-06-01")
            } else {
                reqBuilder.addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
            }

            client.newCall(reqBuilder.build()).awaitResponse().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("拉取失敗 (HTTP ${resp.code}): ${extractErrorDetail(body)}")
                }
                val root = JSONObject(body)
                val list = mutableListOf<String>()
                val dataArr = root.optJSONArray("data") ?: root.optJSONArray("models")
                if (dataArr != null) {
                    for (i in 0 until dataArr.length()) {
                        val item = dataArr.opt(i)
                        when (item) {
                            is JSONObject -> {
                                val id = item.optString("id").ifBlank { item.optString("name") }
                                if (id.isNotBlank()) list.add(id.removePrefix("models/"))
                            }
                            is String -> if (item.isNotBlank()) list.add(item)
                        }
                    }
                }
                val sorted = list.distinct().sorted()
                if (sorted.isEmpty()) throw IllegalStateException("端點未回傳任何可用模型")
                Result.success(sorted)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * 呼叫 BYOK 模型生成摘要或群組詳解。
     * - 支援即時協程取消（停止生成會立刻中止 HTTP 請求）
     * - 依供應商原生協議注入「獨立關閉深度思考」與「思考強度」，避免相衝突欄位導致 400
     * - 若部分模型限制 max_tokens 上限而回傳 400，會自動逐步降級重試（65536 -> 32768 -> 16384 -> 8192）
     */
    suspend fun generate(
        config: AiConfig,
        systemPrompt: String,
        userPrompt: String
    ): Result<AiCompletionResult> = withContext(Dispatchers.IO) {
        try {
            val startTime = System.currentTimeMillis()
            val base = cleanBaseUrl(config.baseUrl)
            require(base.startsWith("http")) { "請先於設定頁填寫有效的 API Base URL" }
            require(config.apiKey.isNotBlank()) { "請先於設定頁填寫 API Key" }
            require(config.modelId.isNotBlank()) { "請先選擇或輸入模型名稱" }

            val finalSystem = if (config.customSystemPrompt.isNotBlank()) {
                "${systemPrompt}\n\n額外偏好指示：${config.customSystemPrompt.trim()}"
            } else {
                systemPrompt
            }

            val result = if (config.apiStyle == ApiStyle.ANTHROPIC) {
                executeAnthropic(base, config, finalSystem, userPrompt, config.maxTokens, startTime)
            } else {
                executeOpenAiCompat(
                    base = base,
                    config = config,
                    systemPrompt = finalSystem,
                    userPrompt = userPrompt,
                    maxTokensToUse = config.maxTokens,
                    includeThinkingControl = true,
                    startTime = startTime
                )
            }
            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun executeOpenAiCompat(
        base: String,
        config: AiConfig,
        systemPrompt: String,
        userPrompt: String,
        maxTokensToUse: Int,
        includeThinkingControl: Boolean,
        startTime: Long
    ): AiCompletionResult {
        val url = "$base/chat/completions"
        val modelLower = config.modelId.lowercase()
        val isOpenAiReasoning = config.providerId == "openai" &&
            (modelLower.startsWith("o1") || modelLower.startsWith("o3") || modelLower.startsWith("o4") || modelLower.startsWith("gpt-5"))
        val isDeepSeekReasoner = modelLower.contains("deepseek-reasoner")

        val payload = JSONObject().apply {
            put("model", config.modelId.trim())
            put("stream", false)

            if (isOpenAiReasoning) {
                put("max_completion_tokens", maxTokensToUse)
            } else {
                put("max_tokens", maxTokensToUse)
                if (!isDeepSeekReasoner) {
                    put("temperature", config.temperature.toDouble())
                }
            }

            if (includeThinkingControl) {
                applyOpenAiThinkingControls(this, config, modelLower, isOpenAiReasoning)
            }

            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", systemPrompt)
                })
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", userPrompt)
                })
            })
        }

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        return client.newCall(request).awaitResponse().use { resp ->
            val rawBody = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val lowerErr = rawBody.lowercase()
                // 1) Auto step-down max_tokens if model enforces a lower cap
                if (resp.code == 400 && (lowerErr.contains("max_tokens") || lowerErr.contains("max_completion_tokens") || lowerErr.contains("exceed"))) {
                    val nextCap = stepDownMaxTokens(maxTokensToUse)
                    if (nextCap != null) {
                        return@use executeOpenAiCompat(
                            base = base,
                            config = config,
                            systemPrompt = systemPrompt,
                            userPrompt = userPrompt,
                            maxTokensToUse = nextCap,
                            includeThinkingControl = includeThinkingControl,
                            startTime = startTime
                        )
                    }
                }
                // 2) Auto-retry once without vendor-specific thinking fields if endpoint rejects them
                if (resp.code == 400 && includeThinkingControl) {
                    return@use executeOpenAiCompat(
                        base = base,
                        config = config,
                        systemPrompt = systemPrompt,
                        userPrompt = userPrompt,
                        maxTokensToUse = maxTokensToUse,
                        includeThinkingControl = false,
                        startTime = startTime
                    )
                }
                throw IllegalStateException("模型請求失敗 (HTTP ${resp.code}): ${extractErrorDetail(rawBody)}")
            }

            val root = JSONObject(rawBody)
            val choices = root.optJSONArray("choices")
            val firstChoice = choices?.optJSONObject(0)
            val msgObj = firstChoice?.optJSONObject("message")
            val rawContent = msgObj?.optString("content", "").orEmpty()
            val reasoningField = msgObj?.optString("reasoning_content", "")
                ?.ifBlank { msgObj.optString("reasoning", "") }
                .orEmpty()

            val (cleanContent, inlineThink) = splitThinkTags(rawContent)
            val combinedThink = listOf(reasoningField.trim(), inlineThink.trim())
                .filter { it.isNotEmpty() }
                .joinToString("\n\n")

            AiCompletionResult(
                content = cleanContent.ifBlank { rawContent.trim() },
                thinking = combinedThink,
                modelUsed = root.optString("model", config.modelId),
                durationMs = System.currentTimeMillis() - startTime
            )
        }
    }

    private fun stepDownMaxTokens(current: Int): Int? = when {
        current > 32768 -> 32768
        current > 16384 -> 16384
        current > 8192 -> 8192
        current > 4096 -> 4096
        else -> null
    }

    /**
     * 依各家供應商官方規格精準注入思考控制參數（避免同時送出衝突欄位）。
     */
    private fun applyOpenAiThinkingControls(
        payload: JSONObject,
        config: AiConfig,
        modelLower: String,
        isOpenAiReasoning: Boolean
    ) {
        val pid = config.providerId
        if (config.disableDeepThinking) {
            when {
                pid == "deepseek" -> {
                    payload.put("thinking", JSONObject().put("type", "disabled"))
                }
                pid == "siliconflow" || pid == "dashscope" || modelLower.contains("qwen") -> {
                    payload.put("enable_thinking", false)
                }
                pid == "zhipu" || modelLower.contains("glm") -> {
                    payload.put("thinking", JSONObject().put("type", "disabled"))
                }
                pid == "openrouter" -> {
                    payload.put("reasoning", JSONObject().put("enabled", false))
                }
                pid == "gemini" -> {
                    payload.put("reasoning_effort", "none")
                }
                isOpenAiReasoning -> {
                    payload.put("reasoning_effort", "low")
                }
                pid == "custom" -> {
                    if (modelLower.contains("deepseek") || modelLower.contains("qwen") || modelLower.contains("r1") || modelLower.contains("think")) {
                        payload.put("enable_thinking", false)
                    }
                }
            }
        } else {
            val effort = config.reasoningEffort
            when {
                pid == "deepseek" -> {
                    payload.put("thinking", JSONObject().put("type", "enabled"))
                    if (effort != ReasoningEffort.NONE) {
                        payload.put("reasoning_effort", effort.code)
                    }
                }
                pid == "siliconflow" || pid == "dashscope" || modelLower.contains("qwen") -> {
                    payload.put("enable_thinking", true)
                }
                pid == "zhipu" || modelLower.contains("glm") -> {
                    payload.put("thinking", JSONObject().put("type", "enabled"))
                }
                pid == "openrouter" -> {
                    if (effort != ReasoningEffort.NONE) {
                        payload.put("reasoning", JSONObject().put("effort", effort.code))
                    }
                }
                pid == "gemini" || isOpenAiReasoning -> {
                    if (effort != ReasoningEffort.NONE) {
                        payload.put("reasoning_effort", effort.code)
                    }
                }
            }
        }
    }

    private suspend fun executeAnthropic(
        base: String,
        config: AiConfig,
        systemPrompt: String,
        userPrompt: String,
        maxTokensToUse: Int,
        startTime: Long
    ): AiCompletionResult {
        val url = "$base/messages"
        val payload = JSONObject().apply {
            put("model", config.modelId.trim())
            put("max_tokens", maxTokensToUse)
            put("system", systemPrompt)
            if (config.disableDeepThinking) {
                put("temperature", config.temperature.toDouble())
            } else if (config.reasoningEffort != ReasoningEffort.NONE) {
                val budget = when (config.reasoningEffort) {
                    ReasoningEffort.LOW -> 2048
                    ReasoningEffort.MEDIUM -> 8192
                    ReasoningEffort.HIGH -> 16384
                    ReasoningEffort.NONE -> 0
                }
                if (budget > 0) {
                    val safeMax = maxOf(maxTokensToUse, budget + 4096)
                    put("max_tokens", safeMax)
                    put("thinking", JSONObject().apply {
                        put("type", "enabled")
                        put("budget_tokens", budget)
                    })
                }
            }
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", userPrompt)
                })
            })
        }

        val request = Request.Builder()
            .url(url)
            .addHeader("x-api-key", config.apiKey.trim())
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        return client.newCall(request).awaitResponse().use { resp ->
            val rawBody = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                if (resp.code == 400 && rawBody.lowercase().contains("max_tokens")) {
                    val nextCap = stepDownMaxTokens(maxTokensToUse)
                    if (nextCap != null) {
                        return@use executeAnthropic(base, config, systemPrompt, userPrompt, nextCap, startTime)
                    }
                }
                throw IllegalStateException("Anthropic 請求失敗 (HTTP ${resp.code}): ${extractErrorDetail(rawBody)}")
            }
            val root = JSONObject(rawBody)
            val contentArr = root.optJSONArray("content")
            val textParts = mutableListOf<String>()
            val thinkParts = mutableListOf<String>()
            if (contentArr != null) {
                for (i in 0 until contentArr.length()) {
                    val block = contentArr.optJSONObject(i) ?: continue
                    when (block.optString("type")) {
                        "thinking" -> thinkParts.add(block.optString("thinking"))
                        "text" -> textParts.add(block.optString("text"))
                    }
                }
            }
            AiCompletionResult(
                content = textParts.joinToString("\n").trim(),
                thinking = thinkParts.joinToString("\n").trim(),
                modelUsed = root.optString("model", config.modelId),
                durationMs = System.currentTimeMillis() - startTime
            )
        }
    }

    private fun extractErrorDetail(rawBody: String): String {
        return try {
            val obj = JSONObject(rawBody)
            val errObj = obj.optJSONObject("error")
            errObj?.optString("message")?.ifBlank { rawBody.take(240) }
                ?: obj.optString("message").ifBlank { rawBody.take(240) }
        } catch (_: Exception) {
            rawBody.take(240)
        }
    }

    private fun splitThinkTags(raw: String): Pair<String, String> {
        val regex = Regex("<think>(.*?)</think>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val thinks = regex.findAll(raw).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.toList()
        val cleaned = regex.replace(raw, "").trim()
        return cleaned to thinks.joinToString("\n\n")
    }

    // ---------- Prompt Builders with Context Budget Guard ----------

    private fun formatTime(ts: Long): String {
        val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
        return fmt.format(Date(ts))
    }

    private fun trimToBudget(messages: List<ChatMessage>): Pair<List<ChatMessage>, Int> {
        var chars = 0
        val kept = ArrayList<ChatMessage>()
        // Keep newest messages first within budget, then restore chronological order
        for (m in messages.asReversed()) {
            val len = m.sourceName.length + m.senderName.length + m.content.length + 24
            if (chars + len > MAX_PROMPT_CHARS && kept.isNotEmpty()) break
            kept.add(m)
            chars += len
        }
        kept.reverse()
        val dropped = messages.size - kept.size
        return kept to dropped
    }

    fun buildGlobalBriefingPrompts(messages: List<ChatMessage>): Pair<String, String> {
        val system = """
            你是用戶的專屬微信未讀訊息情報助理。請用繁體中文、條理清晰、精煉且不遺漏關鍵細節的方式，匯報所有來源的未讀訊息。
            輸出結構請依序包含：
            ## 1. 全局概況
            一句話概括目前未讀重點與緊急度。
            ## 2. 緊急待辦與需回覆事項
            列出被 @、有截止時間、或需要決策與回覆的項目（標明來源與發送者）。
            ## 3. 群組重點摘要
            逐一整理每個群組的核心討論與結論。
            ## 4. 私訊重點
            整理一對一私訊內容與建議動作。
            ## 5. 低優先級 / 可略過
            簡短帶過純閒聊或一般通知。
        """.trimIndent()

        val (kept, dropped) = trimToBudget(messages)
        val grouped = kept.groupBy { it.sourceName }
        val sb = StringBuilder()
        sb.append("以下為自動收集到的全部未讀微信訊息（共 ${kept.size} 條，來自 ${grouped.size} 個來源")
        if (dropped > 0) sb.append("；另有 $dropped 條更早訊息已略過以控制上下文長度")
        sb.append("）：\n\n")
        grouped.forEach { (sourceName, list) ->
            sb.append("### 來源：$sourceName（${list.size} 條）\n")
            list.forEach { m ->
                sb.append("- [${formatTime(m.timestamp)}] ${m.senderName}: ${m.content}\n")
            }
            sb.append("\n")
        }
        sb.append("請開始產生完整的未讀訊息總結匯報。")
        return system to sb.toString()
    }

    fun buildGroupDeepDivePrompts(source: ChatSource, messages: List<ChatMessage>, includeRead: Boolean): Pair<String, String> {
        val system = """
            你是專業的群組對話分析助理。請針對用戶指定的單一微信來源進行深度詳解，使用繁體中文，不遺漏任何重要細節、時間點、人名與決議。
            請依序輸出：
            ## 1. 核心摘要
            快速掌握本段對話在討論什麼。
            ## 2. 議題逐項詳解
            將對話按主題拆解，列出關鍵時間線、各方觀點與結論。
            ## 3. 關鍵人物與待辦
            誰提出什麼要求、有沒有提到用戶或截止時間。
            ## 4. 建議回覆草稿
            提供 1–2 條簡潔得體、可直接複製發送的回覆建議。
        """.trimIndent()

        val (kept, dropped) = trimToBudget(messages)
        val scopeLabel = if (includeRead) "含近期歷史上下文" else "僅未讀訊息"
        val sb = StringBuilder()
        sb.append("指定分析來源：${source.name}（${source.type.label}，$scopeLabel，共 ${kept.size} 條")
        if (dropped > 0) sb.append("；已略過更早 $dropped 條")
        sb.append("）\n\n")
        kept.forEach { m ->
            val tag = if (m.isRead) "[已讀]" else "[未讀]"
            sb.append("- $tag [${formatTime(m.timestamp)}] ${m.senderName}: ${m.content}\n")
        }
        sb.append("\n請對以上對話進行詳盡解析。")
        return system to sb.toString()
    }

    fun buildFollowUpPrompts(
        contextTitle: String,
        messages: List<ChatMessage>,
        previousReport: String,
        question: String
    ): Pair<String, String> {
        val system = "你是微信訊息助理，請完全根據提供的對話紀錄與前次摘要，精準、簡潔地回答用戶的追問（繁體中文）。若紀錄中沒有提及，請直接說明。"
        val (kept, _) = trimToBudget(messages.takeLast(150))
        val sb = StringBuilder()
        sb.append("對話範圍：$contextTitle\n\n")
        sb.append("【原始訊息紀錄】\n")
        kept.forEach { m ->
            sb.append("- [${formatTime(m.timestamp)}] ${m.sourceName} / ${m.senderName}: ${m.content}\n")
        }
        if (previousReport.isNotBlank()) {
            sb.append("\n【前次 AI 報告摘要】\n${previousReport.take(3000)}\n")
        }
        sb.append("\n【用戶追問】\n$question")
        return system to sb.toString()
    }
}
