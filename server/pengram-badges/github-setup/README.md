# Бейджи через GitHub (репозиторий pengramapp/Pengram)

Бесплатная схема без сервера: приложение скачивает подписанный файл
`badges/dist/badges-signed.json` с raw.githubusercontent.com, а собирает
его GitHub Actions из `badges/data.json` при каждом изменении.

## Что нужно положить в репозиторий pengramapp/Pengram

Структура (корень репозитория):

```
.github/workflows/badges.yml   — автоматическая подпись при сохранении data.json
badges/data.json               — исходные данные (редактируете вы)
badges/sign.py                 — скрипт сборки и подписи (запускает Actions)
badges/dist/badges-signed.json — результат (создаст Actions сам)
```

Как положить файлы без git — через сайт github.com:
`Add file` → `Create new file`, в поле имени написать путь целиком
(`badges/data.json`), вставить содержимое, `Commit changes`.
Для `.github/workflows/badges.yml` — аналогично, GitHub сам создаст папки.

## Приватный ключ (один раз)

1. Скачайте `github-signing-key.pem` (выдан отдельно, в git НЕ лежит).
2. Откройте файл любым текстовым редактором, скопируйте всё содержимое.
3. В репозитории `pengramapp/Pengram`: `Settings` → `Secrets and variables`
   → `Actions` → `New repository secret`:
   - Name: `BADGES_SIGNING_KEY`
   - Secret: вставленное содержимое PEM целиком.
4. Удалите скачанный файл. Ключ в репозиторий, в чаты и в git не класть никогда.

Публичная часть этого ключа встроена в приложение Pengram — подделать
подпись без приватного ключа нельзя.

## Выдача бейджа

Откройте на сайте `badges/data.json`, карандаш, и добавьте запись в
`profiles` (формат как в server.py):

```json
"profiles": [
  { "userId": 777001, "badges": ["spark", "crown"] }
]
```

`Commit changes` → Actions за ~минуту пересоберёт
`badges/dist/badges-signed.json` → приложение подхватит при следующем
обновлении (раз в минуту на ходу, при открытии — сразу).

Снять бейджи: убрать запись из `profiles` (или оставить `"badges": []`).
Новый вид бейджа: запись в `badges` (`icon` из spark/gem/shield/crown/bolt,
`color`/`color2` — #RRGGBB).

## Первый запуск

Вкладка `Actions` → workflow «Pengram Badges — подпись payload» →
`Run workflow`. Если в логах нет `signed payload written` — проверьте,
что секрет `BADGES_SIGNING_KEY` создан и в data.json валидный JSON.
