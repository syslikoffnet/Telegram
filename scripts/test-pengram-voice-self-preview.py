#!/usr/bin/env python3
"""Pins for the voice self-preview studio: record yourself and play the same
take back through the current voice mode. Single built-in engine only —
the experimental native engine was removed (see test-pengram-no-rubberband)."""
from pathlib import Path
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]

def read(p):
    return (ROOT / p).read_text(encoding='utf-8')

helper = read('TMessagesProj/src/main/java/org/telegram/messenger/PengramVoiceSelfPreview.java')
settings = read('TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java') + read('TMessagesProj/src/main/java/org/telegram/ui/PengramMediaActivity.java') + read('TMessagesProj/src/main/java/org/telegram/ui/PengramSectionActivity.java')

# helper: bounded mic recording + offline processing through the changer
for token in ('AudioRecord', 'MediaRecorder.AudioSource.VOICE_RECOGNITION',
              'MAX_SECONDS = 10', 'CHUNK_SAMPLES = 1024', 'TAIL_SAMPLES = 2048',
              'processForSource(chunk, n * 2, rate, PengramVoiceChanger.SOURCE_VOICE)',
              'finishSource(PengramVoiceChanger.SOURCE_VOICE)',
              'PengramVoiceChanger.reset()',
              'public static void playProcessed()'):
    assert token in helper, token
assert 'playProcessed(boolean' not in helper
assert 'KEY_VOICE_RUBBER_BAND' not in helper
assert 'rubber' not in helper.lower()

# settings: studio block, record/play buttons and click cases, one engine only
for token in ('BTN_VOICE_SELF_RECORD = 1334', 'BTN_VOICE_SELF_PLAY = 1335',
              'R.string.PengramVoiceStudioHeader', 'R.string.PengramVoiceRecordStart',
              'R.string.PengramVoiceRecordStop', 'R.string.PengramVoicePlayPreview',
              'R.string.PengramVoiceStudioInfo',
              'case BTN_VOICE_SELF_RECORD:', 'case BTN_VOICE_SELF_PLAY:',
              'PengramVoiceSelfPreview.toggleRecording()',
              'PengramVoiceSelfPreview.playProcessed()',
              'PengramVoiceSelfPreview.setOnStateChanged',
              'import org.telegram.messenger.PengramVoiceSelfPreview;'):
    assert token in settings, token
assert 'BTN_VOICE_SELF_PLAY_RB' not in settings
assert 'BTN_VOICE_SELF_PLAY_JAVA' not in settings
assert 'KEY_VOICE_RUBBER_BAND' not in settings
assert 'rubber' not in settings.lower()
# studio block sits above the profile buttons (hear result right after picking a mode)
assert settings.index('PengramVoiceStudioHeader') < settings.index('asButton(BTN_VOICE_PROFILE_COPY')

# strings exist in both locales; removed engine strings stay removed
for locale in ('values', 'values-ru'):
    strings = {e.get('name'): (e.text or '') for e in
               ET.parse(ROOT / f'TMessagesProj/src/main/res/{locale}/strings.xml').iter('string')}
    for name in ('PengramVoiceStudioHeader', 'PengramVoiceRecordStart', 'PengramVoiceRecordStop',
                 'PengramVoicePlayPreview', 'PengramVoiceStudioInfo'):
        assert name in strings and strings[name], (locale, name)
    for gone in ('PengramVoiceRubberBand', 'PengramVoiceRubberBandInfo',
                 'PengramVoicePlayJava', 'PengramVoicePlayRubber'):
        assert gone not in strings, (locale, gone)

# search index carries the new rows (ternary button labels index by the
# first branch, same as the ambience preview button: Stop, not Start)
index = read('TMessagesProj/src/main/java/org/telegram/ui/PengramSearchIndex.java')
for name in ('PengramVoiceRecordStop', 'PengramVoicePlayPreview'):
    assert name in index, name
assert 'PengramVoiceRubberBand' not in index
assert 'PengramVoicePlayRubber' not in index

print('PASS test-pengram-voice-self-preview')
