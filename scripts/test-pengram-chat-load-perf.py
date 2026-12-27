#!/usr/bin/env python3
# Pin-тест: загрузка чата не платит полную цену merge на каждом батче.
#  - shouldMergeDeletedSnapshots: метки загружены и пусты → merge пропускается
#    без запроса в базу (снимков нет — loadMarks лечит метки из снимков);
#  - deserializeSnapshot: кэш распакованных байт (16 МБ), ключ включает хэш
#    сжатого blob — перезаписанный снимок не отдаст старую распаковку;
#  - deserialize делегирует в deserializeUnpacked (один хвост на всех);
#  - билдеры экрана удалёнок идут через кэш и освобождают blob'ы собранных
#    записей (память экрана при глубокой прокрутке не распухает).
import re, sys
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent

def read(rel):
    return (ROOT / rel).read_text(encoding="utf-8")

H = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramHistory.java")
C = read("TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java")
P = read("TMessagesProj/src/main/java/org/telegram/ui/PengramHistoryChatActivity.java")

fails = []
def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond:
        fails.append(name)

m = re.search(r"public static boolean shouldMergeDeletedSnapshots\(int account, long dialogId\) \{(.*?)\n    \}", H, re.S)
check("1 merge gate helper exists", m is not None)
gb = m.group(1) if m else ""
check("2 gate: not loaded -> merge", "marksLoadedDialogs.contains(key)" in gb and "return true" in gb)
check("3 gate: loaded+empty -> skip", "fastMarksByDialog.get(key)" in gb and "!set.isEmpty()" in gb)
check("4 merge helper gated", "shouldMergeDeletedSnapshots(currentAccount, dialog_id)" in C)

check("5 deserialize delegates", "return deserializeUnpacked(unpack(stored), account);" in H)
m2 = re.search(r"public static TLRPC\.Message deserializeSnapshot\(int account, long dialogId, int messageId, byte\[\] stored\) \{(.*?)\n    \}", H, re.S)
check("6 deserializeSnapshot exists", m2 is not None)
sb = m2.group(1) if m2 else ""
check("7 cache key includes hash+length", "Arrays.hashCode(stored)" in sb and "stored.length" in sb)
check("8 cache bounded 16MB", "SNAPSHOT_CACHE_MAX_BYTES = 16 * 1024 * 1024" in H and "snapshotBytesCacheSize > SNAPSHOT_CACHE_MAX_BYTES" in sb)
check("9 cache synchronized", "synchronized (snapshotBytesCache)" in sb)

check("10 builders via snapshot cache", "deserializeSnapshot(currentAccount, entry.dialogId, entry.messageId, entry.data)" in P
      and "deserializeSnapshot(currentAccount, entry.dialogId, entry.messageId, entry.prevData)" in P)
check("11 no direct deserialize(entry) left", "PengramHistory.deserialize(entry" not in P)
check("12 blobs freed after build", "entry.data = null;" in P and "entry.prevData = null;" in P)

print()
if fails:
    print("FAILURES:", len(fails)); sys.exit(1)
print("ALL PASS")
