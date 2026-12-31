#!/usr/bin/env python3
"""Task 7: external chat translator without Premium (own impl)."""
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
failures = []


def check(cond, label):
    if cond:
        print("OK  ", label)
    else:
        failures.append(label)
        print("FAIL", label)


def read(rel):
    return (ROOT / rel).read_text(encoding="utf-8")


cfg = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java")
tc = read("TMessagesProj/src/main/java/org/telegram/messenger/TranslateController.java")
pct = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramChatTranslator.java")
ta = read("TMessagesProj/src/main/java/org/telegram/ui/Components/TranslateAlert2.java")
chat = read("TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java")
settings = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java") + read("TMessagesProj/src/main/java/org/telegram/ui/PengramSectionActivity.java") + read("TMessagesProj/src/main/java/org/telegram/ui/PengramChatsActivity.java")
index = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSearchIndex.java")
en = read("TMessagesProj/src/main/res/values/strings.xml")
ru = read("TMessagesProj/src/main/res/values-ru/strings.xml")

# --- config ---
for token in [
    "EXTERNAL_TRANSLATOR_TELEGRAM = 0",
    "EXTERNAL_TRANSLATOR_GOOGLE = 1",
    'KEY_EXTERNAL_TRANSLATOR = "externalTranslator"',
    "getExternalTranslator()",
    "setExternalTranslator(int value)",
    '"externalTranslator", "swipeMessageAction"',
]:
    check(token in cfg, f"PengramConfig: {token}")
check("getIntCached(KEY_EXTERNAL_TRANSLATOR, EXTERNAL_TRANSLATOR_AUTO)" in cfg, "default = external Auto chain")

# --- translator class ---
for token in [
    "class PengramChatTranslator",
    "isEnabledForDialog(long dialogId)",
    "!DialogObject.isEncryptedDialog(dialogId)",
    "public void translate(String text, String fromLng, String toLng, long dialogId",
    "translateFormatted",
    "translateStrings",
    "translateRichMessage",
    "TranslateAlert2.alternativeTranslate",
    "MIN_REQUEST_INTERVAL_MS",
    # retry policy replaced the single fixed delay: bounded attempts with backoff
    "MAX_ATTEMPTS = 3",
    "RETRY_BASE_MS",
    "RETRY_CAP_MS",
    "CACHE_LIMIT",
    "public void cancelAll()",
    "public void cancelForDialog(long dialogId)",
    "isProtectedEntity",
    "TL_messageEntityTextUrl",
    "mapSegmentPos",
    "collectRichLeavesInText",
    "pageBlockPreformatted",
    "pageBlockAuthorDate",
]:
    check(token in pct, f"PengramChatTranslator: {token}")

# --- TranslateController wiring ---
for token in [
    "UserConfig.getInstance(currentAccount).isPremium() || PengramChatTranslator.isEnabled()",
    "PengramChatTranslator.isEnabledForDialog(dialogId)",
    "pengramTranslateMessagesExternal(pendingTranslation1, dialogId)",
    "pengramTranslatePollsExternal(pendingTranslation1, dialogId)",
    "pengramTranslateRichExternal(pendingTranslation1, dialogId)",
    "pengramSendTelegramMessagesRequest(pendingTranslation1, isTranscription, dialogId)",
    "pengramSendTelegramPollsRequest(pendingTranslation1, dialogId)",
    "pengramSendTelegramRichRequest(pendingTranslation1, dialogId)",
    "cancelAllExternalTranslations()",
    "cancelExternalTranslationsForDialog(long dialogId)",
    "ArrayList<TLGen_RichMessage> richMessages",
    "pendingTranslation.richMessages.add(message.messageOwner.rich_message)",
]:
    check(token in tc, f"TranslateController: {token}")

