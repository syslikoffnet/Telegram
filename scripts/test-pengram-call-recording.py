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
SET = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java") + read("TMessagesProj/src/main/java/org/telegram/ui/PengramMediaActivity.java")
CFG = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java")
IDX = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSearchIndex.java")
PROV = read("TMessagesProj/src/main/res/xml/provider_paths.xml")
EN = read("TMessagesProj/src/main/res/values/strings.xml")
RU = read("TMessagesProj/src/main/res/values-ru/strings.xml")
SMH = read("TMessagesProj/src/main/java/org/telegram/messenger/SendMessagesHelper.java")
CHAT = read("TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java")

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
check("6 timestamped PCM records", "putIntLE(head, 0, chunk.offsetMs)" in REC and "MAX_RECORD_BYTES" in REC)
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
check("14 voices sent only via explicit library actions", "prepareSendingDocuments" in LIB and "ACTION_SEND" not in LIB
      and "renderSendFile" in REC and "renderShareMix" not in REC and "renderShareVoice" not in REC
      and "shareRecording" in LIB)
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
m_dis = re.search(r"public void dismissInternal\(\) \{(.*?)\n        liveCaptions\.stop\(\);", GCA, re.S)
check("19 dismiss does not stop recording (minimized keeps recording)",
      m_dis is not None and "stopPengramCallRecording" not in m_dis.group(1))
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

# 6) WAV header (the playback/download killer): canonical 44-byte layout
check("27 wav header offsets in-bounds", "new byte[44]" in REC
      and "putShortLE(h, 34, (short) 16)" in REC and "putShortLE(h, 32, (short) 2)" in REC
      and "putIntLE(h, 40, (int) pcmBytes)" in REC)
check("28 broken fmt array gone", "byte[] fmt = new byte[16]" not in REC and "putShortLE(fmt" not in REC)

# 7) Recording survives minimizing: static owner + call poll in recorder
check("29 recorder owns the call lifecycle", "public static PengramCallRecorder startForCall" in REC
      and "getActiveForCall(int accountNum, long chatAbs, ChatObject.Call call)" in REC)
check("30 poll finalizes when call ends", "service.getGroupCall() != null" in REC and "pollCallParticipants" in REC
      and "missingSinceMs" in REC and "markSelfStop()" in REC)
check("31 activity start adopts via startForCall", "PengramCallRecorder.startForCall(account, chatId, selfId, call, manualStart)" in GCA
      and "PengramCallRecorder.getActiveForCall(account, chatAbs, call)" in GCA)

# 8) Per-chat button in the three-dot menu + settings control
check("32 menu button item", "pengram_record_item = 15" in GCA
      and "addSubItem(pengram_record_item, 0, pengramRecordDrawable" in GCA
      and "togglePengramCallRecording();" in GCA)
check("33 button visibility from settings", "isCallRecordingButtonShown()" in GCA
      and "pengramRecordItem.setVisibility(available ? View.VISIBLE : View.GONE)" in GCA)
check("34 manual/auto per-call state", "isManualOff(account, chatAbs, gid)" in GCA and "setManualState" in GCA
      and "isManualOff" in REC and "isCallRecordingAuto()" in GCA)
check("35 config auto/button keys+defaults", 'KEY_CALL_RECORDING_AUTO = "callRecordingAuto"' in CFG
      and 'KEY_CALL_RECORDING_BUTTON = "callRecordingButton"' in CFG
      and "getBool(KEY_CALL_RECORDING_AUTO, false)" in CFG
      and "getBool(KEY_CALL_RECORDING_BUTTON, true)" in CFG)
check("36 settings rows auto/button", "PengramConfig.KEY_CALL_RECORDING_AUTO" in SET
      and "PengramConfig.KEY_CALL_RECORDING_BUTTON" in SET)
for name in ["PengramCallRecordingAuto", "PengramCallRecordingButton", "PengramCallRecordingMenu", "PengramCallRecordingMenuStop"]:
    check(f"37 string EN {name}", f'name="{name}"' in EN)
    check(f"38 string RU {name}", f'name="{name}"' in RU)
check("39 search index new rows", "{R.string.PengramCallRecordingAuto, PengramSettingsActivity.SECTION_MEDIA" in IDX
      and "{R.string.PengramCallRecordingButton, PengramSettingsActivity.SECTION_MEDIA" in IDX)

