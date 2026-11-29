package com.wusper.wechathelper.model

enum class SourceType(val code: String, val label: String) {
    GROUP("GROUP", "群組"),
    DIRECT("DIRECT", "私訊"),
    SYSTEM("SYSTEM", "系統");

    companion object {
        fun fromCode(code: String?): SourceType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: DIRECT
    }
}

enum class CollectorChannel(val code: String, val label: String) {
    HIDDEN_DESKTOP_WEB("HIDDEN_DESKTOP_WEB", "隱形電腦版"),
    NOTIFICATION_LISTENER("NOTIFICATION_LISTENER", "通知收集"),
    MANUAL_IMPORT("MANUAL_IMPORT", "手動匯入");

    companion object {
        fun fromCode(code: String?): CollectorChannel =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: NOTIFICATION_LISTENER
    }
}

data class ChatSource(
    val id: String,
    val name: String,
    val type: SourceType,
    val unreadCount: Int,
    val totalCount: Int,
    val lastMessagePreview: String,
    val lastTimestamp: Long,
    val isMuted: Boolean,
    val channel: CollectorChannel
)

data class ChatMessage(
    val id: Long,
    val sourceId: String,
    val sourceName: String,
    val senderName: String,
    val content: String,
    val timestamp: Long,
    val isRead: Boolean,
    val channel: CollectorChannel,
    val msgHash: String
)

data class AiReport(
    val id: Long,
    val scopeType: String, // "ALL_UNREAD" | "SINGLE_SOURCE" | "FOLLOW_UP"
    val sourceId: String?,
    val sourceName: String,
    val modelName: String,
    val promptSummary: String,
    val markdownContent: String,
    val thinkingContent: String,
    val messageCount: Int,
    val createdAt: Long
)

enum class ApiStyle(val code: String) {
    OPENAI_COMPAT("OPENAI_COMPAT"),
    ANTHROPIC("ANTHROPIC");

    companion object {
        fun fromCode(code: String?): ApiStyle =
            entries.firstOrNull { it.code == code } ?: OPENAI_COMPAT
    }
}

enum class ReasoningEffort(val code: String, val label: String) {
    NONE("none", "關閉"),
    LOW("low", "低"),
    MEDIUM("medium", "中"),
    HIGH("high", "高");

    companion object {
        fun fromCode(code: String?): ReasoningEffort =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: NONE
    }
}

data class AiProviderPreset(
    val id: String,
    val displayName: String,
    val shortName: String,
    val baseUrl: String,
    val apiStyle: ApiStyle,
    val defaultModel: String,
    val defaultMaxTokens: Int = 16384,
    val supportsIndependentDisableThinking: Boolean = true,
    val note: String
)

