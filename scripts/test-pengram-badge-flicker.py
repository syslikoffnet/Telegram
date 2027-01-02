#!/usr/bin/env python3
"""Badges flickered in group chats during active correspondence.

Root cause: the sender name row is drawn through TWO paths in
ChatMessageCell — drawOutboundsContent (which had the Pengram badge draw)
and drawNamesLayout (which did not). Grouping/animation flips route a cell
between the paths, so badges blinked in and out while the name stayed.
Second cause: the measure path reserved badge width only when currentUser
was non-null, while the draw path fell back to the message senderId — when
the user object was not loaded yet, badges drew without reserved width and
the bubble jumped once the user arrived.

Pins:
0 both name paths draw badges (outbounds + drawNamesLayout)
1 sender identity is resolved identically everywhere
   (currentUser.id != 0 guard, senderId fallback — never plain : 0)
2 the names-layout pass fades badges with the name (saveLayerAlpha)
"""
import pathlib
import sys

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


cell = read("TMessagesProj", "src", "main", "java", "org", "telegram", "ui", "Cells", "ChatMessageCell.java")

RESOLVE = "currentUser != null && currentUser.id != 0 ? currentUser.id : "

# --- 0. both name paths draw badges ------------------------------------------
outbounds_at = cell.find("public void drawOutboundsContent(Canvas canvas)")
names_at = cell.find("public void drawNamesLayout(Canvas canvas, float alpha)")
check("methods located", outbounds_at >= 0 and names_at > outbounds_at, "")
outbounds_body = cell[outbounds_at:names_at]
names_end = cell.find("\n    public ", names_at + 10)
names_body = cell[names_at:names_end if names_end > 0 else names_at + 20000]
check("0a outbounds draws badges", "drawBadgesCapped(canvas, this, pengramSenderId" in outbounds_body)
check("0b drawNamesLayout draws badges", "drawBadgesCapped(canvas, this, pengramSenderId" in names_body)

# --- 1. one sender identity resolution everywhere ----------------------------
check("1a measure resolves senderId fallback with id guard",
      "pengramMeasureSenderId = " + RESOLVE + "messageObject.getSenderId()" in cell)
check("1b outbounds gate never falls back to 0",
      "hasBadges(" + RESOLVE + "currentMessageObject.getSenderId())" in cell
      and "hasBadges(currentUser != null ? currentUser.id : 0)" not in cell)
check("1c every draw resolves with the id guard",
      cell.count(RESOLVE + "currentMessageObject.getSenderId()") >= 3,
      f"count={cell.count(RESOLVE + 'currentMessageObject.getSenderId()')}")

# --- 2. names pass fades badges together with the name -----------------------
check("2 badges fade with nameAlpha via saveLayerAlpha",
      "canvas.saveLayerAlpha(badgeX, badgeY - dp(2)" in names_body
      and "pengramBadgeLayer = nameAlpha < 1f" in names_body)

print()
if FAILED:
    print(f"{len(FAILED)} FAILED: {FAILED}")
    sys.exit(1)
print("Badge flicker pins: OK")
