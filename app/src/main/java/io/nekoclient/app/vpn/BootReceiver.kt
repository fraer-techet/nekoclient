package io.nekoclient.app.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import io.nekoclient.app.logs.LogManager
import io.nekoclient.app.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_LOCKED_BOOT_COMPLETED) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = SettingsRepository(context).current()
                if (settings.autoConnectOnBoot && VpnService.prepare(context) == null) {
                    LogManager.i("Boot", "Auto-connecting nekoclient after device boot.")
                    NekoVpnService.start(context, settings.selectedProfileId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
