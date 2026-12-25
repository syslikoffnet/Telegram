#!/usr/bin/env python3
"""Queue shield: BOTH DispatchQueue (player/camera) and DispatchQueue2 (all main
queues: stage/global/storage/search) must guard posted runnables — an unguarded
throw kills the queue thread forever. The history screen must never render
silent void on load failure."""
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent

def read(rel):
    return (ROOT / rel).read_text(encoding="utf-8")

def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond:
        raise AssertionError(name)

dq2 = read("TMessagesProj/src/main/java/org/telegram/messenger/DispatchQueue2.java")
dq1 = read("TMessagesProj/src/main/java/org/telegram/messenger/DispatchQueue.java")
act = read("TMessagesProj/src/main/java/org/telegram/ui/PengramHistoryChatActivity.java")

for label, src in [("DispatchQueue2", dq2), ("DispatchQueue", dq1)]:
    check(label + " guards posted runnables", "guardRunnable(runnable)" in src and "runnable failed" in src)
    check(label + " unwraps on cancel", "unwrapRunnable(runnable)" in src)
    check(label + " protects handleMessage", "handleMessage failed" in src)

check("dq2 pending path stores guarded runnable", "new Pending(PENDING_RUNNABLE, guarded, null, uptime)" in dq2)
check("dq2 front pending path stores guarded", "new Pending(PENDING_FRONT_RUNNABLE, guarded, null, 0)" in dq2)
check("dq2 cancel matches wrapped in pending list", "pending.get(i).runnable == target" in dq2)
check("dq2 cleanup clears shield map", "wrappedRunnables.clear()" in dq2)

check("history screen builds both message variants", "buildMessages(entries)" in act and "boolean includePrevious" not in act)
check("history screen failure renders visible error",
      "PengramHistoryReadFailed" in act and "emptyView.setVisibility(View.VISIBLE)" in act)
check("history screen failure still releases reload state", "loadingEntries = false;" in act)

print("\nALL PASSED")
