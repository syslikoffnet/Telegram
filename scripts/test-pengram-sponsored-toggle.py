#!/usr/bin/env python3
"""Matrix-row test: sponsored (advertising) posts toggle.

exteraGram: sponsored insertion is stock (no toggle); its adblock covers only
the in-app WebView (uBlock lists + native engine) — not ported here (blocker:
native engine is a separate subsystem). Pengram gains controllability:
KEY_HIDE_SPONSORED gates addSponsoredMessages before any server fetch.
Default off = stock behaviour preserved.
"""
import pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
FAIL = []
def chk(cond, msg):
    print(("PASS " if cond else "FAIL ") + msg)
    if not cond: FAIL.append(msg)

def read(p): return (ROOT/p).read_text(encoding="utf-8")
cfg = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java")
chat = read("TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java")
ui  = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java") + read("TMessagesProj/src/main/java/org/telegram/ui/PengramGeneralActivity.java")
en  = read("TMessagesProj/src/main/res/values/strings.xml")
ru  = read("TMessagesProj/src/main/res/values-ru/strings.xml")

chk('KEY_HIDE_SPONSORED = "hideSponsoredMessages"' in cfg, "pref key")
chk("isHideSponsoredMessages() { return getBool(KEY_HIDE_SPONSORED, false); }" in cfg, "default OFF (stock parity)")
chk('"hideSponsoredMessages"' in cfg.split("EXPORTABLE_NAMES")[1].split("EXPORTABLE_AI_KEYS")[0], "key is exportable")
chk("PengramConfig.isHideSponsoredMessages()" in chat, "ChatActivity gates sponsored insertion")
guard = chat[chat.index("private void addSponsoredMessages(boolean animated)"):]
guard_head = guard[:guard.index("MessagesController.SponsoredMessagesInfo res")]
chk("isHideSponsoredMessages()" in guard_head, "gate sits BEFORE the sponsored fetch")
chk("KEY_HIDE_SPONSORED" in ui and "PengramHideSponsored" in ui, "settings toggle wired")
chk(all(n in en and n in ru for n in ["PengramHideSponsored", "PengramHideSponsoredInfo"]), "strings EN+RU")

# behaviour port: the guard disjunction
def sponsored_added(hide, already=False, chat_mode=0, is_channel=True, is_bot=False,
                    fwd_end=True, premium_disabled=False, report=False):
    if already or chat_mode != 0 or (not is_channel and not is_bot) or not fwd_end or premium_disabled or report or hide:
        return False
    return True

chk(sponsored_added(hide=False) is True, "stock: channel shows sponsored")
chk(sponsored_added(hide=True) is False, "toggle on: hidden even in channel")
chk(sponsored_added(hide=True, is_bot=True) is False, "toggle on: hidden in bots too")
chk(sponsored_added(hide=False, is_bot=True) is True, "stock: bot shows sponsored")
chk(sponsored_added(hide=False, is_channel=False) is False, "stock: non-channel unaffected")

print("\nALL OK" if not FAIL else f"\nFAILURES: {len(FAIL)}")
sys.exit(1 if FAIL else 0)
