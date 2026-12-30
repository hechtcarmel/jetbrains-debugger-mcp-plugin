package com.github.hechtcarmel.jetbrainsdebuggermcpplugin.contract

import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.AbstractMcpTool
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.ToolRegistry
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.breakpoint.BreakpointListResult
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.models.*
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.session.*
import com.intellij.openapi.project.Project
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.McpJson
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.UUID

/** Deterministic examples, serialized by the same code as real replies. See docs/token-audit.md. */
class TokenAuditTest {
    private object Encoder : AbstractMcpTool() {
        override val name = "fixture"
        override val description = "fixture"
        override val inputSchema = buildJsonObject {}
        override suspend fun doExecute(project: Project, arguments: JsonObject): CallToolResult = error("fixture")
        inline fun <reified T> result(data: T, compact: Boolean) = createJsonResult(data, compact)
    }

    private val measured = mutableSetOf<String>()

    private fun id(i: Int) = UUID.nameUUIDFromBytes("fixture-$i".toByteArray()).toString()

    private inline fun <reified T> sample(name: String, full: T, brief: T = full, compact: Boolean = false) {
        check(measured.add(name))
        for ((mode, result) in listOf("full" to Encoder.result(full, false), "brief" to Encoder.result(brief, compact))) {
            val text = (result.content.single() as TextContent).text
            assertEquals(result.structuredContent, Json.parseToJsonElement(text))
            val file = File("build/token-audit/$mode/$name.json")
            file.parentFile.mkdirs()
            file.writeText(McpJson.encodeToString(CallToolResult.serializer(), result))
        }
    }

    @Test
    fun representativeResults() {
        val sid = id(0)
        val file = "/work/orders/src/main/java/com/example/orders/CheckoutService.java"
        val bp = List(30) { BreakpointInfo(id(it + 1), "line", file, 42 + it, suspendPolicy = "all") }
        val inventory = BreakpointListResult(bp, 30, 30)
        sample("list_breakpoints", inventory, inventory.compact(), true)
        sample("set_breakpoint", SetBreakpointResult(id(1), "set", true, "Breakpoint set at CheckoutService.java:42", file, 42))
        sample("remove_breakpoint", RemoveBreakpointResult(id(1), "removed", "Breakpoint removed successfully"))

        val threads = List(40) { ThreadInfo((18276600 + it).toString(), "worker-$it", if (it == 0) "paused" else "suspended", it == 0) }
        val frames = List(50) {
            StackFrameInfo(it, file, 42 + it, "com.example.orders.CheckoutService", "process$it", it == 0,
                presentation = "CheckoutService.process$it(CheckoutService.java:${42 + it})")
        }
        val locals = List(30) { VariableInfo("count$it", (17 * it).toString(), "int") }
        val source = SourceContext(file, 37, 47, 42, (37..47).map {
            SourceLine(it, "        total += order.price($it);", it == 42)
        }, listOf(42))
        val location = SourceLocation(file, 42, frames.first().className, "process0")
        val hit = BreakpointHitInfo(id(1), "line", file, 42)
        val status = DebugSessionStatus(sid, "Orders", "paused", "breakpoint", location, hit,
            frames.take(10), 10, locals, source, threads.first(), threads.size)
        val wait = WaitForPauseResult("paused", "Session paused: breakpoint", sid, "Orders", "paused",
            "breakpoint", location, hit, frames.take(10), 10, locals, source, threads.first(), threads.size)
        sample("get_debug_session_status", status, status.copy(stackSummary = emptyList(), totalStackDepth = 0,
            variables = emptyList(), sourceContext = null), true)
        sample("wait_for_pause", wait, wait.copy(stackSummary = emptyList(), totalStackDepth = 0,
            variables = emptyList(), sourceContext = null), true)
        sample("get_stack_trace", StackTraceResult(sid, "worker-0", frames, 50),
            StackTraceResult(sid, "worker-0", frames.map { it.copy(presentation = null) }, 50), true)
        sample("list_threads", ThreadListResult(sid, threads, threads.first().id), compact = true)
        sample("get_variables", VariablesResult(sid, 0, locals), compact = true)
        sample("get_source_context", source)
        sample("select_stack_frame", SelectFrameResult(sid, 1, frames[1], "Selected frame 1"))
        sample("set_variable", SetVariableResult(sid, "count0", "0", "4", "int", "Variable 'count0' set to 4"))
        sample("evaluate_expression", EvaluateResponse(sid, 0, EvaluationResult("count0 + 1", "1", "int")))
        val session = DebugSessionInfo(sid, "Orders", "running", true, "Orders")
        sample("start_debug_session", StartDebugSessionResult("started", "Debug session started for: Orders", session))
        sample("list_debug_sessions", DebugSessionListResult(listOf(session), sid, 1))
        sample("stop_debug_session", StopSessionResult(sid, "stopped", "Debug session 'Orders' stopped"))
        sample("list_android_processes", AndroidProcessListResult(List(20) {
            AndroidProcessInfo("emulator-5554", 1200 + it, "com.example.app$it", false)
        }))
        sample("attach_android_debugger", StartDebugSessionResult("started",
            "Debugger attached to Android process com.example.app0 on emulator-5554", session))
        for ((action, message) in mapOf(
            "step_over" to "Stepped over", "step_into" to "Stepped into", "step_out" to "Stepping out of current method",
            "resume" to "Execution resumed", "pause" to "Execution paused", "run_to_line" to "Running to $file:42",
            "jump_to_line" to "Execution point moved to /work/orders/checkout.py:42. The skipped lines did not run."
        )) {
            val name = if (action in listOf("pause", "resume")) "${action}_execution" else action
            val state = if (action in listOf("pause", "jump_to_line")) "paused" else "running"
            sample(name, ExecutionControlResult(sid, action, "success", message, state))
        }
        val configs = List(20) { RunConfigurationInfo("Orders$it", "Application", "Application", description = "Application: Orders$it") }
        sample("list_run_configurations", RunConfigurationListResult(configs, "Orders0"),
            RunConfigurationListResult(configs.map { it.copy(description = null) }, "Orders0"), true)
        val run = RunSessionInfo("run:$sid", "Orders", "running", consoleAvailable = true)
        val console = ConsoleOutputResult(sid, (1..100).joinToString("\n") { "INFO Processed order $it" },
            100, 1, 100, false, false, false, false)
        sample("get_console_output", console)
        sample("get_run_console_output", RunConsoleOutputResult(run, console.copy(sessionId = run.id)))
        sample("execute_run_configuration", RunConfigurationResult("Orders", "run", "starting", "Starting Orders", run.id))
        sample("list_run_sessions", RunSessionListResult(listOf(run), false, 128))
        sample("stop_run_session", StopSessionResult(run.id, "stopping", "Stop requested for Orders"))
        val tools = ToolRegistry().apply { registerBuiltInTools() }.getAllTools()
        assertEquals(tools.map { it.name }.toSet(), measured)
    }
}
