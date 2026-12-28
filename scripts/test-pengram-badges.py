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
en = (root / 'TMessagesProj/src/main/res/values/strings.xml').read_text()
ru = (root / 'TMessagesProj/src/main/res/values-ru/strings.xml').read_text()

server_dir = root / 'server/pengram-badges'
server_py = (server_dir / 'server.py').read_text()
seed = (server_dir / 'badges.seed.json').read_text()
deploy = (server_dir / 'deploy.sh').read_text()
unit = (server_dir / 'pengram-badges.service').read_text()
readme = (server_dir / 'README.md').read_text()
gitignore = (server_dir / '.gitignore').read_text()

# --- клиент: ядро ------------------------------------------------------------
assert 'public static final String KEY_ENABLED = "pengramBadgesEnabled";' in badges
assert 'PengramConfig.getBool(KEY_ENABLED, true)' in badges
assert 'API_PROFILES = "/api/v1/profiles"' in badges
assert 'If-None-Match' in badges                      # ETag/304 как в exteraGram sync
assert 'HTTP_NOT_MODIFIED' in badges
assert 'public static void init()' in badges
assert 'public static void refreshAsync()' in badges
assert 'public static Drawable createComposite(Drawable base, long userId, int heightPx)' in badges
assert 'public static Drawable unwrapBase(Drawable drawable)' in badges
assert 'public static int getWidthPx(long userId, int heightPx)' in badges
assert 'public static int drawBadges(Canvas canvas, long userId, float x, float y, int heightPx)' in badges
for icon in ('"spark"', '"gem"', '"shield"', '"crown"', '"bolt"'):
    assert icon in badges, icon
assert 'class CompositeDrawable extends Drawable implements Drawable.Callback' in badges
assert 'class ChipDrawable extends Drawable' in badges
assert 'LinearGradient' in badges
assert 'org.telegram.messenger.PengramBadges.init();' in loader
assert '"pengramBadgesEnabled"' in config              # бэкап-экспорт ключа (см. test-pengram-backup)

# --- клиент: шесть точек отрисовки -------------------------------------------
assert 'PengramBadges.getWidthPx(currentDialogId, dp(16))' in dialog_cell
assert 'PengramBadges.drawBadges(canvas, currentDialogId, badgeX, badgeY, badgeHeight)' in dialog_cell
assert 'PengramBadges.getWidthPx(currentUser.id, dp(16))' in message_cell
assert 'PengramBadges.drawBadges(canvas, currentUser.id, badgeX, badgeY, badgeHeight)' in message_cell
assert 'PengramBadges.hasBadges(currentUser != null ? currentUser.id : 0)' in message_cell
assert 'pengramWrapTopBadge(verifiedDrawable)' in avatar_container
assert 'pengramWrapTopBadge(drawable)' in avatar_container
assert 'pengramWrapTopBadge(null)' in avatar_container
assert 'PengramBadges.unwrapBase(titleTextView.getRightDrawable2())' in avatar_container
assert 'public void pengramSetBadgeUserId(long userId)' in avatar_container
assert chat_activity.count('avatarContainer.pengramSetBadgeUserId(') == 2
assert 'PengramBadges.createComposite(null, currentUser.id, dp(16))' in user_cell
assert 'nameTextView.setRightDrawable2(currentUser != null' in user_cell
assert 'PengramBadges.getWidthPx(user.id, dp(16))' in search_cell
assert 'PengramBadges.drawBadges(canvas, user.id, badgeX, badgeY, badgeHeight)' in search_cell
assert profile_activity.count('PengramBadges.createComposite(') == 3

# --- настройки и строки --------------------------------------------------------
assert 'items.add(checkInfo(org.telegram.messenger.PengramBadges.KEY_ENABLED, true,' in settings
assert 'org.telegram.messenger.PengramBadges.refreshAsync();' in settings
for locale, text in (('en', en), ('ru', ru)):
    for key in ('PengramBadgesHeader', 'PengramBadges', 'PengramBadgesInfo'):
        assert 'name="%s"' % key in text, (locale, key)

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

print('pengram badges: server profiles API + client chips in dialogs/messages/'
      'header/profile/members/search: OK')
