#!/usr/bin/env python3
"""Ghost mode + spy features — ONE combined item on purpose: they are the same
privacy surface (what we hide from others vs what we keep for ourselves), so
they are regression-tested together. A ghost toggle that stops gating on the
master switch, or a spy saver that starts ignoring its per-account option,
must fail here regardless of which settings screen exposes it."""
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
settings = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java")

# --- ghost: every sub-toggle is gated by the master switch ---
check("public static boolean ghostMode;" in cfg, "ghost master switch field")
for fn in [
    "isGhostAutoOffline() { return isGhostMode() && getGhostOption(UserConfig.selectedAccount, \"autoOffline\"); }",
    "isGhostSendDelay() { return isGhostMode() && getGhostOption(UserConfig.selectedAccount, \"sendDelay\"); }",
    "isNotSendingReactionsRead() { return isGhostMode() && getGhostOption(UserConfig.selectedAccount, \"dontSendReactions\"); }",
    "isNotSendingVoiceRead() { return isGhostMode() && getGhostOption(UserConfig.selectedAccount, \"dontSendVoiceRead\"); }",
]:
    check(fn in cfg, f"ghost sub-toggle gated: {fn.split('(')[0]}")
for key in [
    "KEY_GHOST_AUTO_OFFLINE",
    "KEY_GHOST_STORIES_WARN",
    "KEY_GHOST_SEND_DELAY",
    "KEY_GHOST_DONT_SEND_REACTIONS",
    "KEY_GHOST_DONT_SEND_VOICE_READ",
]:
    check(key in cfg, f"ghost key persisted: {key}")
check("setGhostMode(boolean value)" in cfg, "ghost setter present")
check("public static boolean hasGhostProfile(int account)" in cfg, "ghost per-account profile getter")
check("public static boolean getGhostOption(int account, String key)" in cfg, "ghost scoped getter")
check("public static boolean isGhostMode()" in cfg, "effective ghost mode getter")
check("SECTION_GHOST = 2" in settings, "ghost settings section exists")

# --- spy: per-account options behind one accessor pair ---
for option in [
    '"saveDeleted"', '"saveEdited"', '"saveMessages"', '"saveOutgoing2"',
    '"saveInBots"', '"saveReadDate"', '"saveLastOnline"', '"saveEditedMedia"',
]:
    check(option in cfg, f"spy option: {option}")
check("public static boolean getSpyOption(int account, String key)" in cfg, "spy getter")
check("public static void setSpyOption(int account, String key, boolean enabled)" in cfg, "spy setter")
check('isSavingDeleted(int account) { return getSpyOption(account, "saveDeleted"); }' in cfg,
      "deleted saver reads its spy option")
check('isSavingEdited(int account) { return getSpyOption(account, "saveEdited"); }' in cfg,
      "edited saver reads its spy option")
check('return isSavingEdited(account) && getSpyOption(account, "saveEditedMedia");' in cfg,
      "edited-media saver requires both switches")
check("SECTION_HISTORY = 3" in settings, "history/spy settings section exists")

# --- the two halves stay connected: saving gates quote-restore of deleted text ---
check("(isSavingDeleted() || PengramLocalKeep.keepDeletedMessages())" in cfg,
      "deleted-quote path honours the spy switch")

print()
if failures:
    print(f"{len(failures)} FAILURES")
    sys.exit(1)
print("Ghost + Spy combined privacy surface: OK")
