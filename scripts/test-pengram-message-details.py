#!/usr/bin/env python3
"""Section 4 regression test: message details (детали сообщения).

Long-press menu gains OPTION_PENGRAM_DETAILS (info icon, all
non-sponsored messages with a real id). The handler opens a dialog
built in pengramShowMessageDetails: message/dialog ids, sender name
+ id (resolved via getUserOrChat), in/out, date + edit date, views,
forwards, forward source, reply target, album id, auto-delete TTL,
post author, and media specifics (document name/mime/size/DC, max
photo dimensions, webpage URL). Buttons copy the id or the whole
text. No new setting, so no search-index/exportable plumbing.
"""
import pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
def read(rel):
    p = ROOT / rel
    return p.read_text(encoding="utf-8", errors="ignore") if p.exists() else ""

ca = read("TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java")
en = read("TMessagesProj/src/main/res/values/strings.xml")
ru = read("TMessagesProj/src/main/res/values-ru/strings.xml")
fail = []
def chk(cond, msg):
    if not cond: fail.append(msg)
    print(("PASS " if cond else "FAIL ") + msg)

chk("OPTION_PENGRAM_DETAILS = 929" in ca, "option id allocated after 928")
chk("options.add(OPTION_PENGRAM_DETAILS);" in ca, "menu item added")
chk("if (!message.isSponsored() && message.getId() != 0)" in ca, "menu gated to real messages")
chk("case OPTION_PENGRAM_DETAILS:" in ca, "handler case exists")
chk("pengramShowMessageDetails(selectedObject);" in ca, "handler opens the dialog")
chk("private void pengramShowMessageDetails(MessageObject message)" in ca, "details builder exists")
for frag, label in [
    ("message.getId()", "message id"),
    ("message.getDialogId()", "dialog id"),
    ("getUserOrChat(fromId)", "sender resolution"),
    ("UserObject.getUserName", "sender user name"),
    ("message.isOut()", "in/out"),
    ("owner.edit_date", "edit_date"),
    ("owner.views", "views"),
    ("owner.forwards", "forwards count"),
    ("owner.fwd_from.from_name", "forward source"),
    ("owner.reply_to.reply_to_msg_id", "reply target"),
    ("owner.grouped_id", "album id"),
    ("owner.ttl_period", "auto-delete ttl"),
    ("owner.post_author", "post author"),
    ("message.getDocumentName()", "document name"),
    ("AndroidUtilities.formatFileSize(document.size)", "document size"),
    ("document.dc_id", "document dc"),
    ("message.photoThumbs", "photo sizes"),
    ("TL_messageMediaWebPage", "webpage url"),
    ("PengramDetailsCopyAll", "copy-all button"),
    ("PengramDetailsCopyId", "copy-id button"),
]:
    chk(frag in ca, f"details include {label}")

for name in ["PengramMenuDetails", "PengramDetailsTitle", "PengramDetailsId", "PengramDetailsDialog",
             "PengramDetailsSender", "PengramDetailsDate", "PengramDetailsEdited", "PengramDetailsViews",
             "PengramDetailsForwards", "PengramDetailsForwardFrom", "PengramDetailsReplyTo",
             "PengramDetailsAlbum", "PengramDetailsTtl", "PengramDetailsPostAuthor", "PengramDetailsMedia",
             "PengramDetailsOutgoing", "PengramDetailsIncoming", "PengramDetailsCopyId",
             "PengramDetailsCopyAll", "PengramDetailsCopied"]:
    chk(f'name="{name}"' in en and f'name="{name}"' in ru, f"string {name} EN+RU")
    chk(f"R.string.{name}" in ca, f"string {name} referenced")

print()
if fail:
    print(f"{len(fail)} FAILURES:")
    for f in fail: print(" -", f)
    sys.exit(1)
print("ALL OK")
