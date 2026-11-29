# Wusper WeChat Helper

現代黑白平面流線體 UI 的 Android 微信未讀訊息 AI 助理，支援 **背景雙軌訊息收集（內置隱形桌面版微信引擎 + 系統通知監聽）** 與 **多供應商 BYOK 模型（自動拉取模型清單、高 Max Tokens、獨立關閉深度思考）**。

## 核心特色

- **現代黑白平面流線體 UI**：純淨黑白高對比介面（支援純黑深色模式），圓潤流線卡片與膠囊按鈕，**每個項目與按鈕皆附帶向量 Icon**。
- **雙軌背景自動收集**：
  - **內置對用戶不可見的桌面版微信引擎**：以桌面 Linux UA 於背景運行並透過輕量 JS Hook 攔截 `webwxinit` / `webwxsync` 新訊息，僅在掃碼登入時彈出視窗，登入後完全隱藏。
  - **系統通知層全自動收集（NotificationListenerService）**：零封號風險，自動解析群組與私訊通知並與隱形引擎跨通道去重寫入本機 SQLite。
  - **手動匯入 & 示範資料**：隨時可貼上聊天紀錄或載入示範未讀訊息測試 AI 效果。
- **BYOK 多模型與精準參數控制**：
  - 內建 **DeepSeek、OpenAI、Google Gemini、Anthropic Claude、OpenRouter、SiliconFlow 矽基流動、阿里雲百煉 Qwen、智譜 GLM、Groq、自訂 OpenAI 相容端點** 一鍵預設。
  - **自動拉取 `/models` 模型清單**並支援即時關鍵字搜尋挑選。
  - **預設高 `max_tokens`（16384，可一鍵切換至 32K / 64K / 自訂至 128K）**，避免長群聊摘要被截斷。
  - **深度思考獨立開關（Disable Deep Thinking）與思考強度（Reasoning Effort）完全分開**：針對 DeepSeek / Qwen / GLM / Claude / OpenRouter 獨立下達關閉深度思考參數，並自動過濾 `<think>` 標籤；若中轉端點回傳 400 則自動降級重試。
- **核心 AI 閱讀體驗**：
  - **一鍵 AI 總結匯報全部未讀**：自動按緊急待辦、群組重點、私訊摘要、可略過訊息分層整理。
  - **手動指定單一群組詳解**：逐項拆解議題、時間線、各方觀點與建議回覆草稿，並支援「包含已讀歷史上下文」與即時追問。
  - **純本機儲存**：所有聊天紀錄與 API Key 僅存於手機本機 SQLite 與 SharedPreferences，不經過任何第三方伺服器。

## 自動編譯與發布（GitHub Actions）

每次推送至 `main` 分支或建立 `v*` Tag，GitHub Actions 會自動使用加密儲存於 Repository Secrets 的持久簽章 Keystore 編譯正式版 Release APK 並發布至 GitHub Releases。

## 授權

[MIT License](LICENSE)
