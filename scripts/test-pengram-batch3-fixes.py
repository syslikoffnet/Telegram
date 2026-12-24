#!/usr/bin/env python3
"""Batch 3 fixes:

1  one-time media: viewed once-media is preserved immediately when keeping/saving
   is enabled; sender deleting the message cannot destroy the saved copy;
   incoming once-media stays as a kept ghost when deleted-retention applies.
   "Burn" confirms to the server for PM/groups/channels (incl. basic-group
   fallback) so media really burns for the sender; outgoing once-media still
   empties normally (direction-aware emptyMessagesMedia).
2  on-device voice transcription: tinylid hears start/middle/end windows,
   a sure-but-foreign verdict yields to a clearly heard user language
   (multi-language route), long voice messages are transcribed in chunks
   cut at quiet points, and an empty result retries with the user route.
3  stories stealth window: compact layout, works without premium by enabling
   the client ghost (ghostMode + dontSendStoryViews) instead of the paywall;
   already-on ghost goes straight to viewing with no server call.
4  dialogs: stuck "end of list" server offset self-heals once per process;
   frozen dialog list cannot survive a resume.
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


history = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramHistory.java")
check("1 isOnceMedia helper", "public static boolean isOnceMedia(TLRPC.Message message)" in history
      and "message.media.ttl_seconds != 0" in history)
check("1 canRetain once branch", "if (isOnceMedia(message) && !DialogObject.isEncryptedDialog(dialogId)" in history
      and "if (!PengramConfig.isKeepingOnceMedia())" in history)

storage = read("TMessagesProj/src/main/java/org/telegram/messenger/MessagesStorage.java")
check("1 preserve at sender-delete", "final boolean preserveOnce = onceMedia && (forceSave || keepOnceMedia" in storage
      and "if ((archivable && (archived || keepVisible)) || preserveOnce || retainAny)" in storage)
check("1 snapshot for retained once", "final boolean retainAny = PengramHistory.canRetainDeletedMessage(currentAccount, did, message);" in storage
      and "(archivable || retainAny) ? PengramHistory.serialize(message) : null" in storage)
check("1 eager preserve method", "public void pengramPreserveOnceMedia(long dialogId, TLRPC.Message message)" in storage)
check("1 empty direction-aware", "final boolean pengramKeepOnce = PengramConfig.isKeepingOnceMedia();" in storage
      and "if (pengramKeepOnce && PengramHistory.isOnceMedia(message))" in storage)

mc = read("TMessagesProj/src/main/java/org/telegram/messenger/MessagesController.java")
check("1 eager preserve on view", "getMessagesStorage().pengramPreserveOnceMedia(messageObject.getDialogId(), messageObject.messageOwner);" in mc)
check("4 dialogs offset self-heal", "pengramHealedDialogOffset" in mc
      and "i_dialogsLoadOffsetId] == Integer.MAX_VALUE" in mc
      and "setDialogsLoadOffset(folderId, 0, 0, 0, 0, 0, 0)" in mc)

chat = read("TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java")
check("1 burn channel resolution", "TLRPC.InputChannel burnChannel = null;" in chat
      and "markMessageAsRead2(burnDialogId, id, burnChannel, 0, 0, false)" in chat)
check("1 burn basic-group fallback", "req.id.add(id);" in chat and "pengramPreserveOnceMedia(messageObject.getDialogId()" in chat)
check("1 burn local content read", "markMessagesContentAsRead(messageObject.getDialogId(), ids, 0, 0)" in chat)

asr = read("TMessagesProj/src/main/java/org/telegram/ui/Dictation/DictationAsr.java")
check("2 lid aggregated windows", "private static float[] predictAggregated(float[] pcm, int[] speechMsOut)" in asr
      and "pcm.length / 2 - window / 2" in asr)
check("2 user-language prior", "preferredFallbackLang(fallback, v.lang, probs)" in asr
      and "probs[i] >= topP * .35f" in asr)
check("2 chunked transcription", "transcribeInternal" in asr and "quietestCut(pcm, end, start + 16000)" in asr
      and "start * 1000 / 16000" in asr)
check("2 empty-result retry", "retrying with user route" in asr
      and "(out.text.isEmpty() || pengramWrongScript(out.text, r.first(), route.first()))" in asr)

stealth = read("TMessagesProj/src/main/java/org/telegram/ui/Stories/StealthModeAlert.java")
check("3 compact stealth window", "dp(56)" in stealth and "createFrame(56, 56" in stealth)
check("3 ghost enable without premium", "setGhostMode(true)" in stealth
      and "setDontSendStoryViews(true)" in stealth
      and "isNotSendingStoryViews()) {" in stealth)
config = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java")
check("3 setDontSendStoryViews setter", "public static void setDontSendStoryViews(boolean value)" in config)

dialogs = read("TMessagesProj/src/main/java/org/telegram/ui/DialogsActivity.java")
check("4 unfreeze on resume", "if (dialogsListFrozen)" in dialogs
      and "setDialogsListFrozen(false);" in dialogs.split("public void onResume()", 1)[1].split("}", 1)[0]
      if "public void onResume()" in dialogs else False)

if FAILED:
    print(f"\n{len(FAILED)} FAILED: {FAILED}")
    raise SystemExit(1)
print("\nALL BATCH-3 CHECKS PASSED")
