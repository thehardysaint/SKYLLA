#!/usr/bin/env python3
"""Parse-verify Java sources without a JDK.

The sandbox has no JVM, so compile errors are otherwise only visible after a full CI run (~10 min).
tree-sitter-java is a real Java 17 grammar, so a clean parse catches the error class that dominates port
work: unbalanced braces, whole-method deletions that leave a stray `static {`, malformed generics,
dangling semicolons. It cannot catch type errors — CI still owns those — but it removes the dumb failures.

Usage:
    python3 tools/parse_check.py                  # every source root
    python3 tools/parse_check.py src/fabric/java  # just one

Exits non-zero and lists every file that fails to parse, with line numbers.
"""

from __future__ import annotations

import pathlib
import sys

try:
    from tree_sitter import Language, Parser
    import tree_sitter_java
except ImportError:  # pragma: no cover - optional tooling
    print("tree-sitter not installed; skipping parse check "
          "(pip install tree-sitter tree-sitter-java)", file=sys.stderr)
    raise SystemExit(0)

ROOT = pathlib.Path(__file__).resolve().parent.parent
DEFAULT_ROOTS = ["src/main/java", "src/forge/java", "src/neoforge/java", "src/fabric/java", "src/test/java"]

PARSER = Parser(Language(tree_sitter_java.language()))


def error_nodes(node):
    """Collect the shallowest ERROR / MISSING nodes, which are the actual syntax failures."""
    found = []
    stack = [node]
    while stack:
        current = stack.pop()
        if current.type == "ERROR" or current.is_missing:
            found.append(current)
            continue
        stack.extend(current.children)
    return sorted(found, key=lambda n: (n.start_point[0], n.start_point[1]))


def main() -> int:
    roots = sys.argv[1:] or DEFAULT_ROOTS
    files = []
    for root in roots:
        path = ROOT / root
        if path.is_dir():
            files.extend(sorted(path.rglob("*.java")))

    failures = []
    for file in files:
        tree = PARSER.parse(file.read_bytes())
        if tree.root_node.has_error:
            problems = error_nodes(tree.root_node)[:3]
            detail = "; ".join(
                f"line {n.start_point[0] + 1}: {n.type}"
                + (f" {n.text.decode('utf-8', 'replace')[:40]!r}" if n.text else "")
                for n in problems
            )
            failures.append((file, detail))

    for file, message in failures:
        print(f"FAIL {file.relative_to(ROOT)}: {message}")
    print(f"Parsed {len(files) - len(failures)}/{len(files)} Java files successfully.")
    return 1 if failures else 0


if __name__ == "__main__":
    raise SystemExit(main())
