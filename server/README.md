# Wusper WeChat Bridge & Cloud Desktop Stack

此目錄提供兩層開源組件：

1. **核心中轉服務（`docker-compose.yml`，Port `8787`）**：接收微信訊息並提供加密 Bearer 認證的增量拉取 API 給 Android App。
2. **選配無頭桌面版微信＋通用 Webhook 轉發器（`docker-compose.wechat.yml`，noVNC Port `6080` + Webhook Adapter Port `8788`）**：在 VPS 背景常駐桌面版微信，掃碼一次後即可關閉瀏覽器。

## 快速啟動

```bash
cd wusper-wechat-helper/server
echo 'BRIDGE_TOKEN=change-to-a-strong-random-token' > .env

# 1. 僅啟動 Bridge 接收服務（8787）
docker compose up -d --build

# 2. 連同雲端桌面版微信（noVNC 6080）與轉發適配器（8788）一起啟動（建議 x86_64、2GB+ RAM）
docker compose -f docker-compose.yml -f docker-compose.wechat.yml up -d --build
```

## 測試連通性

```bash
curl http://127.0.0.1:8787/health
```
