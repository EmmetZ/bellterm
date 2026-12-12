package app.bellterm.service

import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.platform.app.InstrumentationRegistry
import app.bellterm.R
import app.bellterm.core.Connection.State
import org.junit.Assert.assertEquals
import org.junit.Test

class ConnectionTextTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun localized(tag: String) = context.createConfigurationContext(
        Configuration().apply { setLocales(LocaleList.forLanguageTags(tag)) },
    )
    private val zh = localized("zh-CN")
    private val connected = State.Connected("test")
    private val failed = State.Failed("missing jump host")

    @Test
    fun singleNodeOnlySaysConnectedAfterTheSessionOpens() {
        fun text(state: State) = zh.connectionText("dev", listOf(state))
        assertEquals(ConnectionText("dev", "正在连接…"), text(State.Connecting))
        assertEquals(ConnectionText("dev", "无法连接"), text(failed))
        assertEquals("已连接到 dev", text(connected).title)
        assertEquals(ConnectionText("dev", "已断开"), text(State.Disconnected()))
    }

    @Test
    fun countsExcludePendingAndFailedNodes() {
        val mixed = listOf(connected, failed, State.Connecting)
        assertEquals("共 3 个节点，已连接 1 个", zh.connectionText(null, mixed).title)
        assertEquals("Attached to 1 of 3 nodes", localized("en").connectionText(null, mixed).title)
        assertEquals(ConnectionText("共 2 个节点，已连接 0 个", null), zh.connectionText(null, listOf(failed, failed)))
        assertEquals("已连接 2 个节点", zh.connectionText(null, listOf(connected, connected)).title)
        assertEquals("已连接 · 工作区 2 · 智能体 3", zh.getString(R.string.attached_summary, 2, 3))
    }
}
