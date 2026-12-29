#!/usr/bin/env python3
"""Section 4 regression test: Material animations (анимации Material).

New default-on PengramConfig setting materialMotion (exportable,
indexed in settings search, toggle row in Appearance next to the
glass checks). When enabled, BottomSheet opens with Material
emphasized-decelerate and closes with emphasized-accelerate —
but only while the sheet kept the stock interpolators: a sheet
that set its own openInterpolator keeps it. Implementation reuses
the emphasized PathInterpolators already defined in
CubicBezierInterpolator (EmphasizedDecelerate/Accelerate).
"""
import pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
def read(rel):
    p = ROOT / rel
    return p.read_text(encoding="utf-8", errors="ignore") if p.exists() else ""

cfg = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java")
bs = read("TMessagesProj/src/main/java/org/telegram/ui/ActionBar/BottomSheet.java")
seta = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java") + read("TMessagesProj/src/main/java/org/telegram/ui/PengramAppearanceActivity.java")
idx = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSearchIndex.java")
en = read("TMessagesProj/src/main/res/values/strings.xml")
ru = read("TMessagesProj/src/main/res/values-ru/strings.xml")
fail = []
def chk(cond, msg):
    if not cond: fail.append(msg)
    print(("PASS " if cond else "FAIL ") + msg)

chk('KEY_MATERIAL_MOTION = "materialMotion"' in cfg, "config key")
chk("public static boolean isMaterialMotion() { return getBool(KEY_MATERIAL_MOTION, true); }" in cfg,
    "default-on accessor")
chk('"materialMotion"' in cfg.split("EXPORTABLE_NAMES")[1].split(";")[0] if "EXPORTABLE_NAMES" in cfg else False,
    "key is exportable")
chk("private Interpolator resolveOpenInterpolator()" in bs, "open resolver")
chk("private Interpolator resolveCloseInterpolator()" in bs, "close resolver")
chk("openInterpolator == CubicBezierInterpolator.EASE_OUT_QUINT" in bs,
    "custom sheet interpolators respected")
chk("CubicBezierInterpolator.EmphasizedDecelerate" in bs, "emphasized decelerate on open")
chk("CubicBezierInterpolator.EmphasizedAccelerate" in bs, "emphasized accelerate on close")
chk("PengramConfig.isMaterialMotion()" in bs, "both gated by the setting")
chk(bs.count("setInterpolator(resolveOpenInterpolator())") == 2, "both open call sites routed")
chk(bs.count("setInterpolator(resolveCloseInterpolator())") == 2, "both close call sites routed")
chk("items.add(check(PengramConfig.KEY_MATERIAL_MOTION, true, getString(R.string.PengramMaterialMotion)));" in seta,
    "Appearance toggle row (generic persistence)")
chk("R.string.PengramMaterialMotion, PengramSettingsActivity.SECTION_APPEARANCE" in idx,
    "search index entry regenerated")
chk('name="PengramMaterialMotion"' in en and 'name="PengramMaterialMotion"' in ru, "strings EN+RU")

print()
if fail:
    print(f"{len(fail)} FAILURES:")
    for f in fail: print(" -", f)
    sys.exit(1)
print("ALL OK")