# 9) No session spam: stable identity + self-stop cooldown + writer thread + continuous timeline
check("40 stable session identity", "sameSessionParts(activeAccount, activeChatAbs, activeGroupId" in REC
      and "lastSelfStopAtMs" in REC and "markSelfStop()" in REC)
check("41 writer thread drains queue", "new LinkedBlockingQueue<>(4096)" in REC and "runWriter()" in REC
      and "wt.join(3000)" in REC)
check("42 batched frames get continuous timestamps", "t.nextMs" in REC and "SAMPLES_PER_MS" in REC
      and "t.nextMs + 300" in REC
      and 'FileLog.d("PengramCallRecorder: write queue full, chunk dropped")' in REC)
check("43 poll survives transient gaps", "isHangingUp()" in REC and "isConference()" in REC
      and "now - missingSinceMs >= 15000" in REC)
check("44 self-stop latches in registry", "markSelfStopLimit" in REC and "stopForCallEnd" in REC
      and "setManualState(account, Math.abs(chatId), groupId, false)" in REC
      and "clearManualState(account, Math.abs(chatId), groupId)" in REC
      and "pengramRecordManualOff" not in GCA and "pengramRecordManualOn" not in GCA)
check("45 long-press multi-select", "toggleSelected(session)" in LIB and "selectedIds" in LIB
      and "return true;" in LIB and "ROW_DELETE_SELECTED" in LIB)
check("46 delete all + selected", "ROW_DELETE_ALL" in LIB and "confirmDeleteMany" in LIB)
check("47 send mix and tracks to a chat", "shareRecording(session, false)" in LIB and "shareRecording(session, true)" in LIB
      and "ACTION_SEND_MULTIPLE" not in LIB and "renderSendFile(context, session, voice, label)" in LIB
      and "PengramCallRecordingSendAs" in LIB)
for name in ["PengramCallRecordingShareMix", "PengramCallRecordingShareTracks", "PengramCallRecordingDeleteSelected",
             "PengramCallRecordingDeleteAll", "PengramCallRecordingSelected"]:
    check(f"48 string EN {name}", f'name="{name}"' in EN)
    check(f"48 string RU {name}", f'name="{name}"' in RU)
check("49 track base offsets in readers", "TrackReader(File file, long baseOffsetMs)" in REC
      and "new TrackReader(t.file, t.offsetMs)" in REC and "t.offsetMs = ti.optLong" in REC)

# 10) Tap cadence/placement, live library clock, share provider root, gid learning
check("50 tap drains at 20ms cadence", "POLL_MS = 20" in TAP and "reads++ < 100" in TAP and "cycleStart" in TAP)
check("51 share dir has provider root", '<cache-path name="pengram_call_share" path="pengram_call_share/"/>' in PROV)
check("52 meta written every second", "lastMetaWrite >= 1000" in REC and "lastMetaWrite >= 10000" not in REC)
check("53 library live clock + running gate", "isSessionRunning" in LIB and "liveTickRunnable" in LIB
      and "liveSubtitle" in LIB and "row.enabled = voice.hasAudio() && !running" in LIB)
check("54 group id learned + upgraded", "gid != 0 && groupId == 0" in REC and "activeGroupId == 0 && gid != 0" in REC)
check("55 selection chrome animation", "animateSelectionChrome" in LIB)
check("56 string EN PengramCallRecordingLive", 'name="PengramCallRecordingLive"' in EN)
check("56 string RU PengramCallRecordingLive", 'name="PengramCallRecordingLive"' in RU)
check("57 tap rejects negative frame length", "length < 0 || length > b.remaining()" in TAP)

# 11) Lifecycle ownership (menu-open restart fix): UI never stops the recorder,
#     chatAbs is a wildcard while unknown + backfilled on adoption, the
#     recorder's poll honours the master switch, auto is off by default.
check("58 chatAbs wildcard in identity",
      "(c1 == 0 || c2 == 0 || c1 == c2)" in REC)
check("59 chatAbs backfilled on adoption",
      "if (activeChatAbs == 0 && chat != 0)" in REC
      and "if (activeChatAbs == 0 && chatAbs != 0)" in REC)
m_upd = re.search(r"private void updatePengramCallRecording\(\) \{(.*?)\n    private void togglePengramCallRecording", GCA, re.S)
check("60 UI update never stops the recorder",
      m_upd is not None and "stopPengramCallRecording" not in m_upd.group(1))
