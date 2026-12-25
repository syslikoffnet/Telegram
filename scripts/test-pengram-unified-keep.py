#!/usr/bin/env python3
"""Guards: unified retention — everything kept as a chat ghost also gets a
private media copy and an archive snapshot; ephemeral content is retained too."""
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
check("ephemeral helper exists", "public static boolean isRetainableEphemeral(long dialogId, TLRPC.Message message)" in ph)
check("ephemeral helper requires content", "(message.media != null || message.message != null && !message.message.isEmpty())" in ph)
check("ephemeral helper gated by local keep", "PengramLocalKeep.keepDeletedMessages();" in ph)
check("canRetain falls back to ephemeral retention",
      "return isRetainableEphemeral(dialogId, message);" in ph)
check("pending edit snapshot also covers ephemeral",
      "&& !isRetainableEphemeral(MessageObject.getDialogId(message), message))) return;" in ph)

ms = read("messenger/MessagesStorage.java")
check("retention decided before media preserve",
      "final boolean retainAny = PengramHistory.canRetainDeletedMessage(currentAccount, did, message);" in ms)
check("retained ghosts always preserve media",
      "if ((archivable && (archived || keepVisible)) || preserveOnce || retainAny) {" in ms)
check("snapshot serialized for retained ghosts",
      "final byte[] snapshot = (archivable || retainAny) ? PengramHistory.serialize(message) : null;" in ms)
check("snapshot saved for retained ghosts",
      "if (snapshot != null && (archived || keepVisible || retainAny)) {" in ms)
check("retainable list driven by retainAny", "if (snapshot != null && retainAny) {" in ms)

# mixed-batch partition and once bypass must stay intact
check("mixed batch split stays", "if (deleteNormally.isEmpty()) {" in ms)
check("once ghosts bypass keep-in-chat gate", "pengramRetainedIds.addAll(onceRetainedDeleted);" in ms)


check("savedMediaDir uses the static files-dir accessor (javac: instance "
      "getFilesDir() from a static method does not compile)",
      "ApplicationLoader.getFilesDir()" not in ph
      and "ApplicationLoader.getFilesDirFixed()" in ph)

print("\nALL PASSED")
