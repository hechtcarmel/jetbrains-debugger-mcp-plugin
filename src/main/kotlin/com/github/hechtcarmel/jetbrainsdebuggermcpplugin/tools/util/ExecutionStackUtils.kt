package com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.util

import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.ToolExecutionError
import com.intellij.xdebugger.frame.XExecutionStack
import com.intellij.xdebugger.frame.XSuspendContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Bridges XSuspendContext.computeExecutionStacks' callback API to coroutines.
 * Unpaged callers retain the active stack on timeout and collected stacks on error.
 * Explicit pages require the final batch to distinguish a short page from a partial list.
 */
object ExecutionStackUtils {

    private const val DEFAULT_TIMEOUT_MS = 3000L

    suspend fun collectExecutionStacks(
        suspendContext: XSuspendContext,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        requireComplete: Boolean = false
    ): List<XExecutionStack> {
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { continuation ->
                val stacks = mutableListOf<XExecutionStack>()

                // Stacks arrive in batches; a misbehaving debug process calling back after
                // last=true (or erroring after completion) must not resume twice.
                val resumed = AtomicBoolean(false)
                continuation.invokeOnCancellation { resumed.set(true) }

                suspendContext.activeExecutionStack?.let { stacks.add(it) }

                suspendContext.computeExecutionStacks(object : XSuspendContext.XExecutionStackContainer {
                    override fun addExecutionStack(
                        executionStacks: MutableList<out XExecutionStack>,
                        last: Boolean
                    ) {
                        for (stack in executionStacks) {
                            val previous = stacks.firstOrNull { it.hashCode() == stack.hashCode() }
                            if (previous == null) {
                                stacks.add(stack)
                            } else if (requireComplete && previous != stack) {
                                // The legacy wire ID cannot distinguish these two threads.
                                incomplete("thread IDs collide")
                                return
                            }
                        }
                        if (last && resumed.compareAndSet(false, true)) {
                            continuation.resume(stacks.toList())
                        }
                    }

                    private fun incomplete(reason: String) {
                        if (!resumed.compareAndSet(false, true)) return
                        if (requireComplete) continuation.resumeWithException(incompleteThreads(reason))
                        else continuation.resume(stacks.toList())
                    }

                    override fun errorOccurred(errorMessage: String) {
                        incomplete("the debugger reported an error")
                    }
                })
            }
        } ?: if (requireComplete) throw incompleteThreads("the debugger timed out")
        else listOfNotNull(suspendContext.activeExecutionStack)
    }

    private fun incompleteThreads(reason: String) =
        ToolExecutionError("Incomplete thread list because $reason. No page returned.")
}
