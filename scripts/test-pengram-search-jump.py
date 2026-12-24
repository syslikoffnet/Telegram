#!/usr/bin/env python3
"""Guards: in-chat search must behave like stock Telegram — a fresh search
auto-jumps to the newest hit and the up/down arrows move through the merged
(server + archived deleted) result list. The archived layer may only keep
the view when the user already opened a deleted snapshot; it must never
swallow the stock jump."""
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
BASE = ROOT / "TMessagesProj/src/main/java/org/telegram"

def read(rel):
    return (BASE / rel).read_text(encoding="utf-8")

def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond:
        raise AssertionError(name)

ca = read("ui/ChatActivity.java")
start = ca.index("id == NotificationCenter.chatSearchResultsAvailable")
end = ca.index("id == NotificationCenter.chatSearchResultsLoading", start)
handler = ca[start:end]

check("dead pending-server flag fully removed", "pendingDeletedServerResult" not in ca)
check("stock jump scroll kept in handler",
      "scrollToMessageId(messageId, 0, true, did == dialog_id ? 0 : 1, true, 0)" in handler)
check("exactly one jump suppression (the ghost guard)",
      handler.count("jumpToMessage = false") == 1)
check("ghost guard keeps opened deleted snapshot in view",
      "messagesSearchAdapter.getDeletedResult(currentHit) != null" in handler
      and "jumpToMessage = false;" in handler)
check("jump settles the pending local auto-open",
      "pendingDeletedSearchQuery = null;" in handler)
check("handler no longer waits for local search before jumping",
      "pendingDeletedSearchQuery |= " not in handler
      and "Wait for the matching local search" not in handler)

check("navigation follows the local query, not stale searchingQuery",
      "&& !TextUtils.isEmpty(messagesSearchAdapter.getLocalQuery());" in ca
      and "!TextUtils.isEmpty(searchingQuery);\n        if (localDeletedNavigation)" not in ca)
check("arrow navigation walks the merged list",
      "private void goToNextOrPrevSearchMessage(boolean searchUp)" in ca
      and "pengramOpenLocalSearchResult(next);" in ca)
check("local auto-open on Enter kept for deleted-only queries",
      "if (localSearchHitMessageId == 0) {\n                pengramOpenLocalSearchResult(0);" in ca)

check("no stale-index suppression left in handler",
      "localDeletedSearchIndex >= 0" not in handler)
check("jump is not gated on the pending local query",
      "pendingDeletedSearchQuery != null" not in handler)
check("arrow handler does not depend on searchingQuery",
      "searchingQuery" not in ca[ca.index("private void goToNextOrPrevSearchMessage"):
                                 ca.index("private void loadLastUnreadMention")])

print("\nALL PASSED")
