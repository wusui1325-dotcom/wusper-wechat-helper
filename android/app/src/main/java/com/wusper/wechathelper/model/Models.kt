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
    NOTIFICATION_LISTENER("NOTIFICATION_LISTENER", "通知收集"),
    ACCESSIBILITY_READER("ACCESSIBILITY_READER", "無障礙免打擾"),
    SERVER_BRIDGE("SERVER_BRIDGE", "自架伺服器"),
    MANUAL_IMPORT("MANUAL_IMPORT", "手動匯入");

    companion object {
        fun fromCode(code: String?): CollectorChannel =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: NOTIFICATION_LISTENER
    }
}

data class ServerSyncConfig(
    val baseUrl: String = "",
    val token: String = "",
    val autoSyncEnabled: Boolean = false,
    val lastSyncTimestamp: Long = 0L
)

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
    val createdAt: Long,
    val durationMs: Long = 0L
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
    NONE("none", "不設定"),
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
            note = "深度思考（thinking）與思考強度（reasoning_effort）完全獨立控制"
        ),
        AiProviderPreset(
            id = "openai",
            displayName = "OpenAI",
            shortName = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
            apiStyle = ApiStyle.OPENAI_COMPAT,
            defaultModel = "gpt-4.1",
            defaultMaxTokens = 16384,
            note = "自動區分 max_tokens 與推理模型 max_completion_tokens / reasoning_effort"
        ),
        AiProviderPreset(
            id = "gemini",
            displayName = "Google Gemini",
            shortName = "Gemini",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
            apiStyle = ApiStyle.OPENAI_COMPAT,
            defaultModel = "gemini-2.5-flash",
            defaultMaxTokens = 32768,
            note = "OpenAI 相容端點，預設 32K 高輸出上限，支援獨立思考強度"
        ),
        AiProviderPreset(
            id = "anthropic",
            displayName = "Anthropic Claude",
            shortName = "Claude",
            baseUrl = "https://api.anthropic.com/v1",
            apiStyle = ApiStyle.ANTHROPIC,
            defaultModel = "claude-sonnet-4-20250514",
            defaultMaxTokens = 16384,
            note = "原生 Messages API，獨立開關 Extended Thinking 與思考預算"
        ),
        AiProviderPreset(
            id = "openrouter",
            displayName = "OpenRouter",
            shortName = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            apiStyle = ApiStyle.OPENAI_COMPAT,
            defaultModel = "deepseek/deepseek-chat-v3-0324",
            defaultMaxTokens = 16384,
            note = "聚合多模型，獨立控制 reasoning.enabled 與 reasoning.effort"
        ),
        AiProviderPreset(
            id = "siliconflow",
            displayName = "矽基流動 SiliconFlow",
            shortName = "SiliconFlow",
            baseUrl = "https://api.siliconflow.cn/v1",
            apiStyle = ApiStyle.OPENAI_COMPAT,
            defaultModel = "deepseek-ai/DeepSeek-V3",
            defaultMaxTokens = 16384,
            note = "獨立注入 enable_thinking 與 reasoning_effort"
        ),
        AiProviderPreset(
            id = "dashscope",
            displayName = "阿里雲百煉 Qwen",
            shortName = "Qwen",
            baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
            apiStyle = ApiStyle.OPENAI_COMPAT,
            defaultModel = "qwen-plus",
            defaultMaxTokens = 16384,
            note = "獨立注入 enable_thinking 與 reasoning_effort"
        ),
        AiProviderPreset(
            id = "zhipu",
            displayName = "智譜 Zhipu GLM",
            shortName = "GLM",
            baseUrl = "https://open.bigmodel.cn/api/paas/v4",
            apiStyle = ApiStyle.OPENAI_COMPAT,
            defaultModel = "glm-4-plus",
            defaultMaxTokens = 16384,
            note = "獨立注入 thinking.type 與 reasoning_effort"
        ),
        AiProviderPreset(
            id = "groq",
            displayName = "Groq",
            shortName = "Groq",
            baseUrl = "https://api.groq.com/openai/v1",
            apiStyle = ApiStyle.OPENAI_COMPAT,
            defaultModel = "llama-3.3-70b-versatile",
            defaultMaxTokens = 16384,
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
            note = "適用於任何中轉站 / Ollama / vLLM，具多層 400 自動相容重試"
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
    val disableDeepThinking: Boolean = true,
    val reasoningEffort: ReasoningEffort = ReasoningEffort.NONE,
    val customSystemPrompt: String = "",
    val showThinkingProcess: Boolean = false
)
