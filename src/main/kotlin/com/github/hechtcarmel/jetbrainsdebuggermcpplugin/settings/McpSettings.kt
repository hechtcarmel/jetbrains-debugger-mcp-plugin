package com.github.hechtcarmel.jetbrainsdebuggermcpplugin.settings

import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.McpConstants
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.evaluation.CustomEvaluateExpressionBlockRule
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.evaluation.EvaluateExpressionSafetyMode
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.RoamingType
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.service
import com.intellij.util.xmlb.XmlSerializerUtil

@Service(Service.Level.APP)
@State(
    name = "com.github.hechtcarmel.jetbrainsdebuggermcpplugin.settings.McpSettings",
    // Host and port are machine-specific; syncing them between machines via Settings Sync
    // would replicate one machine's port conflicts onto every other machine.
    storages = [Storage("JetBrainsDebuggerMcpPlugin.xml", roamingType = RoamingType.DISABLED)]
)
class McpSettings : PersistentStateComponent<McpSettings.State> {

    /**
     * Persistent state for MCP settings.
     * Note: serverPort defaults to -1 (unset), which means "use IDE-specific default".
     * This allows different IDEs to have different default ports.
     */
    data class State(
        var maxHistorySize: Int = 1000,
        var serverPort: Int = -1, // -1 means use IDE-specific default
        var serverHost: String = "", // empty means use DEFAULT_SERVER_HOST
        var evaluateExpressionSafetyModeId: String = EvaluateExpressionSafetyMode.DEFAULT.id,
        var customEvaluateExpressionBlockRules: MutableList<CustomEvaluateExpressionBlockRule> = mutableListOf(),
        @Volatile var compactResults: Boolean = false,
        var disabledTools: MutableList<String> = mutableListOf(),
        var migratedToVersion: Int = 0 // Track migration status (2 = v2.0.0 migration done)
    )

    private var myState = State()

    override fun getState(): State = myState

    override fun loadState(state: State) {
        XmlSerializerUtil.copyBean(state, myState)
    }

    var compactResults: Boolean
        get() = myState.compactResults
        set(value) { myState.compactResults = value }

    var disabledTools: Set<String>
        get() = myState.disabledTools.toSet()
        set(value) { myState.disabledTools = value.sorted().toMutableList() }

    var maxHistorySize: Int
        get() = myState.maxHistorySize
        set(value) { myState.maxHistorySize = value }

    var serverPort: Int
        get() = if (myState.serverPort == -1) McpConstants.getDefaultServerPort() else myState.serverPort
        set(value) { myState.serverPort = value }

    var serverHost: String
        get() = myState.serverHost.ifEmpty { McpConstants.DEFAULT_SERVER_HOST }
        set(value) { myState.serverHost = value }

    var evaluateExpressionSafetyMode: EvaluateExpressionSafetyMode
        get() = EvaluateExpressionSafetyMode.fromId(myState.evaluateExpressionSafetyModeId)
        set(value) { myState.evaluateExpressionSafetyModeId = value.id }

    var customEvaluateExpressionBlockRules: MutableList<CustomEvaluateExpressionBlockRule>
        get() = myState.customEvaluateExpressionBlockRules
            .map { it.copyForPersistence() }
            .toMutableList()
        set(value) {
            myState.customEvaluateExpressionBlockRules = value
                .map { it.copyForPersistence() }
                .toMutableList()
        }

    /**
     * Claims the one-time v2 migration notice, if the saved state looks like a v1.x
     * installation. v1 stored only maxHistorySize; an explicit port, host, or any
     * other modern preference is evidence that the settings were saved by v2+.
     *
     * A default state is indistinguishable from a fresh installation, so do not
     * warn in that case. Record the check even when no notice is needed: a later
     * settings edit must not be mistaken for a legacy upgrade. The application
     * service can be checked by several project startup activities concurrently.
     */
    @Synchronized
    fun consumeV2MigrationNotification(): Boolean {
        if (myState.migratedToVersion >= 2) return false

        val defaults = State()
        val looksLikeV1Settings = myState.maxHistorySize != defaults.maxHistorySize &&
            myState == defaults.copy(maxHistorySize = myState.maxHistorySize)

        myState.migratedToVersion = 2
        return looksLikeV1Settings
    }

    companion object {
        @JvmStatic
        fun getInstance(): McpSettings = service()
    }
}