check("61 UI always re-reads the registry",
      "final PengramCallRecorder active = PengramCallRecorder.getActiveForCall(account, chatAbs, call);" in GCA)
m_poll = re.search(r"private void pollCallParticipants\(\) \{(.*?)\n    private", REC, re.S)
check("62 poll honours the master switch",
      m_poll is not None and "!PengramConfig.isCallRecordingEnabled()" in m_poll.group(1)
      and "stopForCallEnd()" in m_poll.group(1))
check("63 auto-record is off by default",
      "getBool(KEY_CALL_RECORDING_AUTO, false)" in CFG
      and "getBool(KEY_CALL_RECORDING, false)" in CFG)

# 12) Export format: codec-encoded single file (no WAV share), in-app send
check("64 format setting key + values",
      'KEY_CALL_RECORDING_FORMAT = "callRecordingFormat"' in CFG
      and "CALL_RECORDING_FORMAT_OPUS = 0" in CFG and "CALL_RECORDING_FORMAT_AAC = 1" in CFG
      and "getCallRecordingFormat()" in CFG and "setCallRecordingFormat(int format)" in CFG)
check("65 codec encoder sink (opus/ogg + aac/mp4)",
      "class CodecPcmSink" in REC and "MediaCodec.createEncoderByType(mime)" in REC
      and "MUXER_OUTPUT_MPEG_4" in REC and "writeOggPacket" in REC
      and "audio/opus" in REC and '"audio/mp4"' in REC)
check("66 ogg muxing primitives",
      "buildOggCrcTable" in REC and "0x04c11db7" in REC and "putLongLE(header, 6, granulePos)" in REC
      and "minimalOpusTags" in REC and 'getByteBuffer("csd-0")' in REC)
check("67 renderSendFile falls back codec->codec->wav",
      "public static File renderSendFile(Context context, SessionInfo session, VoiceInfo voice, String label)" in REC
      and "exportExtensionForFormat(attempt)" in REC and 'base + ".wav"' in REC)
check("68 downloads save uses real mime",
      "saveFileToDownloads(Context context, File source, String filename, String mime)" in REC
      and "MediaStore.MediaColumns.MIME_TYPE, mime" in REC and "saveWavToDownloads" not in REC)
check("69 in-app chat picker send",
      "new DialogsActivity(args)" in LIB and "DIALOGS_TYPE_FORWARD" in LIB
      and "SendMessagesHelper.prepareSendingDocuments" in LIB
      and "exportMimeForExtension(ext)" in LIB and "presentFragment(fragment)" in LIB)
check("70 no wav share intent left",
      "ACTION_SEND" not in LIB and "audio/wav" not in LIB
      and 'intent.setType("audio/wav")' not in LIB)
for name in ["PengramCallRecordingFormat", "PengramCallRecordingFormatOpus",
             "PengramCallRecordingFormatAac", "PengramCallRecordingSendAs",
             "PengramCallRecordingSent", "PengramCallRecordingSendFailed"]:
    check(f"71 string EN {name}", f'name="{name}"' in EN)
    check(f"72 string RU {name}", f'name="{name}"' in RU)
check("73 settings format row + search index",
      "BTN_CALL_RECORDING_FORMAT" in SET
      and "{R.string.PengramCallRecordingFormat, PengramSettingsActivity.SECTION_MEDIA" in IDX)
check("74 pcm sink refactor keeps wav preview",
      "interface PcmSink" in REC and "renderVoiceTo(SessionInfo session, VoiceInfo voice, PcmSink sink)" in REC
      and "renderMixTo(SessionInfo session, PcmSink sink)" in REC
      and "public static void renderVoice(SessionInfo session, VoiceInfo voice, File outWav)" in REC)

# 13) Internal-URI exemption: cache renders must be sendable as documents
#     (device: «Вложение не поддерживается» on every recording forward).
check("75 share-file exemption predicate",
      "public static boolean isShareFile(String path)" in REC
      and '"pengram_call_share".equals(parent.getName())' in REC
      and "file.length() > 0" in REC)
check("76 send helper exempts share files",
      "!org.telegram.ui.Dictation.PengramCallRecorder.isShareFile(path)" in SMH
      and "!PengramProfileHistory.isCloudAvatarFile(path)" in SMH)

