#!/usr/bin/env python3
"""Section 4 regression test: smooth header blur (плавное размытие шапки).

The chat header glass lens used to sit at full strength always.
Now ActionBar.setGlassIntensity(fraction) scales the skin's base
intensity (PengramTabBarGlass.intensity) and ChatActivity drives
the fraction from scroll: 0 while the newest content is at rest,
ramping to 1 as the first visible row passes under the header
zone (paddingTop .. paddingTop+64dp), lerped per scroll frame.
Re-setup of the header glass resets the fraction to 1 and the
next scroll frame re-derives it from position, so there is no
visible jump. Gated by the existing isChatHeaderGlass setting.
"""
import pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
def read(rel):
    p = ROOT / rel
    return p.read_text(encoding="utf-8", errors="ignore") if p.exists() else ""

ab = read("TMessagesProj/src/main/java/org/telegram/ui/ActionBar/ActionBar.java")
ca = read("TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java")
fail = []
def chk(cond, msg):
    if not cond: fail.append(msg)
    print(("PASS " if cond else "FAIL ") + msg)

chk("public void setGlassIntensity(float fraction)" in ab, "ActionBar fractional intensity API")
chk("PengramTabBarGlass.intensity()" in ab, "base intensity from the skin setting")
chk("glassDrawable.setIntensity(value)" in ab, "main glass drawable driven")
chk("glassDrawableBack.setIntensity(value)" in ab, "back glass drawable driven")
chk("fraction < 0f ? 0f : (fraction > 1f ? 1f : fraction)" in ab, "fraction clamped")

chk("private float pengramHeaderGlassIntensity = 1f;" in ca, "smoothed fraction state")
chk("private void updatePengramHeaderGlassIntensity(int firstVisibleItem)" in ca, "scroll driver")
chk("!PengramConfig.isChatHeaderGlass()" in ca, "gated by header glass setting")
chk("chatLayoutManager.findViewByPosition(firstVisibleItem)" in ca, "first visible row measured")
chk("chatListView.getPaddingTop()" in ca, "header zone from list padding")
chk("(target - pengramHeaderGlassIntensity) * 0.35f" in ca, "per-frame lerp smoothing")
chk("actionBar.setGlassIntensity(next);" in ca, "driver applies through ActionBar")
chk("updatePengramHeaderGlassIntensity(firstVisibleItem);" in ca, "hooked into onScrolled")
chk("pengramHeaderGlassIntensity = 1f;" in ca, "reset on glass re-setup")

print()
if fail:
    print(f"{len(fail)} FAILURES:")
    for f in fail: print(" -", f)
    sys.exit(1)
print("ALL OK")
