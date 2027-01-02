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
bot_py = (server_dir / 'bot.py').read_text()
bot_unit = (server_dir / 'pengram-badges-bot.service').read_text()
seed = (server_dir / 'badges.seed.json').read_text()
deploy = (server_dir / 'deploy.sh').read_text()
readme = (server_dir / 'README.md').read_text()
gitignore = (server_dir / '.gitignore').read_text()

# --- клиент: ядро ------------------------------------------------------------
# встроенная функция без отключения: никакого ключа настройки и гейта
assert 'KEY_ENABLED' not in badges
assert 'isEnabled' not in badges
assert 'pengramBadgesEnabled' not in config          # и в бэкапе ей делать нечего
assert 'API_PROFILES = "/api/v1/profiles"' in badges
assert '31.76.79.216' in badges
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
assert 'PengramBadges.drawBadgesCapped(canvas, this, currentDialogId, badgeX, badgeY, badgeHeight, dp(148))' in dialog_cell
assert 'PengramBadges.getWidthPxCapped(pengramMeasureSenderId, dp(16), dp(120))' in message_cell
assert 'pengramMeasureSenderId = currentUser != null && currentUser.id != 0 ? currentUser.id : messageObject.getSenderId()' in message_cell
assert 'PengramBadges.drawBadgesCapped(canvas, this, pengramSenderId, badgeX, badgeY, badgeHeight, dp(120))' in message_cell
assert 'PengramBadges.hasBadges(currentUser != null && currentUser.id != 0 ? currentUser.id : currentMessageObject.getSenderId())' in message_cell
assert 'PengramBadges.hasBadges(currentUser != null ? currentUser.id : 0)' not in message_cell
assert 'pengramWrapTopBadge(verifiedDrawable)' in avatar_container
assert 'pengramWrapTopBadge(drawable)' in avatar_container
assert 'pengramWrapTopBadge(null)' in avatar_container
assert 'PengramBadges.unwrapBase(titleTextView.getRightDrawable2())' in avatar_container
assert 'public void pengramSetBadgeUserId(long userId)' in avatar_container
assert chat_activity.count('avatarContainer.pengramSetBadgeUserId(') == 3
assert 'PengramBadges.createCompositeCapped(null, currentUser.id, dp(16), dp(148), nameTextView)' in user_cell
assert 'nameTextView.setRightDrawable2(currentUser != null' in user_cell
assert 'PengramBadges.getWidthPxCapped(user.id, dp(16), dp(120))' in search_cell
assert 'PengramBadges.drawBadgesCapped(canvas, this, user.id, badgeX, badgeY, badgeHeight, dp(120))' in search_cell
assert profile_activity.count('PengramBadges.createComposite(') == 6

# --- настройки и строки: тумблера нет в принципе --------------------------------
assert 'PengramBadges.KEY_ENABLED' not in settings
assert 'R.string.PengramBadges' not in settings
for text in (en, ru):
    assert 'name="PengramBadges' not in text

# --- сервер: HTTP-сервера больше нет, остался один бот ----------------------------
assert not (server_dir / 'server.py').exists()
assert not (server_dir / 'badge-tool.sh').exists()
assert not (server_dir / 'pengram-badges.service').exists()
assert 'X-Admin-Token' not in bot_py and '_admin_fails' not in bot_py
assert 'ThreadingHTTPServer' in bot_py and '/api/v1/profiles' in bot_py
assert 'BADGES_PORT' in bot_py and '18080' in readme
assert 'build_channel_messages' not in bot_py and 'PGBADGES-PART' not in bot_py
for icon in ('spark', 'gem', 'shield', 'crown', 'bolt'):
    assert '"%s"' % icon in seed, icon
assert 'systemctl enable --now pengram-badges-bot' in deploy
assert 'admin.token' not in deploy
assert 'signing-key.pem' in deploy
# секреты и жилые данные не лежат в репозитории
assert not (server_dir / 'admin.token').exists()
assert not (server_dir / 'data.json').exists()
assert 'data.json' in gitignore and 'signing-key.pem' in gitignore
assert 'admin.token' not in gitignore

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
assert 'PGBADGES-SIG' not in badges
assert 'rejected unsigned payload' in badges
# бот подписывает payload той же схемой (SHA256withRSA, ключ только на сервере)
assert 'SIGNATURE_HEADER' in bot_py and 'X-Pengram-Badges-Signature' in bot_py
assert 'def sign_payload(raw)' in bot_py
assert '_SHA256_DIGESTINFO' in bot_py
assert 'SIGNING_KEY_FILE' in bot_py
assert 'signing-key.pem' in gitignore
assert 'signing-key.pem' in deploy
# выдача — только через бота, CLI/токенов больше нет
assert 'pengram-badge grant' not in readme and 'pengram-badge grant' not in deploy
assert 'def handle_command' in bot_py
# аудит отрисовки: градиент чипа в локальных координатах, пузырь не шире нарисованного
assert 'new LinearGradient(0, 0, w, h' in badges
assert '(!viaBot || currentNameStatus != null)' in message_cell