object ProviderCatalog {
    val presets: List<AiProviderPreset> = listOf(
        AiProviderPreset(
            id = "deepseek",
            displayName = "DeepSeek",
            shortName = "DeepSeek",
            baseUrl = "https://api.deepseek.com/v1",
            apiStyle = ApiStyle.OPENAI_COMPAT,
            defaultModel = "deepseek-chat",
            defaultMaxTokens = 16384,
            supportsIndependentDisableThinking = true,
            note = "支援獨立關閉深度思考（thinking: disabled / enable_thinking: false）"
        ),
        AiProviderPreset(
            id = "openai",
            displayName = "OpenAI",
            shortName = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
            apiStyle = ApiStyle.OPENAI_COMPAT,
            defaultModel = "gpt-4.1",
            defaultMaxTokens = 16384,
            supportsIndependentDisableThinking = true,
            note = "支援 max_completion_tokens 與獨立 reasoning_effort"
        ),
        AiProviderPreset(
            id = "gemini",
            displayName = "Google Gemini",
            shortName = "Gemini",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
            apiStyle = ApiStyle.OPENAI_COMPAT,
            defaultModel = "gemini-2.5-flash",
            defaultMaxTokens = 32768,
            supportsIndependentDisableThinking = true,
            note = "OpenAI 相容端點，支援高輸出 Token 與關閉思考"
        ),
        AiProviderPreset(
            id = "anthropic",
            displayName = "Anthropic Claude",
            shortName = "Claude",
            baseUrl = "https://api.anthropic.com/v1",
            apiStyle = ApiStyle.ANTHROPIC,
            defaultModel = "claude-sonnet-4-20250514",
            defaultMaxTokens = 16384,
            supportsIndependentDisableThinking = true,
            note = "原生 Messages API，獨立開關 Extended Thinking"
        ),
        AiProviderPreset(
            id = "openrouter",
            displayName = "OpenRouter",
            shortName = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            apiStyle = ApiStyle.OPENAI_COMPAT,
            defaultModel = "deepseek/deepseek-chat-v3-0324",
            defaultMaxTokens = 16384,
            supportsIndependentDisableThinking = true,
            note = "聚合多模型，支援 reasoning.enabled=false 獨立關閉思考"
        ),
        AiProviderPreset(
            id = "siliconflow",
            displayName = "矽基流動 SiliconFlow",
            shortName = "SiliconFlow",
            baseUrl = "https://api.siliconflow.cn/v1",
            apiStyle = ApiStyle.OPENAI_COMPAT,
            defaultModel = "deepseek-ai/DeepSeek-V3",
            defaultMaxTokens = 16384,
            supportsIndependentDisableThinking = true,
            note = "支援 enable_thinking: false 獨立關閉深度思考"
        ),
        AiProviderPreset(
            id = "dashscope",
            displayName = "阿里雲百煉 Qwen",
            shortName = "Qwen",
            baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
            apiStyle = ApiStyle.OPENAI_COMPAT,
            defaultModel = "qwen-plus",
            defaultMaxTokens = 16384,
            supportsIndependentDisableThinking = true,
            note = "支援 enable_thinking: false 獨立關閉深度思考"
        ),
        AiProviderPreset(
            id = "zhipu",
            displayName = "智譜 Zhipu GLM",
            shortName = "GLM",
            baseUrl = "https://open.bigmodel.cn/api/paas/v4",
            apiStyle = ApiStyle.OPENAI_COMPAT,
            defaultModel = "glm-4-plus",
            defaultMaxTokens = 16384,
            supportsIndependentDisableThinking = true,
            note = "支援 thinking: { type: disabled } 獨立關閉深度思考"
        ),
        AiProviderPreset(
            id = "groq",
            displayName = "Groq",
            shortName = "Groq",
            baseUrl = "https://api.groq.com/openai/v1",
            apiStyle = ApiStyle.OPENAI_COMPAT,
            defaultModel = "llama-3.3-70b-versatile",
            defaultMaxTokens = 16384,
            supportsIndependentDisableThinking = true,
            note = "極速推論引擎，相容 OpenAI 格式"
        ),
        AiProviderPreset(
            id = "custom",
            displayName = "自訂 OpenAI 相容",
            shortName = "自訂",
            baseUrl = "https://",
            apiStyle = ApiStyle.OPENAI_COMPAT,
            defaultModel = "",
            defaultMaxTokens = 16384,
            supportsIndependentDisableThinking = true,
            note = "適用於任何自架 / 中轉站 / Ollama / vLLM"
        )
    )

    fun findById(id: String): AiProviderPreset =
        presets.firstOrNull { it.id == id } ?: presets.first()
}

data class AiConfig(
    val providerId: String = "deepseek",
    val baseUrl: String = "https://api.deepseek.com/v1",
    val apiStyle: ApiStyle = ApiStyle.OPENAI_COMPAT,
    val apiKey: String = "",
    val modelId: String = "deepseek-chat",
    val maxTokens: Int = 16384,
    val temperature: Float = 0.3f,
    /**
     * 獨立關閉深度思考開關（與 reasoningEffort 完全分開控制）。
     * true = 強制關閉深度思考（DeepSeek/Qwen/GLM/Claude/OpenRouter 等皆下達關閉指令並過濾 <think>）。
     */
    val disableDeepThinking: Boolean = true,
    /**
     * 思考強度（僅在 disableDeepThinking == false 時生效）。
     */
    val reasoningEffort: ReasoningEffort = ReasoningEffort.NONE,
    val customSystemPrompt: String = "",
    val showThinkingProcess: Boolean = false
)

enum class HiddenEngineState(val label: String) {
    IDLE("未啟動"),
    LOADING("背景初始化中"),
    WAITING_QR("待掃碼登入"),
    CONNECTED("隱形背景運行中"),
    ERROR("連線異常")
}
