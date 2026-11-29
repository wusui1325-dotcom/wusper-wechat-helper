# Wusper WeChat Helper

現代黑白平面流線體 UI 的 Android 微信未讀訊息 AI 助理，採用 **零封號風險原生雙軌收集（系統通知監聽 + 無障礙免打擾群組收集）** 與 **多供應商 BYOK 模型（自動拉取模型清單、高 Max Tokens、深度思考與思考強度完全獨立控制）**。

## 核心特色

- **現代黑白平面流線體 UI**：純淨黑白高對比介面（支援純黑深色模式），圓潤流線卡片與膠囊按鈕，**每個項目與按鈕皆附帶向量 Icon**。
- **原生雙軌背景自動收集（不依賴已被騰訊停用的網頁版微信）**：
  - **系統通知層全自動收集（`NotificationListenerService`）**：全自動抓取每一條微信群組與私訊通知並自動清理群名計數尾綴與去重。
  - **無障礙免打擾群組收集（`AccessibilityService`，選配）**：僅限 `com.tencent.mm` 唯讀，專補免打擾靜音群組不發系統通知的盲區。
  - **手動匯入 & 示範資料**：隨時可貼上聊天紀錄或載入示範未讀訊息測試 AI 效果。
- **BYOK 多模型與完全獨立的思考參數**：
  - 內建 **DeepSeek、OpenAI、Google Gemini、Anthropic Claude、OpenRouter、SiliconFlow、阿里雲百煉 Qwen、智譜 GLM、Groq、自訂 OpenAI 相容端點** 一鍵切換。
  - **自動拉取 `/models` 模型清單**與即時關鍵字搜尋挑選。
  - **預設高 `max_tokens`（16384，可一鍵切換 32K / 64K / 自訂至 128K）**，遇到端點限制自動降級重試。
  - **深度思考開關（`thinking` / `enable_thinking`）與思考強度（`reasoning_effort`）100% 獨立、互不聯動**：可自由單獨關閉深度思考同時獨立設定或留空思考強度。
- **AI 閱讀與追問**：一鍵 AI 總結全部未讀、手動指定單一群組深度詳解（含已讀歷史上下文開關）、即時停止生成、追問 AI、Markdown 排版、複製與系統分享。

## 授權

[MIT License](LICENSE)
