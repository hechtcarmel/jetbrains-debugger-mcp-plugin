package com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.util

import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.McpConstants
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.server.transport.McpHttpTestCase
import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.ToolExecutionError
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.execution.ui.ExecutionConsole
import com.intellij.execution.ui.RunContentDescriptor
import com.intellij.testFramework.replaceService
import com.intellij.xdebugger.*
import com.intellij.xdebugger.frame.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import javax.swing.Icon

/** Exercise the real tools and error mapping, substituting only the IDE's asynchronous producers. */
class PagedInspectionTest : McpHttpTestCase() {
    private val active = stack("active")
    private val worker = stack("worker")
    private val session = FakeDebugSession()
    private lateinit var headers: Map<String, String>

    override fun setUp() {
        super.setUp()
        project.replaceService(XDebuggerManager::class.java, TestManager(session), testRootDisposable)
        headers = sessionHeaders(initializeStreamable())
    }

    private fun stack(name: String) = object : XExecutionStack(name) {
        override fun getTopFrame(): XStackFrame? = null
        override fun computeStackFrames(firstFrameIndex: Int, container: XStackFrameContainer) = error("unused")
    }

    private fun supply(
        children: (XCompositeNode) -> Unit,
        threads: (XSuspendContext.XExecutionStackContainer) -> Unit
    ) {
        session.fakeCurrentStackFrame = object : XStackFrame() {
            override fun computeChildren(node: XCompositeNode) = children(node)
        }
        session.fakeSuspendContext = object : XSuspendContext() {
            override fun getActiveExecutionStack() = active
            override fun computeExecutionStacks(container: XExecutionStackContainer) = threads(container)
        }
    }

    private fun batch() = XValueChildrenList().apply {
        add("total", object : XValue() {
            override fun computePresentation(node: XValueNode, place: XValuePlace) =
                node.setPresentation(null, "int", "42", false)
        })
    }

    private fun call(name: String, args: String) = pumpingEdt {
        post(McpConstants.STREAMABLE_HTTP_ENDPOINT_PATH, toolCall(name, args), headers)
    }.jsonBody().getValue("result").jsonObject

    private fun assertIncomplete(name: String, args: String) {
        val result = call(name, args)
        assertEquals(result.toString(), "true", result["isError"].toString())
        assertNull(result["structuredContent"])
        val text = result.getValue("content").jsonArray.single().jsonObject.getValue("text").jsonPrimitive.content
        assertTrue(text, text.contains("incomplete", ignoreCase = true))
    }

    private fun items(name: String, args: String, key: String): JsonArray {
        val result = call(name, args)
        assertEquals(result.toString(), "false", result["isError"].toString())
        return result.getValue("structuredContent").jsonObject.getValue(key).jsonArray
    }

    fun testErrorsAfterPartialBatchesFailOnlyExplicitPages() {
        supply({ node ->
            node.addChildren(batch(), false)
            node.setErrorMessage("frame gone", null)
            node.addChildren(XValueChildrenList.EMPTY, true)
        }, { container ->
            container.addExecutionStack(listOf(worker), false)
            container.errorOccurred("process gone")
            container.addExecutionStack(emptyList(), true)
        })
        for (args in listOf("""{"limit":10}""", """{"offset":0,"compact":true}""", """{"offset":2}""")) {
            assertIncomplete("get_variables", args)
            assertIncomplete("list_threads", args)
        }
        for (args in listOf("{}", """{"compact":true}""", """{"offset":null,"limit":null}""")) {
            assertEquals(0, items("get_variables", args, "variables").size)
            assertEquals(2, items("list_threads", args, "threads").size)
        }
    }

    fun testBackendTruncationIsNotTheEndOfTheVariableList() {
        supply({ node ->
            node.addChildren(batch(), false)
            node.tooManyChildren(10, object : Runnable { override fun run() = error("Do not expand implicitly") })
            node.addChildren(XValueChildrenList.EMPTY, true)
        }, {})
        assertIncomplete("get_variables", """{"limit":2}""")
        assertEquals(1, items("get_variables", "{}", "variables").size)
    }

