package com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.session

import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.AbstractMcpTool
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.ToolAnnotationPresets
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.putSessionStatusProperties
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.util.SessionStatusCollector
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.util.ToolArguments
import com.intellij.openapi.project.Project
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Gets comprehensive status of a debug session.
 *
 * This is the primary tool for understanding debug state in a single call.
 * Returns variables, stack summary, source context, and more.
 */
class GetDebugSessionStatusTool : AbstractMcpTool() {

    override val name = "get_debug_session_status"

    override val description = "Inspect session state and pause location. Full mode adds locals, stack and source."

    override val annotations = ToolAnnotationPresets.readOnly("Get Debug Status")

    override val outputSchema: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("sessionId") { put("type", "string") }
            putJsonObject("name") { put("type", "string") }
            putJsonObject("state") { put("type", "string"); put("description", "Current state: 'running', 'paused', or 'stopped'") }
            putSessionStatusProperties()
        }
        put("required", buildJsonArray { add(JsonPrimitive("sessionId")); add(JsonPrimitive("name")); add(JsonPrimitive("state")) })
    }

    override val inputSchema: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            val (propName, propSchema) = projectPathProperty()
            put(propName, propSchema)
            put("compact", booleanProperty("Skip locals, source and stack unless requested."))
            val (sessionName, sessionSchema) = sessionIdProperty()
            put(sessionName, sessionSchema)
            put("include_variables", booleanProperty("Frame locals. Default on in full mode."))
            put("include_source_context", booleanProperty("Nearby source. Default on in full mode."))
            put("source_context_lines", integerProperty("Lines of context above/below current line", default = 5, minimum = 0, maximum = 50))
            put("max_stack_frames", integerProperty("Stack limit. Full mode defaults to 10.", minimum = 1, maximum = 200))
        }
        put("required", buildJsonArray { })
        put("additionalProperties", false)
    }

    override suspend fun doExecute(project: Project, arguments: JsonObject): CallToolResult {
        val compact = compactRequested(arguments)
        val sessionId = ToolArguments.optionalString(arguments, "session_id")
        val includeVariables = ToolArguments.optionalBoolean(arguments, "include_variables", default = !compact)
        val includeSourceContext = ToolArguments.optionalBoolean(arguments, "include_source_context", default = !compact)
        val sourceContextLines = ToolArguments.optionalInt(arguments, "source_context_lines", default = 5, min = 0, max = 50)
        val maxStackFrames = ToolArguments.optionalInt(arguments, "max_stack_frames", default = if (compact) 0 else 10, min = 1, max = 200)

        val session = requireSession(project, sessionId)

        val status = SessionStatusCollector.collectStatus(
            project = project,
            session = session,
            includeVariables = includeVariables,
            includeSourceContext = includeSourceContext,
            sourceContextLines = sourceContextLines,
            maxStackFrames = maxStackFrames
        )

        return createJsonResult(status, compact)
    }
}
