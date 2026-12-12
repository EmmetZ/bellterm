package app.bellterm.ui.nodes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.bellterm.R
import app.bellterm.data.HostIcon
import app.bellterm.ui.components.ItemRow
import app.bellterm.ui.components.NodeAvatar
import app.bellterm.ui.glass.AppAlertDialog
import app.bellterm.ui.glass.AppButton
import app.bellterm.ui.glass.AppDivider
import app.bellterm.ui.glass.AppTextField

@Composable
internal fun IconPicker(
    selected: HostIcon?,
    detected: HostIcon?,
    color: Int,
    name: String,
    onSelect: (HostIcon?) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.host_icon)
    val automatic = listOfNotNull(stringResource(R.string.icon_automatic), detected?.label).joinToString(" · ")
    AppDivider()
    ItemRow(title, detail = selected?.label ?: automatic, onClick = { open = true }, chevron = true)
    if (!open) return

    var query by rememberSaveable { mutableStateOf("") }
    val search = query.trim()
    val matches = HostIcon.entries.filter { it.label.contains(search, true) || it.id.contains(search, true) }
    AppAlertDialog(
        title = { Text(title) },
        onDismissRequest = { open = false },
        confirmButton = { AppButton(stringResource(android.R.string.cancel), onClick = { open = false }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTextField(
                    query, { query = it }, label = { Text(stringResource(R.string.search)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth().testTag("icon_search"),
                )
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    if (search.isEmpty()) {
                        item {
                            ItemRow(
                                stringResource(R.string.icon_automatic), detail = detected?.label,
                                onClick = { onSelect(null); open = false },
                                leading = { NodeAvatar(name, color, 30.dp, detected) },
                                trailing = { if (selected == null) Icon(Icons.Default.Check, null) },
                            )
                        }
                    }
                    items(matches, key = { it.id }) { icon ->
                        ItemRow(
                            icon.label, onClick = { onSelect(icon); open = false },
                            leading = { NodeAvatar(name, color, 30.dp, icon) },
                            trailing = { if (icon == selected) Icon(Icons.Default.Check, null) },
                        )
                    }
                    if (matches.isEmpty()) item { Text(stringResource(R.string.no_matching_icon)) }
                }
            }
        },
    )
}
