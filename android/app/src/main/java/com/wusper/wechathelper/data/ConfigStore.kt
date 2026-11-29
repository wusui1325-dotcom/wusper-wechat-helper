package com.wusper.wechathelper.data

import android.content.Context
import com.wusper.wechathelper.model.AiConfig
import com.wusper.wechathelper.model.ApiStyle
import com.wusper.wechathelper.model.ProviderCatalog
import com.wusper.wechathelper.model.ReasoningEffort
import com.wusper.wechathelper.model.ServerSyncConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

class ConfigStore(context: Context) {

    private val prefs = context.getSharedPreferences("wusper_wechat_helper_prefs", Context.MODE_PRIVATE)

    private val _aiConfig = MutableStateFlow(loadAiConfig())
    val aiConfig: StateFlow<AiConfig> = _aiConfig.asStateFlow()

    private val _serverConfig = MutableStateFlow(loadServerConfig())
    val serverConfig: StateFlow<ServerSyncConfig> = _serverConfig.asStateFlow()

    private val _darkTheme = MutableStateFlow(prefs.getBoolean(KEY_DARK_THEME, false))
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()

    private val _foregroundKeepAlive = MutableStateFlow(prefs.getBoolean(KEY_KEEP_ALIVE, false))
    val foregroundKeepAlive: StateFlow<Boolean> = _foregroundKeepAlive.asStateFlow()

    private fun loadAiConfig(): AiConfig {
        val providerId = prefs.getString(KEY_PROVIDER_ID, "deepseek") ?: "deepseek"
        val preset = ProviderCatalog.findById(providerId)
        return AiConfig(
            providerId = providerId,
            baseUrl = prefs.getString(KEY_BASE_URL, preset.baseUrl) ?: preset.baseUrl,
            apiStyle = ApiStyle.fromCode(prefs.getString(KEY_API_STYLE, preset.apiStyle.code)),
            apiKey = prefs.getString(KEY_API_KEY, "") ?: "",
            modelId = prefs.getString(KEY_MODEL_ID, preset.defaultModel) ?: preset.defaultModel,
            maxTokens = prefs.getInt(KEY_MAX_TOKENS, 16384).coerceIn(1024, 131072),
            temperature = prefs.getFloat(KEY_TEMPERATURE, 0.3f).coerceIn(0f, 2f),
            disableDeepThinking = prefs.getBoolean(KEY_DISABLE_DEEP_THINKING, true),
            reasoningEffort = ReasoningEffort.fromCode(prefs.getString(KEY_REASONING_EFFORT, "none")),
            customSystemPrompt = prefs.getString(KEY_CUSTOM_SYSTEM_PROMPT, "") ?: "",
            showThinkingProcess = prefs.getBoolean(KEY_SHOW_THINKING_PROCESS, false)
        )
    }

    private fun loadServerConfig(): ServerSyncConfig {
        return ServerSyncConfig(
            baseUrl = prefs.getString(KEY_SERVER_URL, "") ?: "",
            token = prefs.getString(KEY_SERVER_TOKEN, "") ?: "",
            autoSyncEnabled = prefs.getBoolean(KEY_SERVER_AUTO_SYNC, false),
            lastSyncTimestamp = prefs.getLong(KEY_SERVER_LAST_SYNC, 0L)
        )
    }

    fun saveAiConfig(config: AiConfig) {
        prefs.edit()
            .putString(KEY_PROVIDER_ID, config.providerId)
            .putString(KEY_BASE_URL, config.baseUrl.trim())
            .putString(KEY_API_STYLE, config.apiStyle.code)
            .putString(KEY_API_KEY, config.apiKey.trim())
            .putString(KEY_MODEL_ID, config.modelId.trim())
            .putInt(KEY_MAX_TOKENS, config.maxTokens.coerceIn(1024, 131072))
            .putFloat(KEY_TEMPERATURE, config.temperature.coerceIn(0f, 2f))
            .putBoolean(KEY_DISABLE_DEEP_THINKING, config.disableDeepThinking)
            .putString(KEY_REASONING_EFFORT, config.reasoningEffort.code)
            .putString(KEY_CUSTOM_SYSTEM_PROMPT, config.customSystemPrompt)
            .putBoolean(KEY_SHOW_THINKING_PROCESS, config.showThinkingProcess)
            .apply()
        if (config.apiKey.isNotBlank()) {
            prefs.edit().putString("key_for_${config.providerId}", config.apiKey.trim()).apply()
        }
        _aiConfig.value = config
    }

    fun saveServerConfig(config: ServerSyncConfig) {
        prefs.edit()
            .putString(KEY_SERVER_URL, config.baseUrl.trim())
            .putString(KEY_SERVER_TOKEN, config.token.trim())
            .putBoolean(KEY_SERVER_AUTO_SYNC, config.autoSyncEnabled)
            .putLong(KEY_SERVER_LAST_SYNC, config.lastSyncTimestamp)
            .apply()
        _serverConfig.value = config
    }

    fun getSavedKeyForProvider(providerId: String): String {
        return prefs.getString("key_for_$providerId", "") ?: ""
    }

    fun saveCachedModels(providerId: String, models: List<String>) {
        val arr = JSONArray()
        models.forEach { arr.put(it) }
        prefs.edit().putString("models_cache_$providerId", arr.toString()).apply()
    }

    fun getCachedModels(providerId: String): List<String> {
        val raw = prefs.getString("models_cache_$providerId", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { i -> arr.getString(i) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_THEME, enabled).apply()
        _darkTheme.value = enabled
    }

    fun setForegroundKeepAlive(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEEP_ALIVE, enabled).apply()
        _foregroundKeepAlive.value = enabled
    }

    companion object {
        private const val KEY_PROVIDER_ID = "provider_id"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_API_STYLE = "api_style"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_MODEL_ID = "model_id"
        private const val KEY_MAX_TOKENS = "max_tokens"
        private const val KEY_TEMPERATURE = "temperature"
        private const val KEY_DISABLE_DEEP_THINKING = "disable_deep_thinking"
        private const val KEY_REASONING_EFFORT = "reasoning_effort"
        private const val KEY_CUSTOM_SYSTEM_PROMPT = "custom_system_prompt"
        private const val KEY_SHOW_THINKING_PROCESS = "show_thinking_process"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_SERVER_TOKEN = "server_token"
        private const val KEY_SERVER_AUTO_SYNC = "server_auto_sync"
        private const val KEY_SERVER_LAST_SYNC = "server_last_sync"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_KEEP_ALIVE = "foreground_keep_alive"
    }
}
