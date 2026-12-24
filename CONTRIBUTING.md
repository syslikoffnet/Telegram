# Вклад в Pengram

Fork Telegram Android с собственными фичами (Pengram). Этот документ —
как устроены тесты, CI и ветки, чтобы изменения не ломали сборку молча.

## Тесты

- Регрессионные тесты — `scripts/test-pengram-*.py`: каждый проверяет одно
  свойство кода (наличие хука, отсутствие мёртвой настройки и т.п.).
  Запуск локально: `pip install -r scripts/requirements.txt`, затем
  `for f in scripts/test-pengram-*.py; do python3 "$f" || echo "FAIL $f"; done`.
- Тесты, которым нужна мастер-база `4a0740dc…` (исторические диффы), в
  shallow-клоне честно завершаются кодом 77 (SKIP) с подсказкой про
  `fetch-depth: 0` — это не падение.
- JVM-юнит-тесты — `TMessagesProj/src/test`, запускаются в preflight
  (`./gradlew :TMessagesProj:testDebugUnitTest`).
- Новый тест ничего подключать не нужно: preflight гоняет цикл по всем
  `scripts/test-pengram-*.py` и падает на первом провале.

## Документация

- Новая функция или файл `Pengram*.java` = обязательное обновление документации
  **в том же коммите**: описание в `README.md` («Что уже есть» и, если изменился
  список исходников, — раздел «Исходники»), счётчики в `docs/pengram-search-coverage.md`
  и `docs/pengram-visual-editor-coverage.md` после `gen-search-index.py`, статус в
  `docs/ROADMAP.md` §0.
- Сторожевой тест `scripts/test-pengram-docs.py` падает, если в README нет ключевых
  маркеров свежих фич, если какой-то `Pengram*.java` не записан в «Исходники» или
  если счётчики в docs разошлись с генератором поискового индекса.

## CI

- `preflight-android.yml` — компиляция + python-suite + JVM-тесты.
  Триггеры: push/PR в `arena/*` и `master`, плюс ручной
  `gh workflow run preflight-android.yml`.
- `build-android-arm64.yml` — полная сборка APK. Тип сборки — input
  `build_type` у `workflow_dispatch` (дефолт `release`; push всегда `release`).
- Ручной запуск из консоли (нужен `gh` с правами на репозиторий):
  `gh workflow run preflight-android.yml --ref <ветка>` и
  `gh workflow run build-android-arm64.yml --ref <ветка> -f build_type=release`.

## Ветки

- Рабочие ветки — `arena/*`; в `master` попадают только проверенные изменения.
- Оба workflow'а слушают `arena/*` + `master` на push и pull_request;
  хардкод конкретных веток в YAML не добавлять.
- Не коммитить секреты (`api.properties`, APP_ID/APP_HASH, keystore) и мусор
  (`*.elyx`, `*.plugin`, `ci-logs/`) — они в `.gitignore`.
