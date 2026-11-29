package com.wusper.wechathelper

import android.app.Application
import com.wusper.wechathelper.data.ConfigStore
import com.wusper.wechathelper.data.MessageDatabase

class WusperWeChatApp : Application() {

    lateinit var database: MessageDatabase
        private set

    lateinit var configStore: ConfigStore
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        database = MessageDatabase(this)
        configStore = ConfigStore(this)
    }

    companion object {
        @Volatile
        lateinit var instance: WusperWeChatApp
            private set
    }
}
