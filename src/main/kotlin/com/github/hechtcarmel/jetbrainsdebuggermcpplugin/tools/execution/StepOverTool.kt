package com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.execution

import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.ToolAnnotationPresets
import com.intellij.xdebugger.XDebugSession

/**
 * Steps over the current line (executes it without entering functions).
 */
class StepOverTool : AbstractExecutionControlTool() {

    override val name = "step_over"

    override val description = "Step past the current line without entering calls. Use wait_for_pause afterward."

    override val annotations = ToolAnnotationPresets.mutable("Step Over")

    override val action = "step_over"
    override val successMessage = "Stepped over"
    override val newState = "running" // Will pause again after step completes
    override val failurePrefix = "Failed to step over"

    override fun checkPauseState(session: XDebugSession): String? =
        if (!session.isPaused) "Session must be paused to step over" else null

    override fun performAction(session: XDebugSession) = session.stepOver(false)
}
