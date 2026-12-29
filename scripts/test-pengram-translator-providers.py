#!/usr/bin/env python3
"""Translator providers: Microsoft (published MSTranslatorAndroidApp signature),
Auto fallback chain, bounded retry/backoff, token protection, abortable HTTP.
Behaviour of token protection itself is covered by PengramTranslatorTokensTest
(JVM); this file guards the wiring so the pieces cannot silently unwrap."""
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
pct = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramChatTranslator.java")
tokens = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramTranslatorTokens.java")
settings = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java") + read("TMessagesProj/src/main/java/org/telegram/ui/PengramChatsActivity.java")
en = read("TMessagesProj/src/main/res/values/strings.xml")
ru = read("TMessagesProj/src/main/res/values-ru/strings.xml")

for token in [
    "EXTERNAL_TRANSLATOR_MICROSOFT = 3",
    "EXTERNAL_TRANSLATOR_AUTO = 4",
    "value == EXTERNAL_TRANSLATOR_MICROSOFT || value == EXTERNAL_TRANSLATOR_AUTO",
]:
    check(token in cfg, f"PengramConfig: {token}")

for token in [
    # Microsoft client with the published app signature scheme
    "translateWithMicrosoft",
    "microsoftTranslateOnce",
    "api.cognitive.microsofttranslator.com/translate?api-version=3.0",
    "MSTranslatorAndroidApp",
    "X-Mt-Signature",
    "HmacSHA256",
    "parseMicrosoftResponse",
    "code / 1000 == 401",
    # Auto chain order and rate-limit memory
    "EXTERNAL_TRANSLATOR_AUTO",
    "translateChain",
    "sawRateLimit ? KIND_RATE_LIMIT : KIND_TRANSIENT",
    # error taxonomy + bounded retry with backoff
    "KIND_RATE_LIMIT = 1",
    "KIND_TRANSIENT = 2",
    "KIND_FATAL = 3",
    "MAX_ATTEMPTS = 3",
    "RETRY_BASE_MS << (request.attempts - 1)",
    "kind == KIND_RATE_LIMIT || kind == KIND_TRANSIENT",
    # Yandex classification
    "code == 429 || code == 1052",
    "httpStatus >= 500 ? KIND_TRANSIENT : KIND_FATAL",
    # token protection wiring: lost placeholder republishes unprotected once
    "PengramTranslatorTokens.protect(request.text)",
    "PengramTranslatorTokens.restore(result, protectedText.tokens)",
    "retriedPlain[0] = true",
    # cancel aborts the in-flight HTTP request, not only queued ones
    "activeConnection = connection",
    "connection.disconnect()",
]:
    check(token in pct, f"PengramChatTranslator: {token}")

for token in [
    "PENGRAMTOKEN",
    "https?://",
    "return null",  # dropped placeholder -> refuse, never leak the stub
]:
    check(token in tokens, f"PengramTranslatorTokens: {token}")

for token in [
    "PengramExternalTranslatorMicrosoft",
    "PengramExternalTranslatorAuto",
    "value > 4",  # picker bound matches the five modes
    "PengramConfig.setExternalTranslator(value)",
]:
    check(token in settings, f"PengramSettingsActivity: {token}")

for name in ["PengramExternalTranslatorMicrosoft", "PengramExternalTranslatorAuto"]:
    check(f'name="{name}"' in en, f"values: {name}")
    check(f'name="{name}"' in ru, f"values-ru: {name}")
check("Microsoft" in en and "Microsoft" in ru, "provider info mentions Microsoft in both locales")
check("Secret chats are never sent" in en, "secret-chat guarantee stays in the EN info string")
check("Секретные чаты никогда не отправляются" in ru, "secret-chat guarantee stays in the RU info string")

print()
if failures:
    print(f"{len(failures)} FAILURES")
    sys.exit(1)
print("Translator providers (Microsoft/Auto/retry/tokens/abort): OK")
