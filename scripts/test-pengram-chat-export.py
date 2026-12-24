#!/usr/bin/env python3
"""Task 10 regression test: chat export in a foreground service.

Verifies, statically:
  - the export core is fragment-free and talks through ProgressListener;
  - closing the chat does not cancel a running export;
  - the chosen destination is only written after the full document was
    assembled in a temp file (a cancelled export leaves no ready file);
  - JSON format (format=1) emits parseable JSON objects with a media
    data-URL expansion in copyJson;
  - the service is a dataSync foreground service with progress+Cancel
    notification, re-checks the export gates and timeout handling;
  - ChatActivity starts the service instead of owning the exporter, and
    refuses a second concurrent export;
  - strings exist in EN and RU, and the service is registered in the manifest.
"""
import pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
def read(rel):
    p = ROOT / rel
    return p.read_text(encoding="utf-8", errors="ignore") if p.exists() else ""

CORE = "TMessagesProj/src/main/java/org/telegram/ui/Components/PengramChatExport.java"
SVC = "TMessagesProj/src/main/java/org/telegram/ui/Components/PengramChatExportService.java"
CHAT = "TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java"
MANIFEST = "TMessagesProj/src/main/AndroidManifest.xml"

core = read(CORE); svc = read(SVC); chat = read(CHAT); manifest = read(MANIFEST)
fail = []
def chk(cond, msg):
    if not cond: fail.append(msg)
    print(("PASS " if cond else "FAIL ") + msg)

# --- core: fragment-free, listener based ---
chk("private final ChatActivity fragment" not in core, "no ChatActivity field in core")
chk("import org.telegram.ui.ChatActivity" not in core, "no ChatActivity import in core")
chk("AlertDialog" not in core, "no AlertDialog in core (progress moved to service)")
chk("interface ProgressListener" in core, "ProgressListener interface exists")
chk("public void start(Uri destination, boolean media, int format, ProgressListener listener)" in core,
    "start(Uri, media, format, listener) exists")
chk("restoreSelection(int savedFormat, boolean savedMedia)" in core, "restoreSelection retained")
chk("selectedFormat()" in core and "includesMedia()" in core, "selectedFormat/includesMedia retained")
chk("showResult" not in core and "onPickerResult" not in core and "choose()" not in core,
    "old picker/result/dialog helpers removed")

# --- atomic destination write (temp file, copy after success) ---
chk('new File(directory, "export" + stageSuffix())' in core, "assembles into a temp file first")
chk("copyToDestination(assembled, destination)" in core, "copies temp file to the destination only after success")
chk("check();" in core, "cancellation checks present")
fin = re.search(r"An interrupted/failed export must never masquerade(.{0,900})", core, re.S)
chk(bool(fin) and "context.getContentResolver().delete(destination" in fin.group(0)
    and "current.onFinished(this, done)" in fin.group(0),
    "failed/cancelled export deletes the destination and reports via listener")

# --- preserved behaviour ---
chk("safeMime" in core, "attachment MIME validation preserved")
chk("PengramHistory.forEachDeleted" in core, "locally deleted messages preserved")
chk("exportedFiles" in core and "writtenMedia" in core, "media counters present")

# --- JSON format ---
chk("private String renderJson(TLRPC.Message msg, Attachment a, String section)" in core, "renderJson exists")
chk('format == 1 ? renderJson' in core, "JSON render dispatch wired")
chk("private void copyJson(File source, OutputStream out)" in core, "copyJson exists")
chk('"pengram-inline:"' in core and 'data:" + item.mime + ";base64,"' in core,
    "JSON media expands to data URLs like HTML")
chk('\\"messages\\":[' in core and 'write(out, "]}")' in core, "JSON document envelope is closed")
chk("private static String jsonString(String value)" in core, "jsonString escaper exists")
for frag in ['\\"id\\"','\\"date_iso\\"','\\"from_id\\"','\\"out\\"','\\"section\\"',
             '\\"attachment\\"','\\"forward_from\\"','\\"reply_to_msg_id\\"','\\"edit_date\\"']:
    chk(frag in core, "JSON field " + frag)

