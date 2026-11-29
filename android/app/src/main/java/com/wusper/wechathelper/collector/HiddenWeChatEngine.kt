package com.wusper.wechathelper.collector

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.wusper.wechathelper.WusperWeChatApp
import com.wusper.wechathelper.model.CollectorChannel
import com.wusper.wechathelper.model.HiddenEngineState
import com.wusper.wechathelper.model.SourceType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/**
 * 內置隱形桌面版微信收集引擎。
 * 正常運行時完全隱藏於背景（對用戶不可見），透過桌面版 UOS/Linux UA 載入網頁桌面版微信，
 * 並注入輕量 Hook 攔截 webwxinit / webwxsync 聯絡人與新訊息，寫入本機 SQLite 資料庫。
 * 僅在用戶主動點擊「掃碼登入」時，才將此 WebView 掛載至彈出視窗顯示 QR Code。
 */
object HiddenWeChatEngine {

    private const val DESKTOP_UA =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    private const val WECHAT_WEB_URL = "https://wx.qq.com/?lang=zh_TW"

    private val mainHandler = Handler(Looper.getMainLooper())

    @SuppressLint("StaticFieldLeak")
    private var webView: WebView? = null

    private val _state = MutableStateFlow(HiddenEngineState.IDLE)
    val state: StateFlow<HiddenEngineState> = _state.asStateFlow()

    private val _statusDetail = MutableStateFlow("背景隱形引擎待命")
    val statusDetail: StateFlow<String> = _statusDetail.asStateFlow()

    private val _capturedCount = MutableStateFlow(0)
    val capturedCount: StateFlow<Int> = _capturedCount.asStateFlow()

