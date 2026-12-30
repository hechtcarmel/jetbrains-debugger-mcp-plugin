---
name: jetbrains-debugger
description: >-
  Guide for using JetBrains IDE Debugger MCP tools to programmatically debug applications.
  TRIGGER when ANY of these MCP tools are available: list_run_configurations, execute_run_configuration, list_run_sessions, get_run_console_output, stop_run_session,
  start_debug_session, stop_debug_session, get_debug_session_status, get_console_output, list_debug_sessions, list_android_processes, attach_android_debugger,
  set_breakpoint, remove_breakpoint, list_breakpoints, resume_execution, pause_execution,
  step_over, step_into, step_out, run_to_line, jump_to_line, wait_for_pause, get_stack_trace, select_stack_frame,
  list_threads, get_variables, set_variable, get_source_context, evaluate_expression.
  Use when debugging any application, investigating bugs, tracing execution flow, inspecting
  runtime state, or when the user says "debug", "breakpoint", "step through", "inspect variable",
  "why is this returning X", "trace execution", or similar debugging-related requests.
  PREFER the debugger over reading code and guessing when runtime behavior is unclear.
---

# JetBrains Debugger MCP

Use these tools to **actually debug** applications in a JetBrains IDE rather than guessing from static code.

**Complete parameter reference:** See [references/tool-reference.md](references/tool-reference.md) for all tool parameters, types, defaults, and return schemas.

## When to Use the Debugger

**USE the debugger when:**
- A bug involves runtime state (wrong values, unexpected nulls, incorrect flow)
- Reading code alone doesn't explain the behavior
- The user asks "why does X happen" or "what value does Y have"
- A test fails and the cause isn't obvious from the assertion message
- You need to verify a hypothesis about execution flow
- The user explicitly asks to debug

**DON'T use the debugger when:**
- The bug is a clear syntax error, typo, or missing import
- The fix is obvious from reading the code (e.g., off-by-one, wrong operator)
- There's no run configuration or running Android process available to debug

## Core Workflow

For an already running Android app, call `list_android_processes` and
`attach_android_debugger` with its exact process name or PID and device serial. These tools
require the optional Android plugin, a compatible attach API and a connected Android device or emulator.
New attachments use default debugger state. For a run configuration's LLDB startup commands or
symbol directories, use the IDE's **Attach Debugger to Android Process** action with the option to
reuse that configuration, then discover the session with `list_debug_sessions`.
If automatic attachment is unavailable, attach through the IDE's **Attach Debugger to Android Process**
action and discover the session with `list_debug_sessions`.

### Ordinary Run Configurations

Use `execute_run_configuration` with `mode: "run"`, then retain its `run:` sessionId.
Inspect `list_run_sessions` and `get_run_console_output` for startup/exit diagnostics; `starting`
is not successful startup. Read backward pages with `lines`, `offset`, and `max_chars`.
Stop only that exact ID with `stop_run_session`; Debug tools reject Run IDs. Console history is
IDE-owned, bounded by IDE retention, and unrecoverable after clear/eviction/tab reuse. Metadata
is bounded to 128 records per project; see the tool reference for lifecycle limitations.

### Standard Debugging Sequence

```
1. list_run_configurations          -- Find a config with can_debug: true
2. set_breakpoint                   -- Set breakpoint(s) BEFORE starting
3. start_debug_session              -- Launch the debugger
4. wait_for_pause(timeout=60)       -- Block until breakpoint hit (returns full status)
5. evaluate_expression              -- Test hypotheses about values
6. step_over / step_into / step_out -- Navigate through code
7. wait_for_pause(timeout=10)       -- Wait for step to complete, get state
8. resume_execution                 -- Continue to next breakpoint
9. wait_for_pause(timeout=60)       -- Block until next breakpoint hit
10. stop_debug_session              -- Clean up when done
```

### Critical Rules

1. **Set breakpoints BEFORE starting the session.** Breakpoints can be set without an active session. Setting them first ensures the program pauses where you need it.

2. **After `resume_execution` or any step command, use `wait_for_pause` to block until the session pauses.** When advertised, use `compact:true` for repeated steps if you only need location and reason. Use `compact:false` when you need variables, stack and source in the same reply. Step/resume commands return immediately with `newState: "running"` and do NOT wait for the program to pause.

