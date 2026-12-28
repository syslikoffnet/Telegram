#!/usr/bin/env python3
"""Task 11 regression test: quote maker 'Like in chat' mode.

Verifies, statically:
  - KEY_CHAT_MODE + MAX_CHAT_MESSAGES=100 wired into show()'s limit with a
    dedicated error string; card mode keeps the 12-message limit;
  - chat mode forces theme bubbles, chat wallpaper background, full width,
    right-aligned outgoing and a small chat-like padding;
  - oversized PNGs are streamed strip by strip through StripPngWriter
    (DeflaterOutputStream + manual IHDR/IDAT/IEND chunks with CRC32),
    entries outside the strip are skipped, the single-bitmap path and the
    JPEG path are unchanged in structure;
  - the preview toggle chip, the settings row, EXPORTABLE_NAMES, the
    search index and EN/RU strings (incl. safeString fallbacks) exist.
"""
import pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
def read(rel):
    p = ROOT / rel
    return p.read_text(encoding="utf-8", errors="ignore") if p.exists() else ""

MAKER = "TMessagesProj/src/main/java/org/telegram/ui/Components/PengramQuoteMaker.java"
SETTINGS = "TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java"
CONFIG = "TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java"
INDEX = "TMessagesProj/src/main/java/org/telegram/ui/PengramSearchIndex.java"

maker = read(MAKER); settings = read(SETTINGS) + read("TMessagesProj/src/main/java/org/telegram/ui/PengramTextActivity.java"); config = read(CONFIG); index = read(INDEX)
fail = []
def chk(cond, msg):
    if not cond: fail.append(msg)
    print(("PASS " if cond else "FAIL ") + msg)

# --- mode key + limits ---
chk('public static final String KEY_CHAT_MODE = "quoteChatMode";' in maker, "KEY_CHAT_MODE defined")
chk("public static final int MAX_CHAT_MESSAGES = 100;" in maker, "MAX_CHAT_MESSAGES = 100")
chk("public static final int MAX_MESSAGES = 12;" in maker, "card mode keeps MAX_MESSAGES = 12")
chk("selected.size() > (chatMode ? MAX_CHAT_MESSAGES : MAX_MESSAGES)" in maker, "show() limit is mode-aware")
chk("chatMode ? R.string.PengramQuoteTooManyChat : R.string.PengramQuoteTooMany" in maker,
    "mode-aware too-many error string")
chk('final boolean chatMode = PengramConfig.getBool(KEY_CHAT_MODE, false);' in maker, "show() reads the mode")
chk("capturePalette(chat, chatMode || PengramConfig.getIntCached(KEY_BACKGROUND, 0) == 0)" in maker,
    "chat mode always captures the chat wallpaper")

# --- chat-mode rendering semantics ---
chk("final boolean chatMode = !sticker && PengramConfig.getBool(KEY_CHAT_MODE, false);" in maker,
    "render() chat mode off for stickers")
chk("final boolean followTheme = chatMode || PengramConfig.getBool(KEY_THEME_STYLE, true);" in maker,
    "chat mode follows the chat theme bubbles")
chk("chatMode ? 0\n" in maker or ": chatMode ? 0" in maker, "chat mode forces the wallpaper background type")
chk("final int pad = chatMode ? 12 :" in maker, "chat mode uses chat-like padding")
chk("final boolean alignOutgoing = chatMode ||" in maker, "chat mode aligns outgoing to the right")
chk("final int canvasWidth = chatMode || (hasAnyLeft && hasAnyRight)" in maker, "chat mode is full width")

# --- strip streaming ---
chk("import java.io.IOException;" in maker, "IOException imported (StripPngWriter throws it)")
chk("private static final class StripPngWriter {" in maker, "StripPngWriter exists")
chk("new DeflaterOutputStream(sink, new Deflater(Deflater.BEST_COMPRESSION))" in maker,
    "strips go through a DeflaterOutputStream")
