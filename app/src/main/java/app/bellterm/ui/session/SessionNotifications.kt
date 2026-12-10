package app.bellterm.ui.session

import android.os.SystemClock
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import app.bellterm.core.Connection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private class NotificationVisuals(
    val event: Connection.Event.Notification,
    override val actionLabel: String?,
) : SnackbarVisuals {
    override val message = listOfNotNull(event.title, event.body).joinToString(" — ")
    override val duration = SnackbarDuration.Long
    override val withDismissAction = true
}

/** UI-only coalescing: nothing here acknowledges or changes a daemon/system notification. */
internal class SessionNotifications(private val snackbar: SnackbarHostState) {
    private class Pending(var job: Job? = null)
    private val pending = linkedMapOf<Connection.Event.Notification, Pending>()
    private val dismissed = linkedMapOf<Connection.Event.Notification, Long>()

    fun enqueue(event: Connection.Event.Notification, scope: CoroutineScope, showLabel: String, onShow: () -> Unit) {
        val now = SystemClock.elapsedRealtime()
        dismissed.entries.removeAll { now - it.value >= QUIET_PERIOD_MS }
        if (dismissed.containsKey(event)) {
            // A continuing burst stays quiet until there has been a full quiet interval.
            dismissed[event] = now
            return
        }
        if (event in pending) return
        if (pending.size >= MAX_PENDING) {
            val visible = (snackbar.currentSnackbarData?.visuals as? NotificationVisuals)?.event
            val oldest = pending.keys.firstOrNull { it != visible }
            oldest?.let { pending.remove(it)?.job?.cancel() }
        }
        val entry = Pending()
        pending[event] = entry
        entry.job = scope.launch {
            try {
                val result = snackbar.showSnackbar(NotificationVisuals(event, showLabel.takeIf { event.pane != null }))
                if (result == SnackbarResult.ActionPerformed) onShow()
            } finally {
                // Cancellation of an evicted item must not remove a later copy of the event.
                if (pending[event] === entry) pending.remove(event)
            }
        }
    }

    /** Called only for an explicit close/swipe, before SnackbarData.dismiss releases the queue. */
    fun onUserDismiss(data: SnackbarData) {
        val event = (data.visuals as? NotificationVisuals)?.event ?: return
        dismissed.remove(event)
        dismissed[event] = SystemClock.elapsedRealtime()
        while (dismissed.size > MAX_DISMISSED) dismissed.remove(dismissed.keys.first())
    }

    private companion object {
        const val MAX_PENDING = 8
        const val MAX_DISMISSED = 64
        const val QUIET_PERIOD_MS = 30_000L
    }
}
