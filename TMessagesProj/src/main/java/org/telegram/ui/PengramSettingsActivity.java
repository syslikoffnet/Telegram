package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.os.Bundle;
import android.graphics.Typeface;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextPaint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.EditText;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.PengramAntiCrash;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.PengramConfig;
import org.telegram.messenger.PengramLyrics;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.PengramHistory;
import org.telegram.messenger.PengramTextStyle;
import org.telegram.messenger.PengramVoiceChanger;
import org.telegram.messenger.PengramVoiceSelfPreview;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextCheckCell2;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.IconBackgroundColors;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.SwipeGestureSettingsView;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Cells.TextDetailCell;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.PengramMessageIslandView;
import org.telegram.ui.Components.PengramPenguinView;
import androidx.recyclerview.widget.LinearLayoutManager;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/**
 * Настройки клиента Pengram: призрак-режим и отображение ID в профиле
 * с живым превью карточки профиля.
 */
public class PengramSettingsActivity extends PengramSectionActivity {









    public static final String LINK_CHANNEL = "mishadox";
    public static final String LINK_AUTHOR = "handsgod";

    public static final int SECTION_ROOT = 0;
    public static final int SECTION_PROFILE = 1;
    public static final int SECTION_GHOST = 2;
    public static final int SECTION_HISTORY = 3;
    public static final int SECTION_APPEARANCE = 4;

    public static final int SECTION_FREEDOM = 6;
    public static final int SECTION_MEDIA = 7;
    public static final int SECTION_GENERAL = 8;
    public static final int SECTION_PENGUIN = 10;
    public static final int SECTION_PLAYER = 11;
    public static final int SECTION_CHAT_ACTIONS = 12;
    public static final int SECTION_CHAT_MESSAGES = 13;
    public static final int SECTION_CHAT_INTERFACE = 14;
    public static final int SECTION_CHAT_MENUS = 15;
    public static final int SECTION_ABOUT = 16;
    public static final int SECTION_AI = 17;
    public static final int SECTION_LYRICS = 18;
    public static final int SECTION_TYPING = 19;
    public static final int SECTION_QUOTES = 20;
    public static final int SECTION_LINK_ASSISTANT = 21;
    public static final int SECTION_INPUT_TOOLS = 22;
    public static final int SECTION_LINK_PLATFORMS = 23;


    // AI: сервисы, роли и поведение ответа
    /** строки сервисов и ролей: к базе прибавляется номер в списке */





    // время поверх медиа (стикеры / кружки / фото)
    /** экран выбора анимации удаления */
    /** экран обхода блокировок */
    /** строки выбора скина пингвина: BTN_SKIN_BASE + номер скина */
    /** строки результатов поиска: BTN_SEARCH_BASE + номер в списке найденного */
    /** недавние переходы в поиске по настройкам — как в поиске настроек Telegram */
    /** переключатели «чужих» настроек Telegram и LiteMode */

    /** раскрывающиеся блоки: id кнопки «Показать ещё» = BTN_COLLAPSE_BASE + группа */
    /** подмена имени устройства: выбор модели, случайная, «применить» */




    public PengramSettingsActivity() {
        this(SECTION_ROOT);
    }

    public PengramSettingsActivity(int section) {
        this(section, 0);
    }

    /**
     * Pengram: открыть раздел и показать в нём конкретную настройку.
     *
     * Так работает переход из поиска: человек нашёл функцию — и попадает прямо
     * к ней, где бы она ни лежала, а строка на пару секунд подсвечивается,
     * чтобы её не пришлось выискивать глазами.
     */
    public PengramSettingsActivity(int section, int highlightRes) {
        this(section, highlightRes, 0);
    }

    public PengramSettingsActivity(int section, int highlightRes, int groupRes) {
        super(section, highlightRes, groupRes);
    }

    /**
     * Экран раздела по его SECTION_*: корень — этим классом, остальные —
     * своими активностями разделов. Точка входа для поиска, диплинков и
     * внешних переходов, чтобы вызывающим не знать про внутреннее деление.
     */
    public static org.telegram.ui.BaseFragment fragmentForSection(int section) {
        return fragmentForSection(section, 0, 0);
    }

    public static org.telegram.ui.BaseFragment fragmentForSection(int section, int highlightRes, int groupRes) {
        if (section == SECTION_ROOT) {
            return new PengramSettingsActivity(SECTION_ROOT, highlightRes, groupRes);
        }
        if (section == SECTION_LINK_PLATFORMS || section == SECTION_LINK_ASSISTANT
                || section == SECTION_INPUT_TOOLS || section == SECTION_QUOTES
                || section == SECTION_TYPING) {
            return new PengramTextActivity(section, highlightRes, groupRes);
        }
        if (section == SECTION_AI) {
            return new PengramAiActivity(section, highlightRes, groupRes);
        }
        if (section == SECTION_PROFILE || section == SECTION_GHOST || section == SECTION_HISTORY) {
            return new PengramPrivacyActivity(section, highlightRes, groupRes);
        }
        if (section == SECTION_CHAT_MESSAGES || section == SECTION_CHAT_MENUS
                || section == SECTION_CHAT_ACTIONS || section == SECTION_CHAT_INTERFACE) {
            return new PengramChatsActivity(section, highlightRes, groupRes);
        }
        if (section == SECTION_APPEARANCE) {
            return new PengramAppearanceActivity(section, highlightRes, groupRes);
        }
        if (section == SECTION_MEDIA || section == SECTION_PLAYER || section == SECTION_LYRICS) {
            return new PengramMediaActivity(section, highlightRes, groupRes);
        }
        if (section == SECTION_GENERAL || section == SECTION_FREEDOM
                || section == SECTION_PENGUIN || section == SECTION_ABOUT) {
            return new PengramGeneralActivity(section, highlightRes, groupRes);
        }
        return new PengramSettingsActivity(section, highlightRes, groupRes);
    }





    /**
     * Ряд быстрых плиток над разделами.
     *
     * <p>По умолчанию его нет вовсе: четыре разноцветных квадрата на главном экране
     * выглядели случайным набором. Теперь пользователь сам собирает ряд в
     * «Внешний вид → Плитки на главном» — показываем только то, что он выбрал,
     * в постоянном порядке. Долгое нажатие по ряду открывает тот же выбор.
     */
    private org.telegram.ui.Components.PengramQuickToggles quickTogglesView;


    private org.telegram.ui.Components.PengramQuickToggles quickToggles() {
        final Runnable refresh = () -> {
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
        };
        if (quickTogglesView == null) {
            quickTogglesView = new org.telegram.ui.Components.PengramQuickToggles(getContext());
            quickTogglesView.setOnLongClickListener(v -> {
                showQuickTilesPicker();
                return true;
            });
        }
        quickTogglesView.clear();
        for (int tile = 0; tile < PengramConfig.QUICK_TILE_COUNT; ++tile) {
            if (!PengramConfig.isQuickTileOn(tile)) {
                continue;
            }
            switch (tile) {
                case PengramConfig.QUICK_TILE_GHOST:
                    quickTogglesView.add(R.drawable.msg_secret, quickTileName(tile),
                            IconBackgroundColors.GREEN.bottom,
                            new org.telegram.ui.Components.PengramQuickToggles.Toggle() {
                                @Override public boolean isOn() { return PengramConfig.ghostMode; }
                                @Override public void toggle() { PengramConfig.toggleGhostMode(); }
                            }, refresh);
                    break;
                case PengramConfig.QUICK_TILE_DELETED:
                    quickTogglesView.add(R.drawable.msg_viewchats, quickTileName(tile),
                            IconBackgroundColors.RED.bottom,
                            new org.telegram.ui.Components.PengramQuickToggles.Toggle() {
                                // читаем через геттер, а не поле: у аккаунта может
                                // быть собственный профиль настроек, и поле помнит
                                // только общее значение
                                @Override public boolean isOn() { return PengramConfig.isSavingDeleted(currentAccount); }
                                @Override public void toggle() {
                                    if (PengramConfig.hasSpyProfile(currentAccount)) {
                                        PengramConfig.setSpyOption(currentAccount, "saveDeleted",
                                                !PengramConfig.isSavingDeleted(currentAccount));
                                    } else {
                                        PengramConfig.toggleSaveDeleted();
                                    }
                                    // удалённые сообщения и прозрачность читаются открытыми
                                    // чатами — обновляем их сразу, без перезахода
                                    org.telegram.messenger.PengramHistory.notifyMarksChanged();
                                }
                            }, refresh);
                    break;
                case PengramConfig.QUICK_TILE_ADS:
                    quickTogglesView.add(R.drawable.msg_block, quickTileName(tile),
                            IconBackgroundColors.ORANGE.bottom,
                            new org.telegram.ui.Components.PengramQuickToggles.Toggle() {
                                @Override public boolean isOn() { return PengramConfig.hideAds; }
                                @Override public void toggle() { PengramConfig.toggleHideAds(); }
                            }, refresh);
                    break;
                case PengramConfig.QUICK_TILE_PREMIUM:
                    quickTogglesView.add(R.drawable.msg_premium_liststar, quickTileName(tile),
                            IconBackgroundColors.PURPLE.bottom,
                            new org.telegram.ui.Components.PengramQuickToggles.Toggle() {
                                @Override public boolean isOn() { return PengramConfig.localPremium; }
                                @Override public void toggle() { PengramConfig.toggleLocalPremium(); }
                            }, refresh);
                    break;
            }
        }
        quickTogglesView.update();
        return quickTogglesView;
    }