# --- транспорт прямой: HTTP с VPS бота, канал удалён -----------------------------
assert 'CHANNEL_USERNAME' not in badges
assert 'fetchFromHttp()' in badges and 'fetchFromChannel' not in badges
assert 'TLMethod_contacts_resolveUsername' not in badges
assert 'TLMethod_messages_getHistory' not in badges
assert 'PGBADGES-PART' not in badges and 'PGBADGES-PUBKEY' not in badges
assert 'applyVerifiedPayload' in badges
# бот: long polling, админ-команды, панель кнопками, HTTP-раздача
assert 'getUpdates' in bot_py
assert 'build_channel_messages' not in bot_py
assert 'callback_query' in bot_py and 'inline_keyboard' in bot_py
assert 'answerCallbackQuery' in bot_py and 'def handle_callback' in bot_py
assert 'COLOR_PRESETS' in bot_py and 'def grant_badges' in bot_py
assert 'PGBADGES-PART' not in bot_py
assert 'PGBADGES-SIG' not in bot_py
for cmd in ('/grant', '/revoke', '/publish'):
    assert cmd in bot_py or cmd.strip('/') in bot_py, cmd
assert 'bot.token' in bot_py and 'bot.admins' in bot_py
assert 'ExecStart=/usr/bin/python3 /opt/pengram-badges/bot.py' in bot_unit
assert 'pengram-badges-bot' in deploy
assert 'bot.token' in gitignore and 'bot.admins' in gitignore
assert not (server_dir / 'bot.token').exists()
assert 'Telegram-бота' in readme

# --- установка одной командой + ротация ключа заголовком --------------------------
setup_sh = server_dir / 'setup.sh'
assert setup_sh.exists()
setup = setup_sh.read_text()
assert 'git clone' in setup and 'deploy.sh' in setup
assert 'BADGES_BOT_TOKEN' in setup and 'bot.admins' in setup
assert 'X-Pengram-Badges-PublicKey' in bot_py and 'PUBKEY_HEADER' in bot_py
assert 'def publish_pubkey' not in bot_py
assert 'X-Pengram-Badges-PublicKey' in badges
assert 'STORAGE_PUBLIC_KEY' in badges and 'verifySignatureWithKey' in badges
assert 'одной командой' in readme

# --- GitHub- и канал-транспортов больше нет: только прямой HTTP --------------------
assert 'GITHUB_RAW_URL' not in badges and 'pengramapp/Pengram' not in badges
assert 'fetchFromGitHub' not in badges
assert not (server_dir / 'github-setup').exists()
assert 'github-signing-key.pem' not in gitignore

# --- payload v2: типы бейджей, титул, verified, управление из приложения ------------
assert 'showBadgesInfoSheet' in badges and 'VerifiedSealDrawable' in badges
assert 'isText()' in badges and 'rowDrawables' in badges
assert 'isBadgeManager' in badges and 'shouldShowBadgesInfo' in badges
assert '"admins"' in bot_py and '"title"' in bot_py and '"verified"' in bot_py
assert 'deftext' in bot_py and 'badge_grant_' in bot_py and 'badge_revoke_' in bot_py
assert 'deftext' in bot_py and 'cmd == "title"' in bot_py and 'cmd == "verified"' in bot_py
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
assert 'showBadgesInfoForTap(ProfileActivity.this, badgeId' in profile_activity
# прежний баг: отдельный setOnTouchListener в updateProfileData затирал OriginalName.attach
assert 'showBadgesInfoSheet(ProfileActivity.this, user.id)' not in profile_activity


# --- бейджи: единственный транспорт — прямой HTTP, watchdog фетча ---
assert 'fetchFromHttp();' in badges
assert 'FETCH_STUCK_MS' in badges
chat_activity = (root / 'TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java').read_text()
assert 'PengramBadges.maybeRefresh()' in chat_activity
# офлайн-копия: мёртвая плашка только для localOnly/unavailable, "вышел" — штатный Join
assert 'isLocalOnly(currentAccount) || org.telegram.messenger.PengramLocalKeep.isUnavailableDialog' in chat_activity


# --- бейджи чатов/каналов (отрицательный id), verified только админам, звезда ---
assert 'case "star"' in badges and 'userId == 0' in badges
assert 'case "fire"' in badges and 'case "heart"' in badges
assert '"fire"' in bot_py and '"heart"' in bot_py
assert '"star"' in bot_py and 'admin_ids' in bot_py
dialog_cell = (root / 'TMessagesProj/src/main/java/org/telegram/ui/Cells/DialogCell.java').read_text()
assert 'pengramBadgeWidth = currentDialogId != 0 && currentDialogId != UserConfig' in dialog_cell
assert 'createComposite(null, -chat.id, dp(20), nameTextView)' in profile_activity
assert '-currentChat.id' in chat_activity


# --- баланс листа: без заглушек, about вместо перечисления каталога ---
assert 'Бейджей нет' not in badges
assert 'extra.about' in badges and '"about"' in bot_py

print('pengram badges: bot panel + direct HTTP + client chips in '
      'dialogs/messages/header/profile/members/search: OK')
