package com.qiangzhe.yingshi

import android.app.Application
import com.qiangzhe.yingshi.data.AppContainer

class App : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
