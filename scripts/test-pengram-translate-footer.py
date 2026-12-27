#!/usr/bin/env python3
# Pin-тест: плашка перевода честно называет реально используемый переводчик.
# Когда переводит неофициальный внешний движок, подвал меню перевода пишет
# его имя («хорошо»), а не стоковое «Powered by Cocoon». Cocoon остаётся
# только при серверном переводе Telegram. У Premium-аккаунтов внешний
# переводчик всегда получает fromLng=null (auto): язык оригинала определяет
# провайдер, а не устаревшее локальное предположение.
import re, sys
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent

def read(rel):
    return (ROOT / rel).read_text(encoding="utf-8")

T = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramChatTranslator.java")
TB = read("TMessagesProj/src/main/java/org/telegram/ui/Components/TranslateButton.java")
RU = read("TMessagesProj/src/main/res/values-ru/strings.xml")
EN = read("TMessagesProj/src/main/res/values/strings.xml")

fails = []
def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond:
        fails.append(name)

# 1) Premium → auto-источник во внешнем переводчике
m = re.search(r"public void translate\(String text, String fromLng, String toLng, long dialogId, TranslationCallback<String> done\) \{(.*?)\n        if \(TextUtils\.isEmpty\(text\)\)", T, re.S)
check("1 translate() normalizes premium to auto", m is not None and "isPremium()" in m.group(1) and "fromLng = null" in m.group(1))

# 2) Подпись активного провайдера
m2 = re.search(r"public static String getExternalProviderLabel\(\) \{(.*?)\n    \}", T, re.S)
check("2 provider label helper exists", m2 is not None)
lb = m2.group(1) if m2 else ""
for mode in ("EXTERNAL_TRANSLATOR_GOOGLE", "EXTERNAL_TRANSLATOR_YANDEX", "EXTERNAL_TRANSLATOR_MICROSOFT", "EXTERNAL_TRANSLATOR_AUTO"):
    check(f"3 label covers {mode}", mode in lb)

# 3) Подвал меню плашки: внешний движок — честно, сервер — Cocoon
check("4 footer branches on external usage", "PengramChatTranslator.shouldUseExternalForDialog(currentAccount, dialogId)" in TB)
check("5 footer external text uses label", "R.string.PengramTranslationPoweredExternal" in TB and "getExternalProviderLabel()" in TB)
check("6 Cocoon kept for server path", "R.string.CocoonPoweredBy" in TB and "showCocoonAlert" in TB)

# 4) Строки RU/EN
check("7 RU footer string", '<string name="PengramTranslationPoweredExternal">Перевод: %1$s (неофициальный сервис)</string>' in RU)
check("8 EN footer string", '<string name="PengramTranslationPoweredExternal">Translation: %1$s (unofficial service)</string>' in EN)

print()
if fails:
    print("FAILURES:", len(fails)); sys.exit(1)
print("ALL PASS")
