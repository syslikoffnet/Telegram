#!/usr/bin/env python3
"""Guards: temporary story ghost, on-device voice transcription, avatar preview,
copy author signature default. Pins the fixes so they cannot silently regress."""
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
BASE = ROOT / "TMessagesProj/src/main/java/org/telegram"

def read(rel):
    return (BASE / rel).read_text(encoding="utf-8")

def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond:
        raise AssertionError(name)

sv = read("ui/Stories/StoryViewer.java")
check("stories: session ghost flag exists", "private boolean pengramGhostForStories;" in sv)
check("stories: session story-views flag exists", "private boolean pengramStoryViewsForStories;" in sv)
check("stories: dialog enables ghost for the session only",
      "pengramGhostForStories = true;" in sv and "org.telegram.messenger.PengramConfig.setGhostModeForCurrentAccount(true);" in sv)
check("stories: dialog also enables dontSendStoryViews for the session",
      "pengramStoryViewsForStories = true;" in sv and "setDontSendStoryViewsForCurrentAccount(true)" in sv)
close_body = sv[sv.index("public void close(boolean backAnimation) {"):]
close_head = close_body[:900]
check("stories: close() restores ghost mode", "pengramGhostForStories = false;" in close_head and "setGhostModeForCurrentAccount(false)" in close_head)
check("stories: close() restores story-views suppression", "pengramStoryViewsForStories = false;" in close_head and "setDontSendStoryViewsForCurrentAccount(false)" in close_head)

cfg = read("messenger/PengramConfig.java")
check("stt: local transcription key", 'KEY_LOCAL_VOICE_TRANSCRIPTION = "localVoiceTranscription"' in cfg)
check("stt: local transcription getter defaults on",
      "isLocalVoiceTranscription() { return getBool(KEY_LOCAL_VOICE_TRANSCRIPTION, true); }" in cfg)
check("stt: key registered for reset/export", '"localVoiceTranscription"' in cfg)
check("copy: author signature defaults on",
      "isCopySignAuthor() { return getBool(KEY_COPY_SIGN_AUTHOR, true); }" in cfg)

tb = read("ui/Components/TranscribeButton.java")
check("stt: useLocal honors the Pengram toggle",
      "final boolean pengramLocal = org.telegram.messenger.PengramConfig.isLocalVoiceTranscription();" in tb)
check("stt: useLocal relaxes pre-downloaded model requirement when toggle on",
      "(pengramLocal && org.telegram.ui.Dictation.DictationAsr.isSupported())" in tb)
check("stt: manual-download detour skipped when toggle on",
      "needsManualDownload(route.model)\n                        && !org.telegram.messenger.PengramConfig.isLocalVoiceTranscription()" in tb)

asr = read("ui/Dictation/DictationAsr.java")
check("stt: sibling-language multilingual route in detectRoute",
      "sureRoute.model.has(userLang)" in asr and "routeAmong(DictationLid.languages(), probs, fallback, true)" in asr)
check("stt: wrong-script detector exists", "private static boolean pengramWrongScript(String text, String lang, String otherLang)" in asr)
check("stt: empty-or-wrong-script retry with user route",
      "(out.text.isEmpty() || pengramWrongScript(out.text, r.first(), route.first()))" in asr)
check("stt: retry keeps first result when the retry is also wrong",
      "pengramWrongScript(retry.text, route.first(), r.first())" in asr)
check("stt: model download forced when our transcription is on",
      "whenReady(r.model, org.telegram.messenger.PengramConfig.isLocalVoiceTranscription(), ok -> {" in asr)

sa = read("ui/PengramSettingsActivity.java") + read("ui/PengramSectionActivity.java") + read("ui/PengramPrivacyActivity.java") + read("ui/PengramChatsActivity.java") + read("ui/PengramMediaActivity.java")
check("stt: settings row in ghost section", "KEY_LOCAL_VOICE_TRANSCRIPTION, true," in sa)
check("stt: enabling prefetches speech models", "pengramEnsureSpeechModels();" in sa and "DictationLid.ensureForFile(app)" in sa)
check("copy: settings row defaults on", "checkInfo(PengramConfig.KEY_COPY_SIGN_AUTHOR, true," in sa)

check("preview: chat-interface preview field", "chatInterfaceDialogPreview;" in sa)
check("preview: preview added under avatar shape in chat interface",
      "items.add(UItem.asCustom(chatInterfaceDialogPreview));" in sa)
check("preview: shape change invalidates both previews",
      sa.count("chatInterfaceDialogPreview.invalidate()") >= 2)
check("preview: sender position change invalidates previews",
      "setDialogSenderAvatarPosition(value);" in sa)

dp = read("ui/Components/PengramDialogPreviewView.java")
check("preview: initials avatar clipped by real shape path",
      "PengramAvatarShape.buildPath(previewShapePath, previewAvatarRect, 1f);" in dp and "canvas.clipPath(previewShapePath);" in dp)

en = (ROOT / "TMessagesProj/src/main/res/values/strings.xml").read_text(encoding="utf-8")
ru = (ROOT / "TMessagesProj/src/main/res/values-ru/strings.xml").read_text(encoding="utf-8")
check("stt: EN strings", 'name="PengramLocalTranscribe"' in en and 'name="PengramLocalTranscribeInfo"' in en)
check("stt: RU strings", 'name="PengramLocalTranscribe"' in ru and 'name="PengramLocalTranscribeInfo"' in ru)

print("\nALL PASSED")
