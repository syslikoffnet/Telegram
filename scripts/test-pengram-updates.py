#!/usr/bin/env python3
"""Docs/code consistency for the planned in-app updater (docs/pengram-updates.md).

The doc's step table references scripts/test-pengram-updates.py (this file) —
the rot this guard exists to catch: every scripts/ path named in the doc must
exist, and any update-related helper script must be valid Python. When the
updater itself lands, extend this test with its wiring checks (same style as
the other test-pengram-*.py), not instead of them.
"""
import pathlib
import py_compile
import re
import sys
import tempfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
DOC = ROOT / "docs" / "pengram-updates.md"

def main() -> int:
    assert DOC.is_file(), "docs/pengram-updates.md missing"
    text = DOC.read_text(encoding="utf-8")
    assert "scripts/test-pengram-updates.py" in text, "doc must reference this test"

    refs = sorted(set(re.findall(r"scripts/[\w./-]+", text)))
    missing = [r for r in refs if not (ROOT / r).exists()]
    assert not missing, f"doc references missing files: {missing}"

    # update helper scripts (if/when they appear): must exist and compile
    helpers = sorted((ROOT / "scripts").glob("*updat*.py"))
    for helper in helpers:
        with tempfile.TemporaryDirectory() as tmp:
            py_compile.compile(str(helper), cfile=str(pathlib.Path(tmp) / (helper.stem + ".pyc")), doraise=True)
        print(f"OK: {helper.name} compiles")

    # the doc's network surface stays the constrained one it promises
    for host in ("api.github.com", "raw.githubusercontent.com"):
        assert host in text, f"doc must keep naming allowed host {host}"

    print(f"Pengram updates doc/code consistency: OK ({len(refs)} referenced paths, {len(helpers)} helper scripts)")
    return 0

if __name__ == "__main__":
    sys.exit(main())