    /** цвет раздела — тот же, что у его строки в корне настроек */
    public static IconBackgroundColors sectionColors(int section) {
        switch (section) {
            case SECTION_GENERAL: return IconBackgroundColors.GRAY;
            case SECTION_PROFILE: return IconBackgroundColors.BLUE;
            case SECTION_APPEARANCE: return IconBackgroundColors.PURPLE;
            case SECTION_CHAT_ACTIONS:
            case SECTION_CHAT_MESSAGES:
            case SECTION_CHAT_INTERFACE:
            case SECTION_CHAT_MENUS:
            case SECTION_TYPING:
            case SECTION_QUOTES:
            case SECTION_LINK_ASSISTANT:
            case SECTION_LINK_PLATFORMS:
            case SECTION_INPUT_TOOLS: return IconBackgroundColors.BLUE_ALT;
            case SECTION_GHOST: return IconBackgroundColors.GREEN;
            case SECTION_HISTORY: return IconBackgroundColors.RED;
            case SECTION_MEDIA: return IconBackgroundColors.BLUE_DEEP;
            case SECTION_PLAYER: return IconBackgroundColors.ORANGE_DEEP;
            case SECTION_PENGUIN: return IconBackgroundColors.BLUE_LIGHT;
            case SECTION_FREEDOM: return IconBackgroundColors.CYAN;
            case SECTION_ABOUT: return IconBackgroundColors.BLUE_LIGHT;
            case SECTION_AI: return IconBackgroundColors.PURPLE;
            case SECTION_LYRICS: return IconBackgroundColors.ORANGE;
            default: return IconBackgroundColors.GRAY;
        }
    }

    /** одна строка о том, что умеет раздел */
    public static int sectionInfo(int section) {
        switch (section) {
            case SECTION_GENERAL: return R.string.PengramHeroGeneral;
            case SECTION_PROFILE: return R.string.PengramHeroProfile;
            case SECTION_APPEARANCE: return R.string.PengramHeroAppearance;
            case SECTION_CHAT_ACTIONS: return R.string.PengramHeroChatActions;
            case SECTION_CHAT_MESSAGES: return R.string.PengramHeroChatMessages;
            case SECTION_CHAT_INTERFACE: return R.string.PengramHeroChatInterface;
            case SECTION_CHAT_MENUS: return R.string.PengramHeroChatMenus;
            case SECTION_GHOST: return R.string.PengramHeroGhost;
            case SECTION_HISTORY: return R.string.PengramHeroSpy;
            case SECTION_MEDIA: return R.string.PengramHeroMedia;
            case SECTION_PLAYER: return R.string.PengramHeroPlayer;
            case SECTION_PENGUIN: return R.string.PengramHeroPenguin;
            case SECTION_FREEDOM: return R.string.PengramHeroFreedom;
            case SECTION_ABOUT: return R.string.PengramHeroAbout;
            case SECTION_AI: return R.string.PengramHeroAI;
            case SECTION_LYRICS: return R.string.PengramHeroLyrics;
            case SECTION_LINK_ASSISTANT: return R.string.PengramLinkSectionDesc;
            case SECTION_LINK_PLATFORMS: return R.string.PengramLinkSectionDesc;
            case SECTION_INPUT_TOOLS: return R.string.PengramHeroInputTools;
            default: return 0;
        }
    }

    /** иконка раздела — та же, что на главном экране настроек */
    public static int sectionIcon(int section) {
        switch (section) {
            case SECTION_GENERAL: return R.drawable.msg_settings;
            case SECTION_PROFILE: return R.drawable.settings_account;
            case SECTION_APPEARANCE: return R.drawable.msg_theme;
            case SECTION_CHAT_ACTIONS:
            case SECTION_CHAT_MESSAGES:
            case SECTION_CHAT_INTERFACE:
            case SECTION_CHAT_MENUS: return R.drawable.settings_chat;
            case SECTION_TYPING: return R.drawable.msg_customize;
            case SECTION_QUOTES: return R.drawable.msg_copy;
            case SECTION_LINK_ASSISTANT: return R.drawable.msg_link2;
            case SECTION_LINK_PLATFORMS: return R.drawable.msg_link2;
            case SECTION_INPUT_TOOLS: return R.drawable.msg_search;
            case SECTION_GHOST: return R.drawable.msg_secret;
            case SECTION_HISTORY: return R.drawable.msg_viewchats;
            case SECTION_MEDIA: return R.drawable.settings_data;
            case SECTION_PLAYER: return R.drawable.msg_played;
            case SECTION_PENGUIN: return R.drawable.pengram_penguin_glyph;
            case SECTION_FREEDOM: return R.drawable.settings_features;
            case SECTION_ABOUT: return R.drawable.msg_info;
            case SECTION_AI: return R.drawable.msg_bot;
            case SECTION_LYRICS: return R.drawable.msg_msgbubble3;
            default: return R.drawable.msg_settings;
        }
    }

    /** название раздела настроек — одно на все экраны и на поиск */
    public static CharSequence sectionTitle(int section) {
        switch (section) {
            case SECTION_PROFILE: return getString(R.string.PengramSectionProfile);
            case SECTION_GHOST: return getString(R.string.PengramSectionGhost);
            case SECTION_HISTORY: return getString(R.string.PengramSectionSpy);
            case SECTION_APPEARANCE: return getString(R.string.PengramSectionAppearance);
            case SECTION_CHAT_ACTIONS: return getString(R.string.PengramSubsectionActions);
            case SECTION_CHAT_MESSAGES: return getString(R.string.PengramSubsectionMessages);
            case SECTION_TYPING: return getString(R.string.PengramTypingSection);
            case SECTION_QUOTES: return getString(R.string.PengramQuoteSection);
            case SECTION_LINK_ASSISTANT: return getString(R.string.PengramLinkAssistant);
            case SECTION_LINK_PLATFORMS: return getString(R.string.PengramLinkHeaderPlatforms);
            case SECTION_INPUT_TOOLS: return getString(R.string.PengramInputToolsSection);
            case SECTION_CHAT_INTERFACE: return getString(R.string.PengramSubsectionInterface);
            case SECTION_CHAT_MENUS: return getString(R.string.PengramSubsectionMenus);
            case SECTION_FREEDOM: return getString(R.string.PengramSectionFreedom);
            case SECTION_MEDIA: return getString(R.string.PengramSectionMedia);
            case SECTION_GENERAL: return getString(R.string.PengramSectionGeneral);
            case SECTION_PENGUIN: return getString(R.string.PengramSectionPenguin);
            case SECTION_PLAYER: return getString(R.string.PengramSectionPlayer);
            case SECTION_ABOUT: return getString(R.string.PengramAbout);
            case SECTION_AI: return getString(R.string.PengramSectionAI);
            case SECTION_LYRICS: return getString(R.string.PengramLyricsSection);
            default: return getString(R.string.PengramSettings);
        }
    }

    /** локализованный заголовок → его строковый ресурс: точный прыжок к строке */
    private java.util.HashMap<String, Integer> searchTitleRes;












    @Override
    protected void fillSection(ArrayList<UItem> items) {
        switch (section) {
            default: fillRoot(items); break;
        }
    }





    // ------------------------------------------------------------ сброс настроек

