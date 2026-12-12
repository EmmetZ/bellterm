package app.bellterm.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HostIconTest {
    @Test
    fun legacyNodesUseInitialsAndOverridesSurviveDetectionAndReload() {
        val node = Node.fromJson(JSONObject("""{"id":"1","name":"dev","address":"host","user":"dev"}"""))
        assertNull(node.displayIcon)
        val manual = node.copy(icon = HostIcon.Arch, detectedIcon = HostIcon.Debian)
        val restored = Node.fromJson(manual.toJson())
        assertEquals(HostIcon.Arch, restored.displayIcon)
        assertEquals(HostIcon.Debian, restored.copy(icon = null).displayIcon)
        assertNull(Node.fromJson(node.toJson().put("icon", "missing")).displayIcon)
    }

    @Test
    fun osReleaseIdsSelectBundledIcons() {
        assertEquals(HostIcon.entries.size, HostIcon.entries.distinctBy { it.id }.size)
        HostIcon.entries.forEach { assertEquals(it, HostIcon.detected(it.id)) }
        assertEquals(HostIcon.Arch, HostIcon.detected("archlinux"))
        assertEquals(HostIcon.Tumbleweed, HostIcon.detected("opensuse-tumbleweed"))
        assertEquals(HostIcon.Linux, HostIcon.detected("unknown-distro"))
    }
}
