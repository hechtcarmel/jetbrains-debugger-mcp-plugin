package com.github.hechtcarmel.jetbrainsdebuggermcpplugin.server.transport

import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.McpConstants
import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.xdebugger.XDebuggerManager
import com.intellij.xdebugger.breakpoints.XLineBreakpoint
import kotlinx.serialization.json.*
import java.io.File
import java.nio.file.Files
import java.nio.file.Path

/** Export actual Streamable HTTP responses alongside the deterministic result fixtures. */
class TokenAuditHttpTest : McpHttpTestCase() {
    private val endpoint = McpConstants.STREAMABLE_HTTP_ENDPOINT_PATH
    private val output = File("build/token-audit")

    fun testAdvertisedTools() {
        val response = post(endpoint, rpc("tools/list"), sessionHeaders(initializeStreamable()))
        assertEquals(200, response.statusCode())
        assertEquals(registry.getToolCount(), response.jsonBody()["result"]!!.jsonObject["tools"]!!.jsonArray.size)
        output.mkdirs()
        output.resolve("manifest.json").writeText(response.body())
    }

    fun testThirtyBreakpoints() {
        val headers = sessionHeaders(initializeStreamable())
        val file = Path.of(requireNotNull(project.basePath), "src", "Batch.java")
        Files.createDirectories(file.parent)
        Files.writeString(file, buildString {
            appendLine("class Batch { static void run(int total) {")
            repeat(30) { appendLine("    total += $it;") }
            appendLine("}}")
        })
        val source = requireNotNull(LocalFileSystem.getInstance().refreshAndFindFileByPath(file.toString()))
        try {
            val ids = (2..31).map { line ->
                val args = buildJsonObject { put("file_path", source.path); put("line", line) }
                val response = pumpingEdt { post(endpoint, toolCall("set_breakpoint", args.toString()), headers) }
                val result = response.jsonBody()["result"]!!.jsonObject
                assertEquals(result.toString(), "false", result["isError"].toString())
                result["structuredContent"]!!.jsonObject["breakpointId"]
            }.toSet()
            assertEquals(30, ids.size)
            output.mkdirs()
            for (compact in listOf(false, true)) {
                val args = buildJsonObject { put("file_path", source.path); put("compact", compact) }
                val response = pumpingEdt { post(endpoint, toolCall("list_breakpoints", args.toString()), headers) }
                val result = response.jsonBody()["result"]!!.jsonObject
                val items = result["structuredContent"]!!.jsonObject["breakpoints"]!!.jsonArray
                assertEquals(30, items.size)
                val shared = result["structuredContent"]!!.jsonObject["sharedFile"]
                assertEquals(if (compact) JsonPrimitive(source.path) else null, shared)
                assertTrue(items.all { (it.jsonObject["file"] ?: shared) == JsonPrimitive(source.path) })
                assertEquals(ids, items.map { it.jsonObject["id"] }.toSet())
                assertTrue(items.all { ("hitCount" in it.jsonObject) == !compact })
                output.resolve("http-$compact.json").writeText(response.body())
            }
        } finally {
            val manager = XDebuggerManager.getInstance(project).breakpointManager
            WriteAction.runAndWait<RuntimeException> {
                manager.allBreakpoints.filterIsInstance<XLineBreakpoint<*>>()
                    .filter { it.fileUrl == source.url }.forEach(manager::removeBreakpoint)
            }
            Files.deleteIfExists(file)
        }
    }
}
