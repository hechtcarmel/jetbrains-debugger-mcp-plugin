# Debugger MCP Server - Tool Reference

This document provides detailed documentation for all 30 MCP tools available in the JetBrains Debugger MCP Server plugin.

In **Settings > Tools > Debugger MCP Server**, use **Exposed tools** to enable or disable individual tools. All are enabled by default. Disabled tools are omitted from `tools/list` and cannot be called. Changes apply to existing connections and emit a tool-list change notification; clients that cache the list may need to refresh or reconnect. Calls already in progress continue. The selection applies across projects and debugger backends; it does not detect backend capabilities automatically.

## Compact inspection

The default is full detail. Send `"compact":true` on any of the seven tools below, or enable
**Settings > Tools > Debugger MCP Server > Use compact inspection results by default for all clients**.
This applies to subsequent calls across projects in that IDE. Send `"compact":false` to override it.
Leave the preference off for clients that assume every legacy field exists. Refresh cached tool
definitions on upgrade. Examples elsewhere in this guide assume full mode.

| Tool | What compact mode returns |
|---|---|
| `wait_for_pause` | Outcome and session identity. When paused, keep reason, available location, hit and current thread. Skip locals, stack and source. Filtering and automatic resume rules are unchanged. |
| `get_debug_session_status` | Same lightweight inspection. Request individual sections with `include_variables:true`, `include_source_context:true` or a positive `max_stack_frames`. Set `source_context_lines` alongside the source flag. Full defaults remain true, true and 10. |
| `list_breakpoints` | IDs, type, enabled state, location and available policy, conditions, logs and exception details. Read `item.file ?? result.sharedFile`. A page of two or more entries all in one file carries the exact path once. Mixed and missing paths stay per entry. `hitCount:0` in full mode is an unavailable counter. |
| `get_variables` | Name, value, type and `hasChildren`, including false. Use `name` for exact, case-sensitive matches before rendering values. |
| `get_stack_trace` | Same frames, dropping redundant presentation text where source is known. Keeps the fallback for unmapped frames. Use `max_frames` (1–200, default 50) to request fewer. |
| `list_threads` | Thread IDs, names, states and current selection. |
| `list_run_configurations` | Names, types, run/debug capabilities and available folders. Skips free-form descriptions. |

Compact results omit nulls and optional defaults, including false flags such as `temporary`,
`isStatic`, `isLibrary` and `isCurrent`. Empty optional status sections can be absent. An omitted
section does not prove that no locals or frames exist. A full request still shows unavailable
values and empty lists. No mode shortens identifiers or truncates variable values.

### Paging

`list_breakpoints`, `get_variables`, `list_threads` and `list_run_configurations` accept `offset`
(nonnegative, default 0) and `limit` (1–500, omitted means all remaining) in either mode.
For example, call `list_breakpoints` with `{"compact":true,"limit":10,"offset":0}`, then offset 10.
Use the exact returned path for `file_path`. Counts cover the filtered set before paging.
Only a **successful** page with fewer than `limit` entries (possibly zero) indicates the end.
When you send `limit` or `offset` (even zero), `get_variables` and `list_threads` return
`isError: true` without a page if enumeration times out, fails or is incomplete. Keep the
offset unchanged on error. Retry transient failures while the session is still paused.
Calls without either argument retain the earlier best-effort behavior. An unavailable
individual value still occupies its slot in a successfully enumerated list.
The active thread or configuration may be outside the page. Pages follow live IDE order and
can shift across calls. Refresh after mutations or stepping and always use returned IDs.

## Tool Overview

Tools are organized into categories based on functionality:

### Run Configuration Tools (5)

| Tool | Description |
|------|-------------|
| `list_run_configurations` | List all available run configurations |
| `execute_run_configuration` | Execute a run configuration in run or debug mode |
| `list_run_sessions` | Discover ordinary Run executions and lifecycle diagnostics |
| `get_run_console_output` | Read bounded retained output from an exact Run session |
| `stop_run_session` | Stop only the requested Run session |

#### list_run_sessions

Lists ordinary **Run** executions observed by the plugin, including IDE UI launches and
`execute_run_configuration` with `mode: "run"`. Run IDs start with `run:`. Debug sessions
remain in `list_debug_sessions`, with their existing IDs and behavior. Every Run read/stop
requires an exact Run ID; no name, PID, focused tab or current-session fallback is used.
`project_path` follows the usual multi-project selection rules.

The result contains `sessions`, `trackingLimitReached` and `maxSessions` (128 identities per project,
including aliases retained when early UI discovery is reconciled with a launch response).
Discovery lists canonical sessions once; reads/stops accept either identity and return the canonical ID.
Each session contains `id`, `configurationName`, `mode` (`run`), `state`, nullable `exitCode`
and `failureMessage`, and `consoleAvailable` (a retained ConsoleView exists; reading may
still report an unsupported text view). States are `starting`, `running`, `stopping`,
`failed_start`, `terminated` and `unavailable`. `starting` only confirms that execution was
requested. `failed_start` preserves the startup error even when no process/console was created.
A terminated process can have a nonzero exit code and retained failure output.

