#!/usr/bin/env python3
# Pin-тест: тихая запись групповых звонков.
#  - один читатель native-захвата (PengramCallAudioTap): субтитры и рекордер
#    получают одни и те же чанки, без борьбы за буфер;
#  - рекордер пишет каждого участника отдельной дорожкой (по ssrc), свой
#    голос — отдельной настройкой, хранилище ограничено лимитом;
#  - библиотека аккаунта: выбор участника с момента старта записи, голоса
#    только внутри форка, наружу — скачиваемый общий микс;
#  - GroupCallActivity: запись следует жизненному циклу звонка без
#    индикаторов в интерфейсе звонка; настройка живёт в Медиа.
import re, sys
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent

def read(rel):
    return (ROOT / rel).read_text(encoding="utf-8")

TAP = read("TMessagesProj/src/main/java/org/telegram/ui/Dictation/PengramCallAudioTap.java")
LC = read("TMessagesProj/src/main/java/org/telegram/ui/Dictation/LiveCaptions.java")
REC = read("TMessagesProj/src/main/java/org/telegram/ui/Dictation/PengramCallRecorder.java")
LIB = read("TMessagesProj/src/main/java/org/telegram/ui/PengramCallRecordingsActivity.java")
GCA = read("TMessagesProj/src/main/java/org/telegram/ui/GroupCallActivity.java")
SET = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java")
CFG = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java")
IDX = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSearchIndex.java")
EN = read("TMessagesProj/src/main/res/values/strings.xml")
RU = read("TMessagesProj/src/main/res/values-ru/strings.xml")

fails = []
def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond:
        fails.append(name)

# 1) Один читатель захвата
check("1 tap is the only native reader", TAP.count("NativeInstance.readIncomingAudio()") >= 1
      and "readIncomingAudio" not in LC)
check("2 tap owns capture on/off", "NativeInstance.setIncomingAudioCapture(true)" in TAP
      and "NativeInstance.setIncomingAudioCapture(false)" in TAP
      and "setIncomingAudioCapture" not in LC)
check("3 captions consume the tap", "implements PengramCallAudioTap.Listener" in LC
      and "PengramCallAudioTap.acquire(this)" in LC
      and "PengramCallAudioTap.release(this)" in LC)
check("4 recorder consumes the tap", "implements PengramCallAudioTap.Listener" in REC
      and "PengramCallAudioTap.acquire(this)" in REC)

# 2) Дорожки по участникам + свой голос + лимит
check("5 per-ssrc track files", "createTrackLocked(ssrc)" in REC and '"t_"' in REC and ".pgr" in REC)
check("6 timestamped PCM records", "putIntLE(head, 0, (int) offsetMs)" in REC and "MAX_RECORD_BYTES" in REC)
check("7 own voice behind setting", "ssrc == LiveCaptions.SSRC_SELF && !recordOwn" in REC
      and "isCallRecordingOwn()" in REC)
check("8 storage limit from config", "sessionBytes + existingBytesAtStart > limitBytes" in REC
      and "existingBytesAtStart >= limitBytes" in REC)
check("9 ssrc->peer binding + seen participants", "public void bindSsrc(int ssrc, long peerId)" in REC
      and "public void noteSeenPeers(Collection<Long> peerIds)" in REC
      and '"seenPeers"' in REC)
check("10 per-account private storage", '"pengram_call_recordings"' in REC and '"u" + account' in REC)

# 3) Библиотека и рендер
check("11 voices grouped per participant", "public ArrayList<VoiceInfo> voices()" in REC
      and "hasAudio()" in REC)
check("12 voice + mix rendering to WAV", "public static void renderVoice(SessionInfo session, VoiceInfo voice" in REC
      and "public static void renderMix(SessionInfo session, File outWav)" in REC)
check("13 mix downloadable to Downloads", "public static String exportMix(Context context, SessionInfo session)" in REC
      and '"PengramCallRecordings"' in REC and "MediaStore.Downloads" in REC)
check("14 voices never shared out", "ACTION_SEND" not in REC and "ACTION_SEND" not in LIB)
check("15 library plays voices inside fork", "toggleVoice(session, voice)" in LIB
      and "PengramCallRecorder.renderVoice(session, voice, tmp)" in LIB
      and "new MediaPlayer()" in LIB)
check("16 library downloads mix", "downloadMix(session)" in LIB
      and "PengramCallRecorder.exportMix(context, session)" in LIB)

# 4) Проводка звонка (молча, без индикаторов)
check("17 auto-record gated by setting+call", "PengramConfig.isCallRecordingEnabled()" in GCA
      and "!call.isScheduled()" in GCA and "groupCallInstance == this" in GCA)
check("18 participants snapshot binds sources", "call.participantsBySources.keyAt(i)" in GCA
      and "bindSsrc(ssrc, MessageObject.getPeerId(participant.peer))" in GCA
      and "noteSeenPeers(seen)" in GCA)
check("19 stop on dismiss", "stopPengramCallRecording();" in GCA)
check("20 start hooks show/resume", GCA.count("updatePengramCallRecording();") >= 3)

# 5) Настройка, ключи, строки, индекс
check("21 config keys exported", '"callRecording", "callRecordingOwn", "callRecordingLimitMb"' in CFG
      and "KEY_CALL_RECORDING" in CFG and "getCallRecordingLimitMb()" in CFG)
check("22 settings rows in Media", "PengramConfig.KEY_CALL_RECORDING" in SET
      and "BTN_CALL_RECORDINGS" in SET and "BTN_CALL_RECORDING_LIMIT" in SET)
check("23 library opens per-account", "new PengramCallRecordingsActivity()" in SET
      and "recordings.setCurrentAccount(currentAccount)" in SET)
for name in ["PengramCallRecording", "PengramCallRecordingOwn", "PengramCallRecordingLimit",
             "PengramCallRecordings", "PengramCallRecordingDownloadMix", "PengramCallRecordingPlayMix"]:
    check(f"24 string EN {name}", f'name="{name}"' in EN)
    check(f"25 string RU {name}", f'name="{name}"' in RU)
check("26 search index rows", "{R.string.PengramCallRecording, PengramSettingsActivity.SECTION_MEDIA" in IDX
      and "{R.string.PengramCallRecordings, PengramSettingsActivity.SECTION_MEDIA" in IDX)

print()
if fails:
    print("FAILURES:", len(fails)); sys.exit(1)
print("ALL PASS")
