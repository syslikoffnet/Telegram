#!/usr/bin/env python3
"""Follow-up 2 fixes (24.12.2026):

1  chat ⋮ menu -> Pengram island page: system BACK dismissed the whole menu
   ("выкидывает") instead of returning to the menu list. The popup BACK
   handler now closes an opened swipe-back foreground first (isForegroundOpen
   -> closeForeground), exactly like swiping back to the list.
2  collapsed mini-player: swipe arrows were drawn at the bar edges, right
   under the static close/list/like buttons (and over the play button early
   in a backward drag). FragmentContextView now feeds PengramPlayerSwipe the
   real button insets every frame, so arrows hug the buttons' inner edge.
3  open player sheet: "Now playing" header clearance around the arrow and
   right-side buttons was only 4dp — left margin and every right-inset step
   widened so the label never crowds the controls.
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


UI = "TMessagesProj/src/main/java/org/telegram/ui"

menu = read(UI, "ActionBar/ActionBarMenuItem.java")
check("1 BACK closes opened submenu page before dismissing the menu",
      "popupLayout.getSwipeBack().isForegroundOpen())" in menu
      and "popupLayout.getSwipeBack().closeForeground(true);" in menu
      and "popupWindow.dismiss();" in menu)

swipe = read(UI, "Components/PengramPlayerSwipe.java")
check("2 swipe arrows respect edge insets",
      "private float edgeInsetLeft, edgeInsetRight;" in swipe
      and "public void setEdgeInsets(float leftPx, float rightPx)" in swipe
      and "width - dp(18) - edgeInsetRight : dp(18) + edgeInsetLeft" in swipe)

ctx = read(UI, "Components/FragmentContextView.java")
check("2 bar feeds real button insets to the swipe arrows",
      "pengramSwipe.setEdgeInsets(leftInset, rightInset);" in ctx
      and "barWidth - (int) pengramQueueButton.getX()" in ctx
      and "barWidth - (int) pengramLikeButton.getX()" in ctx
      and "barWidth - (int) closeButton.getX()" in ctx
      and "(int) playButton.getX() - dp(13) - dp(18)" in ctx)

sheet = read(UI, "Components/PengramMusicPlayerSheet.java")
check("3 sheet header left clearance widened",
      "LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 64, 0," in sheet)
check("3 sheet header right insets widened",
      "int headerRightInsetDp = 64;" in sheet
      and "headerRightInsetDp = 110;" in sheet
      and "headerRightInsetDp = 156;" in sheet
      and "headerRightInsetDp = shareCardButton.getVisibility() == View.VISIBLE ? 202 : 156;" in sheet)

if FAILED:
    print(f"\n{len(FAILED)} FAILED: {', '.join(FAILED)}")
    raise SystemExit(1)
print("\nALL PASSED")