# --- service ---
chk("class PengramChatExportService extends Service" in svc, "service class exists")
chk("implements PengramChatExport.ProgressListener" in svc, "service implements the listener")
chk("startForeground(NOTIFICATION_ID" in svc, "service goes foreground")
chk("FOREGROUND_SERVICE_TYPE_DATA_SYNC" in svc, "dataSync foreground type")
chk("OTHER_NOTIFICATIONS_CHANNEL" in svc, "uses the other-notifications channel")
chk("checkOtherNotificationsChannel()" in svc, "channel checked before use")
chk("ACTION_CANCEL" in svc and "PendingIntent.getService" in svc, "Cancel action in the notification")
chk("active.cancel()" in svc, "Cancel reaches the exporter")
chk("EXTRA_DESTINATION" in svc and "Uri.parse(value)" in svc, "destination travels in the intent")
chk("KEY_EXPORT_CHAT" in svc and "canExport(account, dialogId, mergeDialogId)" in svc,
    "service re-checks the export gates")
chk("getEncryptedChat(DialogObject.getEncryptedChatId(dialogId))" in svc, "encrypted chats rejected in service")
chk("noforwards" in svc, "noforwards rejected in service")
chk("onTimeout(int startId, int fgsType)" in svc, "dataSync timeout handled")
chk("START_NOT_STICKY" in svc, "service is not restarted implicitly")
chk("isBusy()" in svc and "activeExport != null" in svc, "single-export guard in the service")
chk("android.R.drawable.stat_sys_download_done" in svc and "android.R.drawable.stat_sys_download" in svc,
    "notification icons are real framework drawables (no stat_sys_done/stat_sys_warning)")
chk("ACTION_VIEW" in svc and "application/json" in svc and '"text/html"' in svc,
    "finished notification opens the exported file")

# --- ChatActivity wiring ---
chk("PengramChatExportService.isBusy()" in chat, "chat checks for a running export")
chk("PengramChatExportService.start(getContext()" in chat, "chat starts the service")
chk("PengramChatExportService.createIntent(getContext(), currentAccount, dialog_id" in chat,
    "service intent built from the current chat")
chk('which >= 2 ? 1 : 0' in chat and "which % 2 == 0" in chat, "format/media menu mapping")
chk('pengramSavedExportFormat == 1 ? "application/json" : "text/html"' in chat, "picker MIME follows format")
chk("pengramChatExport" not in chat, "chat no longer owns an exporter instance")
chk("pengramChatExport.cancel()" not in chat, "closing the chat does not cancel the export")
chk("PengramExportAlreadyRunning" in chat, "second export is refused with a message")

# --- manifest + strings ---
chk("org.telegram.ui.Components.PengramChatExportService" in manifest, "service registered in manifest")
chk('android:foregroundServiceType="dataSync"' in manifest.split("PengramChatExportService")[1][:400],
    "manifest declares the dataSync type")
en = read("TMessagesProj/src/main/res/values/strings.xml")
ru = read("TMessagesProj/src/main/res/values-ru/strings.xml")
for key in ["PengramExportJson", "PengramExportAlreadyRunning"]:
    chk(f'name="{key}"' in en, "EN string " + key)
    chk(f'name="{key}"' in ru, "RU string " + key)
d_en = re.search(r'name="PengramExportDone">([^<]*)<', en)
d_ru = re.search(r'name="PengramExportDone">([^<]*)<', ru)
chk(bool(d_en) and "Counts:" in d_en.group(1), "EN PengramExportDone documents the numbers")
chk(bool(d_ru) and "\u0427\u0438\u0441\u043b\u0430:" in d_ru.group(1), "RU PengramExportDone documents the numbers")

print()
if fail:
    print(f"{len(fail)} FAILURES:")
    for f in fail: print(" -", f)
    sys.exit(1)
print("ALL OK")
