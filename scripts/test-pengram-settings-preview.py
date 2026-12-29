#!/usr/bin/env python3
"""Settings previews where they were missing: lyrics sample (was blind sliders),
ghost live status (was a static merged paragraph), history message preview
(was only in Customization), plus root-section values and description polish.
Guard-rails the wiring so previews cannot silently unwrap again."""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
failures = []


def check(cond, label):
    if cond:
        print("OK  ", label)
    else:
        failures.append(label)
        print("FAIL", label)


def read(rel):
    return (ROOT / rel).read_text(encoding="utf-8")


act = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java") + read("TMessagesProj/src/main/java/org/telegram/ui/PengramPrivacyActivity.java") + read("TMessagesProj/src/main/java/org/telegram/ui/PengramMediaActivity.java")
lyr = read("TMessagesProj/src/main/java/org/telegram/ui/Components/PengramLyricsPreviewView.java")
en = read("TMessagesProj/src/main/res/values/strings.xml")
ru = read("TMessagesProj/src/main/res/values-ru/strings.xml")

# --- lyrics preview component mirrors the real player settings ---
for token in [
    "class PengramLyricsPreviewView",
    "PengramConfig.getLyricsSize()",
    "PengramConfig.getLyricsDim()",
    "PengramConfig.KEY_LYRICS_BOLD",
    "PengramConfig.KEY_LYRICS_SHADOW",
    "PengramConfig.getLyricsAlign()",
    "Math.max(0.15f, PengramConfig.getLyricsDim() / 100f)",
    "PengramLyricsPreviewLine1",
    "PengramLyricsPreviewLine2",
    "PengramLyricsPreviewLine3",
    "clearShadowLayer()",
]:
    check(token in lyr, f"PengramLyricsPreviewView: {token}")

# --- wired into the lyrics section, sliders refresh it while dragging ---
check("new org.telegram.ui.Components.PengramLyricsPreviewView(getContext())" in act,
      "lyrics preview instantiated in settings")
check("items.add(UItem.asCustom(lyricsPreview))" in act, "lyrics preview inserted as a row")
check("R.string.PengramLyricsPreviewInfo" in act, "lyrics preview caption present")
check(act.count("lyricsPreview.update()") >= 3,
      "lyrics preview refreshed (section refill + size/dim sliders + central toggle handler)")
check("PengramConfig.setLyricsSize(value);" in act and "PengramConfig.setLyricsDim(value);" in act,
      "lyrics sliders still persist values")

# --- ghost: live status instead of the merged static paragraph ---
check("ghostStatusText(boolean autoOffline, boolean voiceRead, boolean reactions)" in act,
      "ghost status builder exists")
check("PengramGhostStatusOff" in act and "PengramGhostStatusEmpty" in act and "PengramGhostStatusHidden" in act,
      "ghost status has off/empty/hidden variants")
check("items.add(UItem.asShadow(ghostStatusText(autoOffline, voiceRead, reactions)))" in act,
      "ghost status shown under the master switch")
check('getString(R.string.PengramGhostWhatInfo)' not in act,
      "merged mega-shadow (info + what) is gone from the ghost screen")
check("PengramGhostHiddenOnline" in act and "PengramGhostHiddenVoiceRead" in act,
      "ghost status composes short fragments, not imperative toggle labels")

# --- history: saved-message preview on top of the spy section ---
check("new org.telegram.ui.Components.PengramMessagePreviewView(getContext(), getResourceProvider())" in act,
      "history preview uses the shared message renderer")
check("items.add(UItem.asCustom(historyPreview))" in act, "history preview inserted")
check("R.string.PengramHistoryPreviewInfo" in act, "history preview caption present")

# --- root: Freedom row carries a live value; filler hint replaced with a tip ---
check("getString(R.string.PengramSectionFreedom), bypassStateName()" in act,
      "Freedom root row shows the live bypass state")
m = re.search(r'<string name="PengramSectionsInfo">(.*?)</string>', en)
check(bool(m) and "search above" in m.group(1), "root hint is an actionable tip (EN)")
m = re.search(r'<string name="PengramSectionsInfo">(.*?)</string>', ru)
check(bool(m) and "поиск выше" in m.group(1), "root hint is an actionable tip (RU)")

# --- every new string exists in both locales ---
for name in [
    "PengramLyricsPreviewInfo", "PengramLyricsPreviewLine1", "PengramLyricsPreviewLine2",
    "PengramLyricsPreviewLine3", "PengramGhostStatusOff", "PengramGhostStatusEmpty",
    "PengramGhostStatusHidden", "PengramGhostHiddenRead", "PengramGhostHiddenStories",
    "PengramGhostHiddenOnline", "PengramGhostHiddenTyping", "PengramGhostHiddenVoiceRead",
    "PengramGhostHiddenReactions", "PengramHistoryPreviewInfo",
]:
    check(f'name="{name}"' in en, f"values: {name}")
    check(f'name="{name}"' in ru, f"values-ru: {name}")

print()
if failures:
    print(f"{len(failures)} FAILURES")
    sys.exit(1)
print("Settings previews (lyrics/ghost/history) + root values + copy polish: OK")
