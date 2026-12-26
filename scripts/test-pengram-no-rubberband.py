#!/usr/bin/env python3
"""Guard pin: the experimental Rubber Band engine was removed at the owner's
request (no audible benefit over the built-in DSP on device). It must not
creep back into the tree, the build, or the main sources unnoticed."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

def read(p):
    return (ROOT / p).read_text(encoding='utf-8')

assert not (ROOT / 'rubberband-engine').exists(), 'module directory is back'
assert not (ROOT / '.github/workflows/rubberband-test.yml').exists(), 'test workflow is back'
assert not (ROOT / 'TMessagesProj/src/main/java/org/telegram/messenger/PengramVoiceEngine.java').exists()

for p in ('settings.gradle',
          'TMessagesProj_AppStandalone/build.gradle',
          'TMessagesProj/src/main/java/org/telegram/messenger/PengramVoiceChanger.java',
          'TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java',
          'TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java',
          'TMessagesProj/src/main/java/org/telegram/messenger/PengramVoiceSelfPreview.java'):
    src = read(p)
    assert 'rubberband' not in src.lower(), p
    assert 'userubberband' not in src.lower(), p

config = read('TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java')
assert 'voiceRubberBand' not in config
assert 'KEY_VOICE_RUBBER_BAND' not in config

print('PASS test-pengram-no-rubberband')
