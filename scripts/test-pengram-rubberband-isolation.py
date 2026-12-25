#!/usr/bin/env python3
"""Pengram: Rubber Band — строго тестовая фича, основная сборка её не видит.

Модуль rubberband-engine подключается в settings.gradle и в зависимость
приложения только при -PuseRubberBand; PengramVoiceChanger грузит движок
рефлексией по имени класса (прямых импортов в основном дереве нет);
без флага основной APK не содержит ни классов, ни .so модуля.
"""
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent


def read(rel):
    return (ROOT / rel).read_text(encoding='utf-8')


def main():
    settings = read('settings.gradle')
    app_gradle = read('TMessagesProj_AppStandalone/build.gradle')
    changer = read('TMessagesProj/src/main/java/org/telegram/messenger/PengramVoiceChanger.java')
    engine_iface = read('TMessagesProj/src/main/java/org/telegram/messenger/PengramVoiceEngine.java')
    module_gradle = read('rubberband-engine/build.gradle')
    workflow = read('.github/workflows/rubberband-test.yml')
    main_workflow = read('.github/workflows/build-android-arm64.yml')

    # 1. Условное подключение модуля: settings + зависимость приложения.
    assert "gradle.startParameter.projectProperties.containsKey('useRubberBand')" in settings
    assert "include ':rubberband-engine'" in settings
    assert "project.hasProperty('useRubberBand')" in app_gradle
    assert "implementation project(':rubberband-engine')" in app_gradle

    # 2. Основное дерево не импортирует модуль напрямую — только рефлексия.
    assert 'Class.forName("org.telegram.rubberband.RubberBandEngine")' in changer
    src_root = ROOT / 'TMessagesProj/src/main/java'
    for java_file in src_root.rglob('*.java'):
        text = java_file.read_text(encoding='utf-8', errors='ignore')
        assert 'import org.telegram.rubberband' not in text, f'direct import found in {java_file}'

    # 2b. Тумблер в настройках виден только при собранном модуле.
    assert 'public static boolean isRubberBandAvailable()' in changer
    assert 'if (!PengramConfig.isVoiceRubberBand())' in changer
    assert 'engine.isNativeLoaded()' in changer
    assert 'default boolean isNativeLoaded()' in read('TMessagesProj/src/main/java/org/telegram/messenger/PengramVoiceEngine.java')
    assert 'isNativeLoaded' in read('rubberband-engine/src/main/java/org/telegram/rubberband/RubberBandEngine.java')
    assert 'max-page-size=16384' in read('rubberband-engine/src/main/cpp/CMakeLists.txt')
    assert 'public static boolean isVoiceRubberBand()' in read('TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java')
    settings_src = read('TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java')
    assert 'PengramVoiceChanger.isRubberBandAvailable()' in settings_src
    assert 'KEY_VOICE_RUBBER_BAND' in settings_src

    # 3. Хук в процессоре: RB до цикла, pitch=1 под ним, форманты пропущены.
    assert 'rbActive = pengramRbApply(mode, buffer, count, rate);' in changer
    assert 'float pitch = rbActive ? 1f : basePitch;' in changer
    assert 'if (frameFormant != 0 && !rbActive)' in changer
    assert 'return rbActive ? x : formant2.process(formant1.process(x));' in changer
    assert 'boolean processBlock(ByteBuffer buffer, int samples, int sampleRate, float pitchScale, float formantRatio);' in engine_iface

    # 4. Модуль самодостаточен: gradle, JNI, CMake, лицензия, вендор.
    assert "abiFilters 'arm64-v8a'" in module_gradle
    assert "project(':TMessagesProj')" in module_gradle
    for rel in [
        'rubberband-engine/src/main/cpp/jni_bridge.cpp',
        'rubberband-engine/src/main/cpp/CMakeLists.txt',
        'rubberband-engine/src/main/cpp/rubberband/single/RubberBandSingle.cpp',
        'rubberband-engine/src/main/cpp/rubberband/rubberband/RubberBandStretcher.h',
        'rubberband-engine/src/main/cpp/rubberband/src/RubberBandStretcher.cpp',
        'rubberband-engine/src/main/java/org/telegram/rubberband/RubberBandEngine.java',
        'rubberband-engine/LICENSE',
        'rubberband-engine/README.md',
    ]:
        assert (ROOT / rel).is_file(), f'missing {rel}'
    jni = read('rubberband-engine/src/main/cpp/jni_bridge.cpp')
    assert 'setFormantScale' in jni and 'OptionEngineFiner' in jni

    # 5. Тестовый workflow отдельный и ручной; основная сборка не тронута.
    assert 'workflow_dispatch' in workflow
    assert 'rubberband-engine/**' in workflow
    assert '-PuseRubberBand' in workflow
    assert 'useRubberBand' not in main_workflow
    # Тестовая APK подписана тем же ключом владельца, что и основная:
    # иначе её нельзя поставить поверх основной без удаления приложения.
    assert 'Prepare signing key' in workflow
    assert 'KEYSTORE_BASE64' in workflow
    assert 'KEYSTORE_PASSWORD' in workflow

    print('PASS test-pengram-rubberband-isolation')


if __name__ == '__main__':
    main()
