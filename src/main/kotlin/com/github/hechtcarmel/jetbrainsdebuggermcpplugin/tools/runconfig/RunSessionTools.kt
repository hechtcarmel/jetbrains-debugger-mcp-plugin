package com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.runconfig

import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.AbstractMcpTool
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.ToolAnnotationPresets
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.ToolExecutionError
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.util.ToolArguments
import com.intellij.openapi.project.Project
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*

class ListRunSessionsTool : AbstractMcpTool() {
    override val name = "list_run_sessions"
    override val description = "List up to 128 observed ordinary Run sessions with lifecycle states. Old finished records and IDE console history can expire. Debug tools reject run: IDs."
    override val annotations = ToolAnnotationPresets.readOnly("List Run Sessions")
    override val inputSchema = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") { val (key, schema) = projectPathProperty(); put(key, schema) }
    }
    override suspend fun doExecute(project: Project, arguments: JsonObject): CallToolResult =
        createJsonResult(onEdt { RunSessionService.getInstance(project).list() })
}

class GetRunConsoleOutputTool : AbstractMcpTool() {
    override val name = "get_run_console_output"
    override val description = "Read lifecycle, diagnostics and retained console (or consoleError) for an exact Run ID. Pages shift as IDE history changes. Lost text cannot be recovered."
    override val annotations = ToolAnnotationPresets.readOnly("Get Run Console Output")
    override val inputSchema = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            val (key, schema) = projectPathProperty(); put(key, schema)
            put("session_id", stringProperty("Required exact run: session ID; Debug IDs are rejected."))
            put("lines", integerProperty("Maximum retained lines returned.", 100, 1, 1000))
            put("offset", integerProperty("Newest retained lines to skip for backward pagination.", 0, 0))
            put("max_chars", integerProperty("Maximum UTF-16 characters; retain the page end when truncated.", 20000, 1, 100000))
        }
        putJsonArray("required") { add(JsonPrimitive("session_id")) }
    }
    override suspend fun doExecute(project: Project, arguments: JsonObject): CallToolResult {
        val id = ToolArguments.requireString(arguments, "session_id")
        val lines = ToolArguments.optionalInt(arguments, "lines", 100, 1, 1000)
        val offset = ToolArguments.optionalInt(arguments, "offset", 0, 0)
        val maxChars = ToolArguments.optionalInt(arguments, "max_chars", 20000, 1, 100000)
        return createJsonResult(onEdt { RunSessionService.getInstance(project).read(id, lines, offset, maxChars) })
    }
}

class StopRunSessionTool : AbstractMcpTool() {
    override val name = "stop_run_session"
    override val description = "Request termination of an exact run: ID only. Check list_run_sessions to confirm exit. No live handler returns not_running."
    override val annotations = ToolAnnotationPresets.mutable("Stop Run Session")
    override val inputSchema = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            val (key, schema) = projectPathProperty(); put(key, schema)
            put("session_id", stringProperty("Required exact run: session ID."))
        }
        putJsonArray("required") { add(JsonPrimitive("session_id")) }
    }
    override suspend fun doExecute(project: Project, arguments: JsonObject): CallToolResult {
        val id = ToolArguments.requireString(arguments, "session_id")
        return try {
            createJsonResult(RunSessionService.getInstance(project).stop(id))
        } catch (e: CancellationException) {
            throw e
        } catch (e: ToolExecutionError) {
            throw e
        } catch (e: Exception) {
            createErrorResult("Failed to stop Run session: ${e.message}")
        }
    }
}
