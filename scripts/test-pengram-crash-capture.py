#!/usr/bin/env python3
# Pin-тест: перехват смертей процесса, которые Java-хэндлер не видит.
# OOM на полной куче, зависание главного потока (ANR) и убийства системой
# (LMK/OOM-kill) не оставляют отчёта штатными средствами — поэтому:
# журнал событий в файл на ключевых точках входа в чат, watchdog стека
# главного потока, append-store без перечитывания журнала и recovery
# по ApplicationExitInfo при следующем запуске.
import sys

def read(p):
    return open(p, encoding="utf-8").read()

CR = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramCrashReport.java")
C = read("TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java")
H = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramHistory.java")
MO = read("TMessagesProj/src/main/java/org/telegram/messenger/MessageObject.java")

fails = []
def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond:
        fails.append(name)

# 1) Журнал событий: файл + кольцо, flush на каждой записи, перенос старого файла
check("1 event log file + ring", "pengram_events.txt" in CR and "eventRing" in CR
      and "public static void logEvent(String" in CR and "w.flush()" in CR)
check("2 event log rotated", "EVENT_LOG_MAX_BYTES" in CR and "f.delete()" in CR)
check("3 install opens event log", "openEventLog();" in CR)
check("4 legacy file migrated", "pengram_breadcrumbs.txt" in CR and "renameTo" in CR)

# 2) Watchdog главного потока: тот же верх стека ~3.5 c = отчёт со стеком
check("5 watchdog samples main thread", "Looper.getMainLooper()" in CR and "getStackTrace()" in CR
      and "stuck >= 7" in CR and "PengramWatchdog" in CR)
check("6 watchdog report has events+stack", "main thread stuck" in CR and "eventLogTail()" in CR
      and "События перед зависанием" in CR and "Стек главного потока" in CR)
check("7 install starts watchdog", "startWatchdog();" in CR)
check("8 watchdog tag readable", '"зафиксировано зависание интерфейса"' in CR)
# Простаивающий главный поток (MessageQueue.nativePollOnce — очередь пуста,
# поток спит) НЕ зависание: раньше простой в фоне считался фризом и писал
# ложный отчёт. Исключение должно стоять до сравнения сигнатур.
wd = CR[CR.index("private static void runWatchdog"):]
check("8b idle looper is not stuck", '"android.os.MessageQueue".equals(st[0].getClassName())' in wd
      and wd.index("android.os.MessageQueue") < wd.index("s.equals(lastSig)"))

# 3) OOM-устойчивость: append-store и emergency-буфер
store_region = CR[CR.index("private static synchronized void store"):CR.index("private static void write")]
check("9 store appends first", "new FileOutputStream(file, true)" in store_region
      and "SEPARATOR_BYTES" in store_region and "appended" in store_region)
check("10 emergency OOM path", "catch (OutOfMemoryError oom)" in CR and "emergencyStore(thread, oom)" in CR
      and "emergencyBuffer = new char[12288]" in CR and "Last events before crash" in CR)

# 4) Recovery смертей системой: ANR/LMK/OOM-kill по рефлексии констант
check("11 sys-exit recovery reasons", "isReportableSysExit" in CR
      and '"REASON_ANR"' in CR and '"REASON_LOW_MEMORY"' in CR
      and '"REASON_EXCESSIVE_RESOURCE_USAGE"' in CR and '"REASON_CRASH"' in CR)
check("12 sys-exit report uses file events", "buildSysExitReport" in CR and "eventLogFileTail()" in CR
      and "События перед завершением процесса" in CR)

# 5) Человеческие заголовки и подписи; старого жаргона в отчётах нет
check("13 readable headings", CR.count("События перед") >= 3
      and '"Хлебные крошки' not in CR and '"B: "' not in CR
      and "public static void breadcrumb" not in CR and "watchdog fired" not in CR)
check("14 tag chat open", '"открыт диалог "' in C and "logEvent(" in C)
check("15 tag batch loaded", '"загружена очередная партия сообщений: диалог "' in C)
check("16 tag merge start/end", '"встраивание удалённых сообщений: начало, диалог "' in C
      and '"встраивание удалённых сообщений: готово, вставлено "' in C
      and "остальное довстроится при следующих партиях" in C)
check("17 tag corrupt snapshot", '"битый снимок сообщения "' in H and "PengramCrashReport.logEvent(" in H)

# 6) Read-more truncation + block subSequence bounds (device crash 28.12:
#    StringIndexOutOfBounds, end 8 > length 6, in pengramGenerateLayout).
#    Layout offsets can outlive a shrunk/sanitized text — clamp everywhere.
check("18 read-more offset clamped to text",
      "int offset = Math.min(end, text.length());" in MO
      and "offset = Math.max(0, Math.min(offset, text.length()));" in MO
      and "offset >= start && offset < text.length()" in MO)
check("19 block subSequence clamped",
      "final int blockStart = Math.max(0, Math.min(range.start, text.length()));" in MO
      and "text.subSequence(blockStart, blockEnd)" in MO
      and "text.subSequence(range.start, range.end)" not in MO)

print()
if fails:
    print("FAILURES:", len(fails)); sys.exit(1)
print("ALL PASS")
