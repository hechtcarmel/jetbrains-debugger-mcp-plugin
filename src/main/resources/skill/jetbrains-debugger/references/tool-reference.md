# JetBrains Debugger MCP - Complete Tool Reference

## Controlling response size

If advertised, `compact:true` skips locals, source and stack on `wait_for_pause` and
`get_debug_session_status`. On status, explicitly request just the sections you need with
`include_variables`, `include_source_context` or `max_stack_frames`. Use `compact:false` for full
detail even when compact mode is the IDE default. `get_stack_trace` accepts `compact` and
`max_frames` independently.

`list_breakpoints`, `get_variables`, `list_threads` and `list_run_configurations` also accept
`compact`, `offset` (default 0) and `limit` (1–500, omitted means all remaining). Stop only on a successful
short page. If enumeration fails, keep the same offset and retry transient errors while paused.
Filter before paging with exact `file_path` for breakpoints or `name` for variables.
Compact breakpoint entries inherit `sharedFile` from the result when present. Counts cover
all matches. Optional defaults and unavailable fields may be absent. Always use returned IDs.

## Table of Contents
- [Session Management](#session-management)
- [Breakpoints](#breakpoints)
- [Execution Control](#execution-control)
- [Stack & Threads](#stack--threads)
- [Variables](#variables)
- [Navigation](#navigation)
- [Evaluation](#evaluation)

---

## Session Management

### `list_run_configurations`
List available run/debug configurations in the project.

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `project_path` | string | No | Project path (required if multiple projects open) |

**Returns:** `configurations[]` (name, type, canRun, canDebug, isTemporary, folder), `activeConfiguration`

### `execute_run_configuration`
Execute a run configuration in debug or run mode.

| Parameter | Type | Required | Default | Description |
|-----------|------|----------|---------|-------------|
| `project_path` | string | No | | Project path |
| `name` | string | **Yes** | | Configuration name (exact match) |
| `mode` | string | No | `"debug"` | `"debug"` or `"run"` |

**Returns:** `status`, `configurationName`, `mode`, `message`, `sessionId` (`run:` ID in Run mode). Run status is `starting` until lifecycle events confirm startup; `failed_start` preserves the failure message. Debug behavior is unchanged.

### `list_run_sessions`

Lists ordinary Run executions with `run:` IDs and lifecycle/exit/failure metadata, including
terminated or failed starts. Optional `project_path`. Returns `sessions`, `trackingLimitReached`,
and `maxSessions` (128). Oldest finished metadata is evicted first. Active metadata is not
evicted to start another configuration. Existing tabs are observed when selected; executor
identity is supplied by IDE events rather than guessed. No duplicate output store is kept.

### `get_run_console_output`

Requires `session_id` (exact `run:` ID); optional `project_path`, `lines` (100, max 1000),
`offset` (0, nonnegative), `max_chars` (20000, max 100000). Returns `session` diagnostics plus
`console` (the same page fields as `get_console_output`) or `consoleError`. `starting` and
missing output are never successful-start evidence. Offsets skip newest retained lines.
Cleared/cyclic output is unrecoverable; closing/reusing a tab cannot redirect the old ID.

### `stop_run_session`

Requires the exact `run:` session ID, optional `project_path`. Stops only its handler.
Returns `stopping` for a requested stop or `not_running` when there is no process to stop.
This does not cancel a still-pending start. Inspect discovery for completion. Debug IDs
are rejected; name/PID/focus matching is never used.

### `list_debug_sessions`
List all active debug sessions.

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `project_path` | string | No | Project path |

**Returns:** `sessions[]` (id, name, state, isCurrent, runConfigurationName), `currentSessionId`, `totalCount`

### `list_android_processes`
List running Android processes visible to the IDE debugger. Requires the Android plugin and a connected device.

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `project_path` | string | No | Project path |
| `device_serial` | string | No | Exact device serial to filter by |

**Returns:** `processes[]` with `deviceSerial`, `processId`, `processName` (nullable), `debuggerAttached`.

### `attach_android_debugger`
Attach the IDE's Android debugger to a running Android app process without a chooser or installation.
Requires the Android plugin and a connected Android device or emulator.

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `project_path` | string | No | Project path |
| `process_id` | integer | Or use process_name | Positive Android PID |
| `process_name` | string | Or use process_id | Exact Android process name including any :subprocess suffix |
| `device_serial` | string | No | Exact Android device serial; needed when multiple devices match |
| `debugger_id` | string | No | Android debugger ID, default `Java` for Java/Kotlin |

**Returns:** `status` (`started`), `session` (DebugSessionInfo including the Android `processId`), `message`.

Discover targets with `list_android_processes`. Both name and PID must match if both are supplied.
Ambiguous or missing targets return `isError: true` with candidates. Attachment returns the
Android API's session directly and reuses an existing session in the same project. A debugger
owned by another project or client is an error. Only processes exposed by the IDE debugger are
listed; `processName` may be null, in which case select by PID. An empty process list is successful;
unready ADB returns a retryable error.

New attachments use default debugger state and do not inherit a run configuration's LLDB startup
commands or symbol directories. To apply those settings, use the IDE's
[Attach Debugger to Android Process](https://developer.android.com/studio/debug#attach-debugger)
workflow with the option to reuse that configuration, then discover the session with `list_debug_sessions`.

Android is optional. Missing plugins, dependencies or incompatible APIs produce tool errors while
other tools remain available. Fall back to the IDE's **Attach Debugger to Android Process** action,
then use `list_debug_sessions` and the standard inspection/execution tools.

### `start_debug_session`
Start a new debug session for a run configuration.

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `project_path` | string | No | Project path |
| `configuration_name` | string | **Yes** | Run configuration name |

**Returns:** `status` ("started"/"starting"), `session` (DebugSessionInfo), `message`

**Note:** Polls for up to 30 seconds for the session to start. The session may still be in "starting" state for very slow targets.

### `stop_debug_session`
Stop/terminate a debug session.

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session ID (uses current if omitted) |
| `project_path` | string | No | Project path |

**Returns:** `status` ("stopped"), `sessionId`, `message`

### `get_debug_session_status` (PRIMARY INSPECTION TOOL)
Get comprehensive session state in a single call. **Use this as the first inspection tool when paused.**

| Parameter | Type | Required | Default | Description |
|-----------|------|----------|---------|-------------|
| `session_id` | string | No | | Session ID |
| `include_variables` | boolean | No | `true` | Include variables in scope |
| `include_source_context` | boolean | No | `true` | Include surrounding source code |
| `source_context_lines` | integer | No | `5` | Lines of source context (0-50) |
| `max_stack_frames` | integer | No | `10` | Max stack frames (1-200) |
| `project_path` | string | No | | Project path |

**Returns:**
- `sessionId`, `name`, `state` ("running", "paused", "stopped")
- `pausedReason` - null if running. In practice `"breakpoint"` or `"step"` (detection is a pause-site heuristic; `"exception"`/`"pause"` are declared in the schema but not yet distinguished — a manual pause reports `"step"`)
- `currentLocation` (file, line, className, methodName) - null if not paused
- `breakpointHit` (breakpoint info) - null if not hit
- `stackSummary[]` (index, file, line, className, methodName)
- `variables[]` (name, value, type, hasChildren)
- `sourceContext` (file, lines[], currentLine, breakpointsInView[])
- `currentThread` (id, name, state)
- `threadCount`

---

### `get_console_output`

Reads the selected debug session's retained console text while it runs or is paused. This includes debugger-generated logpoint results, not just process stdout/stderr. It does not evaluate expressions, send console input, change focus, pause the debuggee, clear output, or unpause console rendering.

| Parameter | Type | Required | Default | Description |
|-----------|------|----------|---------|-------------|
| `project_path` | string | No | | Required when multiple projects are open |
| `session_id` | string | No | Current/only session | ID from `list_debug_sessions` |
| `lines` | integer | No | 100 | Latest lines to select, 1–1000 |
| `offset` | integer | No | 0 | Skip this many newest retained lines to page backward |
| `max_chars` | integer | No | 20000 | Maximum UTF-16 characters returned, 1–100000; oversized pages keep their end |

Example arguments: `{"lines":100,"offset":0}`. To read the preceding page, use `{"lines":100,"offset":100}` against an unchanged console buffer.

```json
{
  "sessionId": "session-id",
  "output": "TRACE i=3\nTRACE i=4\n",
  "totalLines": 5,
  "startLine": 4,
  "endLine": 5,
  "hasMore": true,
  "truncated": false,
  "hasDeferredOutput": false,
  "outputPaused": false
}
```

`output` keeps its original order and line separators. `startLine`/`endLine` are 1-based within the **currently retained** console buffer, or 0 for empty output. A trailing newline does not add an artificial empty line. `hasMore` means older text exists before this page; `truncated` means the character cap removed a prefix, possibly within a line. Empty consoles and offsets beyond their history return empty output successfully.

Console rendering is asynchronous. `hasDeferredOutput` reports text still queued in the IDE; read again later to include it. `outputPaused` reports the user's console rendering setting, which reading leaves unchanged. Clearing the console and the IDE's cyclic output buffer can remove history, so these line numbers and offsets are **not durable polling cursors**, and pages can shift while output grows.

Standard text consoles and language-console output history are supported. Language-console **unsubmitted input is excluded**. For duplex consoles, the primary console is read regardless of which view is selected. Gradle build composites read their owned process console rather than build-tree output. A console without accessible text returns an explicit error. Only sessions resolvable by `list_debug_sessions` are supported; plain Run configurations, terminals, and sessions already removed from the debugger manager are outside this tool's scope. No separate log store is created.

---

## Breakpoints

### `list_breakpoints`
List all breakpoints in the project.

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `project_path` | string | No | Project path |

**Returns:** `breakpoints[]` (id, type, file, line, enabled, condition, logMessage, suspendPolicy, hitCount, temporary), `totalCount`, `enabledCount`

**Note:** `hitCount` is always `0` — the platform exposes no hit-count accessor for language-agnostic breakpoints.

### `set_breakpoint`
Set a line breakpoint with optional conditions or log messages.

| Parameter | Type | Required | Default | Description |
|-----------|------|----------|---------|-------------|
| `project_path` | string | No | | Project path |
| `file_path` | string | **Yes** | | **Absolute** file path. Supports files inside JARs via the `!/` separator (e.g. `/path/to/lib-sources.jar!/com/example/Foo.kt`) |
| `line` | integer | **Yes** | | 1-based line number (min: 1) |
| `condition` | string | No | | Boolean expression (e.g., `"count > 10"`) |
| `log_message` | string | No | | Message with `{expression}` placeholders |
| `suspend_policy` | string | No | `"all"` | `"all"`, `"thread"`, or `"none"` |
| `enabled` | boolean | No | `true` | Whether breakpoint is active |
| `temporary` | boolean | No | `false` | Remove after first hit |

**Returns:** `breakpointId`, `status` ("set"), `verified`, `file`, `line`, `message`

**Log message syntax:** Use `{expression}` placeholders. Auto-transformed per language:
- Java: `"x={x}"` becomes `"x=" + (x)`
- Kotlin: `"x={x}"` becomes `"x=$x"`
- Python: `"x={x}"` becomes `f"x={x}"`
- JS/TS: `"x={x}"` becomes `` `x=${x}` ``
- Rust / Go / Swift / C / C++: `{expression}` placeholders are **rejected** at `set_breakpoint` — those debuggers cannot evaluate the generated expressions. A message that is a single bare `{expr}` passes through as the raw expression; anything else needs a plain, placeholder-free message.

**Safety:** `condition` and each `log_message` `{expression}` pass through the same safety guard as `evaluate_expression`; a blocked expression fails the `set_breakpoint` call and nothing is created.

**Tracepoint:** Set `suspend_policy: "none"` with a `log_message` to log without stopping. A tracepoint is never reported as `breakpointHit` — it cannot be the cause of a pause.

### `remove_breakpoint`
Remove a breakpoint by its ID.

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `project_path` | string | No | Project path |
| `breakpoint_id` | string | **Yes** | Breakpoint ID from `list_breakpoints` or `set_breakpoint` |

**Returns:** `breakpointId`, `status` ("removed"), `message`

---

## Execution Control

All stepping/resume tools require the session to be **paused**. They return `ExecutionControlResult` with `sessionId`, `action`, `status`, `newState`, `message`.

### `resume_execution`
Resume program execution from paused state.

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session ID |
| `project_path` | string | No | Project path |

**Requires:** Session paused. **New state:** "running"

### `pause_execution`
Pause a running debug session.

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session ID |
| `project_path` | string | No | Project path |

**Requires:** Session running. **New state:** "paused"

### `step_over`
Execute current line, stepping over function calls.

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session ID |
| `project_path` | string | No | Project path |

**Requires:** Session paused. **New state:** "running" (will pause at next line)

### `step_into`
Step into the function call on current line.

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session ID |
| `project_path` | string | No | Project path |

**Requires:** Session paused. **New state:** "running" (will pause inside function)

### `step_out`
Continue execution until current function returns.

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session ID |
| `project_path` | string | No | Project path |

**Requires:** Session paused. **New state:** "running" (will pause at caller)

### `run_to_line`
Continue execution until a specific line is reached.

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session ID |
| `file_path` | string | **Yes** | Absolute file path. Supports files inside JARs via the `!/` separator (e.g. `/path/to/lib-sources.jar!/com/example/Foo.kt`) |
| `line` | integer | **Yes** | 1-based target line (min: 1) |
| `project_path` | string | No | Project path |

**Requires:** Session paused. **New state:** "running" (will pause at target line)

### `jump_to_line`
Move the paused execution point to another line **without running the code in between** (Set Next Statement / Jump to Cursor). Skipped lines never execute; jumping to an earlier line executes it again. Use it to re-run a block after `set_variable`, or to skip a crashing or side-effecting call, without restarting.

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session ID |
| `file_path` | string | **Yes** | Absolute path of the file of the current execution point |
| `line` | integer | **Yes** | 1-based target line in the current function (min: 1) |
| `project_path` | string | No | Project path |

**Requires:** Session paused. **New state on confirmed success:** "paused" (only after the jumped thread is observed at its new position).

**Confirmed support:** Python sessions on pydevd. Backends without a supported jump entry point return an error naming the debugger. Debugpy's error-only callback does not confirm successful completion through the public SDK.

**Outcomes:** Confirmed completion returns `isError: false`, `status: "success"`, and `newState: "paused"`. Authoritative refusal/errors retain `isError: true` and their reason. Unknown completion returns `isError: true`, `status: "completion_unverified"`, and no `newState`, as matching JSON text and `structuredContent`. The jump may have happened, may be pending, or may not have been applied. A method return is not proof of dispatch. Do not automatically retry; inspect the requested session first. A matching line alone does not prove the same thread completed the jump. Errors arriving after the bounded response cannot revise it. Status inspection is observational and cannot establish the original thread identity.

**Limits:** Only within the current function of the paused thread (its top frame, whatever `select_stack_frame` selected) and only in that file. Python refuses jumps into a `for` loop body or an `except` block, and reports why. Right after `step_out` or a step past a `return` the thread is not at the start of a line and the jump is refused — `step_over` once, then retry. A blank or comment line lands on the next line with code. Skipped code leaves variables stale or unassigned (Python 3.12+ sets unassigned locals to `None`); skipped `finally` blocks and `with` exits do not run; jumping back re-runs side effects.

### `wait_for_pause`
Wait for a debug session to pause (breakpoint hit, exception, or manual pause). Returns the full session status when paused, equivalent to calling `get_debug_session_status`. Use after `resume_execution`, `start_debug_session`, or any execution control tool to avoid manual polling.

If `session_id` is omitted and no session exists yet, the tool waits for a session to appear before waiting for it to pause. This means you can call `start_debug_session` followed by `wait_for_pause` without needing to poll for the session ID.

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session ID. If omitted, uses current session. If no session exists yet, waits for one to appear. |
| `timeout` | integer | **Yes** | Maximum wait time in seconds (must be positive) |
| `breakpoint_ids` | string[] | No | Only complete when one of these breakpoints is hit. Non-matching breakpoint pauses are auto-resumed. Pauses where no breakpoint is detected at the current location return immediately. Uses file/line heuristics — may not distinguish all pause causes perfectly. |
| `project_path` | string | No | Project path |

**Returns:** `waitResult` ("paused"/"timeout"/"session_stopped"), `message`, plus full session status (sessionId, name, state, pausedReason, currentLocation, breakpointHit, stackSummary, variables, sourceContext, currentThread, threadCount)

---

## Stack & Threads

### `get_stack_trace`
Get the call stack showing how execution reached current point.

| Parameter | Type | Required | Default | Description |
|-----------|------|----------|---------|-------------|
| `session_id` | string | No | | Session ID |
| `max_frames` | integer | No | `50` | Max frames to return (1-200) |
| `project_path` | string | No | | Project path |

**Requires:** Session paused.

**Returns:** `sessionId`, `threadId`, `frames[]` (index, file, line, className, methodName, isCurrent, isLibrary, presentation), `totalFrames`

### `select_stack_frame`
Change debugger context to a different stack frame (to inspect variables in a different call).

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `frame_index` | integer | **Yes** | 0-based frame index (0 = topmost/current) |
| `session_id` | string | No | Session ID |
| `project_path` | string | No | Project path |

**Requires:** Session paused.

**Returns:** `frameIndex`, `frame` (StackFrameInfo), `message`

### `list_threads`
List all threads in the debugged process.

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session ID |
| `project_path` | string | No | Project path |

**Requires:** Session paused.

**Returns:** `sessionId`, `threads[]` (id, name, state, isCurrent), `currentThreadId`

---

## Variables

### `get_variables`
Get all variables visible in current or specified stack frame.

| Parameter | Type | Required | Default | Description |
|-----------|------|----------|---------|-------------|
| `session_id` | string | No | | Session ID |
| `frame_index` | integer | No | `0` | Stack frame index (0 = current) |
| `project_path` | string | No | | Project path |

**Requires:** Session paused.

**Returns:** `sessionId`, `frameIndex`, `variables[]` (name, value, type, hasChildren)

### `set_variable`
Modify a variable's value at runtime.

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session ID |
| `variable_name` | string | **Yes** | Variable name |
| `new_value` | string | **Yes** | New value expression (e.g., `"42"`, `"\"hello\""`, `"null"`) |
| `project_path` | string | No | Project path |

**Requires:** Session paused.

**Returns:** `sessionId`, `variableName`, `oldValue`, `newValue`, `type`, `message`

**Limitation:** In native debuggers (Rust, C++, Go), complex types may fail. Primitives work reliably.

---

## Navigation

### `get_source_context`
Get source code lines around a location.

| Parameter | Type | Required | Default | Description |
|-----------|------|----------|---------|-------------|
| `session_id` | string | No | | Session ID |
| `file_path` | string | No | | Absolute path (uses current location if omitted). Supports files inside JARs via the `!/` separator (e.g. `/path/to/lib-sources.jar!/com/example/Foo.kt`) |
| `line` | integer | No | | 1-based line (uses current if omitted) |
| `lines_before` | integer | No | `5` | Context lines before |
| `lines_after` | integer | No | `5` | Context lines after |
| `project_path` | string | No | | Project path |

**Returns:** `file`, `startLine`, `endLine`, `currentLine`, `lines[]` (number, content, isCurrent), `breakpointsInView[]`

---

## Evaluation

### `evaluate_expression`
Evaluate an expression in the current debug context.

| Parameter | Type | Required | Default | Description |
|-----------|------|----------|---------|-------------|
| `expression` | string | **Yes** | | Expression to evaluate (e.g., `"x"`, `"list.size()"`, `"a + b"`) |
| `session_id` | string | No | | Session ID |
| `frame_index` | integer | No | `0` | Stack frame index |
| `project_path` | string | No | | Project path |

**Requires:** Session paused.

**Returns:** `sessionId`, `frameIndex`, `result` (expression, value, type, hasChildren, error)

**Safety settings:** The IDE can filter this tool before evaluation:
- `Unrestricted`: no plugin-side filtering
- `Default blocklist`: blocks process execution, JVM termination, filesystem access, network access, reflection/access bypass, native code loading, and environment/system property access
- `Read-only`: includes the default blocklist and custom regex rules, then rejects assignments, increment/decrement, code fragments, constructors, and method calls that cannot be proven read-only

Custom regex block rules apply in `Default blocklist` and `Read-only`, never in `Unrestricted`. They match after comments and string literals are removed.

In `Default blocklist` and `Read-only`, expressions containing **interpolated string templates** (Kotlin `${...}`, JS backticks, Python f-strings, Ruby `#{...}`), unterminated string literals, or more than 10,000 characters are rejected outright — the guard cannot see inside them, so it refuses rather than guesses. Rewrite without interpolation (e.g. plain concatenation or a bare reference).

**Limitations for native languages (Rust, C++, Go, Swift):**
- Variable inspection works
- Method calls (e.g., `s.len()`, `vec.size()`) may fail
- Use `get_variables` as an alternative
