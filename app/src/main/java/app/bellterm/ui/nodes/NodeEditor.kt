package app.bellterm.ui.nodes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.bellterm.BelltermApp
import app.bellterm.R
import app.bellterm.core.Connection
import app.bellterm.data.AuthMethod
import app.bellterm.data.Keychain
import app.bellterm.data.Node
import app.bellterm.ui.components.ColorPicker
import app.bellterm.ui.components.ConfirmDialog
import app.bellterm.ui.glass.AppGroup
import app.bellterm.ui.components.NodeAvatar
import app.bellterm.ui.glass.SectionHeader
import app.bellterm.ui.glass.AppButton
import app.bellterm.ui.glass.AppMenuItem
import app.bellterm.ui.glass.AppTextField
import app.bellterm.ui.glass.GlassScreen
import app.bellterm.ui.glass.AppSegmentedControl
import app.bellterm.ui.glass.MenuShape
import kotlinx.coroutines.launch

/** Adds or edits a node: where it is, how to sign in, how to reach it, how it looks. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NodeEditor(app: BelltermApp, initial: Node?, onDone: () -> Unit) {
    val identities by app.keychain.identities.collectAsState()
    val nodes by app.nodes.nodes.collectAsState()
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var address by rememberSaveable { mutableStateOf(initial?.address ?: "") }
    var port by rememberSaveable { mutableStateOf((initial?.port ?: 22).toString()) }
    var user by rememberSaveable { mutableStateOf(initial?.user ?: "") }
    var session by rememberSaveable { mutableStateOf(initial?.session ?: "default") }
    var auth by rememberSaveable { mutableStateOf(initial?.auth ?: AuthMethod.Key) }
    var identityId by rememberSaveable { mutableStateOf(initial?.identityId) }
    var jumpId by rememberSaveable { mutableStateOf(initial?.jumpId) }
    var group by rememberSaveable { mutableStateOf(initial?.group ?: "") }
    var color by rememberSaveable { mutableStateOf(initial?.color ?: nodes.size % 8) }
    var icon by rememberSaveable { mutableStateOf(initial?.icon) }
    var keepAlive by rememberSaveable { mutableStateOf((initial?.keepAlive ?: 15).toString()) }
    // Blank keeps whatever is saved; the saved password itself is never shown.
    var password by remember { mutableStateOf("") }
    var forgetPassword by rememberSaveable { mutableStateOf(false) }
    var confirmDisconnect by remember { mutableStateOf<List<String>?>(null) }
    var saving by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val machine = initial?.takeIf { it.machine != null }
    val hasSaved = machine == null && initial?.let { app.keychain.hasPassword(it.id) } == true && !forgetPassword

    val portValue = port.toIntOrNull()?.takeIf { it in 1..65535 }
    val keepAliveValue = keepAlive.toIntOrNull()?.takeIf { it in 0..3600 }
    val selectedIdentity = identities.firstOrNull { it.id == (identityId ?: Keychain.DEVICE) }
    val validIdentity = auth != AuthMethod.Key || selectedIdentity != null
    val valid = machine != null || Node.validAddress(address) && Node.validUser(user) && portValue != null &&
        Node.validSession(session) && keepAliveValue != null && validIdentity
    val candidates = app.nodes.jumpCandidates(initial)

    fun save(confirmed: Boolean = false) {
        if (saving) return
        // A Herdr machine owns no SSH credentials or route settings on this device.
        val base = (initial ?: Node(name = "", address = "", user = "")).copy(
            name = name.trim(), group = group.trim(), color = color, icon = icon,
        )
        val saved = if (machine != null) base else base.copy(
            address = address.trim(),
            port = portValue ?: 22,
            user = user.trim(),
            session = session.trim(),
            auth = auth,
            identityId = identityId.takeIf { auth == AuthMethod.Key },
            jumpId = jumpId,
            keepAlive = keepAliveValue ?: 15,
        )
        val secret = password.takeIf { auth == AuthMethod.Password && it.isNotEmpty() }
        val forget = forgetPassword || (initial?.auth == AuthMethod.Password && auth != AuthMethod.Password)
        if (!confirmed) {
            val affected = app.affectedConnections(saved, secret != null || forget)
                .filter { it.isOpen || it.state.value is Connection.State.SettingUp }
            if (affected.isNotEmpty()) {
                confirmDisconnect = affected.map { app.nodes.get(it.node.id)?.title ?: it.node.title }
                return
            }
        }
        saving = true
        scope.launch {
            val node = if (saved.sameHost(base)) saved else saved.copy(detectedIcon = null)
            if (app.saveNode(node, secret, forget)) {
                onDone()
            } else {
                saving = false
                saveFailed = true
            }
        }
    }

    confirmDisconnect?.let { names ->
        ConfirmDialog(
            title = stringResource(R.string.save_disconnect_title),
            text = stringResource(R.string.save_disconnect_text, names.joinToString(", ")),
            confirm = stringResource(R.string.save_disconnect),
            onConfirm = { confirmDisconnect = null; save(confirmed = true) },
            onDismiss = { confirmDisconnect = null },
        )
    }
    BackHandler { if (!saving) onDone() }
    GlassScreen(
        title = stringResource(if (initial == null) R.string.add_node else R.string.edit_node),
        onBack = { if (!saving) onDone() },
        actions = {
            AppButton(
                stringResource(R.string.save),
                onClick = { save() },
                primary = true,
                enabled = valid && !saving,
                icon = Icons.Default.Check,
                modifier = Modifier.testTag("save"),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
        ) {
            AppGroup {
                Row(
                    Modifier.padding(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NodeAvatar(name.ifBlank { address.ifBlank { "?" } }, color, size = 64.dp, icon = icon ?: initial?.detectedIcon)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.color_label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ColorPicker(color) { color = it }
                    }
                }
                IconPicker(icon, initial?.detectedIcon, color, name.ifBlank { address }) { icon = it }
            }

            val groups = nodes.map { it.group.trim() }.filter { it.isNotEmpty() }.distinct().sortedBy { it.lowercase() }
            if (machine != null) {
                SectionHeader(stringResource(R.string.section_connection))
                Fields {
                    Text(machine.destination, style = MaterialTheme.typography.bodyMedium)
                    nodes.firstOrNull { it.id == machine.jumpId }?.let {
                        Hint(stringResource(R.string.via_jump, it.title))
                    }
                    AppTextField(name, { name = it }, label = { Text(stringResource(R.string.node_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("field:name"))
                    GroupField(group, groups) { group = it }
                }
                return@Column
            }
            SectionHeader(stringResource(R.string.section_connection))
            Fields {
                AppTextField(name, { name = it }, label = { Text(stringResource(R.string.node_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("field:name"))
                AppTextField(
                    address, { address = it.trim() },
                    label = { Text(stringResource(R.string.host_address)) },
                    singleLine = true,
                    isError = address.isNotEmpty() && !Node.validAddress(address),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth().testTag("field:address"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppTextField(
                        user, { user = it.trim() },
                        label = { Text(stringResource(R.string.host_user)) },
                        singleLine = true,
                        isError = user.isNotEmpty() && !Node.validUser(user),
                        modifier = Modifier.weight(2f).testTag("field:user"),
                    )
                    AppTextField(
                        port, { port = it.filter(Char::isDigit).take(5) },
                        label = { Text(stringResource(R.string.host_port)) },
                        singleLine = true,
                        isError = portValue == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f).testTag("field:port"),
                    )
                }
                AppTextField(
                    session, { session = it.trim() },
                    label = { Text(stringResource(R.string.host_session)) },
                    supportingText = { Text(stringResource(R.string.host_session_help)) },
                    singleLine = true,
                    isError = !Node.validSession(session),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            SectionHeader(stringResource(R.string.section_sign_in))
            Fields {
                if (saveFailed) Text(stringResource(R.string.password_save_failed), color = MaterialTheme.colorScheme.error)
                AppSegmentedControl(
                    options = AuthMethod.entries.map { stringResource(if (it == AuthMethod.Key) R.string.auth_key else R.string.auth_password) },
                    selected = AuthMethod.entries.indexOf(auth),
                    onSelect = { auth = AuthMethod.entries[it] },
                )
                if (auth == AuthMethod.Key) {
                    Picker(
                        label = stringResource(R.string.identity),
                        selected = selectedIdentity?.let { identity ->
                            identity.name + if (identity.certificate != null) " · " + stringResource(R.string.certificate) else ""
                        } ?: stringResource(R.string.select_key),
                        options = identities.map { identity ->
                            identity.id to identity.name + "  " + identity.algorithm.removePrefix("ssh-") +
                                if (identity.certificate != null) " · " + stringResource(R.string.certificate) else ""
                        },
                        onSelect = { identityId = it.takeUnless { id -> id == Keychain.DEVICE } },
                    )
                    Hint(stringResource(if (selectedIdentity == null) R.string.select_key_help else R.string.auth_key_help))
                } else {
                    AppTextField(
                        password, { password = it },
                        label = { Text(stringResource(R.string.auth_password)) },
                        placeholder = { if (hasSaved) Text(stringResource(R.string.password_saved_placeholder)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Hint(stringResource(if (hasSaved) R.string.password_saved_help else R.string.password_unsaved_help))
                    if (hasSaved && password.isEmpty()) {
                        AppButton(stringResource(R.string.forget_password), onClick = { forgetPassword = true }, destructive = true)
                    }
                }
            }

            SectionHeader(stringResource(R.string.section_route))
            Fields {
                val none = stringResource(R.string.jump_none)
                Picker(
                    label = stringResource(R.string.jump_host),
                    selected = nodes.firstOrNull { it.id == jumpId }?.title ?: none,
                    options = listOf<Pair<String?, String>>(null to none) + candidates.map { it.id to "${it.title}  (${it.destination})" },
                    onSelect = { jumpId = it },
                )
                Hint(stringResource(R.string.jump_help))
            }

            SectionHeader(stringResource(R.string.section_more))
            Fields {
                GroupField(group, groups) { group = it }
                AppTextField(
                    keepAlive, { keepAlive = it.filter(Char::isDigit).take(4) },
                    label = { Text(stringResource(R.string.keepalive)) },
                    supportingText = { Text(stringResource(R.string.keepalive_help)) },
                    singleLine = true,
                    isError = keepAliveValue == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun Fields(content: @Composable () -> Unit) {
    AppGroup {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}

@Composable
private fun Hint(text: String) {
    // Indented like a text field's supporting text, so every hint lines up.
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

/** A group typed in, picked from the [groups] already in use, or left blank for none. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupField(value: String, groups: List<String>, onChange: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded && groups.isNotEmpty(), onExpandedChange = { expanded = it }) {
        AppTextField(
            value, onChange,
            label = { Text(stringResource(R.string.group)) },
            supportingText = { Text(stringResource(R.string.group_help)) },
            trailingIcon = { if (groups.isNotEmpty()) ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(expanded = expanded && groups.isNotEmpty(), onDismissRequest = { expanded = false }, shape = MenuShape, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
            AppMenuItem(stringResource(R.string.no_group), onClick = { onChange(""); expanded = false })
            groups.forEach { group ->
                AppMenuItem(group, onClick = { onChange(group); expanded = false })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Picker(label: String, selected: String, options: List<Pair<T, String>>, onSelect: (T) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        AppTextField(
            selected, {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, shape = MenuShape, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
            options.forEach { (value, text) ->
                AppMenuItem(text, onClick = { onSelect(value); expanded = false })
            }
        }
    }
}