# 14) Bulletproofing: name snapshots, encoder hardening, playable validation,
#     render cache, and the lossless Pengram-to-Pengram bundle round-trip.
check("77 peer name snapshots in meta",
      "snapshotPeerNameLocked(peerId)" in REC
      and "peerNames.put(peerId, name)" in REC
      and 'o.put("names", names)' in REC
      and 'o.optJSONObject("names")' in REC
      and "s.peerNames.put(Long.parseLong(key)" in REC)
m_peer = re.search(r"private String peerName\(long peerId, PengramCallRecorder.SessionInfo session\) \{.*?\n    private static String formatDate", LIB, re.S)
check("78 library prefers snapshots over live resolution",
      m_peer is not None and "session.peerNames.get(peerId)" in m_peer.group(0)
      and m_peer.group(0).index("session.peerNames.get(peerId)") < m_peer.group(0).index("MessagesController.getInstance(currentAccount)"))
check("79 ogg granules monotonic + config buffers skipped",
      "lastGranule" in REC and "BUFFER_FLAG_CODEC_CONFIG" in REC
      and "new byte[16]" in REC)
check("80 playable validation gates every send file",
      "private static boolean isPlayableAudio(File file)" in REC
      and "MediaMetadataRetriever.METADATA_KEY_DURATION" in REC
      and "hasKnownAudioHeader" in REC
      and REC.count("isPlayableAudio(out)") >= 2)
check("81 bundle export is one lossless zip",
      "public static File renderBundleFile(Context context, SessionInfo session)" in REC
      and 'BUNDLE_MARKER = "pengram-call-bundle"' in REC
      and 'zip.putNextEntry(new ZipEntry("bundle.json"))' in REC
      and 'zip.putNextEntry(new ZipEntry("meta.json"))' in REC
      and "new ZipEntry(t.fileName)" in REC)
check("82 bundle import validates and cleans up",
      "public static SessionInfo importBundle(File bundle, int account)" in REC
      and "BUNDLE_MARKER.equals(marker.optString" in REC
      and 'name.contains("..")' in REC
      and "deleteRecursive(targetDir)" in REC
      and "BUNDLE_MAX_BYTES" in REC)
check("83 library bundle send + manual import",
      "ROW_SHARE_BUNDLE" in LIB and "sendBundle(session)" in LIB
      and "renderBundleFile(context, session)" in LIB
      and "ROW_IMPORT_BUNDLE" in LIB and "pickBundleFile()" in LIB
      and "onActivityResultFragment" in LIB
      and "PengramCallRecorder.importBundle(tmp, currentAccount)" in LIB)
check("84 chat tap imports bundle with warning",
      'endsWith("." + org.telegram.ui.Dictation.PengramCallRecorder.BUNDLE_EXTENSION)' in CHAT
      and "showPengramBundleImportDialog(locFile)" in CHAT
      and "private void showPengramBundleImportDialog(final File bundleFile)" in CHAT
      and "PengramCallRecorder.importBundle(bundleFile, currentAccount)" in CHAT)
for name in ["PengramCallRecordingShareBundle", "PengramCallRecordingShareBundleSub",
             "PengramCallRecordingImportBundle", "PengramCallRecordingImportBundleSub",
             "PengramCallRecordingBundleImportTitle", "PengramCallRecordingBundleImportInfo",
             "PengramCallRecordingBundleImported", "PengramCallRecordingBundleImportFailed"]:
    check(f"85 string EN {name}", f'name="{name}"' in EN)
    check(f"86 string RU {name}", f'name="{name}"' in RU)


# 15) Forwarded Ogg must carry its duration even where the device retriever
#     cannot parse Ogg/Opus, and the Opus stream must start with a valid
#     OpusHead regardless of OEM encoder csd quirks.
check("87 opus head magic-validated, synthesised fallback",
      "startsWithMagic(head" in REC and 'startsWithMagic(tags, "OpusTags")' in REC
      and "synthesizedOpusHead" in REC and "opus csd-0 missing" not in REC)
check("88 final ogg granule never goes backwards",
      "Math.max(samplesFed * 3, lastGranule)" in REC)
check("89 ogg duration fallback in send helper",
      "getOggDurationSeconds" in SMH and "duration = getOggDurationSeconds(f);" in SMH
      and 'extL.equals("ogg")' in SMH and "(granule + 47999) / 48000" in SMH)

print()
if fails:
    print("FAILURES:", len(fails)); sys.exit(1)
print("ALL PASS")
