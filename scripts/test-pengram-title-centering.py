#!/usr/bin/env python3
"""Regression contract for live, truly centered ActionBar titles."""
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

def read(path):
    return (ROOT / path).read_text(encoding="utf-8")


def main():
    bar = read("TMessagesProj/src/main/java/org/telegram/ui/ActionBar/ActionBar.java")
    config = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java")
    assert "private static final WeakHashMap<ActionBar, Boolean> pengramActionBars" in bar
    assert "public static void refreshPengramTitleAlignment()" in bar
    assert "bar.requestLayout();" in bar
    assert "if (pengramCentered())" in bar
    assert "Math.min(center - leftBoundary, rightBoundary - center) * 2" in bar, \
        "center mode must measure a symmetric text lane before layout"
    assert "return (getMeasuredWidth() - measuredWidth) / 2;" in bar, \
        "center mode must place title at the actual ActionBar midpoint"
    assert "if (KEY_TITLE_CENTER.equals(key))" in config
    assert "ActionBar.refreshPengramTitleAlignment();" in config
    # AyuGram/exteraGram parity: every header text is centred, not only the
    # title — additional subtitle, subtitle overlay container, CENTER gravity.
    assert "titleLeft = pengramCenterLeft(additionalSubtitleTextView.getMeasuredWidth());" in bar, \
        "additional subtitle must be centred too"
    assert "overlayLeft = pengramCenterLeft(additionalSubTitleOverlayContainer.getMeasuredWidth());" in bar, \
        "subtitle overlay container must be centred too"
    assert "private void pengramSyncTitleGravity()" in bar, \
        "gravity must follow the centred state (long titles centre inside their lane)"
    assert "pengramSyncTitleGravity();" in bar
    dialogs = read("TMessagesProj/src/main/java/org/telegram/ui/DialogsActivity.java")
    assert "actionBar.setPengramCenterTitle(!onlySelect);" in dialogs, \
        "chat list title centres for every dialogs type, not only the default one"
    assert "initialDialogsType == DIALOGS_TYPE_DEFAULT" not in dialogs.split("setPengramCenterTitle")[1].split(";")[0]
    print("OK: title alignment uses a centered symmetric lane and refreshes existing headers")


if __name__ == "__main__":
    main()
