# /// script
# requires-python = ">=3.10"
# dependencies = ["tiktoken==0.12.0", "jsonschema==4.25.1"]
# ///
"""Check full-mode compatibility and print the tables in token-audit.md from actual test outputs."""
import json
from pathlib import Path

import jsonschema
import tiktoken

enc = tiktoken.get_encoding("o200k_base")
before = Path("build/audit/base/build/token-audit")
after = Path("build/token-audit")


def encode(obj):
    return json.dumps(obj, separators=(",", ":"), ensure_ascii=False)


def tokens(text):
    return len(enc.encode_ordinary(text))


def metrics(text, raw):
    return tokens(text), len(raw.encode("utf-8"))


def definitions(root):
    raw = (root / "manifest.json").read_text()
    tools = json.loads(raw)["result"]["tools"]
    projected = [{k: t[k] for k in ("name", "description", "inputSchema")} for t in tools]
    print(f"{root}  tools/list {metrics(raw, raw)}  input projection {tokens(encode(projected))}")
    return {t["name"]: t for t in tools}


def check(result, schema):
    text = result["content"][0]["text"]
    assert json.loads(text) == result["structuredContent"]
    if schema:
        jsonschema.validate(result["structuredContent"], schema)
    return text


def pair(old, new):
    return " | ".join(f"{a} → {b}" for a, b in zip(old, new))


def validation_rules(value):
    if isinstance(value, list):
        return [validation_rules(x) for x in value]
    if isinstance(value, dict):
        return {k: validation_rules(v) for k, v in value.items() if k != "description"}
    return value


def main():
    old, new = definitions(before), definitions(after)
    assert old.keys() == new.keys()
    samples = {}
    print("| Tool | Definition tokens | Definition bytes | Reply tokens | Reply bytes |")
    print("|---|---:|---:|---:|---:|")
    for name in sorted(old):
        assert old[name]["annotations"] == new[name]["annotations"]
        assert old[name]["inputSchema"]["required"] == new[name]["inputSchema"]["required"]
        assert old[name]["inputSchema"]["properties"].keys() <= new[name]["inputSchema"]["properties"].keys()
        assert validation_rules(old[name].get("outputSchema")) == validation_rules(new[name].get("outputSchema"))
        for key, prop in old[name]["inputSchema"]["properties"].items():
            expected = validation_rules(prop)
            if name == "get_debug_session_status" and key in {"include_variables", "include_source_context", "max_stack_frames"}:
                expected.pop("default")
            assert expected == validation_rules(new[name]["inputSchema"]["properties"][key]), (name, key)
        defs = [metrics(encode(t[name]), encode(t[name])) for t in (old, new)]
        filename = name + ".json"
        assert (before / "full" / filename).read_bytes() == (after / "full" / filename).read_bytes(), name
        sizes = []
        for root, mode, tool in [(before, "full", old[name]), (after, "brief", new[name])]:
            raw = (root / mode / filename).read_text()
            result = json.loads(raw)
            text = check(result, tool.get("outputSchema"))
            # Match Streamable HTTP JSON-RPC with numeric request id 1.
            wire = encode({"id": 1, "result": result, "jsonrpc": "2.0"})
            sizes.append(metrics(text, wire))
        samples[name] = sizes
        print(f"| `{name}` | {pair(*defs)} | {pair(*sizes)} |")

    workflows = {
        "Inventory twice": ["list_breakpoints", "remove_breakpoint", "list_breakpoints"],
        "Launch and inspect": ["list_run_configurations", "set_breakpoint", "start_debug_session",
                               "wait_for_pause", "evaluate_expression"],
        "Five step/stop cycles": ["step_over", "wait_for_pause"] * 5,
        "Inspect caller": ["list_threads", "get_stack_trace", "select_stack_frame", "get_variables"],
        "Recheck state three times": ["get_debug_session_status"] * 3,
        "Read console twice": ["get_console_output"] * 2,
    }
    print("\n| Workflow | Reply tokens | Reply bytes |")
    print("|---|---:|---:|")
    for label, calls in workflows.items():
        totals = [[sum(samples[n][mode][k] for n in calls) for k in (0, 1)] for mode in (0, 1)]
        print(f"| {label} | {pair(*totals)} |")

    # Four short waits followed by a fifth full one at the point of interest.
    full, brief = samples["wait_for_pause"]
    step = samples["step_over"][0]
    costs = [[5 * step[k] + full[k] + 4 * wait[k] for k in (0, 1)] for wait in (full, brief)]
    print(f"| Five cycles, full last stop | {pair(*costs)} |")
    for compact in ("false", "true"):
        raw = (after / f"http-{compact}.json").read_text()
        result = json.loads(raw)["result"]
        text = check(result, None)
        print(f"HTTP compact={compact}  tokens/body bytes {metrics(text, raw)}  text bytes {len(text.encode())}")


if __name__ == "__main__":
    main()
