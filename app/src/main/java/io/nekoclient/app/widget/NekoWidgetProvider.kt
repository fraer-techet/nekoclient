package io.nekoclient.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.widget.RemoteViews
import io.nekoclient.app.MainActivity
import io.nekoclient.app.R
import io.nekoclient.app.model.VpnState
import io.nekoclient.app.vpn.NekoVpnService
import io.nekoclient.app.vpn.VpnRuntimeState

class NekoWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_TOGGLE = "io.nekoclient.app.WIDGET_TOGGLE"

        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, NekoWidgetProvider::class.java))
            if (ids.isEmpty()) return
            ids.forEach { id -> updateWidget(context, mgr, id) }
        }

        private fun updateWidget(context: Context, mgr: AppWidgetManager, widgetId: Int) {
            val status = VpnRuntimeState.status.value
            val views = RemoteViews(context.packageName, R.layout.widget_neko)
            val connected = status.state == VpnState.CONNECTED || status.state == VpnState.CONNECTING

            views.setTextViewText(
                R.id.widget_status,
                when (status.state) {
                    VpnState.CONNECTED -> "Connected · ${status.activeProfile?.name ?: "VPN"}"
                    VpnState.CONNECTING -> "Connecting…"
                    VpnState.ERROR -> "Error"
                    else -> status.activeProfile?.name ?: "Disconnected"
                }
            )
            views.setTextViewText(R.id.widget_toggle_btn, if (connected) "OFF" else "ON")

            val toggleIntent = Intent(context, NekoWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE
            }
            val togglePi = PendingIntent.getBroadcast(
                context, widgetId, toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_toggle_btn, togglePi)

            val openIntent = Intent(context, MainActivity::class.java)
            val openPi = PendingIntent.getActivity(
                context, widgetId + 100, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPi)

            mgr.updateAppWidget(widgetId, views)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { updateWidget(context, appWidgetManager, it) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE) {
            val state = VpnRuntimeState.status.value.state
            if (state == VpnState.CONNECTED || state == VpnState.CONNECTING) {
                NekoVpnService.stop(context)
            } else if (VpnService.prepare(context) == null) {
                NekoVpnService.start(context)
            } else {
                val open = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    action = MainActivity.ACTION_QUICK_CONNECT
                }
                context.startActivity(open)
            }
            refreshAll(context)
        }
    }
}
