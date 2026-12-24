#!/usr/bin/env python3
"""Section 4 regression test: real font weights (настоящие веса шрифта).

Style bits (NORMAL/BOLD/ITALIC) collapse medium-500, bold-700 and
extrabold-800 into one bucket. Real weights now flow through:
  - PengramFonts.typeface(font, weight, italic) via
    Typeface.create(family, weight, italic) on API 26+, clamped
    1..1000, cached per (font, weight, italic); PIXEL (single-weight
    asset) and pre-26 keep the style-bit path;
  - the style-bit entry point delegates to 700/400 on API 26+, so
    every existing caller gets real weights without rewrites;
  - AndroidUtilities.pengramTypeface maps bundled assets to the same
    weights getTypefaceOriginal declares with its builder
    (rextrabold 800, medium/rbold/condensedbold 700);
  - PengramFontRuntime preserves current.getWeight()/isItalic()
    (API 28+) when swapping families on live views.
"""
import pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
def read(rel):
    p = ROOT / rel
    return p.read_text(encoding="utf-8", errors="ignore") if p.exists() else ""

fonts = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramFonts.java")
au = read("TMessagesProj/src/main/java/org/telegram/messenger/AndroidUtilities.java")
rt = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramFontRuntime.java")
fail = []
def chk(cond, msg):
    if not cond: fail.append(msg)
    print(("PASS " if cond else "FAIL ") + msg)

chk("public static Typeface typeface(int font, int weight, boolean italic)" in fonts,
    "weighted entry point exists")
chk("Typeface.create(base, weight, italic)" in fonts, "weighted create used")
chk("Typeface.create(family(font), Typeface.NORMAL)" in fonts, "family base created first")
chk("if (weight < 1)" in fonts and "weight > 1000" in fonts, "weight clamped 1..1000")
chk("Build.VERSION.SDK_INT < 28" in fonts, "pre-28 falls back to style bits")
chk("font == PIXEL ||" in fonts, "PIXEL keeps the style path")
chk('font + "#w" + weight + "#" + (italic ? 1 : 0)' in fonts, "cache key carries the weight")
chk("private static int styleWeight(int style)" in fonts, "style->weight mapping helper")
chk("(style & Typeface.BOLD) != 0 ? 700 : 400" in fonts, "BOLD bit becomes real 700")
chk(fonts.count("typeface(font, styleWeight(style), (style & Typeface.ITALIC) != 0)") == 2,
    "both DEFAULT and family branches delegate to weights")

chk('assetPath.contains("rextrabold") ? 800' in au, "extrabold asset -> 800")
chk('assetPath.contains("medium") || assetPath.contains("bold") ? 700 : 400' in au,
    "medium/bold assets -> 700")
chk("PengramFonts.typeface(pengramFont, weight, italic)" in au, "asset replacement uses weights")
chk("builder.setWeight(800)" in au and "builder.setWeight(700)" in au,
    "original builder weights unchanged (the reference)")

chk("current.getWeight(), current.isItalic()" in rt, "runtime preserves numeric weight")
chk("Build.VERSION.SDK_INT >= 28" in rt, "getWeight guarded to API 28+")
chk("weightedTypeface(font, current, style)" in rt, "runtime routes through weighted path")

print()
if fail:
    print(f"{len(fail)} FAILURES:")
    for f in fail: print(" -", f)
    sys.exit(1)
print("ALL OK")
