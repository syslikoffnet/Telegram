#!/usr/bin/env python3
"""Guards: the deleted-messages counter above the history list must count the
same rows the list shows (MODE_ALL = FILTER_CHANGES: deletions + edits).
Full saved copies (ACTION_SAVED) feed a different list and must not inflate
it. The settings total keeps counting every archived row."""
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
BASE = ROOT / "TMessagesProj/src/main/java/org/telegram"

def read(rel):
    return (BASE / rel).read_text(encoding="utf-8")

def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond:
        raise AssertionError(name)

ph = read("messenger/PengramHistory.java")
check("changesOnly cached count exists",
      "public static int getCountCached(final int account, final long dialogId, boolean changesOnly, final Runnable onUpdated)" in ph)
check("old 3-arg count delegates to total",
      "return getCountCached(account, dialogId, false, onUpdated);" in ph)
check("cache key separates changesOnly",
      'return account + ":" + dialogId + (changesOnly ? ":c" : "");' in ph)
check("refresh queries changesOnly variant",
      "value = getCountForAccount(account, dialogId, changesOnly);" in ph)
check("count SQL filters deleted+edited for changesOnly",
      '"action IN (?, ?)"' in ph and "args.add(String.valueOf(ACTION_DELETED));" in ph
      and "args.add(String.valueOf(ACTION_EDITED));" in ph)
check("2-arg count delegates to total (settings semantics kept)",
      "return getCountForAccount(account, dialogId, false);" in ph)

wrap = read("ui/Components/PengramChatMenuWrapper.java")
check("chat menu counts changes only",
      "PengramHistory.getCountCached(account, dialogId, true, () -> {" in wrap)
check("chat menu refresh counts changes only",
      "PengramHistory.getCountCached(account, dialogId, true, null);" in wrap)

prof = read("ui/ProfileActivity.java")
check("profile row counts changes only",
      "PengramHistory.getCountCached(currentAccount, did, true, () -> {" in prof)

sett = read("ui/PengramSettingsActivity.java")
check("settings keeps whole-archive total",
      "PengramHistory.getCountCached(-1, 0, this::refreshList);" in sett)

print("\nALL PASSED")
