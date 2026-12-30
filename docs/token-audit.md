# Debugger MCP token audit

Compared with [main at 53fd660](https://github.com/hechtcarmel/jetbrains-debugger-mcp-plugin/commit/53fd660a08015151eda9eb9f5f64a844b4cdae88),
the 30-tool discovery response shrank **26% in tokens and 29% in bytes**. This saving applies to
all clients fetching the manifest. Smaller inspection replies require an explicit choice. See
[compact inspection and paging](../USAGE.md#compact-inspection) for requests and migration.

## Measured through Streamable HTTP

The IntelliJ IDEA Community 2025.2.6 test fixture initialized a real plugin server on loopback.
The test set 30 line breakpoints in one generated Java file through `tools/call`. It then listed
the same file in both modes and checked all returned IDs and paths against the originals.

| Capture | Tokens before → after | UTF-8 response body bytes before → after |
|---|---:|---:|
| Entire `tools/list` response | 8,346 → 6,148 | 39,290 → 28,014 |
| 30 breakpoints, full → compact | 4,283 → 1,410 | 23,962 → 7,426 |

The breakpoint token count covers just the decoded text block (11,413 → 3,413 bytes).
The temporary directory and UUIDs change each run. Long absolute paths repeated 30 times
explain much of this **67%** reduction. A shorter fixed path yielded **51%** in the repeatable
fixture below. Mixed-file pages omit optional defaults but retain individual paths, so savings
are smaller. The Rider user's estimates of roughly 170 tokens per item and 4,100 for 30 items
motivated this test. Their tokenizer, project, client formatting and distribution of files were
unknown. This test does not reproduce a Rider session.

The manifest measurement tokenizes the entire response as a diagnostic. A second projection
keeps only name, description and input schema per tool, yielding **5,632 → 3,705 tokens**.
These are two ways of measuring discovery, never additive. A host can cache definitions, load
only selected tools, reformat them, or expose output schemas separately. Neither number predicts
a specific host's billing.

## Protocol and compatibility

The [MCP tools specification](https://modelcontextprotocol.io/specification/2025-11-25/server/tools#structured-content)
requires successful structured output to match a declared output schema and recommends including
the JSON text for older consumers. The [TypeScript SDK client](https://github.com/modelcontextprotocol/typescript-sdk/blob/v1.x/src/client/index.ts)
checks the structured result against the advertised schema. The [OpenAI Agents Python adapter](https://github.com/openai/openai-agents-python/blob/main/src/agents/mcp/util.py)
chooses structured output when requested and available on success, otherwise reading content.
This is a source review. It gives no basis for counting both copies as model input in every client.

Both representations remain in each successful JSON result. The tests compare parsed text with
structured content. The audit script checks the five schemas, original input constraints, tool
names, annotations and byte equality of **all 30 full-mode fixtures** against the base build.
Only the seven tools advertising `compact` use the alternate encoder when requested. Required
`hasChildren`, explicit breakpoint enablement and run/debug capabilities survive false or default
values. Full results still include the legacy zero placeholder for unavailable hit counts.
The optional `sharedFile` key is absent in full mode. The three mode-dependent status inputs
describe their defaults in prose to avoid clients injecting a static full-mode value on compact
calls. Existing calls use the same defaults until an operator explicitly changes the IDE preference.

### Example

For a page with two entries in the same file, the first full entry looks like this. IDs here
are abbreviated for readability only.

```json
{"id":"a","type":"line","file":"/work/Cart.java","line":42,"enabled":true,"condition":null,"logMessage":null,"suspendPolicy":"all","hitCount":0,"temporary":false,"exceptionClass":null,"caught":null,"uncaught":null}
```

The compact page retains the condition and the disabled state of the second entry.

```json
{"breakpoints":[{"id":"a","type":"line","line":42,"enabled":true,"suspendPolicy":"all"},{"id":"b","type":"line","line":58,"enabled":false,"condition":"n > 2","suspendPolicy":"all"}],"totalCount":2,"enabledCount":1,"sharedFile":"/work/Cart.java"}
```

## Repeatable measurements

Each definition is one serialized tool object from the HTTP response. Each reply uses the actual
Kotlin model, plugin serializer and SDK result with a numeric ID 1 JSON-RPC envelope. Count the
decoded JSON text once with tiktoken 0.12.0 `o200k_base`. Bytes include both representations,
escaping and the envelope, excluding HTTP headers, compression and transport framing.
The table compares original full mode with compact mode where supported. Unchanged rows are
intentional. The larger definitions for three lists pay for discovery of filtering and paging.

`TokenAuditTest` supplies deterministic synthetic examples, including 30 line breakpoints,
30 integer locals, 50 mapped frames, 40 threads, 20 configurations, 20 Android processes,
100 console lines, and a paused status with 10 frames, 11 source lines and all locals.
These are serialization fixtures. They model independent successes across different backends.
The comparison holds cardinality constant except for the explicitly omitted status sections.
No extra savings from paging, exact-match filters or lower stack limits are assumed.

| Tool | Definition tokens | Definition bytes | Reply tokens | Reply bytes |
|---|---:|---:|---:|---:|
| `attach_android_debugger` | 355 → 213 | 1811 → 1011 | 73 → 73 | 658 → 658 |
| `evaluate_expression` | 333 → 168 | 1536 → 786 | 59 → 59 | 458 → 458 |
| `execute_run_configuration` | 235 → 165 | 1110 → 774 | 46 → 46 | 422 → 422 |
| `get_console_output` | 640 → 457 | 3093 → 2108 | 765 → 765 | 5591 → 5591 |
| `get_debug_session_status` | 755 → 647 | 3417 → 2780 | 2098 → 166 | 16996 → 1310 |
| `get_run_console_output` | 333 → 220 | 1568 → 1017 | 830 → 830 | 6055 → 6055 |
| `get_source_context` | 324 → 203 | 1525 → 933 | 263 → 263 | 2240 → 2240 |
| `get_stack_trace` | 391 → 315 | 1777 → 1385 | 3243 → 2048 | 29164 → 18422 |
| `get_variables` | 341 → 322 | 1629 → 1439 | 1030 → 576 | 7834 → 4626 |
| `jump_to_line` | 481 → 235 | 2288 → 1113 | 64 → 64 | 554 → 554 |
| `list_android_processes` | 171 → 121 | 881 → 612 | 586 → 586 | 4722 → 4722 |
| `list_breakpoints` | 119 → 180 | 577 → 824 | 2766 → 1343 | 19298 → 7286 |
| `list_debug_sessions` | 118 → 87 | 563 → 409 | 86 → 86 | 604 → 604 |
| `list_run_configurations` | 113 → 152 | 557 → 712 | 812 → 492 | 7300 → 4280 |
| `list_run_sessions` | 170 → 105 | 842 → 497 | 70 → 70 | 604 → 604 |
| `list_threads` | 131 → 161 | 628 → 743 | 1278 → 723 | 9478 → 5356 |
| `pause_execution` | 139 → 102 | 668 → 480 | 45 → 45 | 404 → 404 |
| `remove_breakpoint` | 131 → 112 | 596 → 504 | 39 → 39 | 358 → 358 |
| `resume_execution` | 136 → 102 | 681 → 481 | 45 → 45 | 410 → 410 |
| `run_to_line` | 247 → 173 | 1133 → 795 | 62 → 62 | 546 → 546 |
| `select_stack_frame` | 170 → 134 | 806 → 625 | 106 → 106 | 902 → 902 |
| `set_breakpoint` | 428 → 294 | 1915 → 1297 | 68 → 68 | 582 → 582 |
| `set_variable` | 283 → 152 | 1288 → 735 | 59 → 59 | 450 → 450 |
| `start_debug_session` | 137 → 114 | 695 → 561 | 65 → 65 | 584 → 584 |
| `step_into` | 142 → 104 | 664 → 473 | 47 → 47 | 406 → 406 |
| `step_out` | 132 → 99 | 639 → 451 | 50 → 50 | 440 → 440 |
| `step_over` | 145 → 103 | 690 → 485 | 47 → 47 | 406 → 406 |
| `stop_debug_session` | 133 → 105 | 631 → 493 | 41 → 41 | 350 → 350 |
| `stop_run_session` | 164 → 120 | 784 → 557 | 40 → 40 | 350 → 350 |
| `wait_for_pause` | 931 → 665 | 4223 → 2859 | 2110 → 178 | 17126 → 1440 |

| Workflow | Reply tokens | Reply bytes |
|---|---:|---:|
| Inventory twice | 5571 → 2725 | 38954 → 14930 |
| Launch and inspect | 3114 → 862 | 26050 → 7344 |
| Five step/stop cycles | 10785 → 1125 | 87660 → 9230 |
| Inspect caller | 5657 → 3453 | 47378 → 29306 |
| Recheck state three times | 6294 → 498 | 50988 → 3930 |
| Read console twice | 1530 → 1530 | 11182 → 11182 |
| Five cycles, full last stop | 10785 → 3057 | 87660 → 24916 |

Workflows sum individual replies only. No discovery cost, input arguments, model messages,
caching or retries are included. Inventory measures two same-sized lists around one removal.
Launch uses configuration discovery, a breakpoint, start, wait and evaluation. Caller inspection
uses threads, stack, frame selection and variables. Each step cycle counts a step and a paused
wait of the same representative size. The last row requests full context at the fifth stop,
saving 72% while retaining all details at the decision point. If every step needs all details,
use full waits immediately. A separate full status after each compact wait can cost more.

## Remaining cost and design choices

- **Pause and status.** The largest repeat cost was embedding locals, stack and source at every
  stop. Compact waits skip collecting those sections. The active thread and thread count still
  require backend access. Status may opt individual sections back in. The wait listener, timeout,
  breakpoint matching and resume logic stay unchanged.
- **Variable and collection size.** An exact variable name and a requested page are applied before
  rendering values. The debugger still enumerates children. Paging also limits configuration
  checks and breakpoint conversion. No stable cursor exists across debugger changes. Use IDs,
  never page positions, as mutation targets. A single value, condition, log message, exception
  or expression result can still be large. Silent truncation would change debugging evidence.
- **Paths and identity.** The alternative of stripping path prefixes risks ambiguous same-name
  sources, library paths and multiple projects. Sharing one identical full path avoids that risk.
  Unmapped stack frames keep their presentation. Retain opaque session and breakpoint UUIDs
  throughout their lifetime. Short prefixes and hash codes could select the wrong target.
- **Other tools.** Bound console reads with `lines`, `offset` and `max_chars` (default 20,000).
  Standalone source has caller-selected line counts without a character limit. Large single
  lines remain expensive. Android discovery supports device filtering and ambiguous selectors
  can return many candidates. Run history retains up to 128 records. Active sessions and
  native error diagnostics vary by backend. Keep actionable errors, safety advice, exact-target
  identifiers and small control acknowledgements. Disable unused tools in IDE settings to
  avoid advertising them entirely.
- **Scope of verification.** Headless IntelliJ tests cover both HTTP routes, a real JVM debuggee,
  and the existing Python/pydevd test. The expanded JVM test exercises all compact inspection
  paths except breakpoint listing, covered over HTTP. No Rider instance, .NET backend, Android
  hardware, external model billing or cross-IDE Plugin Verifier matrix was exercised.

## Reproduce

Run in a fresh checkout of the change using JDK 21, Gradle wrapper dependencies and `uv`.
The baseline uses a disposable source export under ignored build output. The two substitutions
adapt the fixture to the original single-argument encoder and remove the new path projection.
Only the baseline's full files are read.

```sh
base=build/audit/base
mkdir -p "$base"
git archive 53fd660a08015151eda9eb9f5f64a844b4cdae88 | tar -x -C "$base"
tests=src/test/kotlin/com/github/hechtcarmel/jetbrainsdebuggermcpplugin
cp "$tests/server/transport/TokenAuditHttpTest.kt" "$base/$tests/server/transport/"
sed -e 's/createJsonResult(data, compact)/createJsonResult(data)/' \
    -e 's/inventory.compact()/inventory/' "$tests/contract/TokenAuditTest.kt" > "$base/$tests/contract/TokenAuditTest.kt"
(cd "$base" && ./gradlew test --rerun --tests '*TokenAuditHttpTest.testAdvertisedTools' --tests '*TokenAuditTest')
./gradlew test --rerun --tests '*TokenAudit*'
uv run docs/token_audit.py
./gradlew check --no-configuration-cache
```

Both Gradle tests write into their own `build/token-audit` directories. The raw HTTP fixture
contains temporary local paths and randomized identifiers. Keep those captures local.
