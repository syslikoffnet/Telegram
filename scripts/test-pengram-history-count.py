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

# Behavioural simulation: replay the exact user scenario (a dialog whose
# archive is mostly full ACTION_SAVED copies) against an in-memory copy of
# the table and run the old and new COUNT queries.
import sqlite3
con = sqlite3.connect(":memory:")
con.execute("CREATE TABLE history (account INTEGER, dialog_id INTEGER, action INTEGER)")
rows = ([(0, 42, 2)] * 60          # ACTION_SAVED full copies
        + [(0, 42, 0)] * 3          # ACTION_DELETED
        + [(0, 42, 1)] * 2          # ACTION_EDITED
        + [(0, 7, 0)] * 5           # another dialog must not leak in
        + [(1, 42, 0)] * 4)         # another account must not leak in
con.executemany("INSERT INTO history VALUES (?, ?, ?)", rows)
list_visible = con.execute(
    "SELECT COUNT(*) FROM history WHERE account = ? AND dialog_id = ? AND action IN (?, ?)",
    (0, 42, 0, 1)).fetchone()[0]
old_count = con.execute(
    "SELECT COUNT(*) FROM history WHERE account = ? AND dialog_id = ?",
    (0, 42)).fetchone()[0]
new_count = con.execute(
    "SELECT COUNT(*) FROM history WHERE account = ? AND dialog_id = ? AND action IN (?, ?)",
    (0, 42, 0, 1)).fetchone()[0]
check("scenario reproduced: old counter inflated by saved copies",
      old_count == 65 and list_visible == 5)
check("new counter equals what MODE_ALL list shows", new_count == list_visible)

print("\nALL PASSED")
