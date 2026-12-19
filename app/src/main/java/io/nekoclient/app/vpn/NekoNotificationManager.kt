package io.nekoclient.app.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import io.nekoclient.app.MainActivity
import io.nekoclient.app.R
import io.nekoclient.app.model.TrafficSnapshot
import io.nekoclient.app.model.VpnState
import io.nekoclient.app.utils.Formatters

class NekoNotificationManager(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "nekoclient_vpn_channel"
        const val NOTIFICATION_ID = 1042
    }

    private val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_vpn),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notification_channel_vpn_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun buildNotification(
        state: VpnState,
        serverName: String,
        coreName: String,
        traffic: TrafficSnapshot
    ): Notification {
        ensureChannel()

        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, NekoVpnService::class.java).apply {
                action = NekoVpnService.ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stateLabel = when (state) {
            VpnState.CONNECTING -> "Connecting…"
            VpnState.CONNECTED -> "Connected · ${Formatters.formatDuration(traffic.sessionDurationSec)}"
            VpnState.DISCONNECTING -> "Disconnecting…"
            VpnState.ERROR -> "Connection Error"
            VpnState.DISCONNECTED -> "Disconnected"
        }

        val speedLine = "↓ ${Formatters.formatSpeed(traffic.downloadSpeedBps)}   ↑ ${Formatters.formatSpeed(traffic.uploadSpeedBps)}"
        val totalLine = "$serverName ($coreName) · ${Formatters.formatBytes(traffic.sessionRxBytes + traffic.sessionTxBytes)}"

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_neko_tile)
            .setContentTitle(stateLabel)
            .setContentText(if (state == VpnState.CONNECTED) speedLine else serverName)
            .setSubText(coreName)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$totalLine\n$speedLine"))
            .setOngoing(state == VpnState.CONNECTED || state == VpnState.CONNECTING)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openIntent)
            .addAction(0, "Disconnect", stopIntent)
            .build()
    }

    fun update(state: VpnState, serverName: String, coreName: String, traffic: TrafficSnapshot) {
        nm.notify(NOTIFICATION_ID, buildNotification(state, serverName, coreName, traffic))
    }

    fun cancel() {
        nm.cancel(NOTIFICATION_ID)
    }
}