    @SuppressLint("SetJavaScriptEnabled")
    fun ensureInitialized(context: Context): WebView {
        webView?.let { return it }

        val appCtx = context.applicationContext
        val wv = WebView(appCtx).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                userAgentString = DESKTOP_UA
                useWideViewPort = true
                loadWithOverviewMode = true
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                cacheMode = WebSettings.LOAD_DEFAULT
                mediaPlaybackRequiresUserGesture = true
            }
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(this@apply, true)
            }
            addJavascriptInterface(WeChatJsBridge(), "WusperWeChatBridge")
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    return false
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    injectCollectorHook(view)
                }
            }
        }
        webView = wv
        return wv
    }

    fun startHidden(context: Context) {
        mainHandler.post {
            val wv = ensureInitialized(context)
            if (_state.value == HiddenEngineState.IDLE || _state.value == HiddenEngineState.ERROR) {
                _state.value = HiddenEngineState.LOADING
                _statusDetail.value = "正在背景初始化隱形桌面版微信…"
                wv.loadUrl(WECHAT_WEB_URL)
            }
        }
    }

    fun reload(context: Context) {
        mainHandler.post {
            val wv = ensureInitialized(context)
            _state.value = HiddenEngineState.LOADING
            _statusDetail.value = "正在重新整理隱形桌面版微信…"
            wv.loadUrl(WECHAT_WEB_URL)
        }
    }

    fun clearSession(context: Context) {
        mainHandler.post {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            webView?.clearCache(true)
            webView?.loadUrl("about:blank")
            _state.value = HiddenEngineState.IDLE
            _statusDetail.value = "已清除隱形引擎工作階段"
        }
    }

    private fun injectCollectorHook(view: WebView?) {
        val js = """
            (function() {
              if (window.__wusperHookInstalled) return;
              window.__wusperHookInstalled = true;
              window.__wusperContacts = window.__wusperContacts || {};

              function reportState(st, msg) {
                try { WusperWeChatBridge.onStateChanged(st, msg || ""); } catch (e) {}
              }

              function registerContacts(list) {
                if (!Array.isArray(list)) return;
                for (var i = 0; i < list.length; i++) {
                  var c = list[i];
                  if (c && c.UserName) {
                    var label = c.RemarkName || c.NickName || c.UserName;
                    window.__wusperContacts[c.UserName] = label.replace(/<[^>]+>/g, '');
                    if (Array.isArray(c.MemberList)) {
                      registerContacts(c.MemberList);
                    }
                  }
                }
              }

              function handleSyncJson(text) {
                try {
                  var data = JSON.parse(text);
                  if (data.ContactList) registerContacts(data.ContactList);
                  if (data.MemberList) registerContacts(data.MemberList);
                  if (data.ModContactList) registerContacts(data.ModContactList);
                  if (data.User && data.User.UserName) {
                    window.__wusperSelf = data.User.UserName;
                    reportState("CONNECTED", "隱形桌面版已連線並同步中");
                  }
                  if (Array.isArray(data.AddMsgList) && data.AddMsgList.length > 0) {
                    for (var i = 0; i < data.AddMsgList.length; i++) {
                      var m = data.AddMsgList[i];
                      if (!m || !m.Content) continue;
                      if (m.MsgType !== 1 && m.MsgType !== 49) continue;
                      if (window.__wusperSelf && m.FromUserName === window.__wusperSelf) continue;

                      var fromId = m.FromUserName || "";
                      var isGroup = fromId.indexOf("@@") === 0;
                      var sourceName = window.__wusperContacts[fromId] || (isGroup ? ("群組 " + fromId.slice(0, 8)) : fromId);
                      var rawContent = (m.Content || "").replace(/<br\s*\/?>/gi, "\n");
                      var senderName = sourceName;
                      var content = rawContent;

                      if (isGroup) {
                        var sep = rawContent.indexOf(":\n");
                        if (sep > 0 && sep < 64) {
                          var memberId = rawContent.slice(0, sep);
                          senderName = window.__wusperContacts[memberId] || memberId;
                          content = rawContent.slice(sep + 2);
                        }
                      }
                      content = content.replace(/<[^>]+>/g, '').trim();
                      if (!content) continue;

                      WusperWeChatBridge.onMessageCaptured(JSON.stringify({
                        sourceId: fromId,
                        sourceName: sourceName,
                        isGroup: isGroup,
                        senderName: senderName,
                        content: content,
                        timestamp: (m.CreateTime ? m.CreateTime * 1000 : Date.now())
                      }));
                    }
                  }
                } catch (e) {}
              }

              var origOpen = XMLHttpRequest.prototype.open;
              var origSend = XMLHttpRequest.prototype.send;
              XMLHttpRequest.prototype.open = function(method, url) {
                this.__wusperUrl = String(url || "");
                return origOpen.apply(this, arguments);
              };
              XMLHttpRequest.prototype.send = function() {
                this.addEventListener("load", function() {
                  var u = this.__wusperUrl || "";
                  if (u.indexOf("webwxsync") >= 0 || u.indexOf("webwxinit") >= 0 || u.indexOf("webwxgetcontact") >= 0 || u.indexOf("webwxbatchgetcontact") >= 0) {
                    handleSyncJson(this.responseText || "");
                  }
                });
                return origSend.apply(this, arguments);
              };

              // Periodically detect QR login state vs logged-in chat panel
              setInterval(function() {
                var bodyText = (document.body && document.body.innerText) || "";
                if (document.querySelector(".chat_list") || document.querySelector("#J_NavChatScrollBody")) {
                  reportState("CONNECTED", "隱形桌面版已連線，背景自動收集中");
                } else if (document.querySelector(".qrcode img") || bodyText.indexOf("掃") >= 0 || bodyText.indexOf("扫") >= 0) {
                  reportState("WAITING_QR", "等待掃碼登入隱形桌面版微信");
                }
              }, 3000);
            })();
        """.trimIndent()
        view?.evaluateJavascript(js, null)
    }

    class WeChatJsBridge {
        @JavascriptInterface
        fun onStateChanged(stateName: String, detail: String) {
            val mapped = when (stateName) {
                "CONNECTED" -> HiddenEngineState.CONNECTED
                "WAITING_QR" -> HiddenEngineState.WAITING_QR
                "ERROR" -> HiddenEngineState.ERROR
                else -> HiddenEngineState.LOADING
            }
            _state.value = mapped
            if (detail.isNotBlank()) {
                _statusDetail.value = detail
            }
        }

        @JavascriptInterface
        fun onMessageCaptured(payloadJson: String) {
            try {
                val obj = JSONObject(payloadJson)
                val sourceId = obj.optString("sourceId", "")
                val sourceName = obj.optString("sourceName", "微信對話")
                val isGroup = obj.optBoolean("isGroup", false)
                val senderName = obj.optString("senderName", sourceName)
                val content = obj.optString("content", "")
                val timestamp = obj.optLong("timestamp", System.currentTimeMillis())

                val inserted = WusperWeChatApp.instance.database.ingestMessage(
                    sourceId = sourceId,
                    sourceName = sourceName,
                    sourceType = if (isGroup) SourceType.GROUP else SourceType.DIRECT,
                    senderName = senderName,
                    content = content,
                    timestamp = timestamp,
                    channel = CollectorChannel.HIDDEN_DESKTOP_WEB
                )
                if (inserted) {
                    _capturedCount.value = _capturedCount.value + 1
                }
            } catch (_: Exception) {
                // Ignore malformed payload
            }
        }
    }
}