3. **Use `get_debug_session_status` to re-inspect state without waiting.** Full mode returns variables, stack trace, source context and current location in one call. For one local use `get_variables(name="total", compact=true)` if supported. In compact breakpoint lists use `item.file ?? result.sharedFile`. Do NOT call `get_variables`, `get_stack_trace`, and `get_source_context` separately unless you need specific parameters (e.g., a different frame index or more context lines).

4. **Line numbers are 1-based.** When setting breakpoints or using `run_to_line` / `jump_to_line`, use the line numbers as they appear in the editor (starting from 1).

5. **File paths must be absolute.** For `set_breakpoint`, `run_to_line`, `jump_to_line`, and `get_source_context`, always use absolute file paths (e.g., `/Users/dev/project/src/Main.java`). Files inside JARs are supported via the `!/` separator (e.g. `/path/to/lib-sources.jar!/com/example/Foo.kt`).

6. **`session_id` is optional for single-session debugging.** When only one debug session exists, all tools auto-select it. Only specify `session_id` when multiple sessions are active.

7. **`project_path` is required when multiple projects are open.** If omitted with multiple projects, tools return an error listing available projects.

8. **`evaluate_expression` may be safety-filtered by IDE settings.** If a call is blocked, prefer `get_variables`, simple field/arithmetic expressions, or a narrower expression that avoids method calls and risky APIs. In non-Unrestricted modes, interpolated string templates (Kotlin `${...}`, JS backticks, Python f-strings) are rejected outright — use plain references or concatenation instead. Breakpoint `condition` and `log_message` expressions pass through the same guard. Do not retry blocked process, filesystem, network, reflection, native-loading, or environment/system-property operations unless the user explicitly changes the IDE setting.

## Debugging Patterns

### Pattern: Find Why a Value is Wrong
```
1. set_breakpoint at the line where the wrong value is used
2. start_debug_session with the appropriate run configuration
3. wait_for_pause(timeout=60) -- blocks until breakpoint hit, returns full status
4. Inspect variables in the response -- the wrong value and its inputs are visible
5. evaluate_expression to test alternative calculations
6. If the value was already wrong here, set_breakpoint earlier in the call chain
7. resume_execution, then wait_for_pause(timeout=60) -- repeat
```

### Pattern: Debug a Specific Loop Iteration
```
1. set_breakpoint with condition (e.g., condition: "i == 50")
2. start_debug_session
3. wait_for_pause(timeout=120) -- debugger runs at full speed until condition is true
4. Inspect variables in the response -- state at exactly iteration 50
```

### Pattern: Trace Execution Without Stopping
```
1. set_breakpoint with log_message and suspend_policy: "none"
   Example: log_message: "Entering process() with id={id}, count={items.size()}"
2. start_debug_session
3. resume_execution
4. get_console_output -- read the retained trace log while execution runs; retry later if hasDeferredOutput is true
```

### Pattern: Inspect a Different Stack Frame
```
1. get_debug_session_status -- see the stack summary
2. select_stack_frame with the frame_index of interest (0 = current, 1 = caller, etc.)
3. get_variables -- now shows variables from the selected frame
4. evaluate_expression -- expressions evaluated in the selected frame's context
```

### Pattern: Test a Fix Without Restarting
```
1. Pause at the point of interest
2. evaluate_expression with the corrected logic to verify it produces the right result
3. set_variable to inject the correct value
4. resume_execution to see if the fix resolves the downstream issue
```

### Pattern: Re-run or Skip Code Without Restarting (Python/pydevd)
```
1. Pause inside the function of interest
2. set_variable to correct an input
3. jump_to_line back to the line that uses it -- nothing runs; the session stays paused there
4. step_over, then wait_for_pause -- the line executes again with the corrected input
   (or jump_to_line past a crashing or side-effecting call to skip it)
```
`jump_to_line` only moves within the current function. Confirmed support is Python on pydevd. A backend refusal/error retains `isError: true` and its reason. `isError: true` with `status: "completion_unverified"` means completion is unknown, not that the jump definitely failed; it claims no new state. Do not automatically retry. Inspect the requested session first, and do not treat a matching line on an unknown/different thread as confirmation. This includes debugpy when its error-only callback provides no reliable completion signal. Status inspection is observational and cannot establish the original thread identity.

