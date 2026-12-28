#!/usr/bin/env python3
# Pin-тест: merge призраков при загрузке чата (механика AyuGram).
# Строки сообщений storage удаляет штатно; сохранённые снимки удалённых
# встраиваются обратно в список при каждой загрузке батча в окне его id —
# призрак переживает перезаход независимо от кэша меток и удержания строк.
import re, sys

def read(p):
    return open(p, encoding="utf-8").read()

H = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramHistory.java")
PH = read("TMessagesProj/src/main/java/org/telegram/ui/PengramHistoryChatActivity.java")
C = read("TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java")
AL = read("TMessagesProj/src/main/java/org/telegram/messenger/ApplicationLoader.java")

fails = []
def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond:
        fails.append(name)

# 1) Загрузчик снимков в окне id батча
m = re.search(r"getDeletedSnapshotsInRange\(int account, long dialogId, int minId, int maxId, int limit\) \{(.*?)\n    \}", H, re.S)
check("1 snapshots loader exists", m is not None)
body = m.group(1) if m else ""
check("2 only ACTION_DELETED with data", "action = ?" in body and "ACTION_DELETED" in body and "data IS NOT NULL" in body)
check("3 window by message_id", "message_id >= ?" in body and "message_id <= ?" in body)
check("4 entries carry id+data", "entry.data = c.getBlob(1)" in body and "entry.messageId = c.getInt(0)" in body)

# 2) Merge в didLoadedMessages
m2 = re.search(r"private void pengramMergeDeletedSnapshots\(ArrayList<MessageObject> messArr\) \{(.*?)\n    private void pengramApplyDeletedState", C, re.S)
check("5 merge helper exists", m2 is not None)
mb = m2.group(1) if m2 else ""
check("6 window from batch ids", "Math.min(minId, mo.getId())" in mb and "Math.max(maxId, mo.getId())" in mb)
check("7 dedup against loaded", "present.contains(snapshot.messageId)" in mb)
check("8 own-deleted skipped", "isUserDeleted(currentAccount, dialog_id, snapshot.messageId)" in mb)
check("9 ghost marked + not stock-deleted", "ghost.pengramDeleted = true" in mb and "ghost.deleted = false" in mb)
check("10 snapshot deserialized", "deserializeSnapshot(currentAccount, dialog_id, snapshot.messageId, snapshot.data)" in mb)
check("11 saved media copy attached", "pengramUseSavedMediaCopy(ghost)" in mb)
check("12 topic gate", "ghostTopId != threadMessageId" in mb and "ghostTopId != 0" in mb)
check("13 inserted into batch", "messArr.add(insertAt, ghost)" in mb)

# 3) Вызов до основной обработки + поправка count
ci = C.index("pengramMergeDeletedSnapshots(messArr)")
main_loop = C.index("for (int a = 0; a < messArr.size(); a++) {", ci)
check("14 call site before main loop", ci < main_loop)
check("15 gates: default mode, not secret, own dialog", "chatMode == MODE_DEFAULT && currentEncryptedChat == null" in C)
check("16 count adjusted after merge", "pengramMessSizeBefore == count" in C and "count = messArr.size()" in C)

# 4) База прогрета в фоне на старте: merge не платит открытием/миграцией на UI-потоке
check("17 warmUp() exists + flag", "public static void warmUp()" in H and "public static boolean isWarmedUp()" in H)
check("18 snapshots loader gated on warmedUp", "if (!warmedUp)" in H and "getDeletedSnapshotsInRange" in H)
check("19 ApplicationLoader warms at start", "PengramHistory.warmUp();" in AL)
check("20 merge call site triggers warmUp", "PengramHistory.warmUp();" in C)

# 5) Призрак валидируется при сборке: битая копия не роняет didLoadedMessages
_mg = C[C.index("private void pengramMergeDeletedSnapshots"):C.index("private void pengramApplyDeletedState")]
check("21 merge cheap + time-boxed, no layout on UI thread", "resetLayout()" not in _mg
      and "mergeDeadline" in _mg and "snapshot.data = null" in _mg
      and "getDeletedSnapshotsInRange(currentAccount, dialog_id, minId, maxId, 200)" in _mg)
check("22 empty/dateless snapshots skipped", "ghostMessage.date == 0" in C and "TL_messageEmpty" in C)
check("23 ghost dialog normalized", "ghostMessage.dialog_id = dialog_id;" in C)

# 6) Биндинг/переразметка призраков не роняют вход: каждый pengram-хук на
#    пути входа в чат/экран удалёнок защищён вокруг живой ячейки.
def region(text, start, end):
    a = text.find(start)
    b = text.find(end, a) if a >= 0 else -1
    return text[a:b] if a >= 0 and b > a else ""

rt = region(PH, "private void refreshTheme()", "public void onResume()")
check("24 refreshTheme resetLayout guarded + fallback",
      "try {" in rt and "buildTextFallback(item.entry)" in rt and "broken.add(item)" in rt)
ob = region(PH, "public void onBindViewHolder", "public int getItemCount()")
check("25 deleted-view bind guarded + fallback",
      "catch (Throwable e)" in ob and "buildTextFallback(item.entry)" in ob and "catch (Throwable e2)" in ob)
fb = region(PH, "private MessageObject buildTextFallback", "Archived messages are local snapshots")
check("26 text fallback never throws", "catch (Throwable e)" in fb and "return null;" in fb
      and "if (entry == null)" in fb)
at = region(C, "if (message.pengramDeleted || message.pengramBurned)", "private int pengramMarksSignature")
check("27 applyDeletedState cell tail guarded", "catch (Throwable e)" in at and "forceResetMessageObject()" in at)
rn = region(C, "private void pengramRefreshMarkedCellsNow", "private final Runnable pengramMarksListener")
check("28 refreshMarkedCellsNow per-cell guarded", "catch (Throwable e)" in rn and "forceResetMessageObject()" in rn)
check("29 deleted-view scroll clamped", "Math.max(0, firstVisible + items.size() - oldSize)" in PH)
check("30 loader newest-first (time-box keeps fresh ghosts)", "ORDER BY message_id DESC" in H)
check("31 guard reads honour TTL", "System.currentTimeMillis() - ts <= GUARD_TTL" in H and "System.currentTimeMillis() - ts <= SAVE_TTL" in H)
check("32 guard getters off containsKey", "userDeletedGuard.containsKey(guardKey(account, dialogId, messageId))" not in H)

print()
if fails:
    print("FAILURES:", len(fails)); sys.exit(1)
print("ALL PASS")
