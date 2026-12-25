# Rubber Band — тестовый голосовой движок (изолированный модуль)

Нативный движок смены тона/формантов на **Rubber Band Library 3.3.0**
(GPLv2 — см. `LICENSE`; библиотека вендорена в `src/main/cpp/rubberband/`
как есть, single-file агрегатор + дерево `src`).

## Изоляция

Модуль **не существует** для обычной сборки:

- `settings.gradle` подключает `:rubberband-engine` только при
  `-PuseRubberBand` (проверка `gradle.startParameter.projectProperties`);
- `:TMessagesProj_AppStandalone` зависит от модуля только при том же флаге;
- `PengramVoiceChanger` (основное дерево) обращается к движку рефлексией
  по имени класса `org.telegram.rubberband.RubberBandEngine` через
  интерфейс `org.telegram.messenger.PengramVoiceEngine`: нет модуля —
  `Class.forName` тихо падает, работает встроенный Java-DSP;
- CI основной сборки (`build-android-arm64.yml`, `preflight-android.yml`)
  не изменён и не знает о модуле.

Итог без флага: ни одного класса и ни одного `.so` от Rubber Band в APK,
поведение текущего движка не меняется.

## Сборка тестового APK (arm64, debug)

```bash
./gradlew :TMessagesProj_AppStandalone:assembleAfatDebug \
    -PuseRubberBand -PABI_FILTERS=arm64-v8a
```

Или вручную: workflow **Rubber Band test build** → Run workflow (так собирает CI).

## Что даёт

Rubber Band (R3) умеет двигать высоту и форманты **независимо**
(`setPitchScale` + `setFormantScale`): женский персонаж — высота ×1.2 при
формантах ×1.12 (взрослый голос, а не «чипмунк» гранулярного шифта с
биквадами), низкий — наоборот. В PengramVoiceChanger движок включается
для мелодических режимов (HELIUM, CHILD, FEMALE, MALE, DEEP, MONSTER,
DEMON, ALIEN, CUSTOM) вместо стадии гранулярного сдвига; эффекты
(echo/drive/robot/ambience/limiter) остаются Java-обвязкой после него.
Режимы ROBOT, RADIO, CAVE, PHONE, UNDERWATER, WHISPER, ASSISTANT, ARMOR,
ANONYMOUS, TROLLING всегда идут штатным Java-путём.

## Ограничения тестовой версии

- Только `arm64-v8a`. На других ABI — автоматический откат на Java-движок.
- Задержка стретчера (~50–90 мс) компенсируется очередью с нулями на
  старте; хвост той же длины в конце записи не выводится (flush требует
  доработки рекордера).
- Отдельной настройки-тоггла нет: собран с флагом — движок активен для
  перечисленных режимов.
- Бюджет CPU в `processForSource` может отключить обработку на слабом
  железе (штатная защита от статтера) — тогда слышен сухой звук.
- Лицензия GPLv2: для личного форка/тестов приемлемо; публикация сборок
  с этим модулем требует соблюдения GPL (исходники модуля открыты здесь).

## Файлы

- `src/main/cpp/jni_bridge.cpp` — JNI: create/setParams/feed(Pcm16→float[]).
- `src/main/cpp/rubberband/` — вендор Rubber Band 3.3.0 (single + src + headers).
- `src/main/java/org/telegram/rubberband/RubberBandEngine.java` — стриминговый адаптер.
