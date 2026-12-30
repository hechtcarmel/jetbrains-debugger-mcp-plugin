package com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.breakpoint

import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.AbstractMcpTool
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.ToolAnnotationPresets
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.models.BreakpointInfo
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.util.ResultPage
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.util.ResultPage.Companion.pageProperties
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.util.StableObjectIds
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.util.ToolArguments
import com.intellij.openapi.project.Project
import com.intellij.xdebugger.breakpoints.XBreakpoint
import com.intellij.xdebugger.breakpoints.XLineBreakpoint
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Lists all breakpoints in the project.
 */
class ListBreakpointsTool : AbstractMcpTool() {

    override val name = "list_breakpoints"

    override val description = "Find breakpoint IDs, locations, policies, conditions and logpoints. Counts cover all matches before paging."

    override val annotations = ToolAnnotationPresets.readOnly("List Breakpoints")

    override val inputSchema: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            val (propName, propSchema) = projectPathProperty()
            put(propName, propSchema)
            put("compact", booleanProperty("Omit defaults. A sharedFile replaces identical file paths on this page."))
            pageProperties()
            put("file_path", stringProperty("Exact file returned by this tool."))
        }
        put("required", buildJsonArray { })
        put("additionalProperties", false)
    }

    override suspend fun doExecute(project: Project, arguments: JsonObject): CallToolResult {
        val compact = compactRequested(arguments)
        val page = ResultPage(arguments)
        val file = ToolArguments.optionalString(arguments, "file_path")
        val breakpointManager = getDebuggerManager(project).breakpointManager
        val matches = breakpointManager.allBreakpoints.filter {
            file == null || (it as? XLineBreakpoint<*>)?.fileUrl?.removePrefix("file://") == file
        }

        val result = BreakpointListResult(
            breakpoints = page.select(matches).map(::createBreakpointInfo),
            totalCount = matches.size,
            enabledCount = matches.count { it.isEnabled }
        )
        return createJsonResult(if (compact) result.compact() else result, compact)
    }

    private fun createBreakpointInfo(breakpoint: XBreakpoint<*>): BreakpointInfo {
        val isLineBreakpoint = breakpoint is XLineBreakpoint<*>
        val lineBreakpoint = breakpoint as? XLineBreakpoint<*>

        return BreakpointInfo(
            id = StableObjectIds.idFor(breakpoint),
            type = when {
                isLineBreakpoint -> "line"
                breakpoint.type.id.contains("exception", ignoreCase = true) -> "exception"
                else -> breakpoint.type.id
            },
            file = lineBreakpoint?.fileUrl?.removePrefix("file://"),
            line = lineBreakpoint?.let { it.line + 1 }, // Convert to 1-based
            enabled = breakpoint.isEnabled,
            condition = breakpoint.conditionExpression?.expression,
            logMessage = breakpoint.logExpressionObject?.expression,
            suspendPolicy = breakpoint.suspendPolicy?.name?.lowercase(),
            hitCount = 0, // Not directly available
            temporary = lineBreakpoint?.isTemporary ?: false,
            exceptionClass = if (!isLineBreakpoint) breakpoint.type.id else null,
            caught = null,
            uncaught = null
        )
    }
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BreakpointListResult(
    val breakpoints: List<BreakpointInfo>,
    val totalCount: Int,
    val enabledCount: Int,
    // Keep the new key absent in legacy replies, even with encodeDefaults enabled.
    @EncodeDefault(EncodeDefault.Mode.NEVER) val sharedFile: String? = null
) {
    internal fun compact(): BreakpointListResult {
        if (breakpoints.size < 2) return this
        val file = breakpoints.first().file ?: return this
        if (breakpoints.any { it.file != file }) return this
        return copy(breakpoints = breakpoints.map { it.copy(file = null) }, sharedFile = file)
    }
}
