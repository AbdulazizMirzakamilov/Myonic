package com.myonic.app

import android.app.Application
import android.content.Context
import com.myonic.app.core.i18n.LocaleHelper
import com.myonic.app.core.notification.NotificationChannels
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class MyonicApp : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(base))
    }

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensureAll(this)
    }
}
