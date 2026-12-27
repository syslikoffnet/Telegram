#!/usr/bin/env python3
# Pin-тест: вход в чат и экран удалёнок не могут висеть на бесконечной загрузке.
#  - PengramHistory.warmUp(): база открывается/мигрируется в фоне на старте
#    (ApplicationLoader), а не на главном потоке при первом входе в чат;
#  - экран удалёнок: generation-guard в колбэках сначала сбрасывает
#    loadingEntries и только потом смотрит fragmentView (иначе флаг залипал
#    навсегда); watchdog за 8с честно завершает зависшую загрузку ошибкой;
#  - bulk-сборка сообщений для экрана — валидирующий конструктор (true,true)
#    без дублирующего resetLayout: битый снимок ловится catch'ем билдера.
import re, sys
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent

def read(rel):
    return (ROOT / rel).read_text(encoding="utf-8")

H = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramHistory.java")
A = read("TMessagesProj/src/main/java/org/telegram/messenger/ApplicationLoader.java")
P = read("TMessagesProj/src/main/java/org/telegram/ui/PengramHistoryChatActivity.java")

fails = []
def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond:
        fails.append(name)

# 1) Прогрев базы в фоне
m = re.search(r"public static void warmUp\(\) \{(.*?)\n    \}", H, re.S)
check("1 warmUp exists", m is not None)
wb = m.group(1) if m else ""
check("2 warmUp opens DB on history executor", "executor.execute" in wb and "getReadableDatabase()" in wb)
check("3 warmUp sets flag only after open", "warmedUp = true" in wb and wb.index("getReadableDatabase()") < wb.index("warmedUp = true"))
check("4 isWarmedUp accessor", "public static boolean isWarmedUp()" in H)
check("5 ApplicationLoader warms up at start", "PengramHistory.warmUp();" in A)

# 2) Экран удалёнок: guard не оставляет loadingEntries залипшим
check("6 guard success resets before fragmentView check",
      "if (generation != loadGeneration) return;\n                loadingEntries = false;\n                if (fragmentView == null) return;" in P)
check("7 guard catch resets before fragmentView check",
      "if (generation != loadGeneration) return;\n                    loadingEntries = false;\n                    if (fragmentView == null) return;" in P)
check("8 old immortal guard gone", "generation != loadGeneration || fragmentView == null" not in P)

# 3) Watchdog
check("9 watchdog scheduled on load start", "pengramLoadingWatchdog(generation), 8000" in P)
m2 = re.search(r"private void pengramLoadingWatchdog\(int generation\) \{(.*?)\n    \}", P, re.S)
check("10 watchdog method exists", m2 is not None)
wdb = m2.group(1) if m2 else ""
check("11 watchdog resets state + shows error", "loadingEntries = false" in wdb and "PengramHistoryReadFailed" in wdb)
check("12 watchdog only for its generation", "generation != loadGeneration || !loadingEntries" in wdb)

# 4) Bulk-сборка без eager layout
m3 = re.search(r"private MessageObject buildMessageVariant\(.*?\n(.*?)\n    private MessageObject buildMessage\(", P, re.S)
vb = m3.group(1) if m3 else ""
check("13 variant builder found", m3 is not None)
check("14 variant validating ctor (true,true)", "new MessageObject(currentAccount, message, true, true)" in vb)
check("15 variant no duplicate resetLayout", "resetLayout()" not in vb)

print()
if fails:
    print("FAILURES:", len(fails)); sys.exit(1)
print("ALL PASS")
