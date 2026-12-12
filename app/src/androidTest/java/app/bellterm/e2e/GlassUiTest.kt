package app.bellterm.e2e

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.KeyEvent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import app.bellterm.BelltermApp
import app.bellterm.R
import app.bellterm.data.AuthMethod
import app.bellterm.data.HostIcon
import app.bellterm.data.Node
import app.bellterm.data.ReleaseNotes
import app.bellterm.data.ThemeMode
import app.bellterm.ui.MainActivity
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.regex.Pattern
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/**
 * End-to-end checks of the glass UI on a real device, driven through the
 * accessibility tree as a user would. Every test leaves the app's data as it
 * found it. The connection test runs only when the instrumentation names a
 * host whose authorized_keys already trusts this device's key:
 *
 *     adb shell am instrument -w -e host 192.168.0.100 -e port 2200 -e user me \
 *         app.bellterm.test/androidx.test.runner.AndroidJUnitRunner
 *
 * Add `-e machine <label>` when Herdr on that host saved a machine with
 * `herdr machine add`, and `-e machine_workspace <label>` for a workspace
 * only that machine's session has. `-e publish_key 1` writes the device's
 * public key to e2e/device.pub for a host to trust.
 *
 * Screenshots land in the app's external files, under e2e/.
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class GlassUiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val context: Context = instrumentation.targetContext
    private val app get() = context.applicationContext as BelltermApp
    private val shots by lazy { File(context.getExternalFilesDir(null), "e2e").apply { mkdirs() } }

    @Before
    fun launch() {
        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        need(By.res("action:keys"), "home screen")
        device.waitForIdle()
    }

    /** Whatever a test created, even one that failed midway, goes away with it. */
    @After
    fun cleanUp() {
        instrumentation.runOnMainSync {
            app.nodes.nodes.value.filter { it.name.startsWith("e2e-") }.forEach { node ->
                app.deleteNode(node)
            }
        }
    }

    @Test
    fun t0_publishesDeviceKey() {
        assumeTrue("not asked to publish the key", InstrumentationRegistry.getArguments().getString("publish_key") == "1")
        File(shots, "device.pub").writeText(app.keychain.device(string(R.string.device_key_name)).publicKey + "\n")
    }

    @Test
    fun t1_homeShowsGlassChrome() {
        need(By.res("action:more"))
        need(By.text(string(R.string.app_name)))
        assertTrue(device.hasObject(By.res("add_node")))
        shot("01_home")
    }

    @Test
    fun t2_addEditDeleteNode() {
        need(By.res("add_node")).click()
        need(By.res("field:name"))
        assertFalse("save starts disabled", need(By.res("save")).isEnabled)
        shot("02_editor_empty")

        type("field:name", NODE)
        type("field:address", "e2e.invalid")
        type("field:user", "tester")
        type("field:port", "2222")
        assertTrue("save enables once the form is valid", waitEnabled(By.res("save")))
        shot("03_editor_filled")
        need(By.res("save")).click()

        need(By.res("node:$NODE"), "new node card")
        assertTrue(device.hasObject(By.text("tester@e2e.invalid:2222")))
        shot("04_home_with_node")

        need(By.res("node_more:$NODE")).click()
        need(By.text(string(R.string.edit))).click()
        assertEquals(NODE, need(By.res("field:name")).text)
        type("field:name", RENAMED)
        need(By.res("save")).click()
        need(By.res("node:$RENAMED"), "renamed node card")
        assertFalse(device.hasObject(By.res("node:$NODE")))

        deleteNode(RENAMED)
        assertTrue(device.wait(Until.gone(By.res("node:$RENAMED")), TIMEOUT))
    }

    @Test
    fun editLiveRouteConfirmsAndReleasesOldSocket() {
        // Hold the SSH handshake on loopback. No external host or credentials are needed.
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = TIMEOUT.toInt()
            val node = Node(name = NODE, address = "127.0.0.1", port = server.localPort, user = "dev")
            val original = onMain {
                app.nodes.upsert(node)
                app.connect(node, emptyMap())
            }
            server.accept().use { peer ->
                need(By.res("node_more:$NODE")).click()
                need(By.text(string(R.string.edit))).click()
                type("field:name", RENAMED)
                need(By.res("save")).click()
                need(By.res("node:$RENAMED"))
                assertTrue(original === onMain { app.connect(app.nodes.get(node.id)!!, emptyMap()) })

                need(By.res("node_more:$RENAMED")).click()
                need(By.text(string(R.string.edit))).click()
                type("field:address", "other.invalid")
                need(By.res("save")).click()
                need(By.text(string(R.string.save_disconnect_title)))
                shot("save_disconnect")
                need(By.text(string(android.R.string.cancel))).click()
                assertEquals(node.address, app.nodes.get(node.id)?.address)
                assertTrue(original.isOpen)

                need(By.res("save")).click()
                need(By.text(string(R.string.save_disconnect))).click()
                need(By.text("dev@other.invalid:${node.port}"))
                assertFalse(original.isOpen)
                assertEquals(null, app.connection(node.id))
                peer.soTimeout = TIMEOUT.toInt()
                val input = peer.getInputStream()
                while (input.read() != -1) {
                    // Drain the SSH version sent before disconnecting. A lingering socket times out.
                }
            }
        }
    }

    @Test
    fun changingAJumpHostPreventsReuseEvenWithTheSameNodeIds() {
        val loopback = InetAddress.getByName("127.0.0.1")
        ServerSocket(0, 1, loopback).use { first ->
            ServerSocket(0, 1, loopback).use { second ->
                first.soTimeout = TIMEOUT.toInt()
                second.soTimeout = TIMEOUT.toInt()
                val jump = Node(name = HOST_NODE, address = "127.0.0.1", port = first.localPort, user = "dev")
                val node = Node(name = NODE, address = "target.invalid", user = "dev", jumpId = jump.id)
                val original = onMain {
                    app.nodes.upsertAll(listOf(jump, node))
                    app.connect(node, emptyMap())
                }
                first.accept().use {
                    assertTrue(app.canReuse(node))
                    // Simulate an edit outside the editor, so connect itself has to reject the old route.
                    onMain { app.nodes.upsert(jump.copy(port = second.localPort)) }
                    assertFalse(app.canReuse(node))
                    val replacement = onMain { app.connect(node, emptyMap()) }
                    second.accept().use {
                        assertFalse(original.isOpen)
                        assertTrue(replacement.isOpen)
                        assertTrue(app.connection(node.id) === replacement)
                        onMain { app.disconnect(node.id) }
                        assertFalse(replacement.isOpen)
                    }
                }
            }
        }
    }

    @Test
    fun deleteRelayClosesDependentRoutesAndKeepsOtherNodes() {
        ServerSocket(0, 8, InetAddress.getByName("127.0.0.1")).use { server ->
            val host = Node(name = HOST_NODE, address = "127.0.0.1", port = server.localPort, user = "dev")
            val ordinary = Node(name = "e2e-jump", address = "jump.invalid", user = "dev", jumpId = host.id)
            val chained = Node(name = "e2e-target", address = "target.invalid", user = "dev", jumpId = ordinary.id)
            val unrelated = Node(name = "e2e-other", address = host.address, port = host.port, user = "dev")
            val machine = onMain {
                app.nodes.upsertAll(listOf(host, ordinary, chained, unrelated))
                app.nodes.machine(host, "e2e-build", "dev@build.invalid", "work")
            }
            val affected = listOf(host, ordinary, chained, machine)
            val originals = onMain { (affected + unrelated).associateWith { app.connect(it, emptyMap()) } }
            assertTrue(originals.values.all { it.isOpen })
            deleteNode(HOST_NODE)
            assertTrue(waitFor { affected.all { app.connection(it.id) == null } })
            assertTrue(affected.none { originals.getValue(it).isOpen })
            assertEquals(null, app.nodes.get(machine.id))
            assertEquals(null, app.nodes.get(host.id))
            assertEquals(null, app.nodes.get(ordinary.id)!!.jumpId)
            assertEquals(ordinary.id, app.nodes.get(chained.id)?.jumpId)
            assertTrue(originals.getValue(unrelated) === app.connection(unrelated.id))
            assertTrue(originals.getValue(unrelated).isOpen)
        }
    }

    @Test
    fun editSavedMachineAppearance() {
        val host = Node(name = HOST_NODE, address = "host.invalid", user = "dev", detectedIcon = HostIcon.Debian)
        val machine = onMain {
            app.nodes.upsert(host)
            val node = app.nodes.machine(host, "e2e-build", "dev@build.invalid", "work")
            app.nodes.recordHostOs(node, "arch")
            app.nodes.get(node.id)!!
        }
        need(By.res("node_more:e2e-build")).click()
        need(By.text(string(R.string.edit)))
        assertFalse(device.hasObject(By.text(string(R.string.duplicate))))
        need(By.text(string(R.string.edit))).click()
        need(By.res("node_color:3")).click()
        need(By.text(string(R.string.host_icon))).click()
        need(By.res("icon_search"))
        shot("machine_icons")
        type("icon_search", "ubun")
        // Ubuntu is already visible before filtering, but moves to the first row afterwards.
        assertTrue(device.wait(Until.gone(By.text(string(R.string.icon_automatic))), TIMEOUT))
        device.waitForIdle()
        need(By.text("Ubuntu")).click()
        assertTrue(device.wait(Until.gone(By.res("icon_search")), TIMEOUT))
        need(By.text("Ubuntu"), "selected icon in the editor")
        type("field:name", RENAMED)
        assertFalse(device.hasObject(By.res("field:user")))
        shot("machine_edit")
        need(By.res("save")).click()
        need(By.res("node:$RENAMED"))
        val saved = machine.copy(color = 3, name = RENAMED, icon = HostIcon.Ubuntu)
        assertEquals(saved, app.nodes.get(machine.id))
        onMain { app.nodes.recordHostOs(machine, "fedora") }
        assertEquals(HostIcon.Ubuntu, app.nodes.get(machine.id)?.displayIcon)
        need(By.text(string(R.string.via_jump, HOST_NODE)))
        shot("machine_saved")
    }

    @Test
    fun t3_searchFiltersNodes() {
        assumeTrue("search needs a node", app.nodes.nodes.value.isNotEmpty())
        need(By.res("action:search")).click()
        need(By.res("search_field")).text = "zzz-no-such-node"
        need(By.text(string(R.string.no_matches)))
        shot("05_search_empty")
        need(By.res("action:search")).click()
        assertTrue(device.wait(Until.gone(By.res("search_field")), TIMEOUT))
        assertTrue(device.hasObject(By.res(Pattern.compile("node:.*"))))
    }

    @Test
    fun t4_settingsSwitchesTheme() {
        val before = app.settings.settings.value.themeMode
        openMenu(R.string.settings)
        need(By.res("settings"))
        shot("06_settings")
        need(By.res("segment:${string(R.string.theme_light)}")).click()
        assertTrue("theme becomes light", waitFor { app.settings.settings.value.themeMode == ThemeMode.Light })
        device.waitForIdle()
        shot("07_settings_light")
        need(By.res("segment:${string(R.string.theme_dark)}")).click()
        assertTrue("theme becomes dark", waitFor { app.settings.settings.value.themeMode == ThemeMode.Dark })
        app.settings.update { it.copy(themeMode = before) }
        need(By.res("back")).click()
        need(By.res("action:keys"))
    }

    @Test
    fun t5_keysShowDeviceKey() {
        need(By.res("action:keys")).click()
        val key = need(By.res("public_key"))
        assertTrue("device key is Ed25519", key.text.startsWith("ssh-ed25519 "))
        need(By.res("copy_public_key")).click()
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        assertTrue("public key copied", waitFor { onMain { clipboard.primaryClip?.getItemAt(0)?.text?.toString() } == key.text })
        // From Android 13 the system confirms the copy; Bellterm only does on older releases.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) need(By.text(string(R.string.public_key_copied)), "copied snackbar")
        shot("08_keys")
        need(By.res("back")).click()
        need(By.res("action:keys"))
    }

    @Test
    fun t6_knownHostsAndImport() {
        openMenu(R.string.known_hosts)
        need(By.res("known_hosts"))
        shot("09_known_hosts")
        need(By.res("back")).click()
        openMenu(R.string.import_ssh_config)
        need(By.text(string(R.string.import_help)))
        shot("10_import")
        need(By.res("back")).click()
        need(By.res("action:keys"))
    }

    @Test
    fun t7_connectsToHerdrHost() {
        val args = InstrumentationRegistry.getArguments()
        val host = args.getString("host")
        assumeTrue("no host given; skipping the live connection", host != null)
        connectHost(host!!)
        need(By.res("session:title"))
        need(By.res("session:tabs"))
        need(By.res("extra_keys"))
        device.waitForIdle()
        shot("12_session")

        need(By.res("session:drawer")).click()
        need(By.res("session:drawer_sheet"))
        need(By.res(Pattern.compile("workspace:.*")), "a workspace in the drawer")
        shot("13_drawer")

        // A long press on a workspace offers rename and close; both dialogs open and are cancelled.
        val workspace = need(By.res(Pattern.compile("workspace:.*")))
        val name = workspace.resourceName.substringAfter("workspace:")
        workspace.longClick()
        need(By.text(string(R.string.close_workspace)))
        shot("13b_workspace_menu")
        need(By.text(string(R.string.rename_workspace))).click()
        assertEquals(name, need(By.res("prompt_field")).text)
        need(By.text(string(android.R.string.cancel))).click()
        need(By.res("workspace:$name")).longClick()
        need(By.text(string(R.string.close_workspace))).click()
        need(By.text(string(R.string.close_workspace_title, name)))
        shot("13c_close_workspace_confirm")
        need(By.text(string(android.R.string.cancel))).click()
        assertTrue("the workspace is still there", device.wait(Until.hasObject(By.res("workspace:$name")), TIMEOUT))
        device.pressBack()
        assertTrue(device.wait(Until.gone(By.res("session:drawer_sheet")), TIMEOUT))

        need(By.res("session:more")).click()
        need(By.text(string(R.string.split_right)))
        shot("14_session_menu")
        device.pressBack()

        // A long press on a tab offers rename and close; both dialogs open and are cancelled.
        val tab = need(By.res(Pattern.compile("tab:.*")), "a tab pill")
        val label = tab.resourceName.substringAfter("tab:")
        tab.longClick()
        need(By.text(string(R.string.close_tab)))
        shot("15_tab_menu")
        need(By.text(string(R.string.rename_tab))).click()
        assertEquals(label, need(By.res("prompt_field")).text)
        need(By.text(string(android.R.string.cancel))).click()
        need(By.res(Pattern.compile("tab:.*"))).longClick()
        need(By.text(string(R.string.close_tab))).click()
        need(By.text(string(R.string.close_tab_title, label)))
        shot("16_close_tab_confirm")
        need(By.text(string(android.R.string.cancel))).click()
        assertTrue("the tab is still there", device.wait(Until.hasObject(By.res("tab:$label")), TIMEOUT))

        // The new-tab dialog opens and is dismissed; the user's session is never changed.
        need(By.res("session:more")).click()
        need(By.text(string(R.string.new_tab))).click()
        need(By.text(string(R.string.tab_name)))
        shot("17_new_tab_dialog")
        need(By.text(string(android.R.string.cancel))).click()

        device.pressBack()
        need(By.res("node:$HOST_NODE"))
        // The card's status pill starts with "Attached", before the counts.
        need(By.textStartsWith(string(R.string.attached_summary, 0, 0).substringBefore("·").trim()))
        shot("18_home_attached")
        deleteNode(HOST_NODE)
        assertTrue(device.wait(Until.gone(By.res("node:$HOST_NODE")), TIMEOUT))
        assertTrue("deleting the node disconnects it", waitFor { app.connections.value.isEmpty() })
    }

    @Test
    fun drawerSwitchesSavedHosts() {
        // Missing jump hosts make the sessions fail locally, without needing an SSH server.
        val first = Node(name = "e2e-alpha", address = "alpha.invalid", user = "dev", jumpId = "missing")
        val second = Node(name = "e2e-beta", address = "beta.invalid", user = "dev", jumpId = "missing", session = "work")
        val locked = Node(name = "e2e-locked", address = "locked.invalid", user = "dev", auth = AuthMethod.Password)
        onMain { app.nodes.upsertAll(listOf(first, second, locked)) }
        need(By.res("node:${first.title}")).click()
        need(By.res("session:drawer")).click()
        val picker = By.res("session:host_picker")
        need(picker)
        shot("drawer_before_switch")
        val current = By.res("machine:${first.title}")
        val other = By.res("machine:${second.title}")
        need(picker).click()
        need(current)
        need(other)
        shot("drawer_host_picker")
        need(current).click()
        assertTrue(device.wait(Until.gone(current), TIMEOUT))
        need(picker).click()
        need(By.res("machine:${locked.title}")).click()
        need(By.text(string(R.string.passwords_title)))
        need(By.text(string(android.R.string.cancel))).click()
        need(By.text(first.destination))
        need(picker).click()
        need(current)
        need(other).click()
        assertTrue(device.wait(Until.gone(other), TIMEOUT))
        need(picker)
        need(By.text("${second.destination} · ${second.session}"))
        shot("drawer_switched_host")
        need(picker).click()
        need(other)
        device.waitForIdle()
        device.pressBack()
        assertTrue(device.wait(Until.gone(other), TIMEOUT))
        need(picker)
        device.pressBack()
        assertTrue(device.wait(Until.gone(picker), TIMEOUT))
        need(By.res("session:drawer"))
    }

    @Test
    fun t8_switchesToSavedMachine() {
        val args = InstrumentationRegistry.getArguments()
        val host = args.getString("host")
        val machine = args.getString("machine")
        assumeTrue("no host with a saved machine given; skipping", host != null && machine != null)
        connectHost(host!!)

        // The picker includes the machines saved by this host’s Herdr.
        need(By.res("session:drawer")).click()
        need(By.res("session:drawer_sheet"))
        shot("19_drawer_host")
        need(By.res("session:host_picker").enabled(true), "machine discovery", CONNECT_TIMEOUT)
        need(By.res("session:host_picker")).click()
        need(By.res("machine:$machine"), "the saved machine in the picker", CONNECT_TIMEOUT)
        need(By.res("machine:$HOST_NODE"))
        shot("19_drawer_machines")

        // Its session is the machine's server, reached through the host.
        need(By.res("machine:$machine")).click()
        assertTrue(device.wait(Until.gone(By.res("machine:$machine")), TIMEOUT))
        need(By.res("session:host_picker"))
        need(By.text(machine!!))
        need(By.res("session:state:Connected"), timeout = CONNECT_TIMEOUT)
        args.getString("machine_workspace")?.let { need(By.res("workspace:$it"), "the machine's own workspace", CONNECT_TIMEOUT) }
        shot("20_machine_drawer")

        // And back to the host from the machine's drawer.
        need(By.res("session:host_picker")).click()
        need(By.res("machine:$HOST_NODE")).click()
        assertTrue(device.wait(Until.gone(By.res("machine:$HOST_NODE")), TIMEOUT))
        need(By.res("session:host_picker"))
        need(By.text(HOST_NODE))
        need(By.res("session:state:Connected"), timeout = CONNECT_TIMEOUT)
        device.pressBack()
        assertTrue(device.wait(Until.gone(By.res("session:drawer_sheet")), TIMEOUT))
        device.pressBack()
        need(By.res("node:$machine"))
        need(By.text(string(R.string.via_jump, HOST_NODE)))
        shot("21_home_machine_node")
        deleteNode(HOST_NODE)
        assertTrue("the host's machines go with it", device.wait(Until.gone(By.res("node:$machine")), TIMEOUT))
    }

    @Test
    fun t9_changelogListsReleases() {
        openMenu(R.string.settings)
        val settings = need(By.res("settings"))
        val entry = By.text(string(R.string.changelog))
        repeat(6) { if (!device.hasObject(entry)) settings.scroll(Direction.DOWN, 1f) }
        need(entry).click()
        need(By.res("changelog"))
        need(By.textStartsWith("•  "))
        // The installed version is marked when it has notes of its own.
        val installed = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        if (ReleaseNotes.load(context, "en").any { it.version == installed }) {
            need(By.text(string(R.string.changelog_installed, installed!!)))
        }
        shot("22_changelog")
        need(By.text(string(android.R.string.ok))).click()
        assertTrue(device.wait(Until.gone(By.res("changelog")), TIMEOUT))
        need(By.res("back")).click()
        need(By.res("action:keys"))
    }

    /** Issue #31: Shift latches from the extra-keys row and reaches the pane with the next key. */
    @Test
    fun t10_shiftLatchesForTheNextKey() {
        val host = InstrumentationRegistry.getArguments().getString("host")
        assumeTrue("no host given; skipping the live connection", host != null)
        connectHost(host!!)
        need(By.res("extra_keys"))
        val connection = app.connections.value.values.single()
        val pane = { connection.frame.value?.panes?.firstOrNull { it.focused }?.id }
        val screen = { connection.frame.value?.runs?.joinToString("") { it.text }.orEmpty() }
        assertTrue("a focused pane", waitFor { pane() != null })
        // cat -v shows the bytes each key sends: ESC as ^[.
        connection.text(pane(), "clear; cat -v\n")
        Thread.sleep(SETTLE)

        need(By.res("key:Shift")).click()
        shot("23_shift_latched")
        need(By.res("key:←")).click()
        assertTrue("Shift+← reaches the pane as CSI 1;2D", waitFor { "^[[1;2D" in screen() })
        need(By.res("key:Shift")).click()
        need(By.res("key:Tab")).click()
        assertTrue("Shift+Tab reaches the pane as back-tab", waitFor { "^[[Z" in screen() })
        // The latch was used up: a plain ← follows.
        need(By.res("key:←")).click()
        assertTrue("an unlatched ← stays plain", waitFor { "^[[Z^[[D" in screen() })
        shot("24_shift_chords")

        connection.chord(pane(), 'c'.code, KeyEvent.META_CTRL_ON)
    }

    /** Adds [host] from the instrumentation arguments as a node and opens it. */
    private fun openHost(host: String) {
        val args = InstrumentationRegistry.getArguments()
        need(By.res("add_node")).click()
        type("field:name", HOST_NODE)
        type("field:address", host)
        type("field:user", args.getString("user") ?: "root")
        type("field:port", args.getString("port") ?: "22")
        assertTrue(waitEnabled(By.res("save")))
        need(By.res("save")).click()
        need(By.res("node:$HOST_NODE")).click()
    }

    /** Opens [host] as [openHost] does, and trusts its key when vouched for. */
    private fun connectHost(host: String) {
        val args = InstrumentationRegistry.getArguments()
        openHost(host)

        val settled = device.wait(
            Until.hasObject(By.res(Pattern.compile("session:state:Connected|session:state_card"))),
            CONNECT_TIMEOUT,
        )
        assertTrue("connection settles", settled)
        if (device.hasObject(By.res("session:state_card"))) {
            shot("11_state_card")
            // Only an unknown host key may be trusted here, and only the one the caller vouched for.
            val expected = args.getString("fingerprint")
            assumeTrue("host key prompt without an expected fingerprint", expected != null)
            assertTrue(device.hasObject(By.textContains(expected!!)))
            need(By.res("session:primary_action")).click()
            need(By.res("session:state:Connected"), timeout = CONNECT_TIMEOUT)
        }
    }

    /**
     * A host that takes the device's key and then asks a question of its own,
     * as one with a one-time code does: `-e answer <text>` answers it.
     */
    @Test
    fun t11_answersTheHostsQuestion() {
        val args = InstrumentationRegistry.getArguments()
        val host = args.getString("host")
        val answer = args.getString("answer")
        val fingerprint = args.getString("fingerprint")
        assumeTrue("no host that asks a question given; skipping", host != null && answer != null && fingerprint != null)
        openHost(host!!)
        // Its key is new here. Trusting it connects again, and this time the host gets to ask.
        need(By.res("session:state_card"), timeout = CONNECT_TIMEOUT)
        assertTrue(device.hasObject(By.textContains(fingerprint!!)))
        need(By.res("session:primary_action")).click()

        val field = need(By.res("auth_prompt:answer"), "the host's question", CONNECT_TIMEOUT)
        need(By.text(string(R.string.host_asks, "$host:${args.getString("port") ?: "22"}")))
        shot("25_host_question")
        field.text = answer
        need(By.text(string(R.string.answer))).click()
        need(By.res("session:state:Connected"), timeout = CONNECT_TIMEOUT)
        assertFalse("the question is gone once answered", device.hasObject(By.res("auth_prompt:answer")))
        shot("26_host_question_answered")
    }

    private fun deleteNode(name: String) {
        need(By.res("node_more:$name")).click()
        need(By.text(string(R.string.delete))).click()
        need(By.text(string(R.string.delete_node_title, name)))
        need(By.text(string(R.string.delete))).click()
    }

    private fun openMenu(item: Int) {
        need(By.res("action:more")).click()
        need(By.text(string(item))).click()
    }

    private fun type(tag: String, value: String) {
        need(By.res(tag)).text = value
    }

    private fun string(id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun need(selector: BySelector, what: String = selector.toString(), timeout: Long = TIMEOUT): UiObject2 {
        val found = device.wait(Until.findObject(selector), timeout)
        assertNotNull("not found: $what", found)
        return found!!
    }

    private fun <T> onMain(block: () -> T): T {
        var result: T? = null
        instrumentation.runOnMainSync { result = block() }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    private fun waitEnabled(selector: BySelector): Boolean = waitFor { device.findObject(selector)?.isEnabled == true }

    private fun waitFor(condition: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + TIMEOUT
        while (System.currentTimeMillis() < end) {
            if (condition()) return true
            Thread.sleep(100)
        }
        return condition()
    }

    private fun shot(name: String) {
        Thread.sleep(SETTLE)
        device.takeScreenshot(File(shots, "$name.png"))
    }

    private companion object {
        const val NODE = "e2e-node"
        const val RENAMED = "e2e-renamed"
        const val HOST_NODE = "e2e-host"
        const val TIMEOUT = 8_000L
        const val CONNECT_TIMEOUT = 30_000L
        const val SETTLE = 600L
    }
}
