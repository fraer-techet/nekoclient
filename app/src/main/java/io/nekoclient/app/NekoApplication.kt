package io.nekoclient.app

import android.app.Application
import io.nekoclient.app.core.CoreBinaryManager
import io.nekoclient.app.logs.LogManager
import io.nekoclient.app.settings.SettingsRepository
import io.nekoclient.app.storage.NekoDatabase
import io.nekoclient.app.subscription.SubscriptionManager

class NekoApplication : Application() {

    lateinit var database: NekoDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var subscriptionManager: SubscriptionManager
        private set
    lateinit var coreBinaryManager: CoreBinaryManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = NekoDatabase.getInstance(this)
        settingsRepository = SettingsRepository(this)
        subscriptionManager = SubscriptionManager(this, database)
        coreBinaryManager = CoreBinaryManager(this)
        LogManager.i("App", "nekoclient initialized (SDK ${android.os.Build.VERSION.SDK_INT})")
    }
}
