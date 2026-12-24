#!/usr/bin/env python3
"""Follow-up fixes (24.12.2026):

1  copy author signature: deleted/protected copies routed through
   SendMessagesHelper (stock forward path) must sign too — the text and
   media branches there used to send unsigned copies while PengramCopySender
   signed correctly. Signing is one operation (signedCopy) because
   signedBlock shifts entities in place. In DMs from_id may be absent, so
   author resolution falls back to the dialog peer for incoming messages.
2  edit history: tapping a message shows the current version first and older
   versions below it (list reversed, scrolled to top); a message that was
   edited and then deleted shows its whole chain — the deleted row is the
   final version (the edit duplicate with the same text is dropped), and
   tapping such a ghost opens the chain instead of the dialog-wide deleted
   list.
3  reply to a deleted message: the glued quote prefix ends with a single
   newline, not a blank line that inflated the outgoing message.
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

reply = read(MSG, "PengramDeletedReply.java")
check("3 deleted-reply prefix is a single newline",
      'final String prefix = head + "\\n";' in reply
      and 'head + "\\n\\n"' not in reply)
check("3/1 senderName DM fallback (dialog peer when from_id absent)",
      "if (from == 0 && message.messageOwner != null && !message.messageOwner.out"
      " && message.getDialogId() > 0)" in reply
      and "from = message.getDialogId();" in reply)

copysender = read(MSG, "PengramCopySender.java")
check("1 SignedText + signedCopy public API",
      "public static final class SignedText" in copysender
      and "public static SignedText signedCopy(MessageObject message, String text,"
      " ArrayList<TLRPC.MessageEntity> entities)" in copysender)
check("1 authorName DM fallback",
      "from = message.getDialogId();" in copysender)

helper = read(MSG, "SendMessagesHelper.java")
check("1 text deleted-copy branch signs via signedCopy",
      "PengramCopySender.signedCopy(msgObj, msgObj.messageText.toString(),"
      " msgObj.messageOwner.entities)" in helper
      and "SendMessageParams.of(signed.text, peer, null, replyToTopMsg, webPage,"
      " webPage != null, signed.entities," in helper)
check("1 old unsigned text-branch call is gone",
      "SendMessageParams.of(msgObj.messageText.toString(), peer, null, replyToTopMsg,"
      " webPage, webPage != null, msgObj.messageOwner.entities," not in helper)
check("1 media deleted-copy branch signs caption+entities",
      "PengramCopySender.signedCopy(msgObj," in helper
      and "null, signed.text, signed.entities, null, null, 0, null, notify,"
      " scheduleDate, 0, null);" in helper
      and "signed.text, null, peer, null, replyToTopMsg, null, null, null," in helper
      and "notify, scheduleDate, null, null, false);" in helper)
check("1 exactly two signedCopy call sites in helper",
      helper.count("PengramCopySender.signedCopy(msgObj") == 2)

hchat = read(UI, "PengramHistoryChatActivity.java")
check("2 single-message chain includes the deleted final version",
      "filter = singleMessageId != 0 ? PengramHistory.FILTER_CHANGES"
      " : PengramHistory.FILTER_EDITED;" in hchat)
check("2 edit->delete duplicate dropped, deleted row kept",
      "editItem.message.messageText, lastItem.message.messageText" in hchat
      and "items.remove(i - 1);" in hchat)
check("2 chain reversed: current on top, older below",
      "java.util.Collections.reverse(items.subList(chainStart, items.size()));" in hchat)
check("2 single chain opens scrolled to the current version",
      "int target = singleMessageId != 0 ? 0 : items.size() - 1;" in hchat)

chat = read(UI, "ChatActivity.java")
check("2 tap on edited-then-deleted ghost opens its chain",
      "org.telegram.messenger.PengramHistory.getEditCount(messageObject.getDialogId(),"
      " messageObject.getId()) > 0" in chat
      and "PengramHistoryChatActivity.MODE_EDITED, messageObject.getId())" in chat)

if FAILED:
    print(f"\n{len(FAILED)} FAILED: {', '.join(FAILED)}")
    raise SystemExit(1)
print("\nALL PASSED")
