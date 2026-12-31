#!/usr/bin/env python3
"""Серверные бейджи профиля Pengram: клиент (fetch/cache/отрисовка в шести
местах по логике badges-sdk для exteraGram) и сервер на чистом Python
(server/pengram-badges). Бейджи рисует клиент своими векторными чипами —
сервер отдаёт только метаданные (icon-ключ + два цвета) и список userId."""

from pathlib import Path

root = Path(__file__).resolve().parent.parent
java = root / 'TMessagesProj/src/main/java/org/telegram'

badges = (java / 'messenger/PengramBadges.java').read_text()
loader = (java / 'messenger/ApplicationLoader.java').read_text()
config = (java / 'messenger/PengramConfig.java').read_text()
settings = (java / 'ui/PengramSettingsActivity.java').read_text()
dialog_cell = (java / 'ui/Cells/DialogCell.java').read_text()
message_cell = (java / 'ui/Cells/ChatMessageCell.java').read_text()
avatar_container = (java / 'ui/Components/ChatAvatarContainer.java').read_text()
chat_activity = (java / 'ui/ChatActivity.java').read_text()
user_cell = (java / 'ui/Cells/UserCell.java').read_text()
search_cell = (java / 'ui/Cells/ProfileSearchCell.java').read_text()
profile_activity = (java / 'ui/ProfileActivity.java').read_text()
dialogs_activity = (java / 'ui/DialogsActivity.java').read_text()
en = (root / 'TMessagesProj/src/main/res/values/strings.xml').read_text()
ru = (root / 'TMessagesProj/src/main/res/values-ru/strings.xml').read_text()

server_dir = root / 'server/pengram-badges'
server_py = (server_dir / 'server.py').read_text()
badge_tool = (server_dir / 'badge-tool.sh').read_text()
bot_py = (server_dir / 'bot.py').read_text()
bot_unit = (server_dir / 'pengram-badges-bot.service').read_text()
seed = (server_dir / 'badges.seed.json').read_text()
deploy = (server_dir / 'deploy.sh').read_text()
unit = (server_dir / 'pengram-badges.service').read_text()
readme = (server_dir / 'README.md').read_text()
gitignore = (server_dir / '.gitignore').read_text()

# --- клиент: ядро ------------------------------------------------------------
# встроенная функция без отключения: никакого ключа настройки и гейта
assert 'KEY_ENABLED' not in badges
assert 'isEnabled' not in badges
assert 'pengramBadgesEnabled' not in config          # и в бэкапе ей делать нечего
assert 'API_PROFILES = "/api/v1/profiles"' in badges
assert 'If-None-Match' in badges                      # ETag/304 как в exteraGram sync
assert 'HTTP_NOT_MODIFIED' in badges
assert 'public static void init()' in badges
assert 'public static void refreshAsync()' in badges
assert 'public static Drawable createComposite(Drawable base, long userId, int heightPx)' in badges
assert 'public static Drawable unwrapBase(Drawable drawable)' in badges
assert 'public static int getWidthPx(long userId, int heightPx)' in badges
assert 'public static int drawBadges(Canvas canvas, long userId, float x, float y, int heightPx)' in badges
assert 'public static int drawBadgesCapped(Canvas canvas, long userId, float x, float y, int heightPx, int maxWidthPx)' in badges
assert 'rowDrawablesCapped' in badges
for icon in ('"spark"', '"gem"', '"shield"', '"crown"', '"bolt"'):
    assert icon in badges, icon
assert 'class CompositeDrawable extends Drawable implements Drawable.Callback' in badges
assert 'class ChipDrawable extends Drawable' in badges
assert 'LinearGradient' in badges
assert 'org.telegram.messenger.PengramBadges.init();' in loader

# --- клиент: шесть точек отрисовки -------------------------------------------
assert 'PengramBadges.getWidthPxCapped(currentDialogId, dp(16), dp(148))' in dialog_cell
assert 'PengramBadges.drawBadgesCapped(canvas, currentDialogId, badgeX, badgeY, badgeHeight, dp(148))' in dialog_cell
assert 'PengramBadges.getWidthPxCapped(pengramMeasureSenderId, dp(16), dp(120))' in message_cell
assert 'pengramMeasureSenderId = currentUser != null && currentUser.id != 0 ? currentUser.id : messageObject.getSenderId()' in message_cell
assert 'PengramBadges.drawBadgesCapped(canvas, pengramSenderId, badgeX, badgeY, badgeHeight, dp(120))' in message_cell
assert 'PengramBadges.hasBadges(currentUser != null && currentUser.id != 0 ? currentUser.id : currentMessageObject.getSenderId())' in message_cell
assert 'PengramBadges.hasBadges(currentUser != null ? currentUser.id : 0)' not in message_cell
assert 'pengramWrapTopBadge(verifiedDrawable)' in avatar_container
assert 'pengramWrapTopBadge(drawable)' in avatar_container
assert 'pengramWrapTopBadge(null)' in avatar_container
assert 'PengramBadges.unwrapBase(titleTextView.getRightDrawable2())' in avatar_container
assert 'public void pengramSetBadgeUserId(long userId)' in avatar_container
assert chat_activity.count('avatarContainer.pengramSetBadgeUserId(') == 3
assert 'PengramBadges.createCompositeCapped(null, currentUser.id, dp(16), dp(148))' in user_cell
assert 'nameTextView.setRightDrawable2(currentUser != null' in user_cell
assert 'PengramBadges.getWidthPxCapped(user.id, dp(16), dp(120))' in search_cell
assert 'PengramBadges.drawBadgesCapped(canvas, user.id, badgeX, badgeY, badgeHeight, dp(120))' in search_cell
assert profile_activity.count('PengramBadges.createComposite(') == 6

