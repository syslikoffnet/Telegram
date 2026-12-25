#!/usr/bin/env python3
"""Once-media / deleted-media retention chain hardening (24.12.2026 follow-up):

Root causes found in the audit (batch 3 was not enough):
1  eager once-preserve routed through pengramSaveDeletedMedia, which bailed
   out unless the separate "save deleted media to folder" setting was on —
   with only the keep-once toggle enabled nothing was ever copied.
2  snapshots lost attachPath: stock readAttachPath ignores it for incoming
   messages, so restored ghosts pointed at the volatile Telegram cache.
3  media copies were made ONLY when the public-folder setting was on, and
   only voice copies rewired attachPath — photo/video ghosts kept pointing
   at cache files that Telegram deletes/cleans.
4  outgoing once-media was excluded everywhere (canRetain / emptyMessages /
   saveDeleted) by design — after the peer viewed it, the sender got the
   stock "expired" placeholder.
5  retained once ghosts had no deleted mark unless archiving was on, and
   the keep-in-chat gate could drop the whole batch.

Fixes pinned here:
- serialize() appends an attachPath tail, deserialize() reads it back.
- private copies live in files/pengram_saved/<account>/ named exactly like
  FileLoader attach files (hardlinked per photo size); FileLoader falls
  back to them in getPathToAttach / getLocalFile, getPathToMessage honours
  saved attachPath. Retention no longer depends on the public-folder toggle.
- keep-once protects once-media in BOTH directions; snapshot is always
  saved for retained once-media (mark -> realtime badge); retained once
  ghosts bypass the keep-in-chat batch gate.
- outgoing once-media emptied by a server update is restored in
  putMessagesInternal from the existing row (real media + private copy);
  live outgoing once-media gets a proactive private copy at insert time.
- deleted chat ghosts get the private copy wired as attachPath at bind.
"""
import pathlib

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


MSG = "TMessagesProj/src/main/java/org/telegram/messenger"
UI = "TMessagesProj/src/main/java/org/telegram/ui"

hist = read(MSG, "PengramHistory.java")
check("serialize appends attachPath tail",
      "buffer.writeString(message.attachPath == null ? \"\" : message.attachPath);" in hist)
check("deserialize reads saved attach tail",
      "while (buffer.remaining() > 0)" in hist
      and "savedAttach = candidate;" in hist
      and "message.attachPath = savedAttach;" in hist)
check("saved media dir + name registry",
      "public static File savedMediaDir(int account)" in hist
      and "\"pengram_saved\" + File.separator + account" in hist
      and "public static File getSavedAttachFile(int account, String fileName)" in hist
      and "public static boolean isSavedMediaPath(String path)" in hist)
check("preserveSavedMediaCopy links every photo size + document",
      "public static String preserveSavedMediaCopy(int account, TLRPC.Message message, File source)" in hist
      and "java.nio.file.Files.createLink(dest.toPath(), copySource.toPath())" in hist
      and "FileLoader.getAttachFileName(media.document)" in hist
      and "FileLoader.getAttachFileName(size)" in hist)
check("getSavedAttachPath resolves main copy",
      "public static String getSavedAttachPath(int account, TLRPC.Message message)" in hist)
check("preserveOnceMediaAsync for proactive copies",
      "public static void preserveOnceMediaAsync(final int account, final TLRPC.Message message)" in hist)
check("once retention is direction-agnostic, toggle alone suffices",
      "if (isOnceMedia(message) && !DialogObject.isEncryptedDialog(dialogId)" in hist
      and "if (!PengramConfig.isKeepingOnceMedia())" in hist
      and "isOnceMedia(message) && !message.out" not in hist)

loader = read(MSG, "FileLoader.java")
check("getPathToMessage honours saved attachPath",
      "PengramHistory.isSavedMediaPath(message.attachPath)" in loader)
check("getPathToAttach falls back to saved copy by name",
      "final File stockFile = new File(dir, getAttachFileName(attach, ext));" in loader
      and "PengramHistory.getSavedAttachFile(currentAccount, stockFile.getName())" in loader)
check("getLocalFile falls back to saved copy by name",
      "PengramHistory.getSavedAttachFile(currentAccount, fileName)" in loader)

storage = read(MSG, "MessagesStorage.java")
check("private preserve no longer gated by public-folder setting",
      "if (!PengramConfig.isSavingDeletedMedia(currentAccount)) {" in storage
      and storage.index("preserveSavedMediaCopy(currentAccount, message, file)")
      < storage.index("Публичная копия в папку — отдельная настройка"))
check("emptyMessagesMedia keeps once both directions + preserves",
      "if (pengramKeepOnce && PengramHistory.isOnceMedia(message))" in storage
      and "pengramKeepOnce && !message.out" not in storage)
check("saveDeleted preserves once both directions, snapshot always",
      "final boolean onceMedia = PengramHistory.isOnceMedia(message)\n"
      "                                && !DialogObject.isEncryptedDialog(did);" in storage
      and "if (snapshot != null && (archived || keepVisible || retainAny))" in storage)
check("once ghosts bypass keep-in-chat batch gate",
      "pengramRetainedIds.addAll(onceRetainedDeleted);" in storage
      and "pengramSaveDeleted(dialogId, messages, onceRetainedDeleted)" in storage)
check("outgoing emptied once-media restored in putMessages",
      "pengramRestoreOnceMedia(message);" in storage
      and "message.media = existing.media;" in storage
      and "PengramHistory.preserveOnceMediaAsync(currentAccount, message);" in storage)

chat = read(UI, "ChatActivity.java")
check("deleted ghosts wire private copy at bind",
      "pengramUseSavedMediaCopy(message);" in chat
      and "getSavedAttachPath(currentAccount, message.messageOwner)" in chat
      and "message.attachPathExists = true;" in chat)


# Realtime in-chat retention (the path the docstring above promised but the
# UI side never implemented): saveDeletedSnapshot gated on
# isArchivableSnapshot, which once-media (TTL) can never satisfy, and
# pengramKeepDeletedMessages bailed out on the batch keepInChat gate — so a
# viewed once-photo deleted by the sender vanished from the open chat and
# only reappeared after re-entering it.
snap = hist[hist.index("public static boolean saveDeletedSnapshot"):hist.index("public static boolean saveDeletedSnapshot") + 2500]
check("UI snapshot gate is the unified retention policy",
      "if (!canRetainDeletedMessage(account, dialogId, message)) return false;" in snap
      and "isArchivableSnapshot(dialogId, message, ACTION_DELETED)" not in snap)
keep_slice = chat[chat.index("private ArrayList<Integer> pengramKeepDeletedMessages"):chat.index("private ArrayList<Integer> pengramKeepDeletedMessages") + 4200]
check("once-media bypasses the batch keepInChat gate in chat (mirrors storage)",
      "final boolean batchKeep" in keep_slice
      and "(batchKeep || org.telegram.messenger.PengramHistory.keepInChat(currentAccount, deletedDialogId, java.util.Collections.singletonList(mid)) || org.telegram.messenger.PengramHistory.isOnceMedia(obj.messageOwner))" in keep_slice)

if FAILED:
    print(f"\n{len(FAILED)} FAILED: {', '.join(FAILED)}")
    raise SystemExit(1)
print("\nALL PASSED")