Events are tracked from plugin activation, and already-open Run tabs are observed when selected.
An unobserved tab is not guessed from its title or assigned an executor based on focus. The
plugin keeps bounded metadata and weak references to IDE-owned processes/consoles, with no
output listener or duplicate log buffer. Oldest finished metadata is evicted first; tracked
active/pending executions are not evicted to start a new one. At capacity, a new tool launch
fails before launching. `trackingLimitReached` signals that an external launch could not be
tracked. This warning is latched for the project lifetime: recovering capacity does not recover
missed launch history. IDs and metadata are local to this IDE/project lifetime.

### get_run_console_output

Reads only the required `session_id` from `list_run_sessions` or the Run-mode execution
response. Optional `lines` defaults to 100 (1–1000), `offset` to 0 (nonnegative) and
`max_chars` to 20000 (1–100000 UTF-16 characters). `offset` skips newest retained lines to
page backward: use `lines: 100, offset: 100` for the preceding page of unchanged history.

Returns `{ "session": {...}, "console": {...} | null, "consoleError": string | null }`.
`session` always includes lifecycle/failure diagnostics. An unavailable console is explicit;
it does not mean startup succeeded. `console`, when present, has the same bounded page fields
as `get_console_output`: `sessionId`, `output`, `totalLines`, `startLine`, `endLine`, `hasMore`,
`truncated`, `hasDeferredOutput`, and `outputPaused`.

Text remains in original order. Character limits retain the end of the selected page without
splitting a surrogate pair. Line positions are relative to the currently retained IDE history,
not durable cursors. Clear, cyclic eviction, tab closure/reuse and metadata eviction can remove
history; it cannot be recovered. Closed/reused tabs never redirect an old ID to newer output.
Terminated sessions remain readable while their exact console is retained. Reads do not launch,
stop, pause, flush, send input, unpause output or change the selected console view. Language
console input is excluded; duplex and Gradle build composites select the process console.

### stop_run_session

Requires an exact `session_id` from Run discovery; Debug IDs are rejected. Requests termination
only on that session's process handler. Returns `sessionId`, `status` and `message`.
`stopping` confirms the stop request, not process exit; inspect discovery afterward.
`not_running` means there is no process to stop (including a still-pending start); it does not
cancel pending startup and must not be interpreted as successful execution. It never stops a
process by matching its configuration name or falls back to another session.

**Run workflow:** `execute_run_configuration(name="Application", mode="run")` → inspect its
`sessionId` with `get_run_console_output` / `list_run_sessions` → `stop_run_session` with that
same ID when needed. Do not pass this ID to debugger stepping, evaluation or stop tools.

---

## Debug Session Tools (7)

| Tool | Description |
|------|-------------|
| `list_debug_sessions` | List all active debug sessions |
| `list_android_processes` | List running Android processes for direct attachment |
| `attach_android_debugger` | Attach the Android debugger to a running Android app process |
| `start_debug_session` | Start a new debug session |
| `stop_debug_session` | Stop a debug session |
| `get_debug_session_status` | Get comprehensive session status |
| `get_console_output` | Read retained console text and logpoint results |

### Breakpoint Tools (3)

| Tool | Description |
|------|-------------|
| `list_breakpoints` | List all breakpoints |
| `set_breakpoint` | Set a line breakpoint |
| `remove_breakpoint` | Remove a breakpoint |

### Execution Control Tools (8)

| Tool | Description |
|------|-------------|
| `resume_execution` | Resume execution from paused state |
| `pause_execution` | Pause execution at current point |
| `step_over` | Step over to next line |
| `step_into` | Step into method call |
| `step_out` | Step out of current method |
| `run_to_line` | Run to specific line |
| `jump_to_line` | Move the execution point without running the code in between |
| `wait_for_pause` | Block until the session pauses and return its full status |

### Stack & Thread Tools (3)

| Tool | Description |
|------|-------------|
| `get_stack_trace` | Get call stack |
| `select_stack_frame` | Select a stack frame |
| `list_threads` | List all threads |

### Variable Tools (2)

| Tool | Description |
|------|-------------|
| `get_variables` | Get frame variables |
| `set_variable` | Modify variable value |

### Navigation Tools (1)

| Tool | Description |
|------|-------------|
| `get_source_context` | Get source code context |

### Evaluation Tools (1)

| Tool | Description |
|------|-------------|
| `evaluate_expression` | Evaluate expression in debug context |

---

## Table of Contents

