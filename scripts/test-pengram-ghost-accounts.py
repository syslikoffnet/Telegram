#!/usr/bin/env python3
"""Призрак по аккаунтам: выбор аккаунта сверху секции красивым списком.

1) Вверху «Режима призрака» — строка «Настройки призрака для: …»: тап
   открывает попап-список аккаунтов (аватар, имя, галочка) и отдельную
   строку «Все аккаунты · общие настройки» с собственной иконкой.
2) Тумблеры призрака применяются к выбранному объёму: «все аккаунты» —
   прежние общие ключи; конкретный аккаунт — свой профиль призрака
   (без профиля наследует общие, тумблеры заблокированы).
3) Рантайм читает действующее значение для ТЕКУЩЕГО аккаунта:
   isGhostMode()/getGhostOption(...selectedAccount...); прямые чтения
   полей ghostMode/dontSendStoryViews в DialogsActivity и StoryViewer
   заменены геттерами; профиль призрака чистится при выходе из аккаунта.
4) У шпиона уродливый стрип заменён той же компактной строкой-пикером,
   а ловушка «не свои настройки → скрыт весь раздел» убрана.
"""

from pathlib import Path

root = Path(__file__).resolve().parent.parent
java = root / 'TMessagesProj/src/main/java'
cfg = (java / 'org/telegram/messenger/PengramConfig.java').read_text()
ucfg = (java / 'org/telegram/messenger/UserConfig.java').read_text()
settings = (java / 'org/telegram/ui/PengramSettingsActivity.java').read_text() + (java / 'org/telegram/ui/PengramSectionActivity.java').read_text() + (java / 'org/telegram/ui/PengramPrivacyActivity.java').read_text()
dialogs = (java / 'org/telegram/ui/DialogsActivity.java').read_text()
story = (java / 'org/telegram/ui/Stories/StoryViewer.java').read_text()
str_en = (root / 'TMessagesProj/src/main/res/values/strings.xml').read_text()
str_ru = (root / 'TMessagesProj/src/main/res/values-ru/strings.xml').read_text()

# --- 1. конфиг: профиль призрака по аккаунтам -----------------------------------
for frag in ('public static boolean hasGhostProfile(int account)',
             'public static void setGhostProfile(int account, boolean enabled)',
             'public static void clearGhostProfile(int account)',
             'public static boolean getGhostOption(int account, String key)',
             'public static void setGhostOption(int account, String key, boolean enabled)',
             'public static boolean getGhostGlobalValue(String key)',
             'public static void setGhostGlobalValue(String key, boolean value)',
             'public static boolean isGhostMode()',
             'getGhostOption(UserConfig.selectedAccount, "ghostMode")',
             'public static void setGhostModeForCurrentAccount(boolean value)',
             'public static void setDontSendStoryViewsForCurrentAccount(boolean value)'):
    assert frag in cfg, frag
assert 'return isGhostMode() && getGhostOption(UserConfig.selectedAccount, "dontSendRead");' in cfg
assert 'PengramConfig.clearGhostProfile(currentAccount);' in ucfg

# --- 2. рантайм-NOT-гейтеры по полю убраны ------------------------------------------
assert 'return ghostMode && dontSendRead;' not in cfg
assert 'return ghostMode && hideOnline;' not in cfg

# --- 3. настройки: пикер сверху, попап-список, объём --------------------------------
assert 'BTN_GHOST_ACCOUNT = 1801' in settings
assert 'BTN_GHOST_PROFILE = 1802' in settings
assert 'private int ghostScopeAccount = -1;' in settings
assert 'private void showAccountScopeSheet(int selected, AccountScopeCallback callback)' in settings
assert 'private android.view.View accountScopeRow(' in settings
assert 'drawable.setInfo(account, UserConfig.getInstance(account).getCurrentUser());' in settings
assert 'getString(R.string.PengramGhostAllAccountsInfo)' in settings
assert 'getString(R.string.PengramSpyAllAccounts)' in settings
# тумблеры призрака в объёме аккаунта
assert 'case BTN_GHOST_PROFILE:' in settings
assert 'case BTN_GHOST_AUTO_OFFLINE:' in settings
assert 'setGhostValue("dontSendRead", nowRead);' in settings
assert '.setEnabled(own)' in settings

# --- 4. шпион: стрипа больше нет, ловушки возврата нет --------------------------------
assert 'PengramSpyAccountStripView' not in settings
assert 'spyStrip' not in settings
assert 'BTN_SPY_ACCOUNT = 1809' in settings
assert 'case BTN_SPY_ACCOUNT:' in settings

# --- 5. прямые чтения полей заменены геттерами ---------------------------------------
assert 'PengramConfig.isGhostMode()' in dialogs
assert 'PengramConfig.ghostMode' not in dialogs
assert 'PengramConfig.isGhostMode()' in story
assert 'PengramConfig.setGhostModeForCurrentAccount(true)' in story
assert 'PengramConfig.setDontSendStoryViewsForCurrentAccount(false)' in story
assert 'PengramConfig.ghostMode' not in story
assert 'PengramConfig.dontSendStoryViews' not in story

# --- 6. строки в обеих локалях ----------------------------------------------------------
for name in ('PengramGhostAccountTitle', 'PengramGhostAllAccountsInfo',
             'PengramGhostOwnProfile', 'PengramGhostInherits', 'PengramSpyHeader'):
    assert f'name="{name}"' in str_en, name
    assert f'name="{name}"' in str_ru, name

print('ghost-accounts: OK')
