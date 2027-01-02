package com.github.hechtcarmel.jetbrainsdebuggermcpplugin.settings

import com.intellij.openapi.components.RoamingType
import com.intellij.openapi.components.State
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class McpSettingsStateTest {

    @Test
    fun `compact results require opt-in and survive settings reload`() {
        val settings = McpSettings()
        assertEquals(false, settings.compactResults)
        settings.compactResults = true
        val xml = com.intellij.util.xmlb.XmlSerializer.serialize(settings.state)
        val restored = McpSettings()
        restored.loadState(com.intellij.util.xmlb.XmlSerializer.deserialize(xml, McpSettings.State::class.java))
        assertEquals(true, restored.compactResults)
    }

    @Test
    fun `disabled tools survive state serialization and default to enabled`() {
        val settings = McpSettings()
        assertEquals(emptySet<String>(), settings.disabledTools)
        settings.disabledTools = setOf("jump_to_line", "future_tool")
        val xml = com.intellij.util.xmlb.XmlSerializer.serialize(settings.state)
        val restored = McpSettings()
        restored.loadState(com.intellij.util.xmlb.XmlSerializer.deserialize(xml, McpSettings.State::class.java))
        assertEquals(settings.disabledTools, restored.disabledTools)
        restored.disabledTools = restored.disabledTools - "jump_to_line"
        assertEquals(setOf("future_tool"), restored.disabledTools)
    }

    @Test
    fun `issue 113 saved modern settings do not require v2 migration`() {
        val saved = org.jdom.Element("component").apply {
            addContent(org.jdom.Element("option").setAttribute("name", "compactResults").setAttribute("value", "true"))
            addContent(org.jdom.Element("option").setAttribute("name", "serverHost").setAttribute("value", "127.0.0.1"))
            addContent(org.jdom.Element("option").setAttribute("name", "serverPort").setAttribute("value", "29190"))
        }
        val restored = McpSettings()
        restored.loadState(com.intellij.util.xmlb.XmlSerializer.deserialize(saved, McpSettings.State::class.java))

        assertFalse("Modern saved settings are not evidence of a v1 upgrade", restored.consumeV2MigrationNotification())
        assertEquals(29190, restored.serverPort)
        assertEquals("127.0.0.1", restored.serverHost)
        assertTrue(restored.compactResults)
    }

    @Test
    fun `fresh startup records the migration check even without a notification`() {
        val settings = McpSettings()
        assertFalse(settings.consumeV2MigrationNotification())
        assertEquals(2, settings.state.migratedToVersion)

        settings.serverPort = 29190
        settings.serverHost = "127.0.0.1"
        settings.maxHistorySize = 2000
        settings.compactResults = true
        val restored = reload(settings)

        assertFalse(restored.consumeV2MigrationNotification())
        assertEquals(2, restored.state.migratedToVersion)
        assertEquals(2000, restored.maxHistorySize)
    }

    @Test
    fun `modern settings with a custom endpoint or history do not imply a v1 upgrade`() {
        val states = listOf(
            McpSettings.State(serverPort = 30001, maxHistorySize = 2000),
            McpSettings.State(serverHost = "0.0.0.0", maxHistorySize = 2000),
            McpSettings.State(compactResults = true, maxHistorySize = 2000),
            McpSettings.State(disabledTools = mutableListOf("list_threads"), maxHistorySize = 2000)
        )
        for (state in states) {
            val settings = McpSettings().apply { loadState(state) }
            val restored = reload(settings)
            assertFalse(restored.consumeV2MigrationNotification())
            assertEquals(state.copy(migratedToVersion = 2), restored.state)
        }
    }

    @Test
    fun `legacy history only settings still get one migration notice`() {
        val settings = McpSettings().apply { loadState(McpSettings.State(maxHistorySize = 2000)) }
        assertTrue(settings.consumeV2MigrationNotification())
        assertEquals(2000, settings.maxHistorySize)
        assertFalse(settings.consumeV2MigrationNotification())
        assertFalse(reload(settings).consumeV2MigrationNotification())
    }

    @Test
    fun `a previously migrated state is never reset or warned again`() {
        val settings = McpSettings().apply {
            loadState(McpSettings.State(maxHistorySize = 2000, migratedToVersion = 3))
        }
        assertFalse(settings.consumeV2MigrationNotification())
        assertEquals(3, settings.state.migratedToVersion)
    }

    private fun reload(settings: McpSettings): McpSettings {
        val xml = com.intellij.util.xmlb.XmlSerializer.serialize(settings.state)
        return McpSettings().apply {
            loadState(com.intellij.util.xmlb.XmlSerializer.deserialize(xml, McpSettings.State::class.java))
        }
    }

    /**
     * Host and port are machine-specific. If the storage roamed via Settings Sync, one
     * machine's port choice (made to dodge a local conflict) would propagate to every other
     * machine and recreate the conflict there.
     */
    @Test
    fun `settings storage is excluded from roaming`() {
        val state = McpSettings::class.java.getAnnotation(State::class.java)
        assertNotNull("McpSettings must carry @State", state)

        val storages = state!!.storages
        assertEquals(1, storages.size)
        assertEquals(RoamingType.DISABLED, storages[0].roamingType)
    }
}
