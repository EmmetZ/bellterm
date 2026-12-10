package app.bellterm.ui.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.bellterm.R
import app.bellterm.data.ExtraKeyId
import app.bellterm.ui.glass.GlassAlertDialog
import app.bellterm.ui.terminal.extraKey

/** Reordering stays in Settings, away from taps and holds used to type in the terminal. */
@Composable
internal fun ExtraKeysDialog(initial: List<ExtraKeyId>, onSave: (List<ExtraKeyId>) -> Unit, onDismiss: () -> Unit) {
    var order by remember(initial) { mutableStateOf(initial) }
    fun move(id: ExtraKeyId, delta: Int) {
        val index = order.indexOf(id)
        val destination = index + delta
        if (index >= 0 && destination in order.indices) {
            order = order.toMutableList().apply { add(destination, removeAt(index)) }
        }
    }
    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.extra_key_order)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                item { Text(stringResource(R.string.extra_key_order_help), style = MaterialTheme.typography.bodySmall) }
                item {
                    TextButton(onClick = { order = ExtraKeyId.defaults }) { Text(stringResource(R.string.restore_defaults)) }
                }
                itemsIndexed(order, key = { _, id -> id.preferenceId }) { index, id ->
                    val label = extraKey(id).label
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${index + 1}. $label",
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            fontFamily = FontFamily.Monospace,
                        )
                        IconButton(onClick = { move(id, -1) }, enabled = index > 0) {
                            Icon(Icons.Default.KeyboardArrowUp, stringResource(R.string.move_key_earlier, label))
                        }
                        IconButton(onClick = { move(id, 1) }, enabled = index < order.lastIndex) {
                            Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.move_key_later, label))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(order); onDismiss() }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}