- [Common Parameters](#common-parameters)
- [Run Configuration Tools](#run-configuration-tools)
  - [list_run_configurations](#list_run_configurations)
  - [execute_run_configuration](#execute_run_configuration)
  - [list_run_sessions](#list_run_sessions)
  - [get_run_console_output](#get_run_console_output)
  - [stop_run_session](#stop_run_session)
- [Debug Session Tools](#debug-session-tools)
  - [list_debug_sessions](#list_debug_sessions)
  - [list_android_processes](#list_android_processes)
  - [attach_android_debugger](#attach_android_debugger)
  - [start_debug_session](#start_debug_session)
  - [stop_debug_session](#stop_debug_session)
  - [get_debug_session_status](#get_debug_session_status)
  - [get_console_output](#get_console_output)
- [Breakpoint Tools](#breakpoint-tools)
  - [list_breakpoints](#list_breakpoints)
  - [set_breakpoint](#set_breakpoint)
  - [remove_breakpoint](#remove_breakpoint)
- [Execution Control Tools](#execution-control-tools)
  - [resume_execution](#resume_execution)
  - [pause_execution](#pause_execution)
  - [step_over](#step_over)
  - [step_into](#step_into)
  - [step_out](#step_out)
  - [run_to_line](#run_to_line)
  - [jump_to_line](#jump_to_line)
- [Stack & Thread Tools](#stack--thread-tools)
  - [get_stack_trace](#get_stack_trace)
  - [select_stack_frame](#select_stack_frame)
  - [list_threads](#list_threads)
- [Variable Tools](#variable-tools)
  - [get_variables](#get_variables)
  - [set_variable](#set_variable)
- [Navigation Tools](#navigation-tools)
  - [get_source_context](#get_source_context)
- [Evaluation Tools](#evaluation-tools)
  - [evaluate_expression](#evaluate_expression)
- [Error Handling](#error-handling)
- [Troubleshooting](#troubleshooting)

---

## Common Parameters

All tools accept an optional `project_path` parameter:

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `project_path` | string | No | Absolute path to the project root. Required when multiple projects are open in the IDE. |

### Session Parameters

Many tools operate on debug sessions and accept:

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | ID of the debug session. If omitted, uses the current/active session. |

---

## Run Configuration Tools

### list_run_configurations

Lists all run configurations available in the project.

**Use when:**
- Finding available run configurations to start debugging
- Discovering test configurations to run

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `compact` | boolean | No | [Compact inspection](#compact-inspection) |
| `offset`, `limit` | integer | No | [Paging](#paging) |
| `project_path` | string | No | Project path (required if multiple projects open) |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "list_run_configurations",
    "arguments": {}
  }
}
```

**Example Response:**

```json
{
  "configurations": [
    {
      "name": "Application",
      "type": "Application",
      "canDebug": true
    },
    {
      "name": "All Tests",
      "type": "JUnit",
      "canDebug": true
    },
    {
      "name": "UserServiceTest",
      "type": "JUnit",
      "canDebug": true
    }
  ],
  "count": 3
}
```

---

### execute_run_configuration

Executes a run configuration in either 'run' or 'debug' mode.

**Use when:**
- Starting the application in debug mode
- Running tests to hit breakpoints
- Running without debugging when you don't need breakpoints

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `name` | string | Yes | Name of the run configuration |
| `mode` | string | No | `debug` (default) or `run` |
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "execute_run_configuration",
    "arguments": {
      "name": "UserServiceTest",
      "mode": "debug"
    }
  }
}
```

**Example Response:**

```json
{
  "status": "started",
  "configurationName": "UserServiceTest",
  "mode": "debug",
  "message": "Started 'UserServiceTest' in debug mode"
}
```

---

## Debug Session Tools

### list_debug_sessions

Lists all active debug sessions.

**Use when:**
- Finding active debug sessions
- Checking which sessions are running or paused

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "list_debug_sessions",
    "arguments": {}
  }
}
```

**Example Response:**

```json
{
  "sessions": [
    {
      "id": "session_12345",
      "name": "UserServiceTest",
      "state": "paused",
      "isCurrent": true
    }
  ],
  "count": 1
}
```

**State Values:**
- `running` - Executing code
- `paused` - Stopped at breakpoint or step
- `stopped` - Session terminated

---

### list_android_processes

Lists running Android processes visible to the IDE debugger on online devices and emulators.
Requires the Android plugin and an initialized Android Debug Bridge (ADB).

**Use when:**

- Finding a running app or subprocess to attach to
- Obtaining device serials and PIDs when multiple devices are connected

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `project_path` | string | No | Project path (required if multiple projects open) |
| `device_serial` | string | No | Exact device serial to filter by |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "list_android_processes",
    "arguments": {"device_serial": "emulator-5554"}
  }
}
```

**Example Response:**

```json
{
  "processes": [
    {
      "deviceSerial": "emulator-5554",
      "processId": 123,
      "processName": "com.example.app",
      "debuggerAttached": false
    }
  ]
}
```

`processName` can be null while the device reports process metadata; select such a process by PID.
Only processes exposed by the IDE's ddmlib clients are listed, typically debuggable apps.
No matching online processes returns an empty list. ADB initialization waits up to 10 seconds;
incomplete device discovery returns an error asking you to retry.

---

### attach_android_debugger

Attaches the IDE's Android debugger to an existing Android app process without installation,
launching the app, or opening a process chooser. Requires the Android plugin, a compatible
attach API, and a connected Android device or emulator with a process visible to the IDE debugger.

**Use when:**

- Debugging an app that is already running
- Attaching to a specific subprocess without launching a run configuration

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `project_path` | string | No | Project path (required if multiple projects open) |
| `process_id` | integer | Unless process_name is supplied | Positive Android PID |
| `process_name` | string | Unless process_id is supplied | Exact Android process name including any `:subprocess` suffix |
| `device_serial` | string | No | Exact device serial; required when multiple devices match |
| `debugger_id` | string | No | Android debugger ID; default `Java` for Java/Kotlin. Other IDs depend on installed debuggers. |

**Example Request:**

First call `list_android_processes`, then use the returned process name or PID and device serial:

```json
{
  "method": "tools/call",
  "params": {
    "name": "attach_android_debugger",
    "arguments": {
      "process_name": "com.example.app",
      "device_serial": "emulator-5554"
    }
  }
}
```

**Example Response:**

```json
{
  "status": "started",
  "message": "Debugger attached to Android process com.example.app (PID 123) on emulator-5554",
  "session": {
    "id": "session_12345",
    "name": "Android Java Debugger (123)",
    "state": "running",
    "isCurrent": true,
    "runConfigurationName": null,
    "processId": 123
  }
}
```

Session names and the initial state depend on the Android debugger. Use `session.id` with
`get_debug_session_status`, breakpoints, stepping, evaluation and console tools.

Both name and PID must match when both are supplied. Missing or ambiguous targets return
`isError: true` with available processes. Attachment returns the exact session created by the
Android API or reuses an existing active session in the same project. A debugger owned by another
project or client is an error. `configuration_name` is not accepted; use `start_debug_session`
for configuration launch.

Android support is optional and loaded only when these tools are called. A missing plugin,
incompatible API or missing dependency returns `isError: true` without disabling other tools.
If automatic attachment is unavailable, use the IDE's **Attach Debugger to Android Process**
action, then call `list_debug_sessions` to use the attached session through MCP. Android support is
compiled against a development dependency and loaded through the optional Android descriptor;
installed incompatible APIs return tool errors. The dependency is not bundled or required for
other debugger tools.

---

### start_debug_session

Starts a new debug session for a run configuration.

**Use when:**
- Beginning a debugging session
- Launching app to hit set breakpoints

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `configuration_name` | string | Yes | Name of the run configuration to debug |
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "start_debug_session",
    "arguments": {
      "configuration_name": "Application"
    }
  }
}
```

**Example Response:**

```json
{
  "status": "started",
  "message": "Debug session started for: Application",
  "session": {
    "id": "session_12345",
    "name": "Application",
    "state": "running",
    "isCurrent": true,
    "runConfigurationName": "Application",
    "processId": null
  }
}
```

The tool waits up to 30 seconds for a session. Slow launches return `status: "starting"` and
`session: null`; use `list_debug_sessions` to discover it. For a running Android app, use
`attach_android_debugger`.

---

### stop_debug_session

Stops/terminates a debug session.

**Use when:**
- Ending a debugging session
- Stopping the application

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session to stop (uses current if omitted) |
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "stop_debug_session",
    "arguments": {
      "session_id": "session_12345"
    }
  }
}
```

**Example Response:**

```json
{
  "status": "stopped",
  "sessionId": "session_12345",
  "message": "Debug session stopped"
}
```

---

### get_debug_session_status

> **Primary Debugging Tool** - Use this to understand the current debug state.

Gets comprehensive status of a debug session including variables, stack, and source context.

**Use when:**
- After hitting a breakpoint to see current state
- After stepping to see what changed
- Getting a complete picture of debug state in one call

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session ID (uses current if omitted) |
| `include_variables` | boolean | No | Include variables (default: true) |
| `include_source_context` | boolean | No | Include source code (default: true) |
| `source_context_lines` | integer | No | Lines above/below current line (default: 5) |
| `max_stack_frames` | integer | No | Max stack frames to return (default: 10) |
| `compact` | boolean | No | [Compact inspection](#compact-inspection) |
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "get_debug_session_status",
    "arguments": {
      "include_variables": true,
      "source_context_lines": 5
    }
  }
}
```

**Example Response:**

```json
{
  "sessionId": "session_12345",
  "name": "UserServiceTest",
  "state": "paused",
  "pausedReason": "breakpoint",
  "currentLocation": {
    "file": "/Users/dev/project/src/UserService.java",
    "line": 42,
    "className": "com.example.UserService",
    "methodName": "findUser"
  },
  "breakpointHit": {
    "breakpointId": "bp_123",
    "type": "line",
    "file": "/Users/dev/project/src/UserService.java",
    "line": 42
  },
  "stackSummary": [
    {
      "index": 0,
      "file": "/Users/dev/project/src/UserService.java",
      "line": 42,
      "className": "com.example.UserService",
      "methodName": "findUser",
      "isCurrent": true
    }
  ],
  "variables": [
    {
      "name": "userId",
      "value": "\"user-123\"",
      "type": "String",
      "hasChildren": false
    },
    {
      "name": "this",
      "value": "UserService@1234",
      "type": "com.example.UserService",
      "hasChildren": true
    }
  ],
  "sourceContext": {
    "file": "/Users/dev/project/src/UserService.java",
    "startLine": 37,
    "endLine": 47,
    "currentLine": 42,
    "lines": [
      { "number": 37, "content": "    public User findUser(String userId) {", "isCurrent": false },
      { "number": 38, "content": "        logger.info(\"Finding user: {}\", userId);", "isCurrent": false },
      { "number": 39, "content": "", "isCurrent": false },
      { "number": 40, "content": "        User user = userRepository.findById(userId);", "isCurrent": false },
      { "number": 41, "content": "", "isCurrent": false },
      { "number": 42, "content": "        if (user == null) {", "isCurrent": true },
      { "number": 43, "content": "            throw new UserNotFoundException(userId);", "isCurrent": false },
      { "number": 44, "content": "        }", "isCurrent": false },
      { "number": 45, "content": "", "isCurrent": false },
      { "number": 46, "content": "        return user;", "isCurrent": false },
      { "number": 47, "content": "    }", "isCurrent": false }
    ],
    "breakpointsInView": [42]
  },
  "currentThread": {
    "id": "main",
    "name": "main",
    "state": "paused",
    "isCurrent": true
  }
}
```

---

### get_console_output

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

Standard text consoles and language-console output history are supported. Language-console **unsubmitted input is excluded**. For duplex consoles, the primary console is read regardless of which view is selected. Gradle build composites read their process console rather than the selected build-tree details. A console without accessible text returns an explicit error. Only sessions resolvable by `list_debug_sessions` are supported; plain Run configurations, terminals, and sessions already removed from the debugger manager are outside this tool's scope. No separate log store is created.

---

## Breakpoint Tools

### list_breakpoints

Lists all breakpoints in the project.

**Use when:**
- Reviewing existing breakpoints
- Finding breakpoints to remove

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `file_path` | string | No | Exact returned path |
| `compact` | boolean | No | [Compact inspection](#compact-inspection) |
| `offset`, `limit` | integer | No | [Paging](#paging) |
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "list_breakpoints",
    "arguments": {
      "file_path": "/Users/dev/project/src/UserService.java",
      "compact": true
    }
  }
}
```

**Example Response:**

```json
{
  "breakpoints": [
    {
      "id": "bp_123",
      "type": "line",
      "line": 42,
      "enabled": true,
      "suspendPolicy": "all"
    },
    {
      "id": "bp_456",
      "type": "line",
      "line": 58,
      "enabled": true,
      "condition": "user != null",
      "suspendPolicy": "all"
    }
  ],
  "totalCount": 2,
  "enabledCount": 2,
  "sharedFile": "/Users/dev/project/src/UserService.java"
}
```

---

### set_breakpoint

Sets a line breakpoint at the specified location.

**Use when:**
- Setting a new breakpoint
- Creating conditional breakpoints
- Creating tracepoints (log without pause)

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `file_path` | string | Yes | Absolute path to the file. Supports files inside JARs via the `!/` separator (e.g. `/path/to/lib-sources.jar!/com/example/Foo.kt`) |
| `line` | integer | Yes | 1-based line number |
| `condition` | string | No | Conditional expression (only pause when true) |
| `log_message` | string | No | Log message (use `{expr}` for evaluation) |
| `suspend_policy` | string | No | `all`, `thread`, or `none` (default: `all`) |
| `enabled` | boolean | No | Whether enabled (default: true) |
| `temporary` | boolean | No | Remove after first hit (default: false) |
| `project_path` | string | No | Project path |

**Example Request (simple):**

```json
{
  "method": "tools/call",
  "params": {
    "name": "set_breakpoint",
    "arguments": {
      "file_path": "/Users/dev/project/src/UserService.java",
      "line": 42
    }
  }
}
```

**Example Request (conditional):**

```json
{
  "method": "tools/call",
  "params": {
    "name": "set_breakpoint",
    "arguments": {
      "file_path": "/Users/dev/project/src/UserService.java",
      "line": 42,
      "condition": "userId.equals(\"admin\")"
    }
  }
}
```

**Example Request (tracepoint):**

```json
{
  "method": "tools/call",
  "params": {
    "name": "set_breakpoint",
    "arguments": {
      "file_path": "/Users/dev/project/src/UserService.java",
      "line": 42,
      "log_message": "findUser called with: {userId}",
      "suspend_policy": "none"
    }
  }
}
```

**Example Response:**

```json
{
  "breakpointId": "bp_789",
  "status": "set",
  "verified": true,
  "message": "Breakpoint set at UserService.java:42",
  "file": "/Users/dev/project/src/UserService.java",
  "line": 42
}
```

**Suspend Policy Values:**
- `all` - Suspend all threads (default)
- `thread` - Suspend only the hitting thread
- `none` - Don't suspend (tracepoint)

---

### remove_breakpoint

Removes a breakpoint by its ID. Use `list_breakpoints` to get breakpoint IDs.

**Use when:**
- Removing a specific breakpoint
- Cleaning up after debugging

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `breakpoint_id` | string | Yes | ID of breakpoint to remove (from `list_breakpoints`) |
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "remove_breakpoint",
    "arguments": {
      "breakpoint_id": "bp_123"
    }
  }
}
```

**Example Response:**

```json
{
  "status": "removed",
  "breakpointId": "bp_123",
  "message": "Breakpoint removed successfully"
}
```

---

## Execution Control Tools

### resume_execution

Resumes program execution from a paused state.

**Use when:**
- Continuing after hitting a breakpoint
- Resuming after inspecting state
- Letting execution continue to the next breakpoint

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session to resume |
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "resume_execution",
    "arguments": {}
  }
}
```

**Example Response:**

```json
{
  "status": "resumed",
  "sessionId": "session_12345",
  "message": "Execution resumed"
}
```

---

### pause_execution

Pauses a running debug session at its current execution point.

**Use when:**
- Stopping execution to inspect state
- Pausing to examine what the program is doing
- Breaking into a running program

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session to pause |
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "pause_execution",
    "arguments": {}
  }
}
```

**Example Response:**

```json
{
  "status": "paused",
  "sessionId": "session_12345",
  "message": "Execution paused"
}
```

---

### step_over

Steps over to the next line without entering method calls.

**Use when:**
- Moving to the next line
- Skipping over method call details

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session to step |
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "step_over",
    "arguments": {}
  }
}
```

**Example Response:**

```json
{
  "status": "stepped",
  "action": "step_over",
  "sessionId": "session_12345",
  "message": "Stepped over"
}
```

---

### step_into

Steps into the method call on the current line.

**Use when:**
- Entering a method to debug it
- Drilling into implementation details

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session to step |
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "step_into",
    "arguments": {}
  }
}
```

**Example Response:**

```json
{
  "status": "stepped",
  "action": "step_into",
  "sessionId": "session_12345",
  "message": "Stepped into"
}
```

---

### step_out

Steps out of the current method, returning to the caller.

**Use when:**
- Finishing debugging current method
- Returning to calling context

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session to step |
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "step_out",
    "arguments": {}
  }
}
```

**Example Response:**

```json
{
  "status": "stepped",
  "action": "step_out",
  "sessionId": "session_12345",
  "message": "Stepped out"
}
```

---

### run_to_line

Continues execution until the specified line is reached.

**Use when:**
- Skipping ahead to a specific line
- Running to a point of interest without setting a permanent breakpoint

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `file_path` | string | Yes | Absolute path to target file. Supports files inside JARs via the `!/` separator (e.g. `/path/to/lib-sources.jar!/com/example/Foo.kt`) |
| `line` | integer | Yes | 1-based line number to run to |
| `session_id` | string | No | Session to run |
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "run_to_line",
    "arguments": {
      "file_path": "/Users/dev/project/src/UserService.java",
      "line": 58
    }
  }
}
```

**Example Response:**

```json
{
  "status": "running_to_line",
  "sessionId": "session_12345",
  "targetFile": "/Users/dev/project/src/UserService.java",
  "targetLine": 58,
  "message": "Running to UserService.java:58"
}
```

### jump_to_line

Moves the paused execution point to another line **without running the code in between** — PyCharm's "Jump to Cursor", Visual Studio's "Set Next Statement". Skipped lines never execute, and jumping to an earlier line executes it again. Confirmed success leaves the session paused at the new line.

**Use when:**
- Re-running a block after correcting a value with `set_variable`
- Skipping a call that crashes or has side effects, without restarting the session

**Confirmed support:** Python sessions on the pydevd backend. Backends without a supported jump entry point return an error naming the debugger. PyCharm 2026.3's debugpy entry point can apply a jump but has an error-only callback and does not expose a reliable same-thread completion signal through the public SDK. A matching line alone is not proof of completion on the requested thread.

**Completion reporting:**
- Confirmed completion returns `isError: false`, `status: "success"`, and `newState: "paused"`.
- A debugger refusal or error received during observation returns `isError: true` with its reason.
- If completion cannot be verified, the tool returns `isError: true` and `status: "completion_unverified"`, with no `newState`. This does **not** mean the jump definitely failed: it may have happened, may still be pending, or may not have been applied. The message distinguishes a queued invocation, an invocation still running, and one that returned; none proves backend dispatch. **Do not automatically retry.** Inspect the requested session with `get_debug_session_status` before deciding what to do next. A late backend error cannot revise a response already returned.

The tool invokes the debugger once per call. Unverified completion is reported as both JSON text and `structuredContent`; the conservative error flag also prevents existing clients and command history from treating it as a confirmed success. Status inspection is observational and cannot establish the original thread identity.

**Limits:** Only within the current function of the paused thread (its top frame) and only in that file. Python refuses jumps into a `for` loop body or an `except` block. Right after `step_out` or a step past a `return` the thread is not at the start of a line, so the jump is refused until it steps once more. A blank or comment line lands on the next line with code. Skipped code leaves variables stale or unassigned (Python 3.12+ sets unassigned locals to `None`), skipped `finally` blocks and `with` exits do not run, and jumping back re-runs side effects.

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `file_path` | string | Yes | Absolute path of the file of the current execution point |
| `line` | integer | Yes | 1-based target line in the current function |
| `session_id` | string | No | Session to move |
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "jump_to_line",
    "arguments": {
      "file_path": "/Users/dev/project/app/orders.py",
      "line": 42
    }
  }
}
```

**Example Response:**

```json
{
  "sessionId": "0f8c2a61-5d8e-4f3b-9a57-2c1e7b4d9e10",
  "action": "jump_to_line",
  "status": "success",
  "message": "Execution point moved to /Users/dev/project/app/orders.py:42. The skipped lines did not run.",
  "newState": "paused"
}
```

**Example unverified result body** (`isError: true`; also present as JSON text):

```json
{
  "sessionId": "0f8c2a61-5d8e-4f3b-9a57-2c1e7b4d9e10",
  "action": "jump_to_line",
  "status": "completion_unverified",
  "message": "The debugger's jump method was invoked once and returned; that does not confirm that it dispatched or applied the jump. Completion could not be verified: the jump may have happened, may be pending, or may not have been applied. Do not automatically retry. Inspect the requested session with get_debug_session_status before deciding what to do next; a matching line alone does not confirm completion on the same thread."
}
```

**Example Error (debugger refused the jump):**

```
Cannot jump to /Users/dev/project/app/orders.py:37: can't jump into the body of a for loop
```

---

## Stack & Thread Tools

### get_stack_trace

Gets the current call stack.

**Use when:**
- Understanding how execution reached current point
- Analyzing call hierarchy

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session ID |
| `max_frames` | integer | No | Maximum frames to return (default: 50) |
| `compact` | boolean | No | [Compact inspection](#compact-inspection) |
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "get_stack_trace",
    "arguments": {
      "max_frames": 20
    }
  }
}
```

**Example Response:**

```json
{
  "sessionId": "session_12345",
  "frames": [
    {
      "index": 0,
      "file": "/Users/dev/project/src/UserService.java",
      "line": 42,
      "className": "com.example.UserService",
      "methodName": "findUser",
      "isCurrent": true,
      "isLibrary": false
    },
    {
      "index": 1,
      "file": "/Users/dev/project/src/UserController.java",
      "line": 28,
      "className": "com.example.UserController",
      "methodName": "getUser",
      "isCurrent": false,
      "isLibrary": false
    },
    {
      "index": 2,
      "file": null,
      "line": null,
      "className": "sun.reflect.NativeMethodAccessorImpl",
      "methodName": "invoke0",
      "isCurrent": false,
      "isLibrary": true
    }
  ],
  "totalFrames": 15
}
```

---

### select_stack_frame

Selects a stack frame to change the debugger context.

**Use when:**
- Examining variables in a different call context
- Navigating up the call stack

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `frame_index` | integer | Yes | 0-based frame index (0 = top/current) |
| `session_id` | string | No | Session ID |
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "select_stack_frame",
    "arguments": {
      "frame_index": 1
    }
  }
}
```

**Example Response:**

```json
{
  "status": "selected",
  "frameIndex": 1,
  "location": {
    "file": "/Users/dev/project/src/UserController.java",
    "line": 28,
    "className": "com.example.UserController",
    "methodName": "getUser"
  },
  "message": "Selected frame 1: UserController.getUser()"
}
```

---

### list_threads

Lists all threads in the debug session.

**Use when:**
- Viewing thread states
- Finding blocked or waiting threads
- Multi-threaded debugging

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session ID |
| `compact` | boolean | No | [Compact inspection](#compact-inspection) |
| `offset`, `limit` | integer | No | [Paging](#paging) |
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "list_threads",
    "arguments": {}
  }
}
```

**Example Response:**

```json
{
  "threads": [
    {
      "id": "thread_1",
      "name": "main",
      "state": "paused",
      "isCurrent": true
    },
    {
      "id": "thread_2",
      "name": "pool-1-thread-1",
      "state": "running",
      "isCurrent": false
    },
    {
      "id": "thread_3",
      "name": "Finalizer",
      "state": "waiting",
      "isCurrent": false
    }
  ],
  "count": 3
}
```

**Thread State Values:**
- `running` - Executing
- `paused` - Suspended at breakpoint
- `waiting` - Waiting on monitor
- `blocked` - Blocked on lock

---

## Variable Tools

### get_variables

Gets all variables visible in the current stack frame.

**Use when:**
- Inspecting local variables
- Viewing method arguments
- Checking object state

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `session_id` | string | No | Session ID |
| `frame_index` | integer | No | Stack frame index (default: 0) |
| `compact` | boolean | No | [Compact inspection](#compact-inspection) |
| `offset`, `limit` | integer | No | [Paging](#paging) |
| `name` | string | No | Exact variable name |
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "get_variables",
    "arguments": {
      "frame_index": 0
    }
  }
}
```

**Example Response:**

```json
{
  "sessionId": "session_12345",
  "frameIndex": 0,
  "variables": [
    {
      "name": "userId",
      "value": "\"user-123\"",
      "type": "String",
      "hasChildren": false
    },
    {
      "name": "user",
      "value": "null",
      "type": "User",
      "hasChildren": false
    },
    {
      "name": "this",
      "value": "UserService@a1b2c3",
      "type": "com.example.UserService",
      "hasChildren": true
    }
  ]
}
```

---

### set_variable

Modifies a variable's value during debugging.

**Use when:**
- Testing different values
- Fixing values to continue execution
- Exploring code paths

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `variable_path` | string | Yes | Path to variable |
| `value` | string | Yes | New value (as expression) |
| `session_id` | string | No | Session ID |
| `frame_index` | integer | No | Stack frame index (default: 0) |
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "set_variable",
    "arguments": {
      "variable_path": "userId",
      "value": "\"admin\""
    }
  }
}
```

**Example Response:**

```json
{
  "status": "set",
  "variable": "userId",
  "oldValue": "\"user-123\"",
  "newValue": "\"admin\"",
  "message": "Variable 'userId' set to \"admin\""
}
```

---

## Navigation Tools

### get_source_context

Gets source code around the current execution point or specified location.

**Use when:**
- Viewing code context without switching to IDE
- Understanding surrounding code

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `file_path` | string | No | File path (uses current location if omitted). Supports files inside JARs via the `!/` separator (e.g. `/path/to/lib-sources.jar!/com/example/Foo.kt`) |
| `line` | integer | No | Center line (uses current if omitted) |
| `context_lines` | integer | No | Lines above/below (default: 10) |
| `session_id` | string | No | Session ID |
| `project_path` | string | No | Project path |

**Example Request:**

```json
{
  "method": "tools/call",
  "params": {
    "name": "get_source_context",
    "arguments": {
      "context_lines": 5
    }
  }
}
```

**Example Response:**

```json
{
  "file": "/Users/dev/project/src/UserService.java",
  "startLine": 37,
  "endLine": 47,
  "currentLine": 42,
  "lines": [
    { "number": 37, "content": "    public User findUser(String userId) {", "isCurrent": false },
    { "number": 38, "content": "        logger.info(\"Finding user: {}\", userId);", "isCurrent": false },
    { "number": 39, "content": "", "isCurrent": false },
    { "number": 40, "content": "        User user = userRepository.findById(userId);", "isCurrent": false },
    { "number": 41, "content": "", "isCurrent": false },
    { "number": 42, "content": "        if (user == null) {", "isCurrent": true },
    { "number": 43, "content": "            throw new UserNotFoundException(userId);", "isCurrent": false },
    { "number": 44, "content": "        }", "isCurrent": false },
    { "number": 45, "content": "", "isCurrent": false },
    { "number": 46, "content": "        return user;", "isCurrent": false },
    { "number": 47, "content": "    }", "isCurrent": false }
  ],
  "breakpointsInView": [42]
}
```

---

## Evaluation Tools

### evaluate_expression

Evaluates an arbitrary expression in the current debug context and returns the result.

**Use when:**
- Inspecting computed values
- Calling methods to test behavior
- Checking conditions
- Running code snippets
- Computing complex expressions

**Parameters:**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `expression` | string | Yes | Expression to evaluate (e.g., `x`, `list.size()`, `a + b * 2`) |
| `session_id` | string | No | Session ID |
| `frame_index` | integer | No | Stack frame context (default: 0) |
| `project_path` | string | No | Project path |

**Safety modes:**

Configure at <kbd>Settings</kbd> > <kbd>Tools</kbd> > <kbd>Debugger MCP Server</kbd>.

| Mode | Behavior |
|------|----------|
| `Unrestricted` | No plugin-side filtering. Preserves previous behavior and allows any expression accepted by the debugger evaluator |
| `Default blocklist` | Blocks process execution, JVM termination, filesystem access, network access, reflection/access bypass, native code loading, and environment/system property access. Custom regex rules also apply |
| `Read-only` | Includes default blocklist and custom regex rules, then rejects assignments, increment/decrement operations, code fragments, constructors, and method calls that cannot be proven read-only |

Additional blocked regex patterns can be configured in settings. They apply in `Default blocklist` and `Read-only`, never in `Unrestricted`, and are matched after comments and string literals are removed.

**Example Request (simple):**

```json
{
  "method": "tools/call",
  "params": {
    "name": "evaluate_expression",
    "arguments": {
      "expression": "userId.length()"
    }
  }
}
```

**Example Request (method call):**

```json
{
  "method": "tools/call",
  "params": {
    "name": "evaluate_expression",
    "arguments": {
      "expression": "userRepository.count()"
    }
  }
}
```

**Example Response:**

```json
{
  "sessionId": "session_12345",
  "frameIndex": 0,
  "result": {
    "expression": "userId.length()",
    "value": "8",
    "type": "int",
    "hasChildren": false
  }
}
```

**Example Error Response:**

```json
{
  "sessionId": "session_12345",
  "frameIndex": 0,
  "result": {
    "expression": "nonExistentVar",
    "value": "",
    "type": "error",
    "hasChildren": false,
    "error": "Cannot resolve symbol 'nonExistentVar'"
  }
}
```

---

## Error Handling

### JSON-RPC Standard Errors

| Code | Name | When It Occurs |
|------|------|----------------|
| -32700 | Parse Error | Invalid JSON in request |
| -32600 | Invalid Request | Missing required JSON-RPC fields |
| -32601 | Method Not Found | Unknown JSON-RPC *method*. An unknown *tool* is not a protocol error — see Tool Failures below |
| -32602 | Invalid Params | Missing or invalid parameters |
| -32603 | Internal Error | Unexpected server error |

### Tool Failures

Tool failures are **not** JSON-RPC errors. A tool that fails returns a successful result whose
payload carries `isError: true` and a human-readable message in `content[0].text`, so the model
can read what went wrong and retry:

```json
{
  "jsonrpc": "2.0",
  "id": 1,
  "result": {
    "content": [{ "type": "text", "text": "Session must be paused to get variables" }],
    "isError": true
  }
}
```

The JSON-RPC `error` channel is reserved for protocol-level problems — malformed JSON, an
unparseable message, an unknown *method* (not an unknown tool).

Project resolution is the one failure that returns structured JSON in `content[0].text`, because
an agent that picked the wrong project needs the list of real ones to retry with:

```json
{ "error": "multiple_projects_open", "message": "...", "available_projects": [ ... ] }
```

`error` is one of `no_project_open`, `project_not_found` or `multiple_projects_open`.

### Handling Session State

Before calling tools that require a paused session (get_variables, evaluate, step_*, etc.), you can check the session state:

```json
{
  "method": "tools/call",
  "params": {
    "name": "get_debug_session_status",
    "arguments": {}
  }
}
```

If `state` is not `"paused"`, wait for a breakpoint to be hit or call `pause`.

### Typical Debugging Flow

1. **Set breakpoints** - Use `set_breakpoint` at points of interest
2. **Start debugging** - Use `start_debug_session` or `execute_run_configuration`
3. **Wait for pause** - Session pauses at breakpoint
4. **Inspect state** - Use `get_debug_session_status` for comprehensive view
5. **Evaluate/modify** - Use `evaluate_expression`, `get_variables`, `set_variable`
6. **Navigate** - Use `step_over`, `step_into`, `step_out`, or `resume_execution`
7. **Repeat** - Continue inspecting and stepping until issue found
8. **Clean up** - Use `stop_debug_session` and `remove_breakpoint`

---

## Troubleshooting

### Value shown as `<value not yet computed>`

A variable value of `<value not yet computed>` means the debuggee's `toString()` evaluation did not finish within the timeout. Re-run `get_variables` or evaluate the specific expression with `evaluate_expression` to get the value.