    /**
     * Ключи, которые относятся к разделу. Звёздочка на конце — префикс.
     * Таблица нужна кнопке «сбросить раздел»: она удаляет ровно эти ключи,
     * а всё остальное (другие разделы, состояние экранов) не трогает.
     */
    public static String[] sectionKeys(int section) {
        switch (section) {
            case SECTION_PROFILE:
                return new String[]{"id*", "regDate*", "regTapText", "copyIdOnTap", "hidePhoneNumber", "originalName",
                        "hideSharePhoneOption", "sharePhoneDefault", "sharePhoneMode", "historyRowInProfile",
                        "groupAvatarPos", "coverShape", "showAccountsInSettings", "classicProfileMusic"};
            case SECTION_GHOST:
                return new String[]{"ghost*", "dontSend*", "hideOnline"};
            case SECTION_HISTORY:
                return new String[]{"save*", "history*", "keepDeletedInChat", "fadeDeleted", "markEdited",
                        "deletedMark", "editedMark", "forceDeleteForAll", "resend*", "keepOnceMedia",
                        "mediaFolder", "mediaPattern", "mediaMaxSizeMb", "mediaToGallery"};
            case SECTION_APPEARANCE:
                return new String[]{"appFont", "avatarShape", "dialogAvatar*", "dialogSenderAvatar*",
                        "checkmarkStyle", "onlineBadgeStyle", "bubble*", "cylinder*",
                        "hideBubbleTail", "hideEditedLabel", "hideStories", "hideWriteButton", "mediaTime*", "title*",
                        "tabBarSize", "hideTab*", "forceSnow", "particle*", "md3*",
                        "deletedMark", "editedMark", "deleteEffect*", "markEdited",
                        "fadeDeleted", "keepDeletedInChat", "copySignAuthor"};
            case SECTION_TYPING:
                return new String[]{"inputAnimation*", "typing*", "sendTextStyle", "sendStyleCaptions", "sendStyleLargeEmoji"};
            case SECTION_INPUT_TOOLS:
                return new String[]{"inlineCalc*", "inlineCurrency*", "inlineWebSearch*"};
            case SECTION_QUOTES:
                return new String[]{"quote*"};
            case SECTION_LINK_ASSISTANT:
                return new String[]{"linkAssistant*", "link*"};
            case SECTION_LINK_PLATFORMS:
                return new String[]{"linkAssistantYoutube", "linkAssistantTiktok", "linkAssistantInstagram",
                        "linkAssistantTwitter", "linkAssistantPinterest", "linkAssistantVk", "linkAssistantRutube",
                        "linkAssistantReddit", "linkAssistantSoundcloud", "linkAssistantYandex"};
            case SECTION_CHAT_ACTIONS:
            case SECTION_CHAT_MESSAGES:
            case SECTION_CHAT_INTERFACE:
            case SECTION_CHAT_MENUS:
                return new String[]{"chat*", "menu*", "hideMenu*", "hideChat*", "settingsOrder*",
                        "serviceJoinLeaveProfile", "bubble*", "hideBubbleTail", "inlineCalc*", "inlineCurrency*", "inlineWebSearch*",
                        "pengramCardOnTop", "inputAnimation*", "typingStats*", "sendTextStyle", "sendStyleCaptions", "sendStyleLargeEmoji",
                        "keepFormatting", "selectionLimit", "speedBoost", "deleteEffect*",
                        "forward*", "trackForward*"};
            case SECTION_FREEDOM:
                return new String[]{"allowForwards", "allowScreenshots", "noScreenshotNotify", "hideAds",
                        "localPremium*", "backgroundMode", "backgroundSilentIcon", "notificationIconStyle", "antiCrash*"};
            case SECTION_MEDIA:
                return new String[]{"media*", "saveDeletedMedia", "voiceChanger*", "voiceAmbience*", "trackForward*", "disableVoiceProximity", "localVoiceTranscription"};
            case SECTION_GENERAL:
                return new String[]{"noNumberRounding", "timeWithSeconds", "inAppVibration", "zalgoFilter",
                        "quickAction*"};
            case SECTION_PENGUIN:
                return new String[]{"penguin*"};
            case SECTION_PLAYER:
                return new String[]{"player*", "newPlayer", "coverShape", "trackForward*", "musicForward*", "musicSmartArtist",
                        "miniPlayerQueueBtn", "smartTrackRecognition"};
            case SECTION_LYRICS:
                return new String[]{"lyrics*", "headerLyrics*"};
            default:
                return null;
        }
    }





    /** читалка состояния для переключателей чужих настроек */
    private interface BoolGetter {
        boolean get();
    }





