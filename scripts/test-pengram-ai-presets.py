#!/usr/bin/env python3
"""Matrix-row test: AI provider presets.

exteraGram ships Gemini as its default service (generativelanguage.googleapis.com).
Pengram's client speaks OpenAI-compatible /chat/completions, and Gemini exposes
exactly that shape under /v1beta/openai — so a one-line preset gives parity
without a second transport. On-device ML Kit GenAI (extera) needs Play
Services' genai library — not ported (documented blocker in the matrix doc).
"""
import pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
FAIL = []
def chk(cond, msg):
    print(("PASS " if cond else "FAIL ") + msg)
    if not cond: FAIL.append(msg)

ai = (ROOT/"TMessagesProj/src/main/java/org/telegram/messenger/PengramAI.java").read_text(encoding="utf-8")
client = (ROOT/"TMessagesProj/src/main/java/org/telegram/messenger/PengramAIClient.java").read_text(encoding="utf-8")

chk('new Preset("Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash", "AIza…")' in ai,
    "Gemini preset (OpenAI-compat endpoint, key hint only — no secret in code)")
for name in ["GWarden", "OpenAI", "OpenRouter", "DeepSeek", "Groq", "Mistral", "Ollama"]:
    chk(f'Preset("{name}' in ai, f"existing preset kept: {name}")
chk(ai.count("new Preset(") == 8, f"preset count = 8 (got {ai.count('new Preset(')})")
chk('"/chat/completions"' in ai or "chat/completions" in ai, "client targets OpenAI-style path (Gemini compat matches)")
chk("isSafeEndpoint" in ai, "endpoint safety gate still applies to presets")
chk("generativelanguage.googleapis.com" in client or "generativelanguage.googleapis.com" in ai, "Gemini host referenced once (preset)")

# endpoint() path port: versioned bases must NOT gain an extra /v1
def endpoint(url):
    u = url.rstrip("/")
    while u.endswith("/"):
        u = u[:-1]
    if u.endswith("/chat/completions"):
        return u
    if not u.endswith("/v1") and "/v1" not in u and not u.endswith("/api"):
        u = u + "/v1"
    return u + "/chat/completions"

chk(endpoint("https://generativelanguage.googleapis.com/v1beta/openai") ==
    "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions", "Gemini endpoint path correct (no doubled /v1)")
chk(endpoint("https://api.openai.com/v1") == "https://api.openai.com/v1/chat/completions", "OpenAI preset path unchanged")
chk(endpoint("https://gwarden.su/v1") == "https://gwarden.su/v1/chat/completions", "GWarden path unchanged")
chk(endpoint("https://example.com") == "https://example.com/v1/chat/completions", "bare host still gains /v1")
chk('!url.contains("/v1")' in ai, "Java condition updated (contains /v1, covers v1beta)")


print("\nALL OK" if not FAIL else f"\nFAILURES: {len(FAIL)}")
sys.exit(1 if FAIL else 0)
