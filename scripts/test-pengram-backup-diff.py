#!/usr/bin/env python3
"""Matrix-row test: backup import preview (diff count) vs exteraGram.

extera: plaintext-JSON obfuscated with invisible-unicode encoding, diff count
in the import sheet. Pengram: real AES-256 + PBKDF2 .pen; this row adds the
same honest preview: countImportDifferences mirrors importFromJson acceptance
(exportable whitelist + type compatibility) and counts only real changes.
Behaviour port below mirrors importedValueEqualsCurrent exactly.
"""
import json, pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
FAIL = []
def chk(cond, msg):
    print(("PASS " if cond else "FAIL ") + msg)
    if not cond: FAIL.append(msg)

def read(p): return (ROOT/p).read_text(encoding="utf-8")
cfg = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java")
bak = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramBackup.java")
ui  = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java") + read("TMessagesProj/src/main/java/org/telegram/ui/PengramGeneralActivity.java")
en  = read("TMessagesProj/src/main/res/values/strings.xml")
ru  = read("TMessagesProj/src/main/res/values-ru/strings.xml")

chk("public static int countImportDifferences(String json)" in cfg, "countImportDifferences in PengramConfig")
chk("importedValueEqualsCurrent" in cfg, "equality helper present")
chk("public static int countDifferences(String json)" in bak, "PengramBackup delegate")
chk("confirmBackupApply" in ui and "PengramBackupImportConfirmCount" in ui, "UI: counted confirm dialog")
chk("PengramBackupSameSettings" in ui, "UI: zero-diff bulletin instead of dialog")
chk(ui.count("confirmBackupApply(") >= 3, "both import paths (file+clipboard) use confirmBackupApply")
chk(all(n in en and n in ru for n in ["PengramBackupImportConfirmCount", "PengramBackupSameSettings"]), "strings EN+RU")
# crypto superiority anchors (must stay true)
chk("PBKDF2WithHmacSHA256" in bak and "320000" in bak.replace(" ", ""), "PBKDF2 320k kept")
chk("InvisibleEncryptor" not in bak and "u2060" not in bak.lower(), "no invisible-unicode obfuscation in Pengram backup")

# --- behaviour port ---
def equals_current(current, imported, dtype=None):
    if current is None or imported is None: return False
    if isinstance(current, bool):
        return isinstance(imported, bool) and current == imported
    if isinstance(current, str):
        return isinstance(imported, str) and current == imported
    if isinstance(current, float):
        # Java: current is a Float (float32); Float.compare(cur, imported.floatValue())
        import struct
        f32 = lambda x: struct.unpack('f', struct.pack('f', float(x)))[0]
        return isinstance(imported, (int, float)) and not isinstance(imported, bool) and f32(current) == f32(imported)
    if isinstance(current, int):  # Long/Integer in Java
        return isinstance(imported, (int, float)) and not isinstance(imported, bool) and int(current) == int(imported)
    if isinstance(current, (set, frozenset)):
        if not isinstance(imported, list): return False
        if len(imported) != len(current): return False
        return all(isinstance(x, str) and x in current for x in imported)
    return str(current) == str(imported)

cur = {"b": True, "s": "hi", "i": 5, "l": 9007199254740993, "f": 0.1, "set": {"a", "b"}}
eq_cases = [
    ("b", True, True), ("b", False, False),
    ("s", "hi", True), ("s", "bye", False),
    ("i", 5, True), ("i", 6, False), ("i", 5.0, True),
    ("l", 9007199254740993, True),
    ("f", 0.1, True),  # float32(0.1 double) == float32(0.1f)
    ("set", ["b", "a"], True), ("set", ["a"], False), ("set", ["a", "c"], False),
]
for key, imp, want in eq_cases:
    got = equals_current(cur[key], imp)
    chk(got == want, f"equals {key}={imp!r} -> {got} want {want}")
chk(equals_current(None, "x") is False, "absent current key counts as difference")

# full count port over a synthetic backup
EXPORTABLE = {"b", "s", "i", "l", "f", "set", "newkey"}
def count_diff(values, current, types=None):
    diff = 0
    for k, v in values.items():
        if k not in EXPORTABLE: continue
        if not equals_current(current.get(k), v): diff += 1
    return diff

chk(count_diff({"b": True, "s": "hi"}, cur) == 0, "identical backup -> 0")
chk(count_diff({"b": False, "s": "hi", "i": 9}, cur) == 2, "two changed -> 2")
chk(count_diff({"newkey": 1}, cur) == 1, "absent key -> 1")
chk(count_diff({"evil": 1, "b": True}, cur) == 0, "non-exportable skipped")
chk(count_diff({}, cur) == 0, "empty values -> 0")

print("\nALL OK" if not FAIL else f"\nFAILURES: {len(FAIL)}")
sys.exit(1 if FAIL else 0)
