package com.wusper.wechathelper.ai

import com.wusper.wechathelper.model.AiConfig
import com.wusper.wechathelper.model.ApiStyle
import com.wusper.wechathelper.model.ChatMessage
import com.wusper.wechathelper.model.ChatSource
import com.wusper.wechathelper.model.ReasoningEffort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class AiCompletionResult(
    val content: String,
    val thinking: String,
    val modelUsed: String
)

object ByokAiClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .build()

    private fun cleanBaseUrl(raw: String): String = raw.trim().trimEnd('/')

    /**
     * 自動拉取供應商可用模型清單（相容 OpenAI /v1/models 與 Anthropic /v1/models）。
     */
    suspend fun fetchModels(config: AiConfig): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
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

            client.newCall(reqBuilder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("拉取失敗 (HTTP ${resp.code}): ${body.take(220)}")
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
                sorted
            }
        }
    }

    /**
     * 呼叫 BYOK 模型生成摘要或群組詳解。
     * - 自動拉高 max_tokens（預設 16384，最高可至 131072）
     * - 深度思考開關（disableDeepThinking）與思考強度（reasoningEffort）完全獨立控制
     * - 若部分中轉站不支援延伸思考參數而回傳 400，會自動降級重試一次確保穩定成功
     */
    suspend fun generate(
        config: AiConfig,
        systemPrompt: String,
        userPrompt: String
    ): Result<AiCompletionResult> = withContext(Dispatchers.IO) {
        runCatching {
            val base = cleanBaseUrl(config.baseUrl)
            require(base.startsWith("http")) { "請先於設定頁填寫有效的 API Base URL" }
            require(config.apiKey.isNotBlank()) { "請先於設定頁填寫 API Key" }
            require(config.modelId.isNotBlank()) { "請先選擇或輸入模型名稱" }

            val finalSystem = if (config.customSystemPrompt.isNotBlank()) {
                "${systemPrompt}\n\n額外偏好指示：${config.customSystemPrompt.trim()}"
            } else {
                systemPrompt
            }

            if (config.apiStyle == ApiStyle.ANTHROPIC) {
                executeAnthropic(base, config, finalSystem, userPrompt)
            } else {
                executeOpenAiCompat(base, config, finalSystem, userPrompt, includeThinkingControl = true)
            }
        }
    }

    private fun executeOpenAiCompat(
        base: String,
        config: AiConfig,
        systemPrompt: String,
        userPrompt: String,
        includeThinkingControl: Boolean
    ): AiCompletionResult {
        val url = "$base/chat/completions"
        val modelLower = config.modelId.lowercase()
        val isOpenAiReasoning = config.providerId == "openai" &&
            (modelLower.startsWith("o1") || modelLower.startsWith("o3") || modelLower.startsWith("o4") || modelLower.startsWith("gpt-5"))

        val payload = JSONObject().apply {
            put("model", config.modelId.trim())
            put("stream", false)

            // High max_tokens policy
            if (isOpenAiReasoning) {
                put("max_completion_tokens", config.maxTokens)
            } else {
                put("max_tokens", config.maxTokens)
                put("temperature", config.temperature.toDouble())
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

        return client.newCall(request).execute().use { resp ->
            val rawBody = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                // Auto-retry once without vendor-specific thinking fields if endpoint returns 400
                if (resp.code == 400 && includeThinkingControl) {
                    return executeOpenAiCompat(base, config, systemPrompt, userPrompt, includeThinkingControl = false)
                }
                throw IllegalStateException("模型請求失敗 (HTTP ${resp.code}): ${rawBody.take(280)}")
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
                modelUsed = root.optString("model", config.modelId)
            )
        }
    }

    /**
     * 獨立處理「關閉深度思考」與「思考強度」，針對 DeepSeek / SiliconFlow / DashScope / Zhipu / OpenRouter / Gemini / OpenAI 精準注入。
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
                pid == "deepseek" || modelLower.contains("deepseek") -> {
                    payload.put("thinking", JSONObject().put("type", "disabled"))
                    payload.put("enable_thinking", false)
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
                else -> {
                    // Custom / generic endpoint: safe opt-out when model looks like a thinking model
                    if (modelLower.contains("r1") || modelLower.contains("think") || modelLower.contains("reason")) {
                        payload.put("enable_thinking", false)
                    }
                }
            }
        } else {
            // Deep thinking enabled -> apply independent reasoningEffort
            val effort = config.reasoningEffort
            when {
                pid == "deepseek" || modelLower.contains("deepseek") -> {
                    payload.put("thinking", JSONObject().put("type", "enabled"))
                    payload.put("enable_thinking", true)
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

    private fun executeAnthropic(
        base: String,
        config: AiConfig,
        systemPrompt: String,
        userPrompt: String
    ): AiCompletionResult {
        val url = "$base/messages"
        val payload = JSONObject().apply {
            put("model", config.modelId.trim())
            put("max_tokens", config.maxTokens)
            put("system", systemPrompt)
            if (config.disableDeepThinking) {
                put("temperature", config.temperature.toDouble())
                // Omitting thinking cleanly disables Extended Thinking in Anthropic Messages API
            } else if (config.reasoningEffort != ReasoningEffort.NONE) {
                val budget = when (config.reasoningEffort) {
                    ReasoningEffort.LOW -> 2048
                    ReasoningEffort.MEDIUM -> 8192
                    ReasoningEffort.HIGH -> 16384
                    ReasoningEffort.NONE -> 0
                }
                if (budget > 0) {
                    val safeMax = maxOf(config.maxTokens, budget + 4096)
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

        return client.newCall(request).execute().use { resp ->
            val rawBody = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Anthropic 請求失敗 (HTTP ${resp.code}): ${rawBody.take(280)}")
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
                modelUsed = root.optString("model", config.modelId)
            )
        }
    }

    private fun splitThinkTags(raw: String): Pair<String, String> {
        val regex = Regex("<think>(.*?)</think>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val thinks = regex.findAll(raw).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.toList()
        val cleaned = regex.replace(raw, "").trim()
        return cleaned to thinks.joinToString("\n\n")
    }

    // ---------- Prompt Builders ----------

    private val timeFmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())

    fun buildGlobalBriefingPrompts(messages: List<ChatMessage>): Pair<String, String> {
        val system = """
            你是用戶的專屬微信未讀訊息情報助理。請用繁體中文、條理清晰、精煉且不遺漏關鍵細節的方式，匯報所有來源的未讀訊息。
            輸出結構請依序包含：
            1. 【全局概況】：一句話概括目前未讀重點與緊急度。
            2. 【緊急待辦 / 需回覆事項】：列出被 @、有截止時間、或需要你決策與回覆的項目（標明來源與發送者）。
            3. 【群組重點摘要】：逐一整理每個群組的核心討論與結論。
            4. 【私訊重點】：整理一對一私訊內容與建議動作。
            5. 【低優先級 / 可略過】：簡短帶過純閒聊或通知類訊息。
        """.trimIndent()

        val grouped = messages.groupBy { it.sourceName }
        val sb = StringBuilder()
        sb.append("以下為自動收集到的全部未讀微信訊息（共 ${messages.size} 條，來自 ${grouped.size} 個來源）：\n\n")
        grouped.forEach { (sourceName, list) ->
            sb.append("### 來源：$sourceName（${list.size} 條）\n")
            list.forEach { m ->
                sb.append("- [${timeFmt.format(Date(m.timestamp))}] ${m.senderName}: ${m.content}\n")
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
            1. 【核心摘要】：快速掌握本段對話在討論什麼。
            2. 【議題逐項詳解】：將對話按主題拆解，列出關鍵時間線、各方觀點與結論。
            3. 【關鍵人物與待辦】：誰提出什麼要求、有沒有提到用戶或截止時間。
            4. 【建議回覆草稿】：提供 1–2 條簡潔得體、可直接複製發送的回覆建議。
        """.trimIndent()

        val scopeLabel = if (includeRead) "含近期歷史上下文" else "僅未讀訊息"
        val sb = StringBuilder()
        sb.append("指定分析來源：${source.name}（${source.type.label}，$scopeLabel，共 ${messages.size} 條）\n\n")
        messages.forEach { m ->
            val tag = if (m.isRead) "[已讀]" else "[未讀]"
            sb.append("- $tag [${timeFmt.format(Date(m.timestamp))}] ${m.senderName}: ${m.content}\n")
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
        val sb = StringBuilder()
        sb.append("對話範圍：$contextTitle\n\n")
        sb.append("【原始訊息紀錄】\n")
        messages.takeLast(120).forEach { m ->
            sb.append("- [${timeFmt.format(Date(m.timestamp))}] ${m.sourceName} / ${m.senderName}: ${m.content}\n")
        }
        if (previousReport.isNotBlank()) {
            sb.append("\n【前次 AI 報告摘要】\n${previousReport.take(2500)}\n")
        }
        sb.append("\n【用戶追問】\n$question")
        return system to sb.toString()
    }
}
