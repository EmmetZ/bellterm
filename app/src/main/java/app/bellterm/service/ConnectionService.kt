package app.bellterm.service

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.bellterm.BelltermApp
import app.bellterm.R
import app.bellterm.core.Connection
import app.bellterm.data.AppLanguages
import app.bellterm.ui.MainActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Keeps SSH connections attached while the app is in the background. */
class ConnectionService : Service() {
    private var updates: Job? = null

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguages.wrap(base))

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        updates?.cancel()
        val app = application as BelltermApp
        if (intent?.action == ACTION_DISCONNECT_ALL) {
            app.disconnectAll()
            stopSelf()
            return START_NOT_STICKY
        }
        val connections = app.connections.value
        if (connections.isEmpty()) {
            stopSelf()
            return START_NOT_STICKY
        }
        // The map also contains attempts awaiting authentication and failed sessions.
        val name = connections.values.singleOrNull()?.node?.let { app.nodes.get(it.id)?.title ?: it.title }
        val states = connections.values.map { it.state }
        var displayed = connectionText(name, states.map { it.value })
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            ongoing(displayed, connections.size),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            },
        )
        updates = app.scope.launch {
            combine(states) { connectionText(name, it.toList()) }.collect { text ->
                if (app.connections.value !== connections || text == displayed) return@collect
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) return@collect
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, ongoing(text, connections.size))
                displayed = text
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        updates?.cancel()
        super.onDestroy()
    }

    private fun ongoing(text: ConnectionText, count: Int): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val disconnect = PendingIntent.getService(
            this, 1, Intent(this, ConnectionService::class.java).setAction(ACTION_DISCONNECT_ALL), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, BelltermApp.CHANNEL_CONNECTION)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(text.title)
            .setContentText(text.detail)
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, getString(if (count > 1) R.string.disconnect_all else R.string.disconnect), disconnect)
            .build()
    }

    companion object {
        private const val NOTIFICATION_ID = 1
        private const val ACTION_DISCONNECT_ALL = "app.bellterm.DISCONNECT_ALL"

        fun update(context: Context) {
            val app = context.applicationContext as BelltermApp
            val intent = Intent(context, ConnectionService::class.java)
            if (app.connections.value.isEmpty()) {
                context.stopService(intent)
            } else {
                ContextCompat.startForegroundService(context, intent)
            }
        }
    }
}

internal data class ConnectionText(val title: String, val detail: String?)

internal fun Context.connectionText(name: String?, states: List<Connection.State>): ConnectionText {
    val connected = states.count { it is Connection.State.Connected }
    val title = when {
        name != null && connected == 1 -> getString(R.string.attached_to, name)
        name != null -> name
        connected == states.size -> resources.getQuantityString(R.plurals.attached_hosts, connected, connected)
        else -> getString(R.string.connection_count, states.size, connected)
    }
    val detail = when (states.singleOrNull()) {
        is Connection.State.Connecting -> R.string.connecting
        is Connection.State.SettingUp -> R.string.herdr_setup_pill
        is Connection.State.Disconnected -> R.string.disconnected
        is Connection.State.AuthRejected -> R.string.sign_in_rejected
        is Connection.State.UntrustedHostKey -> R.string.host_key_pending
        is Connection.State.Failed, is Connection.State.Incompatible,
        is Connection.State.HerdrMissing, is Connection.State.SetupFailed -> R.string.could_not_connect
        is Connection.State.Connected, null -> if (connected > 0) R.string.attached_detail else null
    }
    return ConnectionText(title, detail?.let { getString(it) })
}
