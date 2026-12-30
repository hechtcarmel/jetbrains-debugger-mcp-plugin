package com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.session

import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.AbstractMcpTool
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.ToolAnnotationPresets
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.ToolExecutionError
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.models.DebugSessionInfo
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.util.ToolArguments
import com.intellij.openapi.project.Project
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

class AttachAndroidDebuggerTool internal constructor(
    private val backend: AndroidAttachBackend? = null
) : AbstractMcpTool() {
    override val name = "attach_android_debugger"
    override val description = "Attach to a running app from list_android_processes via the Android plugin. Supply PID or exact name (both must match if given). Ambiguity fails. May reuse a session. New attachments omit run configuration LLDB commands and symbols."
    override val annotations = ToolAnnotationPresets.mutable("Attach Android Debugger")
    override val inputSchema = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            val (key, schema) = projectPathProperty()
            put(key, schema)
            put("process_id", integerProperty("Running Android PID.", minimum = 1))
            put("process_name", stringProperty("Exact name including :subprocess."))
            put("device_serial", stringProperty("Device serial to disambiguate matches."))
            put("debugger_id", stringProperty("Android debugger ID; defaults to Java for Java/Kotlin. Other IDs depend on installed Android debuggers.", default = "Java"))
        }
        putJsonArray("required") { }
        put("additionalProperties", false)
    }

    override suspend fun doExecute(project: Project, arguments: JsonObject): CallToolResult {
        if (ToolArguments.optionalString(arguments, "configuration_name") != null) {
            throw ToolExecutionError("attach_android_debugger does not accept configuration_name. Use start_debug_session to launch a configuration.")
        }
        val selector = AndroidProcessSelector.from(arguments)
        val debuggerId = ToolArguments.optionalString(arguments, "debugger_id") ?: "Java"
        return try {
            val (target, session) = withContext(Dispatchers.IO) {
                withAndroidBackend(backend) { active ->
                    val candidates = active.processes(project)
                    val info = selector.select(candidates.map { it.info })
                    val target = candidates.single { it.info == info }
                    target to active.attach(project, target, debuggerId)
                }
            }
            createJsonResult(StartDebugSessionResult(
                status = "started",
                message = "Debugger attached to Android process ${target.info.processName ?: target.info.processId} " +
                    "(PID ${target.info.processId}) on ${target.info.deviceSerial}",
                session = DebugSessionInfo(
                    id = getSessionId(session),
                    name = session.sessionName,
                    state = if (session.isPaused) "paused" else "running",
                    isCurrent = session == getCurrentSession(project),
                    runConfigurationName = null,
                    processId = target.info.processId.toLong()
                )
            ))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            createErrorResult("Failed to attach debugger to Android process: ${e.message}")
        }
    }
}
