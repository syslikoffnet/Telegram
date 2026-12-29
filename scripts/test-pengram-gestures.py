#!/usr/bin/env python3
"""Task 5: configurable swipe / double-tap message actions."""
import pathlib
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


cfg = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java")
chat = read("TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java")
settings = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java") + read("TMessagesProj/src/main/java/org/telegram/ui/PengramSectionActivity.java") + read("TMessagesProj/src/main/java/org/telegram/ui/PengramChatsActivity.java")
index = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSearchIndex.java")
en = read("TMessagesProj/src/main/res/values/strings.xml")
ru = read("TMessagesProj/src/main/res/values-ru/strings.xml")

for token in [
    "MSG_ACTION_NONE = 0",
    "MSG_ACTION_REACTION = 16",
    "MSG_ACTION_TRANSLATE = 17",
    "GESTURE_MESSAGE_ACTIONS",
    'KEY_SWIPE_MESSAGE_ACTION = "swipeMessageAction"',
    'KEY_DOUBLE_TAP_MESSAGE_ACTION = "doubleTapMessageAction"',
    "getSwipeMessageAction()",
    "getDoubleTapMessageAction()",
    "setSwipeMessageAction(int value)",
    "setDoubleTapMessageAction(int value)",
    "isGestureMessageAction(int action)",
    '"swipeMessageAction", "doubleTapMessageAction"',
]:
    check(token in cfg, f"PengramConfig: {token}")

# defaults preserve stock behaviour
check("getIntCached(KEY_SWIPE_MESSAGE_ACTION, MSG_ACTION_REPLY)" in cfg, "swipe default = reply")
check("getIntCached(KEY_DOUBLE_TAP_MESSAGE_ACTION, MSG_ACTION_REACTION)" in cfg, "double-tap default = reaction")

for token in [
    "pengramExecuteGestureAction(int action, MessageObject message)",
    "pengramTranslateMessage(MessageObject message)",
    "pengramSwipeIconDrawable()",
    "MSG_ACTION_TRANSLATE: return new int[]{OPTION_TRANSLATE}",
    "pengramSwipeAction != org.telegram.messenger.PengramConfig.MSG_ACTION_REPLY",
    "Drawable replyIconDrawable = pengramSwipeIconDrawable();",
    "getDoubleTapMessageAction()",
    "fillMessageMenu(message, icons, items, options)",
    "processSelectedOption(option)",
]:
    check(token in chat, f"ChatActivity: {token}")

# stock reply-on-swipe kept as the else branch
check("showFieldPanelForReply(getSlidingMessageObject())" in chat, "stock reply path preserved")
# eligibility guards in dispatch
for token in ["canSendMessageToTopic(message)", "canEditMessage(currentChat)",
              "canDeleteMessage(isInScheduleMode(), currentChat)", "canForwardMessage()",
              "message.messageOwner.media == null"]:
    check(token in chat, f"guard: {token}")

for token in [
    "BTN_SWIPE_MESSAGE_ACTION = 1075",
    "BTN_DOUBLE_TAP_MESSAGE_ACTION = 1076",
    "R.string.PengramMessageGesturesHeader",
    "R.string.PengramSwipeMessageAction",
    "R.string.PengramDoubleTapMessageAction",
    "showMessageGestureActionPicker(true)",
    "showMessageGestureActionPicker(false)",
    "PengramConfig.setSwipeMessageAction",
    "PengramConfig.setDoubleTapMessageAction",
]:
    check(token in settings, f"Settings: {token}")

check("PengramSwipeMessageAction (SECTION_CHAT_ACTIONS)" in index, "search index: swipe")
check("PengramDoubleTapMessageAction (SECTION_CHAT_ACTIONS)" in index, "search index: double tap")

for name in ["PengramMessageGesturesHeader", "PengramSwipeMessageAction", "PengramDoubleTapMessageAction",
             "PengramGesturesInfo", "PengramGestureNone", "PengramGestureCopyLink", "PengramGestureArchive"]:
    check(f'name="{name}"' in en, f"EN string {name}")
    check(f'name="{name}"' in ru, f"RU string {name}")

# gesture actions drawable resources exist
import os
for res in ["ic_pengram_heart_outline", "msg_copy", "msg_forward", "msg_edit",
            "msg_delete", "msg_saved", "msg_translate", "menu_reply", "filled_reactions"]:
    found = False
    for d in os.listdir(ROOT / "TMessagesProj/src/main/res"):
        if not d.startswith("drawable"):
            continue
        folder = ROOT / "TMessagesProj/src/main/res" / d
        if any(f.startswith(res + ".") for f in os.listdir(folder)):
            found = True
            break
    check(found, f"drawable {res}")

print()
if failures:
    print(f"{len(failures)} FAILURES")
    sys.exit(1)
print("ALL OK")
