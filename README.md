# Debugger MCP Server

[![Build](https://github.com/hechtcarmel/jetbrains-debugger-mcp-plugin/actions/workflows/build.yml/badge.svg)](https://github.com/hechtcarmel/jetbrains-debugger-mcp-plugin/actions/workflows/build.yml)
[![codecov](https://codecov.io/gh/hechtcarmel/jetbrains-debugger-mcp-plugin/branch/main/graph/badge.svg)](https://codecov.io/gh/hechtcarmel/jetbrains-debugger-mcp-plugin)
[![Version](https://img.shields.io/jetbrains/plugin/v/29233.svg)](https://plugins.jetbrains.com/plugin/29233)
[![Downloads](https://img.shields.io/jetbrains/plugin/d/29233.svg)](https://plugins.jetbrains.com/plugin/29233)

A JetBrains IDE plugin that exposes an **MCP (Model Context Protocol) server**, giving AI coding assistants full programmatic control over the debugger. Set breakpoints, step through code, inspect variables, and evaluate expressions—all driven autonomously by your AI assistant.

**Verified in CI** (IntelliJ Plugin Verifier): IntelliJ IDEA, PyCharm, WebStorm, GoLand. **Community-tested**: RustRover, Android Studio, PhpStorm
**May work** (untested): RubyMine, CLion, DataGrip

[!["Buy Me A Coffee"](https://www.buymeacoffee.com/assets/img/custom_images/orange_img.png)](https://www.buymeacoffee.com/hechtcarmel)

<!-- Plugin description -->
**Debugger MCP Server** gives AI coding assistants complete control over the IDE's debugger through the Model Context Protocol (MCP). Let your AI assistant debug code autonomously—from setting breakpoints to inspecting variables to stepping through execution.

### Features

**Debug Session Management**
- **Start/Stop Sessions** - Launch run configurations in debug mode
- **Android Process Attachment** - Discover and attach to running Android apps (optional Android plugin)
- **Rich Status** - Get comprehensive state in a single call (variables, stack, source context)
- **Multi-Session Support** - Manage multiple concurrent debug sessions

**Breakpoint Management**
- **Line Breakpoints** - Set breakpoints at any valid location
- **Conditional Breakpoints** - Add conditions that must be true to pause
- **Tracepoints** - Log messages without pausing execution
- **Run Lifecycle** - Discover ordinary Run sessions, retain startup/exit diagnostics, and stop the exact requested process
- **Console Output** - Read logpoint results and retained Run/Debug console text with bounded pagination and exact session selection

**Execution Control**
- **Step Over/Into/Out** - Navigate through code line by line
- **Resume & Pause** - Control execution flow
- **Run to Line** - Continue execution until a specific line
- **Jump to Line** - Move the execution point without running the code in between (Python/pydevd)

**Variable Inspection**
- **View Variables** - Inspect local variables, arguments, and object fields
- **Modify Values** - Change variable values during debugging

**Expression Evaluation**
- **Evaluate Expressions** - Run arbitrary expressions in the current context
- **Code Fragments** - Execute multi-line code snippets
- **Safety Controls** - Choose unrestricted evaluation, a default risky-operation blocklist, or conservative read-only checks with optional custom regex block rules

**Stack & Thread Navigation**
- **Stack Traces** - View the complete call stack with source locations
- **Frame Selection** - Switch context to any stack frame
- **Thread Listing** - See all threads and their states

**Companion Skill**
- **AI Debugging Guidance** - Bundled companion skill teaches AI agents optimal debugger tool usage
- **One-Click Install** - Install to `.claude/skills/` or export as `.skill`/`.zip`

### Why Use This Plugin?

Unlike manual debugging, this plugin enables:
- **Autonomous AI Debugging** - Your AI assistant can debug code without human intervention
- **Rich Context in Single Calls** - Get variables, stack, and source in one request
- **Programmatic Breakpoint Control** - Set conditional breakpoints with complex expressions
- **Cross-IDE Compatibility** - Works with any JetBrains IDE that supports XDebugger
- **30 Comprehensive Tools** - Full debugging capability through MCP
- **Configurable Server** - IDE-specific ports with customizable host binding

Perfect for AI-assisted development workflows where you want your assistant to investigate bugs, validate fixes, or explore code behavior autonomously.
<!-- Plugin description end -->

## Table of Contents

- [Installation](#installation)
- [Quick Start](#quick-start)
- [Client Configuration](#client-configuration)
- [Available Tools](#available-tools)
- [Multi-Project Support](#multi-project-support)
- [Tool Window](#tool-window)
- [Error Codes](#error-codes)
- [Settings](#settings)
- [Requirements](#requirements)
- [Contributing](#contributing)

## Installation

### Using the IDE built-in plugin system

<kbd>Settings/Preferences</kbd> > <kbd>Plugins</kbd> > <kbd>Marketplace</kbd> > <kbd>Search for "Debugger MCP Server"</kbd> > <kbd>Install</kbd>

### Using JetBrains Marketplace

Go to [JetBrains Marketplace](https://plugins.jetbrains.com/plugin/29233) and install it by clicking the <kbd>Install to ...</kbd> button.

### Manual Installation

Download the latest version from the [JetBrains Marketplace versions page](https://plugins.jetbrains.com/plugin/29233/versions) and install it manually:
<kbd>Settings/Preferences</kbd> > <kbd>Plugins</kbd> > <kbd>⚙️</kbd> > <kbd>Install plugin from disk...</kbd>

## Quick Start

1. **Install the plugin** and restart your JetBrains IDE
2. **Open a project** - the MCP server starts automatically on an IDE-specific port
3. **Find your IDE port**: <kbd>Settings</kbd> > <kbd>Tools</kbd> > <kbd>Debugger MCP Server</kbd> (each IDE has a unique default port, e.g., 29190 for IntelliJ IDEA)
4. **Configure your AI assistant** with the server URL: `http://127.0.0.1:{PORT}/debugger-mcp/streamable-http`
5. **Use the tool window** (bottom panel: "Debugger MCP Server") to copy configuration or monitor commands

### Using the "Install on Coding Agents" Button

The easiest way to configure your AI assistant:
1. Open the "Debugger MCP Server" tool window (bottom panel)
2. Click the prominent **"Install on Coding Agents"** button on the right side of the toolbar
3. A popup appears with three sections:
   - **Install Now** - For Claude Code CLI and Codex CLI: Runs the installation command automatically
   - **Copy Configuration** - For other clients (Gemini CLI, Cursor, etc.): Copies the JSON config to your clipboard
   - **Generic MCP Config** - Streamable HTTP or Legacy SSE configuration for any MCP client
4. For "Copy Configuration" clients, paste the config into the appropriate config file

## Example Workflow

Just tell your AI assistant:

> "Debug the calculateTotal function—set a breakpoint at line 42, run the tests in debug mode, and show me the variable values when it pauses."

Or for more complex debugging:

> "There's a bug in UserService. Set a breakpoint at line 42, run the tests in debug mode, and when it breaks, show me the stack trace and all local variables."

## Client Configuration

### Claude Code (CLI)

The easiest way is to use the **"Install on Coding Agents"** button in the IDE's tool window—it generates the correct command with your IDE-specific server name and port.

Or run this command manually in your terminal (replace `<ide>-debugger` and port with your IDE's values):

```bash
claude mcp add --transport http intellij-debugger http://127.0.0.1:29190/debugger-mcp/streamable-http --scope user
```

**IDE-specific server names and default ports:**

| IDE | Server Name | Default Port |
|-----|-------------|-------------|
| IntelliJ IDEA | `intellij-debugger` | 29190 |
| Android Studio | `android-studio-debugger` | 29191 |
| PyCharm | `pycharm-debugger` | 29192 |
| WebStorm | `webstorm-debugger` | 29193 |
| GoLand | `goland-debugger` | 29194 |
| PhpStorm | `phpstorm-debugger` | 29195 |
| RubyMine | `rubymine-debugger` | 29196 |
| CLion | `clion-debugger` | 29197 |
| RustRover | `rustrover-debugger` | 29198 |
| DataGrip | `datagrip-debugger` | 29199 |
| Aqua | `aqua-debugger` | 29200 |
| DataSpell | `dataspell-debugger` | 29201 |
| Rider | `rider-debugger` | 29202 |

Options:
- `--scope user` - Adds globally for all projects
- `--scope project` - Adds to current project only

To remove: `claude mcp remove intellij-debugger` (use your IDE's name)

### Codex CLI

The easiest way is to use the **"Install on Coding Agents"** button in the IDE's tool window—it generates the correct command with your IDE-specific server name and port.

Or run this command manually in your terminal (replace `<ide>-debugger` and port with your IDE's values):

```bash
codex mcp add intellij-debugger --url http://127.0.0.1:29190/debugger-mcp/streamable-http
```

To remove: `codex mcp remove intellij-debugger` (use your IDE's name)

### Gemini CLI

Add to `~/.gemini/settings.json`:

```json
{
  "mcpServers": {
    "intellij-debugger": {
      "httpUrl": "http://127.0.0.1:29190/debugger-mcp/streamable-http"
    }
  }
}
```

### Cursor

Add to `.cursor/mcp.json` in your project root or `~/.cursor/mcp.json` globally:

```json
{
  "mcpServers": {
    "intellij-debugger": {
      "url": "http://127.0.0.1:29190/debugger-mcp/streamable-http"
    }
  }
}
```

### Windsurf

Add to `~/.codeium/windsurf/mcp_config.json`:

```json
{
  "mcpServers": {
    "intellij-debugger": {
      "serverUrl": "http://127.0.0.1:29190/debugger-mcp/streamable-http"
    }
  }
}
```

### VS Code (Generic MCP)

```json
{
  "mcp.servers": {
    "intellij-debugger": {
      "url": "http://127.0.0.1:29190/debugger-mcp/streamable-http"
    }
  }
}
```

> **Note**: Replace `intellij-debugger` and the port with your IDE's server name and default port (see table above).

> **Note**: The port can be changed in <kbd>Settings</kbd> > <kbd>Tools</kbd> > <kbd>Debugger MCP Server</kbd>.

## Smaller debugger replies

Use `wait_for_pause` with `{"timeout":30,"compact":true}` to see where execution stopped. Ask
`get_variables` for `{"name":"total","compact":true}` or request the full state with
`get_debug_session_status` and `{"compact":false}`. When you know you need the full context, get it
directly from `wait_for_pause` in full mode.

Seven inspection tools accept `compact`. The [tool reference](USAGE.md#compact-inspection) covers
the IDE preference, paging, and how to read shared breakpoint paths. The [token audit](docs/token-audit.md)
includes per-tool measurements, sample sessions and reproduction steps.

## Available Tools

The plugin provides **30 MCP tools** organized by category:

### Run Configuration Tools

| Tool | Description |
|------|-------------|
| `list_run_configurations` | List all available run configurations in the project |
| `execute_run_configuration` | Execute a run configuration in debug or run mode |
| `list_run_sessions` | List tracked ordinary Run sessions and their lifecycle status |
| `stop_run_session` | Stop only the process owned by the selected Run session |
| `get_run_console_output` | Read a bounded page from the selected Run session’s retained console |

### Debug Session Tools

| Tool | Description |
|------|-------------|
| `list_debug_sessions` | List all active debug sessions with state and metadata |
| `list_android_processes` | List running Android processes with device serial, PID and process name |
| `attach_android_debugger` | Attach the Android debugger to a running Android app process without a chooser |
| `start_debug_session` | Start a new debug session for a run configuration |
| `stop_debug_session` | Stop/terminate a debug session |
| `get_debug_session_status` | Get comprehensive status (variables, stack, source) in one call |
| `get_console_output` | Read retained console output, including logpoints, while running or paused |

For an already running Android app, call `list_android_processes`, then call
`attach_android_debugger` with `process_name` or `process_id` and, when needed, `device_serial`:

```json
{"process_name": "com.example.app", "device_serial": "emulator-5554"}
```

This uses the Android debugger directly without
installing or launching the app. Names match exactly, including `:subprocess` suffixes. Multiple
matches return an error with candidate processes. Attachment requires the Android plugin and
defaults to its Java/Kotlin debugger. Android support is optional: a missing or incompatible Android
plugin returns a tool error while other tools remain available. If automatic attachment is
unavailable, attach through the IDE's **Attach Debugger to Android Process** action and use
`list_debug_sessions` to discover the session. Process attachment on other platforms is not
currently supported.

New attachments use default debugger state and do not inherit a run configuration's LLDB startup
commands or symbol directories. An existing matching debug session in the same project may be
reused. To apply native debugger settings from a run configuration, use the IDE's
[Attach Debugger to Android Process](https://developer.android.com/studio/debug#attach-debugger)
workflow and select the option to reuse that configuration.

### Breakpoint Tools

| Tool | Description |
|------|-------------|
| `list_breakpoints` | List all breakpoints with optional filtering |
| `set_breakpoint` | Set a line breakpoint with condition, log message, suspend policy |
| `remove_breakpoint` | Remove a breakpoint by ID or location |

### Execution Control Tools

| Tool | Description |
|------|-------------|
| `resume_execution` | Resume paused execution |
| `pause_execution` | Pause running execution |
| `step_over` | Step over to next line (without entering methods) |
| `step_into` | Step into method calls |
| `step_out` | Step out of current method |
| `run_to_line` | Continue execution until a specific line |
| `jump_to_line` | Move the paused execution point to another line without running the code in between (Python/pydevd) |
| `wait_for_pause` | Block until the session pauses (breakpoint, step, manual) and return full or compact status |

`jump_to_line` has confirmed completion support on Python/pydevd. A debugger refusal or error retains `isError: true` and its reason. Unknown completion (including debugpy) returns `isError: true`, `status: "completion_unverified"`, and no `newState`; the jump may have happened, may be pending, or may not have been applied. Do not automatically retry. Inspect the requested session with `get_debug_session_status` before deciding what to do next. Status inspection is observational and cannot establish the original thread identity. See [completion reporting](USAGE.md#jump_to_line).

### Stack & Thread Tools

| Tool | Description |
|------|-------------|
| `get_stack_trace` | Get current call stack with file/line/method info |
| `select_stack_frame` | Change debugger context to a different stack frame |
| `list_threads` | List all threads with state information |

### Variable Tools

| Tool | Description |
|------|-------------|
| `get_variables` | Get all variables visible in current stack frame |
| `set_variable` | Modify a variable's value during debugging |

### Navigation Tools

| Tool | Description |
|------|-------------|
| `get_source_context` | Get source code around current execution point |

### Evaluation Tools

| Tool | Description |
|------|-------------|
| `evaluate_expression` | Evaluate an expression or code fragment in debug context |

Read tracepoint results with `get_console_output` after setting `log_message` and `suspend_policy: "none"`. It returns the newest 100 retained lines by default; `offset` pages backward, and `max_chars` bounds large lines. If `hasDeferredOutput` is true, read again after the IDE renders the queued text. Output is limited to the IDE console buffer; this tool does not retain cleared/evicted output or read plain Run configurations and terminals.

> **Note**: For detailed tool documentation with parameters, examples, and response formats, see [USAGE.md](USAGE.md).

## Multi-Project Support

When multiple projects are open in a single IDE window, you must specify which project to use with the `project_path` parameter:

```json
{
  "name": "set_breakpoint",
  "arguments": {
    "project_path": "/Users/dev/myproject",
    "file_path": "/Users/dev/myproject/src/Main.java",
    "line": 42
  }
}
```

If `project_path` is omitted:
- **Single project open**: That project is used automatically
- **Multiple projects open**: An error is returned with the list of available projects

## Tool Window

The plugin adds a "Debugger MCP Server" tool window (bottom panel) that shows:

- **Server Status**: Running indicator with server URL and port
- **Agent Rule Tip**: Copy a rule for your AI agent's config to prefer debugger MCP tools
- **Project Name**: Currently active project
- **Command History**: Log of all MCP tool calls with:
  - Timestamp
  - Tool name
  - Status (Success/Error/Pending)
  - Parameters and results (expandable)
  - Execution duration
- **Filters**: Filter history by tool name, status, or search text

### Tool Window Actions

| Action                       | Description                                                              |
|------------------------------|--------------------------------------------------------------------------|
| Refresh                      | Refresh server status and command history                                |
| Copy URL                     | Copy the MCP server URL to clipboard                                     |
| Clear History                | Clear the command history                                                |
| Export History               | Export history to JSON file                                              |
| Settings                     | Open settings                                                            |
| Star/Report Issues           | Link to GitHub repository                                                |
| Try IDE Index MCP Server     | Link to companion plugin                                                 |
| Buy Me a Coffee              | Support the developer                                                    |
| **Get Companion Skill**      | Install or export the companion AI skill for enhanced debugging guidance |
| **Install on Coding Agents** | Install MCP server on AI assistants (prominent button on right)          |

## Error Codes

### JSON-RPC Standard Errors

| Code | Name | Description |
|------|------|-------------|
| -32700 | Parse Error | Failed to parse JSON-RPC request |
| -32600 | Invalid Request | Invalid JSON-RPC request format |
| -32601 | Method Not Found | Unknown method name |
| -32602 | Invalid Params | Invalid or missing parameters |
| -32603 | Internal Error | Unexpected internal error |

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

## Settings

Configure the plugin at <kbd>Settings</kbd> > <kbd>Tools</kbd> > <kbd>Debugger MCP Server</kbd>:

| Setting | Default | Description |
|---------|---------|-------------|
| Server Host | 127.0.0.1 | Bind address for the MCP server. Use `127.0.0.1` for localhost only, `0.0.0.0` for all interfaces, or a custom IP |
| Server Port | IDE-specific | Each IDE has a unique default port (e.g., 29190 for IntelliJ, 29192 for PyCharm). Range: 1024-65535 |
| Use compact inspection results by default for all clients | Off | Changes the default for seven tools. An explicit `compact` argument wins. |
| Exposed tools | All enabled | Choose individual tools to expose. Changes apply to existing connections; clients that cache tools may need to refresh or reconnect. Calls already in progress continue. |
| Max History Size | 1000 | Maximum number of commands to keep in history |
| Evaluate Expression Safety Mode | Unrestricted | Controls plugin-side filtering before `evaluate_expression` reaches the debugger evaluator. `Unrestricted` preserves previous behavior. `Default blocklist` blocks built-in risky categories. `Read-only` also rejects mutation syntax and method calls that cannot be proven read-only |
| Additional blocked regex patterns | None | Optional custom deny rules for `evaluate_expression`. They apply in `Default blocklist` and `Read-only`, never in `Unrestricted`, and match expression text after comments and string literals are removed |

### Evaluate Expression Safety

`evaluate_expression` is powerful because IDE debuggers can call methods and run code in the debugged process. The safety setting is a best-effort guardrail, not a sandbox.

- **Unrestricted** - No plugin-side filtering. Expressions may call methods, mutate state, access files/network, or run any operation accepted by the debugger.
- **Default blocklist** - Blocks common high-risk categories: process execution, JVM termination, filesystem access, network access, reflection/access bypass, native code loading, and environment/system property access. Custom regex rules also apply.
- **Read-only** - Includes the default blocklist and custom regex rules, then rejects assignments, increment/decrement operations, code fragments, constructors, and method calls that cannot be proven read-only.

Custom regex rules are additional blocked patterns. They do not replace the built-in restrictions.

## Requirements

- **JetBrains IDE** 2025.2 or later (any IDE based on IntelliJ Platform)
- **JVM** 21 or later
- **MCP Protocol** negotiated per client, from 2024-11-05 up to 2025-11-25, over the official MCP Kotlin SDK

### Supported IDEs

**Verified in CI** (IntelliJ Plugin Verifier): IntelliJ IDEA, PyCharm, WebStorm, GoLand. **Community-tested**: RustRover, Android Studio, PhpStorm
**May work** (untested): RubyMine, CLion, DataGrip, Aqua, DataSpell, Rider

## Architecture

The plugin runs an embedded Ktor CIO server on an IDE-specific port and supports **three MCP transports**.
The protocol itself — JSON-RPC framing, the `initialize` handshake, version negotiation, session
lifecycle and batching — is handled by the official
[MCP Kotlin SDK](https://github.com/modelcontextprotocol/kotlin-sdk); the plugin owns only the
routes, the loopback-Origin guard, and the debugger tools themselves.

### Streamable HTTP Transport (Primary)

```
AI Assistant ──────► POST /debugger-mcp/streamable-http   (JSON-RPC with Mcp-Session-Id header)
                     ◄── JSON-RPC response                (immediate HTTP response)
             ──────► GET /debugger-mcp/streamable-http    (server → client event stream)
                     ◄── event: message                   (notifications, progress)
             ──────► DELETE /debugger-mcp/streamable-http  (session termination)
```

### Legacy HTTP+SSE Transport

```
AI Assistant ──────► GET /debugger-mcp/sse           (establish SSE stream)
                     ◄── event: endpoint             (receive POST URL with sessionId)
             ──────► POST /debugger-mcp?sessionId=x  (JSON-RPC requests)
                     ◄── HTTP 202 Accepted
                     ◄── event: message              (JSON-RPC response via SSE)
```

### Stateless HTTP (Convenience)

```
AI Assistant ──────► POST /debugger-mcp              (JSON-RPC requests, no session)
                     ◄── JSON-RPC response           (immediate HTTP response)
```

This approach:
- **Modern clients** - Streamable HTTP with session management and a server → client event stream
- **Legacy clients** - Full HTTP+SSE transport for pre-2025 clients
- **Protocol version** is negotiated per client, from `2024-11-05` up to `2025-11-25`
- **Simple clients** - Stateless HTTP for quick request/response without sessions
- Each IDE gets a unique default port to avoid conflicts when multiple IDEs run simultaneously
- Works with any MCP-compatible client
- Supports CORS for browser-based clients

## Contributing

Contributions are welcome! See [CONTRIBUTING.md](CONTRIBUTING.md) for the build/test quickstart
and the project-specific tripwires (JDK 21, `pumpingEdt`, golden-contract regeneration). For
security concerns, see [SECURITY.md](SECURITY.md). In short:

1. Fork the repository
2. Create a feature branch
3. Make your changes
4. Run tests: `./gradlew test`
5. Submit a pull request

### Development Setup

```bash
# Build the plugin
./gradlew build

# Run IDE with plugin installed
./gradlew runIde

# Run tests
./gradlew test

# Run plugin verification
./gradlew runPluginVerifier
```

## License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.

---

Plugin based on the [IntelliJ Platform Plugin Template](https://github.com/JetBrains/intellij-platform-plugin-template).