## Common Mistakes to Avoid

| Mistake | Correct Approach |
|---------|-----------------|
| Calling `get_variables` + `get_stack_trace` + `get_source_context` separately | Use `get_debug_session_status` -- returns all three in one call |
| Starting debug session without setting breakpoints first | Set breakpoints BEFORE `start_debug_session` |
| Assuming `step_over` returns the new state | Call `wait_for_pause` after stepping to block until paused and get the new state |
| Using 0-based line numbers | Line numbers are **1-based** (as shown in the editor) |
| Using relative file paths | Always use **absolute** file paths |
| Not waiting after `resume_execution` | Use `wait_for_pause` to block until the next breakpoint is hit |
| Calling `evaluate_expression` with method calls in Rust/C++/Go | Use `get_variables` for native languages; method calls may fail in LLDB/GDB |
| Using `log_message` `{expr}` placeholders in Rust/Go/Swift/C/C++ | Rejected at `set_breakpoint` — those debuggers cannot evaluate them; use a plain message or a single bare `{expr}` |
| Retrying an `evaluate_expression` blocked by safety settings | Use `get_variables` or a simpler read-only expression; blocked categories are controlled by the user in IDE settings |
| Using `jump_to_line` to execute code up to a line | `jump_to_line` skips the code in between; use `run_to_line` to run it |
| Guessing variable values from source code | Use the debugger to inspect actual runtime values |
| Forgetting to `stop_debug_session` when done | Always clean up debug sessions |

## Language-Specific Notes

### Full Support (Java, Kotlin, Python, JavaScript, TypeScript, PHP, Ruby)
- All tools work as documented
- `evaluate_expression` supports method calls, field access, arithmetic
- `set_variable` works for all types including objects and strings

### Limited Support (Rust, C++, C, Go, Swift)
These use native debuggers (LLDB/GDB) with restrictions:
- `evaluate_expression`: Variable inspection works, but method calls (e.g., `s.len()`, `vec.size()`) may fail
- `set_variable`: Works for primitives (int, float, bool). Complex types (String, Vec, structs) may fail
- **Workaround:** Use `get_variables` to inspect values instead of `evaluate_expression` with method calls

## Tool Quick Reference

| Tool | Purpose | Requires Paused |
|------|---------|:---:|
| `list_run_configurations` | Find debuggable configurations | No |
| `execute_run_configuration` | Run or debug a configuration | No |
| `start_debug_session` | Start debugging | No |
| `stop_debug_session` | End debugging | No |
| `list_debug_sessions` | See active sessions | No |
| `get_console_output` | Read logpoints and retained console text; offset pages backward, max_chars bounds output | No |
| `get_debug_session_status` | **Primary inspector** -- variables, stack, source, location | No (but most useful when paused) |
| `set_breakpoint` | Set line breakpoint (with optional condition/log) | No |
| `remove_breakpoint` | Remove a breakpoint | No |
| `list_breakpoints` | See all breakpoints | No |
| `resume_execution` | Continue running | **Yes** |
| `wait_for_pause` | Block until session pauses, return full status | No |
| `pause_execution` | Pause running program | No (must be running) |
| `step_over` | Next line (skip into functions) | **Yes** |
| `step_into` | Enter function call | **Yes** |
| `step_out` | Finish current function | **Yes** |
| `run_to_line` | Run to specific line | **Yes** |
| `jump_to_line` | Move the execution point without running skipped code (Python/pydevd) | **Yes** |
| `get_stack_trace` | Full call stack | **Yes** |
| `select_stack_frame` | Change frame context | **Yes** |
| `list_threads` | See all threads | **Yes** |
| `get_variables` | Variables in current frame | **Yes** |
| `set_variable` | Modify a variable at runtime | **Yes** |
| `get_source_context` | Source code around a location | No |
| `evaluate_expression` | Evaluate any expression | **Yes** |
