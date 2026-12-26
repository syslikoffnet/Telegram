#!/usr/bin/env python3
"""Pins for the voice self-preview studio: record yourself, A/B-play through
the built-in engine and Rubber Band with current mode/sliders, without
changing the persisted engine switch. Toggle lives once, in the studio."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'TMessagesProj/src/main/java/org/telegram'

def read(p):
    return (ROOT / p).read_text(encoding='utf-8')

helper = read('TMessagesProj/src/main/java/org/telegram/messenger/PengramVoiceSelfPreview.java')
settings = read('TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java')

# helper: bounded mic recording + offline processing through the changer
for token in ('AudioRecord', 'MediaRecorder.AudioSource.VOICE_RECOGNITION',
              'MAX_SECONDS = 10', 'CHUNK_SAMPLES = 1024', 'TAIL_SAMPLES = 2048',
              'processForSource(chunk, n * 2, rate, PengramVoiceChanger.SOURCE_VOICE)',
              'finishSource(PengramVoiceChanger.SOURCE_VOICE)',
              'PengramVoiceChanger.reset()'):
    assert token in helper, token
# engine switch is flipped only for the offline pass and always restored
assert 'KEY_VOICE_RUBBER_BAND, useRubberBand' in helper
assert 'KEY_VOICE_RUBBER_BAND, previous' in helper
assert 'finally' in helper.split('processOffline', 1)[1]
# no direct native-module reference from the main tree (isolation rule)
assert 'org.telegram.rubberband' not in helper
assert 'import org.telegram.rubberband' not in helper

# settings: studio block, single toggle, buttons and click cases
for token in ('BTN_VOICE_SELF_RECORD = 1334', 'BTN_VOICE_SELF_PLAY_JAVA = 1335',
              'BTN_VOICE_SELF_PLAY_RB = 1336',
              'R.string.PengramVoiceStudioHeader', 'R.string.PengramVoiceRecordStart',
              'R.string.PengramVoiceRecordStop', 'R.string.PengramVoicePlayJava',
              'R.string.PengramVoicePlayRubber', 'R.string.PengramVoiceStudioInfo',
              'case BTN_VOICE_SELF_RECORD:', 'case BTN_VOICE_SELF_PLAY_JAVA:',
              'case BTN_VOICE_SELF_PLAY_RB:', 'PengramVoiceSelfPreview.toggleRecording()',
              'PengramVoiceSelfPreview.playProcessed(false)',
              'PengramVoiceSelfPreview.playProcessed(true)',
              'PengramVoiceSelfPreview.setOnStateChanged',
              'import org.telegram.messenger.PengramVoiceSelfPreview;'):
    assert token in settings, token
assert settings.count('KEY_VOICE_RUBBER_BAND, true') == 1, 'engine toggle must appear exactly once'
# studio block sits above the profile buttons (hear result right after picking a mode)
assert settings.index('PengramVoiceStudioHeader') < settings.index('asButton(BTN_VOICE_PROFILE_COPY')
# old location in sources block is gone: toggle no longer after SourcesInfo shadow
src_tail = settings.split('PengramVoiceSourcesInfo', 1)[1].split('PengramVoiceGate', 1)[0]
assert 'KEY_VOICE_RUBBER_BAND' not in src_tail

# strings exist in both locales
for locale in ('values', 'values-ru'):
    strings = {e.get('name'): (e.text or '') for e in
               ET.parse(ROOT / f'TMessagesProj/src/main/res/{locale}/strings.xml').iter('string')}
    for name in ('PengramVoiceStudioHeader', 'PengramVoiceRecordStart', 'PengramVoiceRecordStop',
                 'PengramVoicePlayJava', 'PengramVoicePlayRubber', 'PengramVoiceStudioInfo'):
        assert name in strings and strings[name], (locale, name)

# search index carries the new rows (ternary button labels index by the
# first branch, same as the ambience preview button: Stop, not Start)
index = read('TMessagesProj/src/main/java/org/telegram/ui/PengramSearchIndex.java')
for name in ('PengramVoiceRecordStop', 'PengramVoicePlayJava', 'PengramVoicePlayRubber'):
    assert name in index, name

print('PASS test-pengram-voice-self-preview')