# stock telegram/alternative paths preserved
check('"alternative".equals(method) || "system".equals(method)' in tc, "stock alternative path preserved")
check("TLMethod_messages_translateText req = new TLMethod_messages_translateText()" in tc, "telegram request preserved")
check("TLMethod_messages_translateRichMessage req = new TLMethod_messages_translateRichMessage()" in tc, "telegram rich request preserved")
check("!isTranscription && PengramChatTranslator.shouldUseExternalForDialog(currentAccount, dialogId)" in tc, "transcriptions excluded from external")

# --- manual translation (TranslateAlert2) ---
check("PengramChatTranslator.shouldUseExternalForDialog(currentAccount, 0)" in ta, "TranslateAlert2 routes manual translate to external")
check("alternativeTranslate(text, fromLng, toLng, altDone)" in ta, "TranslateAlert2 stock fallback preserved")

# --- chat exit hook ---
check("cancelExternalTranslationsForDialog(dialog_id)" in chat, "ChatActivity cancels on exit")

# --- settings ---
for token in [
    "BTN_EXTERNAL_TRANSLATOR = 1077",
    "R.string.PengramExternalTranslatorHeader",
    "R.string.PengramExternalTranslatorInfo",
    "externalTranslatorNameRes",
    "case BTN_EXTERNAL_TRANSLATOR:",
    "PengramConfig.setExternalTranslator",
    "cancelAllExternalTranslations()",
]:
    check(token in settings, f"Settings: {token}")
check("PengramExternalTranslator (SECTION_CHAT_MENUS)" in index or "PengramExternalTranslator, PengramSettingsActivity.SECTION" in index, "search index entry")

for name in ["PengramExternalTranslatorHeader", "PengramExternalTranslator", "PengramExternalTranslatorTelegram",
             "PengramExternalTranslatorGoogle", "PengramExternalTranslatorInfo"]:
    check(f'name="{name}"' in en, f"EN string {name}")
    check(f'name="{name}"' in ru, f"RU string {name}")
check("Secret chats are never sent" in en, "EN secret-chat warning")
check("Секретные чаты никогда не отправляются" in ru, "RU secret-chat warning")

# --- simulation of formatted segmentation boundary mapping (mirrors Java logic) ---
def build_segments(text, protected):
    protected = sorted(protected)
    merged = []
    for s, e in protected:
        if merged and s <= merged[-1][1]:
            merged[-1][1] = max(merged[-1][1], e)
        else:
            merged.append([s, e])
    segs = []  # (oldStart, oldEnd, verbatim)
    pos = 0
    for s, e in merged:
        if s > pos:
            segs.append((pos, s, False))
        segs.append((s, e, True))
        pos = e
    if pos < len(text):
        segs.append((pos, len(text), False))
    return segs

def map_pos(segs, new_ranges, pos):
    for i, (os_, oe, verb) in enumerate(segs):
        ns, ne = new_ranges[i]
        if pos == os_:
            return ns
        if pos == oe:
            return ne
        if verb and os_ < pos < oe:
            return ns + (pos - os_)
    return None

# "привет https://t.me/x пока" — link protected [7,21), bold over whole text [0,25)
text = "привет https://t.me/x пока"
segs = build_segments(text, [(7, 21)])
# fake translations: gaps translated (lengths change), protected verbatim
translated = {0: "hello ", 1: " bye"}
new_ranges = []
cur = 0
gap_i = 0
for (os_, oe, verb) in segs:
    if verb:
        piece = text[os_:oe]
    else:
        piece = translated[gap_i]
        gap_i += 1
    new_ranges.append((cur, cur + len(piece)))
    cur += len(piece)
check(map_pos(segs, new_ranges, 7) == 6, "sim: link start maps after translated gap")
check(map_pos(segs, new_ranges, 21) == 20, "sim: link end maps")
check(map_pos(segs, new_ranges, 0) == 0 and map_pos(segs, new_ranges, len(text)) == 24, "sim: whole-range entity maps")
check(map_pos(segs, new_ranges, 3) is None, "sim: boundary inside translated gap is unmappable")

print()
if failures:
    print(f"{len(failures)} FAILURES")
    sys.exit(1)
print("ALL OK")
