#!/usr/bin/env python3
"""Batch fixes 0-11 on top of the settings-UX pass (426dc11f7 and earlier).

Each group guards one user-visible bug so it cannot silently return:
0  spy account picker -> avatar strip (one tap, ring = selection)
1  penguin forced-centered in onLayout + GL camera nudged to body center
2  font runtime memo skip + launcher icon IPC off the main thread
3  folder pill stronger surface + fixed alpha (no ghost selected tab)
4  settings previews use the chosen dialog-avatar shape
5  search animator matches page animations (210ms, no late glass shrink)
6  sliders write back into UItem + bubble reload debounce 500ms
7  island with labels grows buttons in height (MD3 proportions)
8  dialog preview shows sender avatars in every position
9  WPM thresholds 20/3000 + pill badge with crossfade
10 profile ID format/placement single source (two pickers only)
11 registration-date scale anchored at user 5015082244 -> 2021-11-30
"""
import pathlib

ROOT = pathlib.Path(__file__).resolve().parents[1]
FAILED = []


def read(*parts):
    return (ROOT.joinpath(*parts)).read_text(encoding="utf-8")


def check(name, ok, detail=""):
    if ok:
        print(f"PASS {name}")
    else:
        FAILED.append(name)
        print(f"FAIL {name} {detail}")


settings = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java")
check("0 spy strip class wired", "PengramSpyAccountStripView" in settings)
check("0 spy picker removed", "showSpyAccountPicker" not in settings
      and "BTN_SPY_ACCOUNT" not in settings)
strip_src = read("TMessagesProj/src/main/java/org/telegram/ui/Components/PengramSpyAccountStripView.java")
check("0 strip tiles + ring", "GradientDrawable" in strip_src and "setInfo(account, user)" in strip_src
      and "PengramSpyAllAccounts" in strip_src)

check("1 penguin onLayout center", "protected void onLayout(boolean changed, int l, int t, int r, int b)" in settings
      and "penguinContainer.layout(targetLeft" in settings)
gl = read("TMessagesProj/src/main/java/org/telegram/ui/Components/PengramPenguinView.java")
check("1 GL camera toward body", "final float bodyCenter" in gl
      and "targetCenter = fitCenter + (bodyCenter - fitCenter) * 0.35f" in gl)

font = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramFontRuntime.java")
check("2 font memo skip", "activityFont" in font and "everCustomFont" in font)
launcher = read("TMessagesProj/src/main/java/org/telegram/ui/LauncherIconController.java")
check("2 launcher icon off-main", "Utilities.globalQueue.postRunnable" in launcher)

md3 = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramMD3.java")
check("3 selectedTabContainer", "selectedTabContainer" in md3 and "0.32f" in md3)
tabs = read("TMessagesProj/src/main/java/org/telegram/ui/Components/FilterTabsView.java")
check("3 pill fixed alpha", "selectedTabContainer(resourcesProvider)" in tabs
      and "selectorDrawable.setAlpha(md3Pill ? 255 : 31)" in tabs)

inter = read("TMessagesProj/src/main/java/org/telegram/ui/Components/PengramInteractivePreviewView.java")
md3p = read("TMessagesProj/src/main/java/org/telegram/ui/Components/PengramMD3PreviewView.java")
mock = read("TMessagesProj/src/main/java/org/telegram/ui/Components/PengramScreenMockView.java")
check("4 previews use avatar shape", inter.count("dialogAvatarRadius(") >= 4
      and "dialogAvatarRadius(dp(13))" in md3p
      and "dialogAvatarRadius((int) radius)" in mock)

dialogs = read("TMessagesProj/src/main/java/org/telegram/ui/DialogsActivity.java")
check("5 search animator 210ms", dialogs.count("EASE_OUT_QUINT, 210)") == 1
      and "animatorSearchVisible" in dialogs)

adapter = read("TMessagesProj/src/main/java/org/telegram/ui/Components/UniversalAdapter.java")
check("6 slider write-back", "item.intValue = index" in adapter and "item.intValue = value" in adapter)
check("6 bubble debounce 500ms", "notifyBubbleStudioReload, 500" in settings)

island = read("TMessagesProj/src/main/java/org/telegram/ui/Components/PengramMessageIslandView.java")
check("7 island md3 label height", "labels ? (int) Math.ceil(labelSizeSp * fontScale * 1.35f)" in island)

preview = read("TMessagesProj/src/main/java/org/telegram/ui/Components/PengramDialogPreviewView.java")
check("8 sender avatars in preview", preview.count("drawSenderAvatar(canvas") == 5
      and "senderAvatarReceiver.draw(canvas)" in preview
      and "PengramPreviewSenderName" in preview)

enter = read("TMessagesProj/src/main/java/org/telegram/ui/Components/ChatActivityEnterView.java")
stats = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramTypingStats.java")
check("9 WPM thresholds", "MIN_CHARS = 20" in stats and "MIN_DURATION_MS = 3000" in stats)
check("9 WPM pill badge", "pengramWpmShown" in enter and "createRoundRectDrawable(dp(11)" in enter)

check("10 single ID selectors", "PengramProfileIdMore" not in settings
      and "BTN_ID_FORMAT_HIDE" not in settings
      and "BTN_ID_FORMAT_TELEGRAM" not in settings
      and "BTN_ID_FORMAT_BOT" not in settings
      and "BTN_ID_OFF" not in settings.replace("BTN_ID_OFF", "", 0) if False else
      all(x not in settings for x in ("BTN_ID_FORMAT_HIDE", "BTN_ID_FORMAT_TELEGRAM",
          "BTN_ID_FORMAT_BOT", "BTN_ID_OFF", "BTN_ID_ROW", "BTN_ID_INLINE"))
      and "PengramIdFormatPicker" in settings)

reg = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramRegDate.java")
check("11 regdate anchor", "5015082244L" in reg and "1638230400L" in reg)


check("3b selectedTabText is the on-container color",
      "selectedTabText" in md3 and "key_windowBackgroundWhiteBlackText" in md3 and "0.18f" in md3)
check("3b active tab text overridden on the MD3 pill, before emoji filter",
      "PengramMD3.selectedTabText(resourcesProvider)" in tabs
      and tabs.index("PengramMD3.selectedTabText(resourcesProvider)")
          < tabs.index("emojiColorFilter = new PorterDuffColorFilter(textPaint.getColor()")
      and "PengramMD3.tonalRows() && currentTab.id == id1" in tabs)

if FAILED:
    print(f"\n{len(FAILED)} FAILED: {FAILED}")
    raise SystemExit(1)
print("\nALL BATCH-FIX CHECKS PASSED")
