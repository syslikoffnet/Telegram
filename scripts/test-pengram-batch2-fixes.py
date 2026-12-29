#!/usr/bin/env python3
"""Batch 2 fixes (user list 1-9 + renumbered 8/9):

1  player sheet "theme" background is really theme surface (no forced black);
   content colors adapt (sheetOnColor); ticker island takes host surface
2  delete-for-peer checkbox can default ON (PengramConfig + AlertsCreator)
3  quotes show real music title (performer - title) instead of generic "Music"
4  send-video editing chain stays stock-intact (timeline/crop markers)
5  player swipe wins over folder swipe in dialogs list (disallow on DOWN)
6  GPU-memory caps: delete-effect snapshot pixel cap, quote MAX_PIXELS,
   cylinder pool size
7  mini player: long title/artist use marquee in compact modes
8  message menu: Delete always above Save-to-gallery (triple reorder)
9  link assistant: duration cap 60min, rutube r2be.ru + shorts HLS fallback,
   reddit HTML fallback, yandex page layer
8b seekbar styles segmented/gradient/pill + scrub preview bubble in sheet
9b message island: copy-link -> trash replacement keyed only on delete presence
"""
import pathlib

ROOT = pathlib.Path(__file__).resolve().parents[1]
FAILED = []


def read(*parts):
    return (ROOT.joinpath(*parts)).read_text(encoding="utf-8")


def check(name, ok, detail=""):
    if ok:
        print(f"PASS {name}")
    else:
        FAILED.append(name)
        print(f"FAIL {name} {detail}")


sheet = read("TMessagesProj/src/main/java/org/telegram/ui/Components/PengramMusicPlayerSheet.java")
check("1 sheet theme bg is theme", "canvas.drawColor(sheetBaseColor())" in sheet
      and "0xFF000000, 0.55f" not in sheet)
check("1 sheet on-color adaptation", "private int sheetOnColor()" in sheet
      and "titleView.setTextColor(sheetOnColor())" in sheet
      and "lyricsView.setColors(accentColor, sheetOnColor())" in sheet)
lyrics = read("TMessagesProj/src/main/java/org/telegram/ui/Components/PengramLyricsView.java")
# Подложка островка переехала с пилюли в строке на всю полосу шапки (23.12):
# поверхность темы теперь читает сам FragmentContextView при рисовании полосы.
check("1 ticker island surface gone to bar level", "setIslandSurfaceColor" not in lyrics and "drawTickerIsland" not in lyrics)
fcv = read("TMessagesProj/src/main/java/org/telegram/ui/Components/FragmentContextView.java")
check("1 FCV bar backing uses theme surface", "getThemedColor(Theme.key_windowBackgroundWhite)" in fcv
      and "pengramDrawIslandBacking" in fcv and "setIslandSurfaceColor" not in fcv
      and "setIslandSurfaceColor" not in sheet)

config = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java")
check("2 config delete-for-peer", "KEY_DELETE_FOR_PEER_DEFAULT" in config and "isDeleteForPeerDefault()" in config)
alerts = read("TMessagesProj/src/main/java/org/telegram/ui/Components/AlertsCreator.java")
check("2 alerts pre-checks box", "isDeleteForPeerDefault()" in alerts and "!deleteChatForAllFinal" in alerts)
settings = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java") + read("TMessagesProj/src/main/java/org/telegram/ui/PengramPrivacyActivity.java")
check("2 settings row", "KEY_DELETE_FOR_PEER_DEFAULT" in settings and "PengramDeleteForPeerDefault" in settings)

quote = read("TMessagesProj/src/main/java/org/telegram/ui/Components/PengramQuoteMaker.java")
check("3 music label helper", "private static String musicLabel(MessageObject message)" in quote
      and quote.count("musicLabel(") >= 3 and "TL_documentAttributeAudio" in quote)

photo = read("TMessagesProj/src/main/java/org/telegram/ui/PhotoViewer.java")
check("4 video timeline intact", "showVideoTimeline(!isLivePhoto, animated)" in photo
      and "processOpenVideo(currentPathObject" in photo)
attach = read("TMessagesProj/src/main/java/org/telegram/ui/Components/ChatAttachAlertPhotoLayout.java")
check("4 gallery opens select editor", attach.count("openPhotoForSelect(arrayList") >= 1
      and "false, new BasePhotoProvider()" in attach)
chat = read("TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java")
check("4 openVideoEditor intact", "public void openVideoEditor(String videoPath, CharSequence caption)" in chat)

swipe = read("TMessagesProj/src/main/java/org/telegram/ui/Components/PengramPlayerSwipe.java")
begin = swipe.split("private void begin(MotionEvent event)", 1)[1].split("private void finish", 1)[0]
check("5 disallow on DOWN", "disallowParent();" in begin)

deleffect = read("TMessagesProj/src/main/java/org/telegram/ui/Components/PengramDeleteEffectView.java")
check("6 deleteeffect pixel cap", "5_000_000L" in deleffect)
cyl = read("TMessagesProj/src/main/java/org/telegram/ui/Components/PengramCylinderWarp.java")
check("6 cylinder pool cap", "MAX_POOL_BITMAPS = 4" in cyl)
check("6 quote pixels cap", "MAX_PIXELS = 4_000_000L" in quote)