# --- настройки и строки: тумблера нет в принципе --------------------------------
assert 'PengramBadges.KEY_ENABLED' not in settings
assert 'R.string.PengramBadges' not in settings
for text in (en, ru):
    assert 'name="PengramBadges' not in text

# --- сервер ---------------------------------------------------------------------
for route in ('/api/v1/profiles', '/api/v1/profiles/updates', '/admin/profiles', '/admin/badges', '/health'):
    assert route in server_py, route
assert 'X-Admin-Token' in server_py
assert 'hmac.compare_digest' in server_py
assert '304' in server_py and 'ETag' in server_py
assert 'BADGES_PORT' in server_py and '18080' in server_py
for icon in ('spark', 'gem', 'shield', 'crown', 'bolt'):
    assert '"%s"' % icon in seed, icon
assert 'systemctl enable --now pengram-badges' in deploy
assert 'admin.token' in deploy
assert 'ExecStart=/usr/bin/python3 /opt/pengram-badges/server.py' in unit
assert '18080' in readme
# секреты и жилые данные не лежат в репозитории
assert not (server_dir / 'admin.token').exists()
assert not (server_dir / 'data.json').exists()
assert 'data.json' in gitignore and 'admin.token' in gitignore

# --- защита от подделки и мгновенные обновления ----------------------------------
assert 'public static void maybeRefresh()' in badges
assert 'MIN_REFRESH_INTERVAL_MS = 60_000L' in badges
assert 'org.telegram.messenger.PengramBadges.maybeRefresh();' in dialogs_activity
assert 'org.telegram.messenger.PengramBadges.maybeRefresh();' in profile_activity
# fail-closed подпись: клиент не применяет payload без валидной RSA-подписи
assert 'SHA256withRSA' in badges
assert 'PUBLIC_KEY_B64' in badges
assert 'verifySignature' in badges
assert 'X-Pengram-Badges-Signature' in badges
assert 'rejected unsigned payload' in badges
# сервер подписывает тем же заголовком (SHA256withRSA, ключ только на сервере)
assert 'X-Pengram-Badges-Signature' in server_py
assert 'def sign_payload(raw)' in server_py
assert '_SHA256_DIGESTINFO' in server_py
assert 'SIGNING_KEY_FILE' in server_py
assert 'signing-key.pem' in gitignore
assert 'signing-key.pem' in deploy
# троттлинг чужих админ-токенов и таймаут сокета
assert '_admin_fails' in server_py
assert 'settimeout(15)' in server_py
# выдача одной командой на сервере
assert 'pengram-badge grant' in readme or 'pengram-badge grant' in deploy
assert 'grant' in badge_tool and 'revoke' in badge_tool
# аудит отрисовки: градиент чипа в локальных координатах, пузырь не шире нарисованного
assert 'new LinearGradient(0, 0, w, h' in badges
assert '(!viaBot || currentNameStatus != null)' in message_cell

# --- транспорт без портов: канал + бот -------------------------------------------
assert 'CHANNEL_USERNAME = "pengram_badges"' in badges
assert 'fetchFromChannel()' in badges and 'fetchFromHttp()' in badges
assert 'TLMethod_contacts_resolveUsername' in badges
assert 'TLMethod_messages_getHistory' in badges
assert 'PGBADGES-PART' in badges and 'PGBADGES-SIG:' in badges
assert 'applyVerifiedPayload' in badges
# бот: long polling, админ-команды, публикация в канал тем же форматом
assert 'getUpdates' in bot_py
assert 'def build_channel_messages(raw, signature)' in bot_py
assert 'PGBADGES-PART %d/%d' in bot_py
assert 'PGBADGES-SIG:' in bot_py
for cmd in ('/grant', '/revoke', '/publish'):
    assert cmd in bot_py or cmd.strip('/') in bot_py, cmd
assert 'bot.token' in bot_py and 'bot.admins' in bot_py
assert 'ExecStart=/usr/bin/python3 /opt/pengram-badges/bot.py' in bot_unit
assert 'pengram-badges-bot' in deploy
assert 'bot.token' in gitignore and 'bot.admins' in gitignore
assert not (server_dir / 'bot.token').exists()
assert 'Telegram-бота' in readme

