#!/usr/bin/env python3
# Pin-тест: перехват смертей процесса, которые Java-хэндлер не видит.
# OOM на полной куче, зависание главного потока (ANR) и убийства системой
# (LMK/OOM-kill) не оставляют отчёта штатными средствами — поэтому:
# breadcrumbs в файл на ключевых точках входа в чат, watchdog стека
# главного потока, append-store без перечитывания журнала и recovery
# по ApplicationExitInfo при следующем запуске.
import sys

def read(p):
    return open(p, encoding="utf-8").read()

CR = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramCrashReport.java")
C = read("TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java")

fails = []
def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond:
        fails.append(name)

# 1) Хлебные крошки: файл + кольцо, flush на каждой метке
check("1 breadcrumbs file + ring", "pengram_breadcrumbs.txt" in CR and "breadcrumbRing" in CR
      and "public static void breadcrumb(String tag)" in CR and "w.flush()" in CR)
check("2 breadcrumbs rotated", "BREADCRUMB_MAX_BYTES" in CR and "f.delete()" in CR)
check("3 install opens breadcrumbs", "openBreadcrumbs();" in CR)

# 2) Watchdog главного потока: тот же верх стека ~3.5 c = отчёт со стеком
check("4 watchdog samples main thread", "Looper.getMainLooper()" in CR and "getStackTrace()" in CR
      and "stuck >= 7" in CR and "PengramWatchdog" in CR)
check("5 watchdog report has crumbs+stack", "main thread stuck" in CR and "breadcrumbsTail()" in CR
      and "Стек главного потока" in CR)
check("6 install starts watchdog", "startWatchdog();" in CR)

# 3) OOM-устойчивость: append-store и emergency-буфер
store_region = CR[CR.index("private static synchronized void store"):CR.index("private static void write")]
check("7 store appends first", "new FileOutputStream(file, true)" in store_region
      and "SEPARATOR_BYTES" in store_region and "appended" in store_region)
check("8 emergency OOM path", "catch (OutOfMemoryError oom)" in CR and "emergencyStore(thread, oom)" in CR
      and "emergencyBuffer = new char[12288]" in CR and "EMERGENCY out-of-memory" in CR)
check("9 normal reports embed crumbs", CR.count("Хлебные крошки:") >= 2)

# 4) Recovery смертей системой: ANR/LMK/OOM-kill по рефлексии констант
check("10 sys-exit recovery reasons", "isReportableSysExit" in CR
      and '"REASON_ANR"' in CR and '"REASON_LOW_MEMORY"' in CR
      and '"REASON_EXCESSIVE_RESOURCE_USAGE"' in CR and '"REASON_CRASH"' in CR)
check("11 sys-exit report uses file crumbs", "buildSysExitReport" in CR and "breadcrumbsFileTail()" in CR
      and "pengram_breadcrumbs.txt" in CR)

# 5) Точки цепочки входа в чат размечены
check("12 breadcrumb chat resume", '"chat resume dialog="' in C)
check("13 breadcrumb didLoaded", '"didLoaded dialog="' in C)
check("14 breadcrumb merge start/end", '"merge start dialog="' in C and '"merge end inserted="' in C
      and "timeboxed=" in C)

print()
if fails:
    print("FAILURES:", len(fails)); sys.exit(1)
print("ALL PASS")
