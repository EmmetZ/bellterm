package app.bellterm.service

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.bellterm.BelltermApp
import app.bellterm.R
import app.bellterm.core.AgentNotification
import app.bellterm.data.Node
import app.bellterm.ui.MainActivity

internal fun Context.postAgentNotification(node: Node, event: AgentNotification) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) return

    // Android ignores intent extras when matching PendingIntents. Give each target its own identity.
    val target = Uri.Builder().scheme("bellterm").authority("notification")
        .appendPath(node.id).appendPath(if (event.pane == null) "message" else "pane")
        .appendPath(event.pane ?: event.title).build()
    val open = PendingIntent.getActivity(
        this, 0, MainActivity.intent(this, node.id, event.pane).setData(target),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val attention = event.kind == AgentNotification.Kind.NeedsAttention
    val notification = NotificationCompat.Builder(this, BelltermApp.CHANNEL_AGENTS)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(event.title)
        .setContentText(event.body ?: node.title)
        .setSubText(node.title)
        .setCategory(if (attention) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_STATUS)
        .setPriority(if (attention) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
        .setSilent(event.kind == AgentNotification.Kind.Finished)
        .setAutoCancel(true)
        .setContentIntent(open)
        .build()
    NotificationManagerCompat.from(this).notify(target.toString(), 0, notification)
}