# --- установка одной командой + ключ подписи из канала ----------------------------
setup_sh = server_dir / 'setup.sh'
assert setup_sh.exists()
setup = setup_sh.read_text()
assert 'git clone' in setup and 'deploy.sh' in setup
assert 'BADGES_BOT_TOKEN' in setup and 'bot.admins' in setup
assert 'PGBADGES-PUBKEY:' in bot_py and 'def publish_pubkey' in bot_py
assert 'PGBADGES-PUBKEY:' in badges
assert 'STORAGE_PUBLIC_KEY' in badges and 'verifySignatureWithKey' in badges
assert 'одной командой' in readme

# --- GitHub-транспорт: подписанный файл в pengramapp/Pengram -----------------------
assert 'GITHUB_RAW_URL' in badges and 'pengramapp/Pengram' in badges
assert 'fetchFromGitHub()' in badges
assert (server_dir / 'github-setup/badges/sign.py').exists()
assert (server_dir / 'github-setup/.github/workflows/badges.yml').exists()
assert (server_dir / 'github-setup/badges/data.json').exists()
assert 'PGBADGES-SIG:' in (server_dir / 'github-setup/badges/sign.py').read_text()
assert 'github-signing-key.pem' in gitignore
assert not (server_dir / 'github-signing-key.pem').exists() or 'github-signing-key.pem' in gitignore

# --- payload v2: типы бейджей, титул, verified, управление из приложения ------------
assert 'showBadgesInfoSheet' in badges and 'VerifiedSealDrawable' in badges
assert 'isText()' in badges and 'rowDrawables' in badges
assert 'isBadgeManager' in badges and 'shouldShowBadgesInfo' in badges
assert '"admins"' in server_py and '"title"' in server_py and '"verified"' in server_py
assert 'deftext' in bot_py and 'badge_grant_' in bot_py and 'badge_revoke_' in bot_py
badge_tool = (server_dir / 'badge-tool.sh').read_text()
assert 'deftext' in badge_tool and 'verified)' in badge_tool
profile_activity = (root / 'TMessagesProj/src/main/java/org/telegram/ui/ProfileActivity.java').read_text()
assert 'shouldShowBadgesInfo' in profile_activity


# --- тап по бейджам ТОЛЬКО из профиля: в диалогах/сообщениях/шапке/контактах/
#     поиске бейджи не кликабельны (жест целиком у ячейки), лист открывает
#     лишь перехватчик в ProfileActivity поверх OriginalName.attach ---
assert 'handleBadgeZoneTouch' not in badges and 'installSimpleTextBadgeTap' not in badges
assert 'UserIdSupplier' not in badges and 'badgeTapConsumed' not in badges
simple_text_view = (root / 'TMessagesProj/src/main/java/org/telegram/ui/ActionBar/SimpleTextView.java').read_text()
assert 'getRightDrawable2Bounds' in simple_text_view
orig_name = (root / 'TMessagesProj/src/main/java/org/telegram/messenger/PengramOriginalName.java').read_text()
assert 'interface TapHandler' in orig_name
ui = root / 'TMessagesProj/src/main/java/org/telegram/ui'
for rel in ('Cells/DialogCell.java', 'Cells/ChatMessageCell.java', 'Cells/ProfileSearchCell.java'):
    assert 'handleBadgeZoneTouch' not in (ui / rel).read_text(), rel
    assert 'pengramBadgeLeft' not in (ui / rel).read_text(), rel
for rel in ('Cells/UserCell.java', 'Components/ChatAvatarContainer.java'):
    assert 'installSimpleTextBadgeTap' not in (ui / rel).read_text(), rel
assert 'getRightDrawable2Bounds' in profile_activity
assert 'showBadgesInfoSheet(ProfileActivity.this, badgeId)' in profile_activity
# прежний баг: отдельный setOnTouchListener в updateProfileData затирал OriginalName.attach
assert 'showBadgesInfoSheet(ProfileActivity.this, user.id)' not in profile_activity


# --- бейджи: GitHub первым (канал не блокирует свежий файл), watchdog фетча ---
assert 'if (!fetchFromGitHub() && !fetchFromChannel())' in badges
assert 'FETCH_STUCK_MS' in badges
chat_activity = (root / 'TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java').read_text()
assert 'PengramBadges.maybeRefresh()' in chat_activity
# офлайн-копия: мёртвая плашка только для localOnly/unavailable, "вышел" — штатный Join
assert 'isLocalOnly(currentAccount) || org.telegram.messenger.PengramLocalKeep.isUnavailableDialog' in chat_activity


# --- бейджи чатов/каналов (отрицательный id), verified только админам, звезда ---
assert 'case "star"' in badges and 'userId == 0' in badges
assert '"star"' in server_py and 'admin_ids' in server_py
dialog_cell = (root / 'TMessagesProj/src/main/java/org/telegram/ui/Cells/DialogCell.java').read_text()
assert 'pengramBadgeWidth = currentDialogId != 0 && currentDialogId != UserConfig' in dialog_cell
assert 'createComposite(null, -chat.id, dp(20))' in profile_activity
assert '-currentChat.id' in chat_activity


# --- баланс листа: без заглушек, about вместо перечисления каталога ---
assert 'Бейджей нет' not in badges
assert 'extra.about' in badges and '"about"' in server_py

print('pengram badges: server profiles API + client chips in dialogs/messages/'
      'header/profile/members/search: OK')
