package io.nekoclient.app.vpn

import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.nekoclient.app.MainActivity
import io.nekoclient.app.model.VpnState

class NekoTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val current = VpnRuntimeState.status.value.state
        if (current == VpnState.CONNECTED || current == VpnState.CONNECTING) {
            NekoVpnService.stop(applicationContext)
        } else {
            val prepareIntent = VpnService.prepare(applicationContext)
            if (prepareIntent == null) {
                NekoVpnService.start(applicationContext)
            } else {
                val launch = Intent(applicationContext, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    action = MainActivity.ACTION_QUICK_CONNECT
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val pi = android.app.PendingIntent.getActivity(
                        applicationContext, 0, launch,
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                    )
                    startActivityAndCollapse(pi)
                } else {
                    @Suppress("DEPRECATION")
                    startActivityAndCollapse(launch)
                }
            }
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val st = VpnRuntimeState.status.value
        tile.state = when (st.state) {
            VpnState.CONNECTED, VpnState.CONNECTING -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.label = "nekoclient"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = st.activeProfile?.name ?: st.state.name.lowercase().replaceFirstChar { it.uppercase() }
        }
        tile.updateTile()
    }
}
