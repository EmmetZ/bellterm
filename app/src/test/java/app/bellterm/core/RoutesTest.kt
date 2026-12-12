package app.bellterm.core

import app.bellterm.data.AuthMethod
import app.bellterm.data.HostIcon
import app.bellterm.data.Keychain
import app.bellterm.data.Node
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutesTest {
    private val jump = Node(id = "jump", name = "", address = "j", user = "u", auth = AuthMethod.Password)
    private val keyed = Node(id = "keyed", name = "", address = "k", user = "u", jumpId = "jump")
    private val target = Node(id = "target", name = "", address = "t", user = "u", auth = AuthMethod.Password, jumpId = "keyed")
    private val route = listOf(jump, keyed, target)

    @Test
    fun keepsTheConnectionForAppearanceAndMetadataChanges() {
        val renamed = target.copy(name = "new", group = "other", color = 3, icon = HostIcon.Debian, lastUsed = 123)
        val explicitDevice = keyed.copy(identityId = Keychain.DEVICE, detectedIcon = HostIcon.Ubuntu)
        assertTrue(Routes.sameConnection(route, listOf(jump, explicitDevice, renamed)))
        assertFalse(Routes.affectedByEdit(route, renamed, passwordChanged = false))
    }

    @Test
    fun changingTheTargetRequiresANewConnection() {
        for (edited in listOf(
            target.copy(address = "new"), target.copy(user = "other"), target.copy(port = 2222),
            target.copy(session = "other"), target.copy(keepAlive = 0), target.copy(auth = AuthMethod.Key),
            target.copy(jumpId = jump.id), target.copy(machine = "build"),
        )) {
            assertFalse(Routes.sameConnection(route, listOf(jump, keyed, edited)))
            assertTrue(Routes.affectedByEdit(route, edited, passwordChanged = false))
        }
        assertTrue(Routes.affectedByEdit(route, target, passwordChanged = true))
    }

    @Test
    fun checksEverySshHopButUsesOnlyTheTargetsSessionAndKeepalive() {
        val changed = jump.copy(address = "new")
        assertFalse(Routes.sameConnection(route, listOf(changed, keyed, target)))
        assertFalse(Routes.sameConnection(route, listOf(jump, keyed.copy(identityId = "other"), target)))
        assertFalse(Routes.sameConnection(route, route.drop(1)))
        assertFalse(Routes.sameConnection(route, emptyList()))
        assertTrue(Routes.affectedByEdit(route, changed, passwordChanged = false))
        assertTrue(Routes.affectedByEdit(route, jump, passwordChanged = true))
        assertFalse(Routes.affectedByEdit(route, jump.copy(session = "other", keepAlive = 45), false))
        assertFalse(Routes.affectedByEdit(route, jump.copy(id = "unrelated"), true))
    }

    @Test
    fun savedMachinesFollowTheirHostsConnectionSettings() {
        val machine = Node(name = "build", address = "build", user = "u", machine = "build", jumpId = target.id)
        val relay = route + machine
        assertTrue(Routes.affectedByEdit(relay, target.copy(port = 2222), false))
        assertTrue(Routes.affectedByEdit(relay, jump.copy(user = "other"), false))
        assertFalse(Routes.affectedByEdit(relay, machine.copy(color = 4), false))
        assertFalse(Routes.sameConnection(relay, route + machine.copy(machine = "new")))
    }

    @Test
    fun asksForEveryPasswordHopWhenNoneIsSaved() {
        assertEquals(listOf(jump, target), Routes.unsavedPasswordHops(route) { false })
    }

    @Test
    fun skipsHopsWithSavedPasswords() {
        assertEquals(listOf(target), Routes.unsavedPasswordHops(route) { it.id == "jump" })
        assertEquals(emptyList<Node>(), Routes.unsavedPasswordHops(route) { true })
    }

    @Test
    fun keyHopsAreNeverAskedFor() {
        assertEquals(emptyList<Node>(), Routes.unsavedPasswordHops(listOf(keyed)) { false })
    }

    @Test
    fun aSavedMachineIsNoHopOfOurs() {
        val machine = Node(id = "machine", name = "b", address = "b", user = "u", auth = AuthMethod.Password, jumpId = "target", machine = "b")
        val relayed = route + machine
        assertEquals(route, Routes.sshHops(relayed))
        assertEquals(route, Routes.sshHops(route))
        assertEquals(listOf(jump, target), Routes.unsavedPasswordHops(relayed) { false })
    }

    @Test
    fun aSavedMachineSurvivesStorage() {
        val machine = Node(id = "machine", name = "b", address = "b", user = "u", jumpId = "target", machine = "ssh://me@b:2222", session = "agents")
        assertEquals(machine, Node.fromJson(machine.toJson()))
        assertEquals("ssh://me@b:2222", machine.destination)
        assertEquals(null, Node.fromJson(target.toJson()).machine)
    }
}
