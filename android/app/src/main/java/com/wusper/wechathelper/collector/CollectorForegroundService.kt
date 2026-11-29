package com.wusper.wechathelper.collector

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.wusper.wechathelper.MainActivity
import com.wusper.wechathelper.WusperWeChatApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CollectorForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        createChannel()
        observeUnreadUpdates()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val unread = WusperWeChatApp.instance.database.getTotalUnreadCount()
        startForeground(NOTIFICATION_ID, buildNotification(unread))
        if (WusperWeChatApp.instance.configStore.hiddenEngineEnabled.value) {
            HiddenWeChatEngine.startHidden(applicationContext)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun observeUnreadUpdates() {
        serviceScope.launch {
            WusperWeChatApp.instance.database.changeTick.collectLatest {
                val unread = WusperWeChatApp.instance.database.getTotalUnreadCount()
                withContext(Dispatchers.Main) {
                    val nm = getSystemService(NotificationManager::class.java)
                    nm?.notify(NOTIFICATION_ID, buildNotification(unread))
                }
            }
        }
    }

    private fun buildNotification(unreadCount: Int): Notification {
        val launchIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle("Wusper 微信助手 · 背景收集運行中")
            .setContentText("目前待匯報未讀訊息：$unreadCount 條")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "背景訊息收集服務",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "維持隱形背景收集引擎持續運作"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "wusper_collector_keepalive"
        private const val NOTIFICATION_ID = 4091

        fun start(context: Context) {
            val intent = Intent(context, CollectorForegroundService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CollectorForegroundService::class.java))
        }
    }
}
