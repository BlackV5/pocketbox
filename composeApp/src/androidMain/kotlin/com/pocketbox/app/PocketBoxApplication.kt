package com.pocketbox.app

import android.app.Application
import com.pocketbox.core.data.platform.AndroidPlatformContext

class PocketBoxApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // 数据库与设置需要 Context，在 Application 阶段注入，避免首帧读取时为空。
        AndroidPlatformContext.install(this)
    }
}