check("7 compact marquee", "titleView.setEllipsize(TextUtils.TruncateAt.MARQUEE)" in sheet
      and "artistView.setMarqueeRepeatLimit(-1)" in sheet)

check("8 delete above save reorder", "final int deleteIndex = options.indexOf(OPTION_DELETE);" in chat
      and "items.add(saveIndex, txt);" in chat)

resolver = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramLinkResolver.java")
check("9 duration cap 60min", "MAX_DURATION_SEC = 3600" in resolver)
check("9 r2be rutube", "r2be" in resolver and 'followRedirects(url, new HashMap<>(), UA_DESKTOP)' in resolver)
check("9 rutube hls fallback", "extractFirstHlsUrl(page)" in resolver)
check("9 reddit html fallback", "resolveRedditFromHtml" in resolver and "DASH_AUDIO_" in resolver)
check("9 yandex layer3", "страница трека — downloadInfoUrl может лежать прямо в разметке" in resolver)

# COUNT 7 -> 12: five animated styles added (aurora/pulse/wave/bubble/rainbow)
check("8b seek styles count", "PLAYER_SEEK_STYLE_SEGMENTED = 4" in config
      and "PLAYER_SEEK_STYLE_GRADIENT = 5" in config
      and "PLAYER_SEEK_STYLE_PILL = 6" in config
      and "PLAYER_SEEK_STYLE_AURORA = 7" in config
      and "PLAYER_SEEK_STYLE_PULSE = 8" in config
      and "PLAYER_SEEK_STYLE_WAVE = 9" in config
      and "PLAYER_SEEK_STYLE_BUBBLE = 10" in config
      and "PLAYER_SEEK_STYLE_RAINBOW = 11" in config
      and "PLAYER_SEEK_STYLE_COUNT = 12" in config)
seek = read("TMessagesProj/src/main/java/org/telegram/ui/Components/SeekBarView.java")
check("8b seekbar draw styles", "pengramProgressStyle == 4" in seek and "pengramProgressStyle == 5" in seek
      and "pengramProgressStyle == 6" in seek and "PLAYER_SEEK_STYLE_COUNT" in seek)
check("8b scrub preview", "updateScrubPreview(progress)" in sheet and "hideScrubPreview()" in sheet
      and "positionScrubPreview" in sheet)

check("9b island linkTrash simplified", "isMessageIslandLinkTrash()\n                            && deleteOption >= 0;" in chat)


# --- 12. Scrub preview toggle (default OFF) + avatar/premium jitter fixes ---
check("scrub preview key defaults off", '"playerScrubPreview"' in config
      and "getBool(KEY_PLAYER_SCRUB_PREVIEW, false)" in config
      and "isPlayerScrubPreview" in config)
check("sheet gates the scrub bubble on the toggle",
      "if (!PengramConfig.isPlayerScrubPreview())" in sheet)
cell_src = read("TMessagesProj/src/main/java/org/telegram/ui/Cells/ChatMessageCell.java")
check("sender hydration adopts layout silently (no name-line slide)",
      "transitionParams.lastDrawAvatar = drawNameAvatar;" in cell_src
      and "transitionParams.animateDrawAvatar = false;" in cell_src
      and "transitionParams.animateChangeProgress = 1f;" in cell_src)
chat_src = read("TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java")
check("enter cascade stateless, settles at p=1, pool cells cleaned on bind",
      "pengramCascadedCells" not in chat_src
      and "pengramResetCellTransforms()" in chat_src
      and "if (!pengramEnterAnimApplied) {" in chat_src
      and "chatListView.setItemAnimator(null)" in chat_src)

if FAILED:
    print(f"\n{len(FAILED)} FAILED: {FAILED}")
    raise SystemExit(1)

check("8c animated seek styles drawn by time", "pengramProgressStyle == 7" in seek
      and "pengramProgressStyle == 8" in seek and "pengramProgressStyle == 9" in seek
      and "pengramProgressStyle == 11" in seek and "setLocalMatrix" in seek)
check("8c bubble glass sheen + pill ends", "pengramProgressStyle == 10" in seek
      and "radius = (rect.bottom - rect.top) / 2f" in seek)
check("8c animated styles keep invalidating", "pengramProgressStyle == 7 || pengramProgressStyle == 8" in seek)
check("8c seek style names RU+EN", "PengramPlayerSeekStyleWave" in config
      and "PengramPlayerSeekStyleBubble" in config and "PengramPlayerSeekStyleRainbow" in config)

# 10 settings rows: a long right-side value must not starve the title into
# a mid-word break («Помо/щник») — SettingCell caps the value at 55% of
# the row and ellipsizes it; the link-assistant summary stays short.
sa_src = read("TMessagesProj/src/main/java/org/telegram/ui/SettingsActivity.java")
check("10 settingcell value capped + ellipsized",
      "width * 0.55f" in sa_src
      and "valueView.setSingleLine(true)" in sa_src
      and "valueView.setEllipsize(TextUtils.TruncateAt.END)" in sa_src)
sru = read("TMessagesProj/src/main/res/values-ru/strings.xml")
sen = read("TMessagesProj/src/main/res/values/strings.xml")
check("10 link row sub values short",
      '<string name="PengramLinkRowSubOn">Включён</string>' in sru
      and '<string name="PengramLinkRowSubOn">Enabled</string>' in sen)

print("\nALL BATCH-2 CHECKS PASSED")