chk('writeChunk(fileOut, "IHDR", ihdr, 0, ihdr.length);' in maker, "IHDR written manually")
chk('writeChunk(fileOut, "IEND", null, 0, 0);' in maker, "IEND written manually")
chk("writeChunk(fileOut, \"IDAT\", data, 0, data.length);" in maker, "IDAT chunks written manually")
chk("new CRC32()" in maker and "crc.update(typeBytes" in maker, "chunk CRC32 computed")
chk("deflaterOut.write(row);" in maker and "row[0] = 0; // filter: none" in maker,
    "rows are fed with filter byte 0")
chk("void writeStrip(Bitmap strip)" in maker, "writeStrip exists")
chk("strip.getPixels(pixels, 0, w, 0, 0, w, h);" in maker, "strip pixels read back")
chk("void finish()" in maker and "deflaterOut.finish();" in maker, "writer finishes the zlib stream")
chk("void closeQuietly()" in maker, "writer has a quiet close for error paths")
chk("final boolean streamedPng = !jpeg && !sticker && layoutPixels > MAX_PIXELS;" in maker,
    "streaming triggers only for oversized PNG (not JPEG/sticker)")
chk("final float scale = streamedPng ? requestedScale :" in maker, "streamed PNG keeps the requested scale")
chk("MAX_STREAM_HEIGHT" in maker and "MAX_STREAM_PIXELS" in maker, "streamed height is sanity-capped")
chk("for (int strip = 0; strip < stripCount; strip++)" in maker, "strip loop exists")
chk("canvas.translate(0, -stripTop);" in maker, "strip canvas is translated into layout coords")
chk("if (streamedPng && (y + e.height < stripTop || y > stripBottom))" in maker,
    "entries outside the strip are skipped")
chk("pngWriter.writeStrip(bitmap);" in maker, "strip bitmap handed to the writer")
chk("if (pngWriter != null) pngWriter.finish();" in maker, "writer finished after the loop")
chk("if (pngWriter != null) pngWriter.closeQuietly();" in maker, "partial file cleaned up on error")
chk("bitmap.compress(jpeg ? Bitmap.CompressFormat.JPEG : Bitmap.CompressFormat.PNG," in maker,
    "single-bitmap compress path preserved")
chk("private static final int STRIP_HEIGHT = 1024;" in maker, "strip height constant")
chk("final int stripDevH = streamedPng ? Math.min(STRIP_HEIGHT, outHeight - stripTopDev) : outHeight;" in maker,
    "single-bitmap path keeps the full height")
chk("while (outHeight / previewSample > 1500 && previewSample < 64) previewSample *= 2;" in maker,
    "tall preview is sampled down")

# --- preview chip + fallbacks ---
chk("R.string.PengramQuoteChatMode,\n                R.string.PengramQuoteAnonMentions," in maker,
    "preview toggle labels include chat mode")
chk("KEY_CHAT_MODE,\n                KEY_ANON_MENTIONS," in maker, "preview toggle keys include chat mode")
chk("resId == R.string.PengramQuoteTooManyChat" in maker, "fallback for the 100-limit string")
chk("resId == R.string.PengramQuoteChatMode)" in maker, "fallback for the mode title")
chk("resId == R.string.PengramQuoteChatModeInfo" in maker, "fallback for the mode info")

# --- settings / config / index / strings ---
chk("PengramQuoteMaker.KEY_CHAT_MODE, false" in settings, "settings row for chat mode")
chk('"quoteChatMode"' in config, "quoteChatMode is exportable")
chk("quoteChatMode" in index or "PengramQuoteChatMode" in index, "search index updated")
en = read("TMessagesProj/src/main/res/values/strings.xml")
ru = read("TMessagesProj/src/main/res/values-ru/strings.xml")
for key in ["PengramQuoteChatMode", "PengramQuoteChatModeInfo", "PengramQuoteTooManyChat"]:
    chk(f'name="{key}"' in en, "EN string " + key)
    chk(f'name="{key}"' in ru, "RU string " + key)
d_en = re.search(r'name="PengramQuoteTooManyChat">([^<]*)<', en)
chk(bool(d_en) and "100" in d_en.group(1), "EN 100-limit text mentions 100")

print()
if fail:
    print(f"{len(fail)} FAILURES:")
    for f in fail: print(" -", f)
    sys.exit(1)
print("ALL OK")