    fun testTimeoutAfterPartialBatchesPreservesOnlyUnpagedFallbacks() {
        supply({ it.addChildren(batch(), false) }, { it.addExecutionStack(listOf(worker), false) })
        val frame = requireNotNull(session.fakeCurrentStackFrame)
        val context = requireNotNull(session.fakeSuspendContext)
        // Use a short deadline here instead of waiting for four production timeouts over HTTP.
        runBlocking {
            assertTrue(FrameVariablesCollector.collectVariables(frame, childrenTimeoutMs = 50).isEmpty())
            assertEquals(listOf(active), ExecutionStackUtils.collectExecutionStacks(context, timeoutMs = 50))
            assertTimeoutFailure {
                FrameVariablesCollector.collectVariables(frame, childrenTimeoutMs = 50, requireComplete = true)
            }
            assertTimeoutFailure {
                ExecutionStackUtils.collectExecutionStacks(context, timeoutMs = 50, requireComplete = true)
            }
        }
    }

    private suspend fun assertTimeoutFailure(block: suspend () -> Unit) {
        try {
            block()
            fail("Expected an incomplete page error")
        } catch (e: ToolExecutionError) {
            assertTrue(e.message, e.message.contains("timed out"))
        }
    }

    fun testCollidingThreadIdsCannotSilentlyShortenAPage() {
        val collision = object : XExecutionStack("other") {
            override fun getTopFrame(): XStackFrame? = null
            override fun computeStackFrames(firstFrameIndex: Int, container: XStackFrameContainer) = error("unused")
            override fun hashCode() = active.hashCode()
        }
        supply({}, { it.addExecutionStack(listOf(collision), true) })
        assertIncomplete("list_threads", """{"limit":3}""")
        assertEquals(1, items("list_threads", "{}", "threads").size)
    }

    fun testCompletedShortAndEmptyPagesSucceed() {
        supply({ node ->
            node.addChildren(batch(), true)
            node.setErrorMessage("late error")
        }, { container ->
            container.addExecutionStack(listOf(active, worker), true)
            container.errorOccurred("late error")
        })
        val variables = items("get_variables", """{"limit":3}""", "variables")
        assertEquals("42", variables.single().jsonObject["value"]!!.jsonPrimitive.content)
        val threads = items("list_threads", """{"offset":1,"limit":3}""", "threads")
        assertEquals("worker", threads.single().jsonObject["name"]!!.jsonPrimitive.content)
        val end = """{"offset":2,"limit":3,"compact":true}"""
        assertTrue(items("get_variables", end, "variables").isEmpty())
        assertTrue(items("list_threads", end, "threads").isEmpty())
    }

    private class TestManager(private val session: XDebugSession) : XDebuggerManager() {
        override fun getCurrentSession() = session
        override fun getDebugSessions() = arrayOf(session)
        override fun getBreakpointManager() = error("unused")
        override fun getDebugSession(console: ExecutionConsole) = error("unused")
        override fun <T : XDebugProcess> getDebugProcesses(type: Class<T>) = emptyList<T>()
        override fun startSession(env: ExecutionEnvironment, starter: XDebugProcessStarter) = error("unused")
        override fun startSessionAndShowTab(name: String, descriptor: RunContentDescriptor?, starter: XDebugProcessStarter) = error("unused")
        override fun startSessionAndShowTab(name: String, starter: XDebugProcessStarter, env: ExecutionEnvironment) = error("unused")
        override fun startSessionAndShowTab(name: String, descriptor: RunContentDescriptor?, show: Boolean, starter: XDebugProcessStarter) = error("unused")
        override fun startSessionAndShowTab(name: String, icon: Icon?, descriptor: RunContentDescriptor?, show: Boolean, starter: XDebugProcessStarter) = error("unused")
    }
}
