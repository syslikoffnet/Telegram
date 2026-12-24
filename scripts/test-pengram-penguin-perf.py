#!/usr/bin/env python3
"""Guards: the penguin must stay featherweight. Render resolution capped,
idle frame rate low (lower still in system power saving), render thread
asleep whenever the view is hidden, active-motion detection covering
every animated state (no mid-motion fps drops), zero allocations in the
per-frame update/draw paths, and a geometry segment budget tripwire."""
import pathlib, re

ROOT = pathlib.Path(__file__).resolve().parent.parent
BASE = ROOT / "TMessagesProj/src/main/java/org/telegram"

def read(rel):
    return (BASE / rel).read_text(encoding="utf-8")

def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond:
        raise AssertionError(name)

v = read("ui/Components/PengramPenguinView.java")

check("render edge cap", "private static final int MAX_GL_EDGE = 720;" in v
      and "surface.setDefaultBufferSize(bufferWidth, bufferHeight);" in v)
check("calm idle stays 30fps", "calmIdleFrameNs = 1_000_000_000L / 30L" in v)
check("power-save idle drops to 12fps",
      "powerSaveIdleFrameNs = 1_000_000_000L / 12L" in v
      and "powerSaveMode ? powerSaveIdleFrameNs : calmIdleFrameNs" in v)
check("power save polled (not per frame)", "pm.isPowerSaveMode()" in v
      and "(frameNo++ & 31) == 0" in v)
check("paused from screen/window/view", "pausedByScreen || pausedByWindow || hiddenByView" in v)
check("thread sleeps on a lock", v.count("wakeLock.wait") >= 2)
for token in ["crouchTimer > 0", "anticipation > 0.01f", "stretchT > 0",
              "glanceT > 0", "gazeHold > 0", "Math.abs(lagVel) > 0.6f",
              "Math.abs(wingTrailVel) > 0.6f"]:
    check(f"active-motion covers {token}", token in v)

upd = v[v.index("private void update(float dt)"):v.index("// ---------------------------------------------------------------- drawing")]
drw = v[v.index("private void drawFrame(float dt)"):v.index("private static final float WING_PIVOT_X")]
check("no allocations in update()", "new " not in upd)
check("no allocations in drawFrame()", "new " not in drw)

def top_level_args(s, start):
    args, depth, cur, i, instr = [], 0, "", start, False
    while i < len(s):
        c = s[i]
        if instr:
            cur += c
            if c == '"' and (i == 0 or s[i - 1] != "\\"):
                instr = False
        elif c == '"':
            instr = True; cur += c
        elif c == "(":
            depth += 1; cur += c if depth > 1 else ""
        elif c == ")":
            depth -= 1
            if depth == 0:
                args.append(cur); return args
            cur += c
        elif c == "," and depth == 1:
            args.append(cur); cur = ""
        else:
            cur += c
        i += 1
    return args

total = 0
hero68 = 0
for m in re.finditer(r"addParamSurface\(", v):
    a = top_level_args(v, m.end() - 1)
    if len(a) >= 3 and a[1].strip().isdigit() and a[2].strip().isdigit():
        total += int(a[1]) * int(a[2]) * 2
        if (a[1].strip(), a[2].strip()) == ("68", "46"):
            hero68 += 1
for m in re.finditer(r"addEllipsoid\(", v):
    a = top_level_args(v, m.end() - 1)
    ints = [x.strip() for x in a if re.fullmatch(r"-?\d+", x.strip())]
    if len(ints) >= 2:
        total += int(ints[-2]) * int(ints[-1]) * 2
check(f"segment budget holds (static total {total} <= 34000)", 25000 <= total <= 34000)
check("hero surfaces stay 68x46", hero68 == 2)

print("\nALL PASSED")
