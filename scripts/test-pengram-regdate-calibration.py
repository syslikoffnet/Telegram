#!/usr/bin/env python3
"""Guards: regdate self-calibration from server exact months."""
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
F = ROOT / "TMessagesProj/src/main/java/org/telegram/messenger/PengramRegDate.java"
s = F.read_text(encoding="utf-8")

def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond:
        raise AssertionError(name)

check("merged table builder exists", "private static long[][] mergedPoints()" in s)
check("merged table is lazy + dirty-flagged", "private static volatile boolean mergedDirty = true;" in s)
check("exact month marks table dirty", "mergedDirty = true; // точная пара" in s)
check("persisted rm_* months are pulled into anchors", 'e.getKey().startsWith("rm_")' in s)
check("month mid anchor computed", "private static long monthMid(String ym)" in s and "return start + (end - start) / 2;" in s)
check("dynamic pairs override static points with same id", "byId.put(e.getKey(), mid); // точная пара старше табличной точки с тем же id" in s)
check("dynamic pairs are fixed in smoothing", "fixed.add(e.getKey());" in s)
check("merged table smoothed monotonic", "mergedCache = smoothWithFixed(src, fixed);" in s)
check("estimate cache invalidated on recalibration", "estimateCache.clear(); // калибровка изменила шкалу" in s)
check("interpolate uses merged table", "final long[][] pts = mergedPoints();" in s)
check("uncertainty uses real anchors span", "final long spanDays = (pts[nextReal][1] - pts[prevReal][1]) / (24 * 3600);" in s)
check("uncertainty floored at month resolution", "Math.max(16, Math.min(365L, spanDays / 2))" in s)
check("dead static firstNewIndex removed", "firstNewIndex()" not in s)
check("exact server month still wins for its own user", "if (exact > 0) {" in s)

check("extera anchor pairs embedded (250)", "private static final long[] EXTERA_PAIRS = {" in s and s.count("L, ") >= 490)
check("extera pairs credited", "exteraGram (assets/extera/registration_dates.bin" in s)
check("extera pairs overlaid as fixed anchors", "byId.put(EXTERA_PAIRS[i], EXTERA_PAIRS[i + 1]); // настоящая пара старше табличной точки" in s)
check("extera ids count as real anchors", "EXTERA_ID_SET.contains(id)" in s)
check("smoothing never moves a fixed predecessor", "!fixed.contains(pts[i - 1][0]) && pts[i][1] < pts[i - 1][1]" in s)

print("\nALL PASSED")