    /** системные эмодзи вместо телеграмных */
    private void toggleSystemEmoji() {
        SharedConfig.useSystemEmoji = !SharedConfig.useSystemEmoji;
        try {
            ApplicationLoader.applicationContext
                    .getSharedPreferences("mainconfig", Context.MODE_PRIVATE)
                    .edit().putBoolean("useSystemEmoji", SharedConfig.useSystemEmoji).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /** плавные анимации интерфейса */
    private void toggleInterfaceAnimations() {
        final boolean enabled = SharedConfig.animationsEnabled();
        SharedConfig.setAnimationsEnabled(!enabled);
        try {
            MessagesController.getGlobalMainSettings().edit().putBoolean("view_animations", !enabled).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }























    /**
     * Состояние раздела «Текст песни».
     *
     * Раньше здесь висело «выкл» у всех, кто выключил автоподбор и настроил
     * источник руками, — хотя текст при этом прекрасно показывался. Теперь
     * строка отвечает на тот вопрос, который человек и задаёт: показывает ли
     * выбранное оформление плеера текст вообще, а уж как он ищется — уточнение.
     */
    private CharSequence lyricsSectionValue() {
        if (!PengramConfig.isNewPlayer()
                || !PengramConfig.playerStyleHasLyrics(PengramConfig.getPlayerStyle())) {
            return onOff(false);
        }
        return getString(R.string.PengramValueOn) + " \u00b7 " + getString(PengramConfig.isLyricsAuto()
                ? R.string.PengramLyricsModeAuto : R.string.PengramLyricsModeManual);
    }









    /** Сколько пунктов интерфейса сейчас скрыто */
    private CharSequence hiddenCountValue() {
        int count = 0;
        final String[] keys = new String[] {
                PengramConfig.KEY_TAB_CONTACTS, PengramConfig.KEY_TAB_CALLS, PengramConfig.KEY_TAB_SETTINGS,
                PengramConfig.KEY_TAB_PROFILE, PengramConfig.KEY_MENU_PENGRAM, PengramConfig.KEY_MENU_GHOST
        };
        for (int a = 0; a < keys.length; ++a) {
            if (PengramConfig.getBool(keys[a], false)) {
                count++;
            }
        }
        final boolean[] flags = new boolean[] {
                PengramConfig.hideMenuNewGroup, PengramConfig.hideMenuSavedMessages, PengramConfig.hideMenuSettings, PengramConfig.hideMenuTheme,
                PengramConfig.hideChatSearch, PengramConfig.hideChatTranslate, PengramConfig.hideChatClearHistory, PengramConfig.hideChatWallpaper,
                PengramConfig.hideChatShortcut, PengramConfig.hideChatReport, PengramConfig.hideChatCall, PengramConfig.hideChatAutoDelete,
                PengramConfig.hideChatShareMyNumber
        };
        for (int a = 0; a < flags.length; ++a) {
            if (flags[a]) {
                count++;
            }
        }
        return count <= 0 ? "" : LocaleController.formatPluralString("PengramHiddenItems", count);
    }


    /** «Вкл · 128» — сколько всего сохранено */
    private CharSequence spySectionValue() {
        final boolean on = PengramConfig.isSavingDeleted() || PengramConfig.isSavingEdited()
                || PengramConfig.isSavingMessages();
        if (!on) {
            return onOff(false);
        }
        // счётчик берём из кэша: SELECT COUNT(*) на UI-потоке подвешивал открытие настроек
        final int count = PengramHistory.getCountCached(-1, 0, this::refreshList);
        return count > 0 ? (getString(R.string.PengramValueOn) + " \u00b7 " + count) : onOff(true);
    }

    /** Коротко о скорости и голосе */
    private CharSequence mediaSectionValue() {
        final int voice = PengramConfig.getVoiceChangerMode();
        if (voice != PengramVoiceChanger.MODE_OFF) {
            return PengramVoiceChanger.getModeName(voice);
        }
        switch (PengramConfig.getSpeedBoost()) {
            case PengramConfig.BOOST_FAST: return getString(R.string.PengramBoostFast);
            case PengramConfig.BOOST_EXTREME: return getString(R.string.PengramBoostExtreme);
            default: return "";
        }
    }
















    private CharSequence tabStateText(String key) {
        return getString(PengramConfig.getBool(key, false) ? R.string.PengramTabHidden : R.string.PengramTabVisible);
    }







    private void fillRoot(ArrayList<UItem> items) {
        if (headerViewCompact == null) {
            headerViewCompact = new PengramHeaderView(getContext(), true);
        }
        // asFullyCustom, а не asCustom: custom-строка получает MATCH_PARENT по
        // высоте и растягивается на весь список, а шапка должна обнимать себя
        items.add(UItem.asFullyCustom(headerViewCompact));
        items.add(UItem.asShadow(null));

        if (getContext() != null && PengramConfig.getQuickTilesCount() > 0) {
            items.add(UItem.asCustom(quickToggles()));
            items.add(UItem.asShadow(null));
        }

        // Разделы разложены по смыслу: сначала то, что видно глазу, потом приватность,
        // потом чаты, потом медиа. Пояснений под группами нет намеренно — заголовка
        // и подписи у строки достаточно, а лишние абзацы делали экран длинным.
        items.add(UItem.asHeader(getString(R.string.PengramGroupLook)));
        items.add(sectionRow(BTN_SECTION_APPEARANCE, IconBackgroundColors.PURPLE, R.drawable.msg_theme,
                getString(R.string.PengramSectionAppearance), fontName(PengramConfig.appFont)));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.PengramGroupPrivacy)));
        items.add(sectionRow(BTN_SECTION_GHOST, IconBackgroundColors.GREEN, R.drawable.msg_secret,
                getString(R.string.PengramSectionGhost), onOff(PengramConfig.ghostMode)));
        items.add(sectionRow(BTN_SECTION_HISTORY, IconBackgroundColors.RED, R.drawable.msg_viewchats,
                getString(R.string.PengramSectionSpy), spySectionValue()));
        items.add(sectionRow(BTN_SECTION_PROFILE, IconBackgroundColors.BLUE, R.drawable.settings_account,
                getString(R.string.PengramSectionProfile), null));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.PengramGroupChats)));
        items.add(sectionRow(BTN_SECTION_CHAT_ACTIONS, IconBackgroundColors.ORANGE, R.drawable.msg_customize,
                getString(R.string.PengramSubsectionActions), String.valueOf(PengramConfig.getQuickActionCount())));
        items.add(sectionRow(BTN_SECTION_CHAT_MESSAGES, IconBackgroundColors.BLUE, R.drawable.msg_message,
                getString(R.string.PengramSubsectionMessages), ""));
        items.add(sectionRow(BTN_SECTION_TYPING, IconBackgroundColors.GREEN, R.drawable.msg_customize,
                getString(R.string.PengramTypingSection), inputAnimationName()));
        items.add(sectionRow(BTN_SECTION_QUOTES, IconBackgroundColors.BLUE, R.drawable.msg_copy,
                getString(R.string.PengramQuoteSection), ""));
        items.add(sectionRow(BTN_SECTION_LINK_ASSISTANT, IconBackgroundColors.BLUE_ALT, R.drawable.msg_link2,
                getString(R.string.PengramLinkAssistant), linkAssistantStateValue()));
        items.add(sectionRow(BTN_SECTION_CHAT_INTERFACE, IconBackgroundColors.PURPLE, R.drawable.settings_chat,
                getString(R.string.PengramSubsectionInterface), hiddenCountValue()));
        items.add(sectionRow(BTN_SECTION_CHAT_MENUS, IconBackgroundColors.GRAY, R.drawable.msg_settings_old,
                getString(R.string.PengramSubsectionMenus), hiddenChatItemsValue()));
        items.add(sectionRow(BTN_SECTION_INPUT_TOOLS, IconBackgroundColors.CYAN, R.drawable.msg_search,
                getString(R.string.PengramInputToolsSection), inputToolsStateValue()));
        items.add(sectionRow(BTN_SECTION_AI, IconBackgroundColors.PURPLE, R.drawable.msg_bot,
                getString(R.string.PengramSectionAI), aiSectionValue()));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.PengramGroupMedia)));
        items.add(sectionRow(BTN_SECTION_PLAYER, IconBackgroundColors.ORANGE_DEEP, R.drawable.msg_played,
                getString(R.string.PengramSectionPlayer), playerSectionValue()));
        items.add(sectionRow(BTN_SECTION_LYRICS, IconBackgroundColors.ORANGE, R.drawable.msg_msgbubble3,
                getString(R.string.PengramLyricsSection), lyricsSectionValue()));
        items.add(sectionRow(BTN_SECTION_MEDIA, IconBackgroundColors.BLUE_DEEP, R.drawable.settings_data,
                getString(R.string.PengramSectionMedia), mediaSectionValue()));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.PengramGroupExtra)));
        items.add(sectionRow(BTN_SECTION_FREEDOM, IconBackgroundColors.CYAN, R.drawable.settings_features,
                getString(R.string.PengramSectionFreedom), bypassStateName()));
        items.add(sectionRow(BTN_SECTION_GENERAL, IconBackgroundColors.GRAY, R.drawable.msg_settings,
                getString(R.string.PengramSectionGeneral), null));
        items.add(sectionRow(BTN_SECTION_ABOUT, IconBackgroundColors.BLUE_LIGHT, R.drawable.msg_info,
                getString(R.string.PengramAbout), org.telegram.messenger.PengramVersion.shortLine()));
        items.add(UItem.asShadow(getString(R.string.PengramSectionsInfo)));

    }




















    // ------------------------------------------------- резервная копия настроек



















    // ------------------------------------------------- быстрый переход по ID / @имени





    /** Кастомизация — как выглядят сообщения */






    private interface AccountScopeCallback {
        void onAccountSelected(int account);
    }






    private android.view.View accountScopeRow(android.content.Context context, Integer account,
                                              String title, String subtitle, boolean allAccounts,
                                              boolean selected, Runnable onClick) {
        final android.widget.LinearLayout row = new android.widget.LinearLayout(context);
        row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), 0, dp(12), 0);
        row.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, dp(64)));
        row.setBackground(Theme.getSelectorDrawable(false));

        if (allAccounts) {
            final android.widget.FrameLayout iconBox = new android.widget.FrameLayout(context);
            final android.graphics.drawable.GradientDrawable circle = new android.graphics.drawable.GradientDrawable();
            circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            circle.setColor(Theme.getColor(Theme.key_featuredStickers_addButton));
            iconBox.setBackground(circle);
            iconBox.setLayoutParams(new android.widget.LinearLayout.LayoutParams(dp(40), dp(40)));
            final android.widget.ImageView icon = new android.widget.ImageView(context);
            icon.setImageResource(R.drawable.msg_contacts);
            icon.setColorFilter(0xFFFFFFFF);
            icon.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                    dp(22), dp(22), android.view.Gravity.CENTER));
            iconBox.addView(icon);
            row.addView(iconBox);
        } else {
            final android.widget.ImageView avatar = new android.widget.ImageView(context);
            final AvatarDrawable drawable = new AvatarDrawable();
            drawable.setInfo(account, UserConfig.getInstance(account).getCurrentUser());
            avatar.setImageDrawable(drawable);
            avatar.setLayoutParams(new android.widget.LinearLayout.LayoutParams(dp(40), dp(40)));
            row.addView(avatar);
        }

        final android.widget.LinearLayout texts = new android.widget.LinearLayout(context);
        texts.setOrientation(android.widget.LinearLayout.VERTICAL);
        texts.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        texts.setPadding(dp(12), 0, 0, 0);
        final android.widget.TextView nameView = new android.widget.TextView(context);
        nameView.setText(title);
        nameView.setTextSize(16);
        nameView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        nameView.setSingleLine(true);
        nameView.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(nameView);
        if (!TextUtils.isEmpty(subtitle)) {
            final android.widget.TextView subView = new android.widget.TextView(context);
            subView.setText(subtitle);
            subView.setTextSize(13);
            subView.setTextColor(Theme.getColor(Theme.key_dialogTextGray2));
            subView.setSingleLine(true);
            texts.addView(subView);
        }
        row.addView(texts);

        if (selected) {
            final android.widget.ImageView check = new android.widget.ImageView(context);
            check.setImageResource(R.drawable.account_check);
            check.setColorFilter(Theme.getColor(Theme.key_actionBarDefaultSubmenuItem));
            check.setLayoutParams(new android.widget.LinearLayout.LayoutParams(dp(22), dp(22)));
            row.addView(check);
        }
        row.setOnClickListener(v -> onClick.run());
        return row;
    }










    /** эффекты, которые всегда видны в свёрнутом списке */
    private static boolean isPrimaryVoiceMode(int mode) {
        return mode == PengramVoiceChanger.MODE_OFF
                || mode == PengramVoiceChanger.MODE_ANONYMOUS
                || mode == PengramVoiceChanger.MODE_TROLLING
                || mode == PengramVoiceChanger.MODE_FEMALE
                || mode == PengramVoiceChanger.MODE_MALE
                || mode == PengramVoiceChanger.MODE_CHILD;
    }



    private CharSequence playerSectionValue() {
        return getString(PengramConfig.getPlayerStyleName(PengramConfig.getPlayerStyle()));
    }







    private CharSequence linkAssistantStateValue() {
        return getString(PengramConfig.isLinkAssistantEnabled()
                ? R.string.PengramLinkRowSubOn : R.string.PengramLinkRowSubOff);
    }

























    private CharSequence inputToolsStateValue() {
        if (PengramConfig.isInlineWebSearchEnabled()) {
            return org.telegram.messenger.LocaleController.formatString(R.string.PengramInputToolsSubWebOn, PengramConfig.getInlineWebSearchPrefix());
        }
        if (PengramConfig.isInlineCalcEnabled() || PengramConfig.isInlineCurrencyEnabled()) {
            return getString(R.string.PengramInputToolsSubCalcOn);
        }
        return getString(R.string.PasswordOff);
    }






    private CharSequence quickUrlPreview(String value) {
        if (value == null) return "";
        String text = value.replaceFirst("(?i)^https?://", "");
        if (text.length() <= 26) return text;
        final int slash = text.lastIndexOf('/');
        final String tail = slash >= 0 ? text.substring(slash) : "";
        return text.substring(0, Math.min(18, text.length())) + "…" + tail;
    }











    @Override
    protected int onSectionSwitch(UItem item) {
        boolean updateAll = false;
        switch (item.id) {
            case BTN_SECTION_PROFILE:
                presentFragment(PengramSettingsActivity.fragmentForSection(SECTION_PROFILE));
                return -1;
            case BTN_SECTION_GHOST:
                presentFragment(PengramSettingsActivity.fragmentForSection(SECTION_GHOST));
                return -1;
            case BTN_SECTION_HISTORY:
                presentFragment(PengramSettingsActivity.fragmentForSection(SECTION_HISTORY));
                return -1;
            case BTN_SECTION_APPEARANCE:
                presentFragment(PengramSettingsActivity.fragmentForSection(SECTION_APPEARANCE));
                return -1;
            case BTN_SECTION_CHAT_ACTIONS:
                presentFragment(PengramSettingsActivity.fragmentForSection(SECTION_CHAT_ACTIONS));
                return -1;
            case BTN_SECTION_CHAT_MESSAGES:
                presentFragment(PengramSettingsActivity.fragmentForSection(SECTION_CHAT_MESSAGES));
                return -1;
            case BTN_SECTION_QUOTES:
                presentFragment(PengramSettingsActivity.fragmentForSection(SECTION_QUOTES));
                return -1;
            case BTN_SECTION_LINK_ASSISTANT:
                presentFragment(PengramSettingsActivity.fragmentForSection(SECTION_LINK_ASSISTANT));
                return -1;
            case BTN_SECTION_INPUT_TOOLS:
                presentFragment(PengramSettingsActivity.fragmentForSection(SECTION_INPUT_TOOLS));
                return -1;
            case BTN_LINK_PLATFORMS:
                presentFragment(PengramSettingsActivity.fragmentForSection(SECTION_LINK_PLATFORMS));
                return -1;
            case BTN_SECTION_TYPING:
                presentFragment(PengramSettingsActivity.fragmentForSection(SECTION_TYPING));
                return -1;
            case BTN_SECTION_CHAT_INTERFACE:
                presentFragment(PengramSettingsActivity.fragmentForSection(SECTION_CHAT_INTERFACE));
                return -1;
            case BTN_SECTION_CHAT_MENUS:
                presentFragment(PengramSettingsActivity.fragmentForSection(SECTION_CHAT_MENUS));
                return -1;
            case BTN_SECTION_FREEDOM:
                presentFragment(PengramSettingsActivity.fragmentForSection(SECTION_FREEDOM));
                return -1;
            case BTN_SECTION_MEDIA:
                presentFragment(PengramSettingsActivity.fragmentForSection(SECTION_MEDIA));
                return -1;
            case BTN_SECTION_GENERAL:
                presentFragment(PengramSettingsActivity.fragmentForSection(SECTION_GENERAL));
                return -1;
            case BTN_SECTION_ABOUT:
                presentFragment(PengramSettingsActivity.fragmentForSection(SECTION_ABOUT));
                return -1;
            case BTN_SECTION_PLAYER:
        }
        return updateAll ? 1 : 0;
    }











    // ------------------------------------------------------------ AI-сервисы

    /** что показать в строке раздела на главном экране: активный сервис или «не настроено» */
    private CharSequence aiSectionValue() {
        final org.telegram.messenger.PengramAI.Service service = org.telegram.messenger.PengramAI.active();
        if (service == null) return getString(R.string.PengramAIEmptyValue);
        final int count = org.telegram.messenger.PengramAIAutoReply.rules(currentAccount).size();
        return count == 0 ? service.title : service.title + " · " + count + " " + getString(R.string.PengramAIAutoChatsShort);
    }


















    /** Шапка настроек: живой 3D-пингвин, название и короткое описание */
    private class PengramHeaderView extends LinearLayout {

        /**
         * Базовый размер пингвина при ползунке 100%. 132–160dp терялись
         * на больших экранах, 224dp читался как слишком огромный. 180dp —
         * средний вариант: тело занимает ~87 % кадра (см. CAM_FILL), то
         * есть ~157dp по высоте — персонаж узнаваем и не занимает
         * половину карточки.
         */
        /** база превью пингвина: было 180dp — крупно и шумно; 150dp остаётся
         *  заметным, но не забивает шапку. Слайдер 70..120 % идёт от этой базы. */
        private static final int BASE_SIZE_DP = 150;
        /** сбалансированный размер пингвина в корне «Настройки -> Pengram» (LayoutHelper принимает dp, не px) */
        private static final int COMPACT_SIZE_DP = 116;

        private PengramPenguinView penguinView;
        private android.widget.ImageView fallbackLogo;
        private TextView bubble;
        /** какой скин реально надет сейчас — чтобы не переодевать пингвина каждую секунду */
        private int appliedSkin = -1;
        /** контейнер пингвина: размер меняется ползунком без пересоздания вьюхи */
        private android.widget.FrameLayout penguinContainer;
        private int phraseIndex;
        private long lastPhraseTime;
        private final Runnable stateTicker = new Runnable() {
            @Override
            public void run() {
                syncWithApp();
                AndroidUtilities.runOnUIThread(this, 1500);
            }
        };

        /** компактная шапка корня: пингвин слева, тексты справа */
        private final boolean compact;

        public PengramHeaderView(Context context) {
            this(context, false);
        }

        public PengramHeaderView(Context context, boolean compact) {
            super(context);
            this.compact = compact;
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER_HORIZONTAL);
            if (compact) {
                setPadding(dp(14), dp(12), dp(14), dp(12));
                buildCompact(context);
            } else {
                setPadding(dp(16), dp(10), dp(16), dp(18));
                buildFull(context);
            }
        }

        /**
         * Строка списка отдаёт полностью кастомной вьюхе WRAP_CONTENT, поэтому
         * шапка ужималась по содержимому и прилипала к левому краю: и пингвин,
         * и «канал» с «создателем» уезжали влево. Берём всю ширину строки —
         * тогда Center_HORIZONTAL действительно центрирует по экрану.
         */
        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int width = MeasureSpec.getSize(widthMeasureSpec);
            if (width > 0) {
                widthMeasureSpec = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY);
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }

        /**
         * Центрирование контейнера пингвина гарантируем в раскладке, а не
         * надеемся на гравитацию: в зависимости от пути измерения строки
         * (FULLY_CUSTOM-обёртка, префетч RecyclerView, планшетная панель)
         * ширина шапки не всегда совпадает с шириной экрана на первом
         * проходе — и пингвин уезжал от центра. Здесь центр считается от
         * фактической ширины шапки при каждой раскладке.
         */
        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            if (penguinContainer != null && penguinContainer.getWidth() > 0) {
                final int targetLeft = (getWidth() - penguinContainer.getWidth()) / 2;
                if (penguinContainer.getLeft() != targetLeft) {
                    final int top = penguinContainer.getTop();
                    penguinContainer.layout(targetLeft, top,
                            targetLeft + penguinContainer.getWidth(), penguinContainer.getBottom());
                }
            }
        }

        /** 3D-пингвин с запасным логотипом; размер кадра задаётся один раз */
        private void createPenguin(Context context, int penguinSize) {
            penguinContainer = new FrameLayout(context);

            fallbackLogo = new android.widget.ImageView(context);
            fallbackLogo.setImageResource(R.drawable.pengram_logo);
            fallbackLogo.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            // запасной логотип (если GL недоступен) — половина от размера пингвина
            penguinContainer.addView(fallbackLogo, LayoutHelper.createFrame(
                    Math.round(penguinSize * 0.55f), Math.round(penguinSize * 0.55f), Gravity.CENTER));

            try {
                penguinView = new PengramPenguinView(context);
                penguinView.setSkin(PengramConfig.getPenguinSkin());
                penguinView.setOnTapListener(() -> {
                    nextPhrase(true);
                    try {
                        if (PengramConfig.isVibrationEnabled()) {
                            penguinView.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP,
                                    android.view.HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                        }
                    } catch (Exception ignore) {}
                });
                penguinView.setOnSecretListener(() -> {
                    // 10 быстрых тапов — все настройки пингвина
                    try {
                        if (section != SECTION_PENGUIN) {
                            presentFragment(PengramSettingsActivity.fragmentForSection(SECTION_PENGUIN));
                        }
                    } catch (Throwable ignore) {}
                });
                penguinView.whenReady(() -> {
                    if (fallbackLogo != null) {
                        fallbackLogo.animate().alpha(0f).setDuration(180).start();
                    }
                });
                // кадр камеры считается по содержимому, поэтому шапка влезает
                // при любом размере — просто масштабируем саму вьюху
                penguinContainer.addView(penguinView, LayoutHelper.createFrame(penguinSize, penguinSize, Gravity.CENTER));
            } catch (Throwable e) {
                org.telegram.messenger.FileLog.e(e);
                penguinView = null;
            }
        }

        /** большое превью: раздел «Пингвин», где его крутят и переодевают */
        private void buildFull(Context context) {
            final int sizePx = clampPenguinSize(dp(
                    Math.round(BASE_SIZE_DP * PengramConfig.getPenguinSize() / 100f)));
            final int penguinSize = Math.max(96, Math.round(sizePx / Math.max(1f, AndroidUtilities.density)));
            createPenguin(context, penguinSize);
            addView(penguinContainer, LayoutHelper.createLinear(penguinSize, penguinSize, Gravity.CENTER_HORIZONTAL));
            applySize();

            // Пузырь с репликой: пингвин рассказывает, что происходит, и подсказывает жесты.
            bubble = createBubble(context, Gravity.CENTER);
            addView(bubble, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 24, 2, 24, 0));

            addView(createTitle(context, Gravity.CENTER_HORIZONTAL),
                    LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));
            addView(createSubtitle(context, Gravity.CENTER_HORIZONTAL),
                    LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 24, 4, 24, 0));

            // Канал и автор — сразу под шапкой, а не в конце списка.
            addView(createLinks(context, 32), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT,
                    LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 16, 10, 16, 0));
        }

        /**
         * Компактная шапка корня: пингвин слева, заголовок, версия и реплика
         * справа. Та же вертикальная шапка, что в разделе «Пингвин», на входе
         * в настройки занимала пол-экрана — здесь она ужата до карточки.
         */
        private void buildCompact(Context context) {
            // Компактная шапка повторяет большую по композиции, только ниже:
            // пингвин, заголовок, версия, реплика и ссылки идут по центру.
            // Важно: LayoutHelper.createLinear / createFrame принимают dp, а не px
            // (раньше туда уходил dp(72), умножался на density повторно и раздувал шапку).
            final int size = COMPACT_SIZE_DP;
            createPenguin(context, size);
            addView(penguinContainer, LayoutHelper.createLinear(size, size, Gravity.CENTER_HORIZONTAL));

            addView(createTitle(context, Gravity.CENTER),
                    LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT,
                            Gravity.CENTER_HORIZONTAL, 0, 8, 0, 0));
            addView(createSubtitle(context, Gravity.CENTER),
                    LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT,
                            Gravity.CENTER_HORIZONTAL, 0, 2, 0, 0));

            bubble = createBubble(context, Gravity.CENTER);
            addView(bubble, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT,
                    Gravity.CENTER_HORIZONTAL, 24, 6, 24, 0));

            addView(createLinks(context, 28), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT,
                    LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 8, 0, 0));
        }

        private TextView createTitle(Context context, int gravity) {
            final TextView title = new TextView(context);
            title.setText("Pengram");
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, compact ? 18 : 20);
            title.setTypeface(AndroidUtilities.bold());
            title.setSingleLine(true);
            title.setGravity(gravity);
            title.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, getResourceProvider()));
            return title;
        }

        private TextView createSubtitle(Context context, int gravity) {
            final String versionText = getAppVersion();
            final TextView subtitle = new TextView(context);
            subtitle.setText(versionText);
            subtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, compact ? 13 : 14);
            subtitle.setGravity(gravity);
            subtitle.setSingleLine(true);
            subtitle.setEllipsize(TextUtils.TruncateAt.END);
            subtitle.setLineSpacing(dp(2), 1f);
            subtitle.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, getResourceProvider()));
            subtitle.setPadding(dp(compact ? 0 : 10), dp(4), dp(compact ? 0 : 10), dp(4));
            subtitle.setBackground(Theme.createRadSelectorDrawable(
                    Theme.getColor(Theme.key_listSelector, getResourceProvider()), 8, 8));
            subtitle.setOnClickListener(v -> {
                AndroidUtilities.addToClipboard(versionText);
                BulletinFactory.of(PengramSettingsActivity.this).createCopyBulletin(getString(R.string.TextCopied)).show();
            });
            return subtitle;
        }

        private TextView createBubble(Context context, int gravity) {
            final TextView view = new TextView(context);
            view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            view.setGravity(gravity);
            view.setMaxLines(2);
            view.setEllipsize(TextUtils.TruncateAt.END);
            view.setPadding(dp(12), dp(6), dp(12), dp(7));
            view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, getResourceProvider()));
            view.setBackground(Theme.createRoundRectDrawable(dp(12),
                    Theme.getColor(Theme.key_windowBackgroundGray, getResourceProvider())));
            view.setOnClickListener(v -> nextPhrase(true));
            return view;
        }

        /** маленькие «таблетки» со ссылками на канал и автора */
        private LinearLayout createLinks(Context context, int chipHeight) {
            final LinearLayout links = new LinearLayout(context);
            links.setOrientation(HORIZONTAL);
            links.setGravity(Gravity.CENTER_HORIZONTAL);
            links.addView(linkChip(context, R.drawable.msg_channel, getString(R.string.PengramLinkChannel),
                    () -> openLink(LINK_CHANNEL)), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, chipHeight, 0, 0, 4, 0));
            links.addView(linkChip(context, R.drawable.msg_openprofile, getString(R.string.PengramLinkAuthor),
                    () -> openLink(LINK_AUTHOR)), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, chipHeight, 4, 0, 0, 0));
            return links;
        }

        /**
         * Даже на 150 % пингвин не должен вылезать за экран: на узких
         * устройствах 336dp могли упереться в края и обрезать шляпу.
         */
        private int clampPenguinSize(int size) {
            final int width = AndroidUtilities.displaySize.x;
            final int height = AndroidUtilities.displaySize.y;
            // по ширине — поля 48dp, по высоте — место под пузырь, версию и ссылки;
            // иначе в горизонтальной ориентации шапка выше экрана и список её обрежет
            final int maxWidth = width > 0 ? width - dp(48) : size;
            final int maxHeight = height > 0 ? height - dp(240) : size;
            final int max = Math.max(dp(96), Math.min(maxWidth, maxHeight));
            return Math.max(dp(96), Math.min(size, max));
        }

        /** маленькая «таблетка» со значком и подписью */
        private View linkChip(Context context, int icon, CharSequence text, Runnable onClick) {
            final LinearLayout chip = new LinearLayout(context);
            chip.setOrientation(HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setPadding(dp(11), 0, dp(13), 0);
            chip.setBackground(Theme.createRoundRectDrawable(dp(16),
                    Theme.getColor(Theme.key_windowBackgroundGray, getResourceProvider())));

            final android.widget.ImageView iconView = new android.widget.ImageView(context);
            iconView.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
            iconView.setImageResource(icon);
            iconView.setColorFilter(new android.graphics.PorterDuffColorFilter(
                    Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, getResourceProvider()),
                    android.graphics.PorterDuff.Mode.SRC_IN));
            chip.addView(iconView, LayoutHelper.createLinear(17, 17, Gravity.CENTER_VERTICAL, 0, 0, 6, 0));

            final TextView label = new TextView(context);
            label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            label.setTypeface(AndroidUtilities.bold());
            label.setSingleLine(true);
            label.setText(text);
            label.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, getResourceProvider()));
            chip.addView(label, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));

            chip.setOnClickListener(v -> {
                AndroidUtilities.vibrateCursor(v);
                onClick.run();
            });
            return chip;
        }

        public void setPaused(boolean paused) {
            if (penguinView != null) {
                penguinView.setPaused(paused);
            }
            if (paused) {
                AndroidUtilities.cancelRunOnUIThread(stateTicker);
            } else if (isAttachedToWindow()) {
                AndroidUtilities.cancelRunOnUIThread(stateTicker);
                AndroidUtilities.runOnUIThread(stateTicker, 300);
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            syncWithApp();
            nextPhrase(false);
            AndroidUtilities.cancelRunOnUIThread(stateTicker);
            AndroidUtilities.runOnUIThread(stateTicker, 1500);
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            AndroidUtilities.cancelRunOnUIThread(stateTicker);
        }

        /** выполнить трюк по кнопке из настроек */
        public void doAction(int id) {
            if (penguinView == null) {
                return;
            }
            penguinView.setSleeping(false);
            if (id == BTN_PENGUIN_FLIP) {
                penguinView.doFlip();
            } else if (id == BTN_PENGUIN_DANCE) {
                penguinView.doDance();
                penguinView.doWave();
            } else {
                penguinView.resetRotation();
            }
        }

        /** переодеть пингвина после выбора скина */
        public void applySkin() {
            appliedSkin = -1;
            syncWithApp();
        }

        /**
         * Ползунок «размер пингвина» меняет шапку сразу: пересоздавать
         * GL-вьюху на каждое движение пальцем нельзя — это мигание и утечка
         * текстур. Масштабируем контейнер и сам кадр, камера подстроится сама.
         */
        public void applySize() {
            if (compact) {
                // ползунок размера относится к большому превью в разделе «Пингвин»
                return;
            }
            final int size = clampPenguinSize(dp(
                    Math.round(BASE_SIZE_DP * PengramConfig.getPenguinSize() / 100f)));
            final int logoSize = Math.round(size * 0.55f);
            if (fallbackLogo != null) {
                final android.view.ViewGroup.LayoutParams logoLp = fallbackLogo.getLayoutParams();
                if (logoLp != null && (logoLp.width != logoSize || logoLp.height != logoSize)) {
                    logoLp.width = logoSize;
                    logoLp.height = logoSize;
                    fallbackLogo.setLayoutParams(logoLp);
                }
            }
            if (penguinView != null) {
                final android.view.ViewGroup.LayoutParams lp = penguinView.getLayoutParams();
                if (lp != null && (lp.width != size || lp.height != size)) {
                    lp.width = size;
                    lp.height = size;
                    penguinView.setLayoutParams(lp);
                }
            }
            final android.view.ViewGroup.LayoutParams containerLp = penguinContainer.getLayoutParams();
            if (containerLp != null && (containerLp.width != size || containerLp.height != size)) {
                containerLp.width = size;
                containerLp.height = size;
                penguinContainer.setLayoutParams(containerLp);
                requestLayout();
            }
        }

        /** играет ли сейчас музыка (именно играет, а не стоит на паузе) */
        private MessageObject playingMusic() {
            try {
                final MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
                if (playing != null && playing.isMusic() && !MediaController.getInstance().isMessagePaused()) {
                    return playing;
                }
            } catch (Throwable ignore) {
            }
            return null;
        }

        /**
         * Пингвин живёт вместе с приложением: спит в режиме призрака, танцует под музыку
         * и переодевается по ситуации. Состояние проверяется раз в полторы секунды —
         * это дешевле и надёжнее, чем подписки на десяток уведомлений.
         */
        private void syncWithApp() {
            if (penguinView == null) {
                return;
            }
            final MessageObject music = playingMusic();
            final boolean sleep = PengramConfig.isPenguinSleepGhost() && PengramConfig.ghostMode && music == null;
            penguinView.setSleeping(sleep);
            penguinView.setDanceLoop(!sleep && music != null && PengramConfig.isPenguinDanceMusic());

            int skin = PengramConfig.getPenguinSkin();
            if (PengramConfig.isPenguinAutoSkin()) {
                if (music != null) {
                    skin = PengramConfig.SKIN_HEADPHONES;
                } else if (java.util.Calendar.getInstance().get(java.util.Calendar.MONTH) == java.util.Calendar.DECEMBER
                        && skin == PengramConfig.SKIN_NONE) {
                    skin = PengramConfig.SKIN_SANTA;
                }
            }
            if (skin != appliedSkin) {
                appliedSkin = skin;
                penguinView.setSkin(skin);
            }

            if (bubble != null) {
                final int visibility = PengramConfig.isPenguinTips() ? VISIBLE : GONE;
                if (bubble.getVisibility() != visibility) {
                    bubble.setVisibility(visibility);
                }
                if (visibility == VISIBLE && System.currentTimeMillis() - lastPhraseTime > 6500) {
                    nextPhrase(false);
                }
            }
        }

        /** следующая реплика; forced — пользователь сам ткнул в пингвина */
        private void nextPhrase(boolean forced) {
            if (bubble == null || !PengramConfig.isPenguinTips()) {
                return;
            }
            final ArrayList<CharSequence> phrases = new ArrayList<>();
            if (penguinView != null && penguinView.isSleeping()) {
                phrases.add(getString(R.string.PengramPenguinSleeping));
            } else {
                final MessageObject music = playingMusic();
                if (music != null) {
                    phrases.add(LocaleController.formatString(R.string.PengramPenguinNowPlaying, music.getMusicTitle()));
                }
                phrases.add(getString(R.string.PengramPenguinHi));
                phrases.add(getString(PengramConfig.ghostMode ? R.string.PengramPenguinGhostOn : R.string.PengramPenguinGhostOff));
                final int lyrics = org.telegram.messenger.PengramLyrics.savedCount();
                if (lyrics > 0) {
                    phrases.add(LocaleController.formatString(R.string.PengramPenguinLyricsSaved, lyrics));
                }
                phrases.add(getString(R.string.PengramPenguinTipSwipe));
                phrases.add(getString(R.string.PengramPenguinTipFlip));
                phrases.add(getString(R.string.PengramPenguinTipHold));
            }
            if (phrases.isEmpty()) {
                return;
            }
            phraseIndex = (phraseIndex + 1) % phrases.size();
            lastPhraseTime = System.currentTimeMillis();
            final CharSequence text = phrases.get(phraseIndex);
            if (text.equals(bubble.getText())) {
                return;
            }
            bubble.setText(text);
            if (forced) {
                bubble.setAlpha(0.4f);
            }
            bubble.animate().cancel();
            bubble.setAlpha(0.35f);
            bubble.animate().alpha(1f).setDuration(180).start();
        }
    }



    /**
     * Живое превью: так карточка профиля будет выглядеть с текущими настройками.
     */
    /** «Островок» с живой волной: наглядно показывает выбранный эффект голоса */
    private class VoicePreviewView extends View {

        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint subtitlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final float[] seeds = new float[48];

        private String title = "";
        private String subtitle = "";
        private float pitch = 1f;
        private long startTime = android.os.SystemClock.elapsedRealtime();
        /** градиент карточки пересобирается только при смене размера или цвета */
        private LinearGradient cardShader;
        private int shaderWidth;
        private int shaderHeight;
        private int shaderAccent;

        public VoicePreviewView(Context context) {
            super(context);
            titlePaint.setTextSize(dp(17));
            titlePaint.setTypeface(AndroidUtilities.bold());
            subtitlePaint.setTextSize(dp(13));
            final java.util.Random random = new java.util.Random(42);
            for (int i = 0; i < seeds.length; ++i) {
                seeds[i] = 0.25f + random.nextFloat() * 0.75f;
            }
        }

        public void update() {
            final int mode = PengramConfig.getVoiceChangerMode();
            title = PengramVoiceChanger.getModeName(mode);
            pitch = PengramVoiceChanger.getPitchFactor();
            if (mode == PengramVoiceChanger.MODE_OFF) {
                subtitle = getString(R.string.PengramVoicePreviewOff);
            } else if (mode == PengramVoiceChanger.MODE_ASSISTANT) {
                subtitle = getString(R.string.PengramVoiceAssistantPreview);
            } else if (mode == PengramVoiceChanger.MODE_ARMOR) {
                subtitle = getString(R.string.PengramVoiceArmorPreview);
            } else if (mode == PengramVoiceChanger.MODE_TROLLING) {
                subtitle = getString(R.string.PengramVoiceTrollingPreview);
            } else if (mode == PengramVoiceChanger.MODE_BARRIER) {
                subtitle = getString(R.string.PengramVoiceBarrierPreview);
            } else if (mode == PengramVoiceChanger.MODE_CUSTOM) {
                subtitle = getString(R.string.PengramVoiceStudioPreview);
            } else {
                final int semitones = Math.round((float) (12.0 * Math.log(pitch) / Math.log(2.0)));
                subtitle = LocaleController.formatString(R.string.PengramVoicePreviewOn,
                        (semitones > 0 ? "+" : "") + semitones);
            }
            startTime = android.os.SystemClock.elapsedRealtime();
            cardShader = null;
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(132), MeasureSpec.EXACTLY));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final int width = getWidth();
            final int height = getHeight();
            if (width <= 0) {
                return;
            }
            final boolean enabled = PengramConfig.getVoiceChangerMode() != PengramVoiceChanger.MODE_OFF;
            final int accent = Theme.getColor(enabled ? Theme.key_switch2TrackChecked : Theme.key_windowBackgroundWhiteGrayText, getResourceProvider());

            rect.set(dp(14), dp(10), width - dp(14), height - dp(10));
            if (cardShader == null || shaderWidth != width || shaderHeight != height || shaderAccent != accent) {
                cardShader = new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                        new int[]{
                                Theme.blendOver(Theme.getColor(Theme.key_windowBackgroundWhite, getResourceProvider()), Theme.multAlpha(accent, 0.14f)),
                                Theme.blendOver(Theme.getColor(Theme.key_windowBackgroundWhite, getResourceProvider()), Theme.multAlpha(accent, 0.04f))
                        }, null, Shader.TileMode.CLAMP);
                shaderWidth = width;
                shaderHeight = height;
                shaderAccent = accent;
                cardPaint.setShader(cardShader);
            }
            canvas.drawRoundRect(rect, dp(16), dp(16), cardPaint);

            titlePaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, getResourceProvider()));
            subtitlePaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, getResourceProvider()));
            canvas.drawText(title, rect.left + dp(16), rect.top + dp(26), titlePaint);
            canvas.drawText(subtitle, rect.left + dp(16), rect.top + dp(46), subtitlePaint);

            // волна: чем выше питч — тем чаще и «звонче» столбики
            final float time = (android.os.SystemClock.elapsedRealtime() - startTime) / 1000f;
            final float left = rect.left + dp(16);
            final float right = rect.right - dp(16);
            final float centerY = rect.bottom - dp(30);
            final float barWidth = dp(3);
            final float gap = dp(3);
            final int count = (int) ((right - left) / (barWidth + gap));
            barPaint.setColor(accent);
            for (int i = 0; i < count; ++i) {
                final float seed = seeds[i % seeds.length];
                final double wave = Math.sin(i * 0.45f * pitch + time * 3.2f * pitch);
                float amplitude = (float) (0.35f + 0.65f * Math.abs(wave)) * seed;
                if (!enabled) {
                    amplitude *= 0.5f;
                }
                final float h = dp(6) + amplitude * dp(26);
                final float x = left + i * (barWidth + gap);
                rect.set(x, centerY - h / 2f, x + barWidth, centerY + h / 2f);
                barPaint.setAlpha((int) (255 * (enabled ? 0.9f : 0.45f)));
                canvas.drawRoundRect(rect, barWidth / 2f, barWidth / 2f, barPaint);
            }
            // крутим волну только когда эффект включён и экран виден —
            // иначе вьюшка жгла бы батарею вхолостую
            if (enabled && isAttachedToWindow() && getVisibility() == VISIBLE) {
                postInvalidateOnAnimation();
            }
        }
    }

    private class ProfilePreviewView extends LinearLayout {

        private final BackupImageView avatarImage;
        private final AvatarDrawable avatarDrawable = new AvatarDrawable();
        private final TextView nameText;
        private final TextView statusText;
        private final TextDetailCell usernameCell;
        private final TextDetailCell idCell;
        private final TextDetailCell regCell;

        public ProfilePreviewView(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setBackground(Theme.createRoundRectDrawable(dp(20),
                    Theme.getColor(Theme.key_windowBackgroundWhite, getResourceProvider())));
            setPadding(dp(12), dp(5), dp(12), dp(7));

            FrameLayout header = new FrameLayout(context);
            avatarImage = new BackupImageView(context);
            avatarImage.setRoundRadius(dp(32));
            header.addView(avatarImage, LayoutHelper.createFrame(64, 64, Gravity.LEFT | Gravity.TOP, 20, 14, 0, 0));

            nameText = new TextView(context);
            nameText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
            nameText.setTypeface(AndroidUtilities.bold());
            nameText.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, getResourceProvider()));
            nameText.setSingleLine(true);
            header.addView(nameText, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 98, 26, 20, 0));

            statusText = new TextView(context);
            statusText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            statusText.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, getResourceProvider()));
            statusText.setSingleLine(true);
            header.addView(statusText, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 98, 50, 20, 0));

            addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 92));

            usernameCell = new TextDetailCell(context, getResourceProvider(), false, true);
            addView(usernameCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            idCell = new TextDetailCell(context, getResourceProvider(), false, true);
            addView(idCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            regCell = new TextDetailCell(context, getResourceProvider(), false, true);
            addView(regCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        /** превью — картинка, а не кнопка: нажатия не ловим, чтобы ничего не подсвечивалось */
        @Override
        public boolean onInterceptTouchEvent(android.view.MotionEvent ev) {
            return true;
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent event) {
            return false;
        }

        public void update() {
            final TLRPC.User user = UserConfig.getInstance(currentAccount).getCurrentUser();
            final long id = user != null ? user.id : 1234567890L;
            String username = user != null ? UserObject.getPublicUsername(user) : null;
            if (username == null) {
                username = "username";
            }
            int dcId = user != null && user.photo != null ? user.photo.dc_id : 2;
            if (dcId <= 0) {
                dcId = 2;
            }

            if (user != null) {
                avatarDrawable.setInfo(currentAccount, user);
                avatarImage.setForUserOrChat(user, avatarDrawable);
                nameText.setText(UserObject.getUserName(user));
            } else {
                nameText.setText("Pengram");
            }

            final long estimate = org.telegram.messenger.PengramRegDate.estimate(id);
            final CharSequence regText = regSampleText(estimate);
            final boolean regVisible = PengramConfig.isRegDateVisible() && !TextUtils.isEmpty(regText);

            CharSequence status = getString(R.string.Online);
            if (regVisible && PengramConfig.isRegDateInSubtitle()) {
                status = status + " \u2022 " + regText;
            }
            statusText.setText(status);

            final int format = PengramConfig.getIdFormat();
            final int style = format == PengramConfig.ID_FORMAT_HIDE ? PengramConfig.ID_STYLE_OFF : PengramConfig.getIdStyle();
            final String formatted = PengramConfig.formatId(id, false, false);

            CharSequence usernameValue = getString(R.string.Username);
            if (style == PengramConfig.ID_STYLE_INLINE) {
                usernameValue = usernameValue + " \u2022 ID: " + formatted;
            }
            final boolean idRowVisible = style == PengramConfig.ID_STYLE_ROW || style == PengramConfig.ID_STYLE_ROW_DC;
            final boolean regRowVisible = regVisible && PengramConfig.getRegDatePlace() != PengramConfig.REG_PLACE_SUBTITLE
                    && (PengramConfig.getRegDatePlace() != PengramConfig.REG_PLACE_ICON || !idRowVisible);
            usernameCell.setTextAndValue("@" + username, usernameValue, idRowVisible || regRowVisible);

            if (idRowVisible) {
                idCell.setVisibility(VISIBLE);
                idCell.setTextAndValue(formatted, style == PengramConfig.ID_STYLE_ROW_DC ? ("ID \u2022 DC" + dcId) : "ID", regRowVisible);
                idCell.setContentDescriptionValueFirst(true);
                if (!regRowVisible && PengramConfig.isRegDateIconVisible() && PengramConfig.getRegDateIconRes() != 0) {
                    idCell.setImage(tintedRegIcon(), getString(R.string.PengramRegDate));
                } else {
                    idCell.setImage(null);
                }
            } else {
                idCell.setVisibility(GONE);
            }

            if (regRowVisible) {
                regCell.setVisibility(VISIBLE);
                regCell.setTextAndValue(regText, getString(R.string.PengramRegDate), false);
                regCell.setContentDescriptionValueFirst(true);
                if (PengramConfig.getRegDateIconRes() != 0) {
                    regCell.setImage(tintedRegIcon(), getString(R.string.PengramRegDate));
                } else {
                    regCell.setImage(null);
                }
            } else {
                regCell.setVisibility(GONE);
            }
        }

        /** значок даты регистрации, перекрашенный под тему (иначе чёрный пингвин тонет в тёмной) */
        private android.graphics.drawable.Drawable tintedRegIcon() {
            final int res = PengramConfig.getRegDateIconRes();
            if (res == 0 || getContext() == null) {
                return null;
            }
            final android.graphics.drawable.Drawable drawable = androidx.core.content.ContextCompat.getDrawable(getContext(), res);
            if (drawable != null) {
                drawable.mutate().setColorFilter(new android.graphics.PorterDuffColorFilter(
                        Theme.getColor(Theme.key_switch2TrackChecked, getResourceProvider()), android.graphics.PorterDuff.Mode.SRC_IN));
            }
            return drawable;
        }

        /** текст даты регистрации в выбранном формате — тот же, что и в профиле */
        private CharSequence regSampleText(long estimate) {
            if (estimate <= 0) {
                return "";
            }
            final int style = PengramConfig.getRegDateStyle();
            final String age = org.telegram.messenger.PengramRegDate.formatAge(estimate);
            if (style == PengramConfig.REG_STYLE_AGE) {
                return age == null ? "" : age;
            }
            String date = style == PengramConfig.REG_STYLE_EXACT
                    ? org.telegram.messenger.PengramRegDate.formatDate(estimate)
                    : org.telegram.messenger.PengramRegDate.formatMonthYear(estimate);
            if (date == null) {
                return "";
            }
            String text = "\u2248 " + date;
            if ((style == PengramConfig.REG_STYLE_DATE_AGE || style == PengramConfig.REG_STYLE_EXACT) && age != null) {
                text = text + " \u2022 " + age;
            }
            return text;
        }
    }
}
