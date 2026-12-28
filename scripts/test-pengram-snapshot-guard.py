#!/usr/bin/env python3
# Pin-тест: зависание входа в Избранное (watchdog поймал readString в мердже).
# Корни:
#  1) serialize() брал new byte[buffer.limit()] = ЁМКОСТЬ (getObjectSize+attachLen+64),
#     а не записанную длину — в снапшот попадали хвостовые нули длиной,
#     не кратной 4.
#  2) Хвост после TL читался циклом while(remaining>0) readString(false);
#     штатный readString(false) при ошибке СБРАСЫВАЕТ позицию и возвращает "" —
#     при остатке 1..3 байта цикл крутился вечно на месте.
# Фикс: записанная длина в serialize, GuardedNativeByteBuffer (строгие чтения —
# любая граница = CorruptSnapshotException), progress-guard в хвостовом цикле,
# карантин битых blob (UPDATE data=NULL), иначе тот же снапшот вешал бы каждый вход.
import sys

def read(p):
    return open(p, encoding="utf-8").read()

H = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramHistory.java")

fails = []
def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond:
        fails.append(name)

# 1) serialize: ровно записанное, не ёмкость
ser = H[H.index("public static byte[] serialize("):H.index("public static TLRPC.Message deserialize(byte[] stored)")]
check("1 serialize uses written length", "final int writtenLength = buffer.position();" in ser
      and "new byte[writtenLength]" in ser and "buffer.limit()" not in ser)

# 2) Строгий буфер
check("2 guarded buffer class", "class GuardedNativeByteBuffer extends org.telegram.tgnet.NativeByteBuffer" in H)
check("3 strict int32", "public int readInt32(boolean exception)" in H and "requireRemaining(4)" in H)
check("4 strict string bounds", "string size " in H and "l > remaining()" in H)
check("5 corrupt exception type", "class CorruptSnapshotException extends RuntimeException" in H)

# 3) deserializeUnpacked на строгом буфере + прогресс-гард хвоста
du = H[H.index("private static TLRPC.Message deserializeUnpacked"):H.index("кэш распакованных снимков")]
check("6 guarded buffer used", "new GuardedNativeByteBuffer(data.length)" in du)
check("7 tail loop progress guard", "pengramTailPos" in du and "pengramPos == pengramTailPos" in du)
check("8 corrupt rethrown", "catch (CorruptSnapshotException e)" in du and "throw e;" in du)

# 4) Карантин и быстрый отказ
check("9 quarantine nulls blob", "SET data = NULL WHERE account = ? AND dialog_id = ? AND message_id = ?" in H
      and "quarantineCorruptSnapshot" in H)
ds = H[H.index("public static TLRPC.Message deserializeSnapshot"):H.index("сжатие записей")]
check("10 snapshot quarantines on corrupt", "quarantineCorruptSnapshot(account, dialogId, messageId, stored.length)" in ds)
check("11 bad set fast path", "badSnapshots.contains(pendingKey(account, dialogId, messageId))" in ds)
d = H[H.index("public static TLRPC.Message deserialize(byte[] stored, int account)"):H.index("private static final class CorruptSnapshotException")]
check("12 plain deserialize maps corrupt to null", "catch (CorruptSnapshotException e)" in d and "return null;" in d)

print()
if fails:
    print("FAILURES:", len(fails)); sys.exit(1)
print("ALL PASS")
