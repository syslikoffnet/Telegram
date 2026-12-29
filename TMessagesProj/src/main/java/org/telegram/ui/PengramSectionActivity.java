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
 * Общая механика экранов настроек Pengram: поисковый UI, шаблон fillItems
 * и кликов, хелперы строк. Конкретный раздел реализует только fillSection
 * и свои кейсы кликов в onSectionSwitch; общие диапазоны id (поиск,
 * generic-строки, сворачивание групп) обрабатывает база.
 */
public abstract class PengramSectionActivity extends UniversalFragment {

    protected static final int BTN_GHOST = 100;
    protected static final int BTN_GHOST_ACCOUNT = 1801;
    protected static final int BTN_GHOST_PROFILE = 1802;
    protected static final int BTN_GHOST_AUTO_OFFLINE = 1803;
    protected static final int BTN_GHOST_VOICE_READ = 1804;
    protected static final int BTN_GHOST_REACTIONS = 1805;
    protected static final int BTN_GHOST_READ_ON_REPLY = 1806;
    protected static final int BTN_GHOST_STORIES_WARN = 1807;
    protected static final int BTN_GHOST_SEND_DELAY = 1808;
    protected static final int BTN_SPY_ACCOUNT = 1809;
    protected static final int BTN_HIDE_ONLINE = 101;
    protected static final int BTN_DONT_READ = 102;
    protected static final int BTN_DONT_TYPE = 103;
    protected static final int BTN_DONT_STORY = 104;
    protected static final int BTN_ID_COPY = 210;
    protected static final int BTN_ID_FORMAT_PICK = 211;
    protected static final int BTN_ID_PLACEMENT_PICK = 212;
    protected static final int BTN_REG_OFF = 300;
    protected static final int BTN_REG_DATE = 301;
    protected static final int BTN_REG_DATE_AGE = 302;
    protected static final int BTN_HIST_DELETED = 400;
    protected static final int BTN_HIST_EDITED = 401;
    protected static final int BTN_HIST_MESSAGES = 409;
    protected static final int BTN_HIST_EDITED_MEDIA = 408;
    protected static final int BTN_HIST_OUTGOING = 402;
    protected static final int BTN_HIST_PROFILE = 403;
    protected static final int BTN_HIST_OPEN = 404;
    protected static final int BTN_HIST_CLEAR = 405;
    protected static final int BTN_PROFILE_HISTORY = 406;
    protected static final int BTN_MEDIA_SAVE = 450;
    protected static final int BTN_MEDIA_FOLDER = 451;
    protected static final int BTN_MEDIA_PATTERN = 452;
    protected static final int BTN_SCREENSHOTS = 500;
    protected static final int BTN_NO_SS_NOTIFY = 501;
    protected static final int BTN_FORWARDS = 502;
    protected static final int BTN_KEEP_ONCE = 503;
    protected static final int BTN_ADS = 510;
    protected static final int BTN_LOCAL_PREMIUM = 520;
    protected static final int BTN_FONT_PICK = 530;
    protected static final int BTN_SHARE_PHONE_MODE = 535;
    protected static final int BTN_EMPTY_COVER = 536;
    protected static final int BTN_PLAYER_ACCENT = 537;
    protected static final int BTN_PLAYER_BEAT = 538;
    protected static final int BTN_CHAT_MENU = 540;
    protected static final int BTN_CHAT_MENU_TOP = 541;
    protected static final int BTN_CHAT_MENU_BOTTOM = 542;
    protected static final int BTN_SENDER_AVATAR_POSITION = 547;
    protected static final int BTN_INPUT_ANIMATION = 548;
    protected static final int BTN_INPUT_ANIMATION_SPEED = 549;
    protected static final int BTN_INPUT_ANIMATION_INTENSITY = 550;
    protected static final int BTN_TYPING_DELETE_STYLE = 552;
    protected static final int BTN_TYPING_STATS_CLEAR = 553;
    protected static final int BTN_NOTIFICATION_ICON = 554;
    protected static final int BTN_QUICK_ADD = 543;
    protected static final int BTN_QUICK_ACTION_BASE = 560;
    protected static final int BTN_LINK_CHANNEL = 1500;
    protected static final int BTN_LINK_AUTHOR = 1501;
    protected static final int BTN_SECTION_PROFILE = 1001;
    protected static final int BTN_SECTION_GHOST = 1002;
    protected static final int BTN_SECTION_HISTORY = 1003;
    protected static final int BTN_SECTION_APPEARANCE = 1004;
    protected static final int BTN_SECTION_FREEDOM = 1006;
    protected static final int BTN_SECTION_MEDIA = 1007;
    protected static final int BTN_SECTION_GENERAL = 1008;
    protected static final int BTN_SECTION_PLAYER = 1011;
    protected static final int BTN_SECTION_CHAT_ACTIONS = 1012;
    protected static final int BTN_SECTION_CHAT_MESSAGES = 1013;
    protected static final int BTN_SECTION_CHAT_INTERFACE = 1014;
    protected static final int BTN_SECTION_CHAT_MENUS = 1015;
    protected static final int BTN_SECTION_AI = 1016;
    protected static final int BTN_SECTION_LYRICS = 1017;
    protected static final int BTN_ORIGINAL_NAME = 1710;
    protected static final int BTN_MENU_READ_ALL = 1711;
    protected static final int BTN_MONET_STRENGTH = 1720;
    protected static final int BTN_AI_ADD_SERVICE = 1700;
    protected static final int BTN_AI_ADD_ROLE = 1701;
    protected static final int BTN_AI_STREAM = 1702;
    protected static final int BTN_AI_ONLY_ANSWER = 1703;
    protected static final int BTN_AI_AS_QUOTE = 1704;
    protected static final int BTN_AI_HISTORY = 1705;
    protected static final int BTN_AI_DEPTH = 1706;
    protected static final int BTN_AI_RESET = 1707;
    protected static final int BTN_AI_EDIT_SERVICE = 1708;
    protected static final int BTN_AI_EDIT_ROLE = 1709;
    protected static final int BTN_AI_SERVICES_EXPAND = 1744;
    protected static final int BTN_AI_ROLES_EXPAND = 1745;
    protected static final int BTN_AI_MANUAL_INFO = 1746;
    protected static final int BTN_AI_AUTO_MASTER = 1731;
    protected static final int BTN_AI_AUTO_STYLE = 1732;
    protected static final int BTN_AI_AUTO_ADD = 1733;
    protected static final int BTN_AI_AUTO_QUIET = 1734;
    protected static final int BTN_AI_AUTO_COOLDOWN = 1735;
    protected static final int BTN_AI_AUTO_REFRESH = 1736;
    protected static final int BTN_AI_AUTO_JUMP = 1737;
    protected static final int BTN_AI_AUTO_CONTEXT = 1738;
    protected static final int BTN_AI_AUTO_SPAM_COUNT = 1739;
    protected static final int BTN_AI_AUTO_SPAM_PAUSE = 1740;
    protected static final int BTN_AI_AUTO_CONTEXT_LIMIT = 1741;
    protected static final int BTN_AI_AUTO_ADVANCED = 1742;
    protected static final int BTN_AI_AUTO_INFO = 1743;
    protected static final int BTN_AI_AUTO_RULE_BASE = 9700;
    protected static final int BTN_AI_SERVICE_BASE = 9000;
    protected static final int BTN_AI_ROLE_BASE = 9500;
    protected static final int BTN_BOOST_OFF = 1300;
    protected static final int BTN_BOOST_FAST = 1301;
    protected static final int BTN_BOOST_EXTREME = 1302;
    protected static final int BTN_VOICE_BASE = 1310; // + режим
    protected static final int BTN_VOICE_GAIN_PRESET = 1330;
    protected static final int BTN_VOICE_GAIN_MAXIMUM = 1333;
    protected static final int BTN_VOICE_PROFILE_COPY = 1331;
    protected static final int BTN_VOICE_PROFILE_IMPORT = 1332;
    protected static final int BTN_VOICE_SELF_RECORD = 1334;
    protected static final int BTN_VOICE_SELF_PLAY = 1335;
    protected static final int BTN_HIDE_PHONE = 1100;
    protected static final int BTN_SAVE_IN_BOTS = 1101;
    protected static final int BTN_SAVE_READ_DATE = 1102;
    protected static final int BTN_SAVE_LAST_ONLINE = 1103;
    protected static final int BTN_MEDIA_LIMIT = 1104;
    protected static final int BTN_MEDIA_CLEAR = 1105;
    protected static final int BTN_HIDE_MENU_NEW_GROUP = 1200;
    protected static final int BTN_HIDE_MENU_SAVED = 1201;
    protected static final int BTN_HIDE_MENU_SETTINGS = 1202;
    protected static final int BTN_HIDE_MENU_THEME = 1203;
    protected static final int BTN_HIDE_CHAT_SEARCH = 1210;
    protected static final int BTN_HIDE_CHAT_TRANSLATE = 1211;
    protected static final int BTN_HIDE_CHAT_CLEAR = 1212;
    protected static final int BTN_HIDE_CHAT_WALLPAPER = 1213;
    protected static final int BTN_HIDE_CHAT_SHORTCUT = 1214;
    protected static final int BTN_HIDE_CHAT_REPORT = 1215;
    protected static final int BTN_HIDE_CHAT_CALL = 1216;
    protected static final int BTN_HIDE_CHAT_AUTODELETE = 1217;
    protected static final int BTN_HIDE_CHAT_SHARE_NUMBER = 1218;
    protected static final int BTN_DELETED_MARK = 1400;
    protected static final int BTN_OPEN_DELETED_CHAT = 1401;
    protected static final int BTN_OPEN_EDITED_CHAT = 1402;
    protected static final int BTN_EDITED_MARK = 1403;
    protected static final int BTN_KEEP_DAYS = 1404;
    protected static final int BTN_OPEN_BY_ID = 1405;
    protected static final int BTN_CFG_EXPORT = 1406;
    protected static final int BTN_CFG_IMPORT = 1407;
    protected static final int BTN_CFG_RESET = 1408;
    protected static final int BTN_SEND_STYLE = 1409;
    protected static final int BTN_REG_STYLE_PICK = 1410;
    protected static final int BTN_REG_PLACE = 1411;
    protected static final int BTN_REG_ICON = 1412;
    protected static final int BTN_PARTICLE_MODE = 1460;
    protected static final int BTN_CHAT_ENTER_STYLE = 1468;
    protected static final int BTN_TITLE_MODE = 1413;
    protected static final int BTN_TITLE_CUSTOM = 1414;
    protected static final int BTN_TABBAR_SIZE = 1415;
    protected static final int BTN_MENU_ITEMS = 1416;
    protected static final int BTN_SETTINGS_ITEMS = 1417;
    protected static final int BTN_FONT_SIZE = 1419;
    protected static final int BTN_BUBBLE_RADIUS = 1420;
    protected static final int BTN_SWIPE_ACTION = 1421;
    protected static final int BTN_CHAT_ITEMS = 1418;
    protected static final int BTN_PENGUIN_SKIN = 1422;
    protected static final int BTN_FIND_BY_ID = 1423;
    protected static final int BTN_SELECTION_LIMIT = 1424;
    protected static final int BTN_AVATAR_POS = 1425;
    protected static final int BTN_LYRICS_ANIM = 1426;
    protected static final int BTN_LYRICS_ALIGN = 1427;
    protected static final int BTN_PLAYER_BG = 1428;
    protected static final int BTN_COVER_SHAPE = 1429;
    protected static final int BTN_LYRICS_CLEAR = 1430;
    protected static final int BTN_PLAYER_STYLE = 1431;
    protected static final int BTN_TRACK_FORWARD_MODE = 1446;
    protected static final int BTN_TRACK_CARD_FORMAT = 1447;
    protected static final int BTN_PLAYER_SEEK_STYLE = 1448;
    protected static final int BTN_PLAYER_HEART_SIDE = 1449;
    protected static final int BTN_QUICK_TILES = 1450;
    protected static final int BTN_TABLET_MODE = 1451;
    protected static final int BTN_SPY_PROFILE = 1453;
    protected static final int BTN_GLASS_JUICY_PRESET = 1454;
    protected static final int BTN_CHAT_LOOK = 1432;
    protected static final int BTN_CONSTRUCTOR = 1433;
    protected static final int BTN_HEADER_LYRICS_ANIM = 1434;
    protected static final int BTN_HEADER_ISLAND_STYLE = 1436;
    protected static final int BTN_TRACKLIST_VARIANT_MINI = 1520;
    protected static final int BTN_TRACKLIST_VARIANT_PLAYER = 1521;
    protected static final int BTN_LYRICS_SOURCE = 1435;
    protected static final int BTN_MEDIA_TIME_DEFAULT = 1440;
    protected static final int BTN_MEDIA_TIME_STICKERS = 1441;
    protected static final int BTN_MEDIA_TIME_MEDIA = 1442;
    protected static final int BTN_DELETE_EFFECT = 1490;
    protected static final int BTN_BYPASS = 1491;
    protected static final int BTN_ANTICRASH_STATS = 1492;
    protected static final int BTN_ANTICRASH_LOG = 1493;
    protected static final int BTN_CRASH_REPORTS = 1494;
    protected static final int BTN_CRASH_AUTOCOPY = 1495;
    protected static final int BTN_SECTION_ABOUT = 1496;
    protected static final int BTN_ABOUT_COPY = 1497;
    protected static final int BTN_RESET_SECTION = 1498;
    protected static final int BTN_RESET_ALL = 1499;
    protected static final int BTN_CALL_RECORDING_LIMIT = 1503;
    protected static final int BTN_CALL_RECORDINGS = 1504;
    protected static final int BTN_CALL_RECORDING_FORMAT = 1505;
    protected static final int BTN_HIST_MAX = 407;
    protected static final int BTN_SKIN_BASE = 1600;
    protected static final int BTN_SEARCH = 1447;
    protected static final int BTN_SEARCH_BASE = 7000;
    protected static final int BTN_SEARCH_HISTORY_BASE = 7800;
    protected static final int BTN_SEARCH_HISTORY_CLEAR = 7900;
    protected static final int BTN_SEARCH_QUICK_SECTION_BASE = 7920;
    protected static final int SEARCH_HISTORY_LIMIT = PengramConfig.SEARCH_HISTORY_MAX;
    protected static final int BTN_PENGUIN_FLIP = 1443;
    protected static final int BTN_PENGUIN_DANCE = 1444;
    protected static final int BTN_PENGUIN_STRAIGHTEN = 1445;
    protected static final int BTN_EXTRA_BASE = 4000;
    protected static final int BTN_GENERIC_BASE = 2000;
    protected static final int BTN_COLLAPSE_BASE = 3000;
    protected static final int BTN_SECTION_TYPING = 1018;
    protected static final int BTN_SECTION_QUOTES = 1019;
    protected static final int BTN_QUOTE_STYLE = 1020;
    protected static final int BTN_QUOTE_BACKGROUND = 1021;
    protected static final int BTN_QUOTE_COLOR = 1022;
    protected static final int BTN_QUOTE_SCALE = 1023;
    protected static final int BTN_QUOTE_FAKE_NAME = 1024;
    protected static final int BTN_QUOTE_WATERMARK_TEXT = 1025;
    protected static final int BTN_QUOTE_WATERMARK_POS = 1026;
    protected static final int BTN_QUOTE_LOGO = 1027;
    protected static final int BTN_QUOTE_LOGO_CLEAR = 1028;
    protected static final int BTN_QUOTE_ACTION_MODE = 1029;
    protected static final int BTN_QUOTE_RESET_APPEARANCE = 1030;
    protected static final int BTN_MESSAGE_ISLAND_ITEMS = 1031;
    protected static final int BTN_MESSAGE_ISLAND_POSITION = 1032;
    protected static final int BTN_MESSAGE_ISLAND_TINT = 1033;
    protected static final int BTN_DEVICE_MODEL = 1034;
    protected static final int BTN_DEVICE_RANDOM = 1035;
    protected static final int BTN_DEVICE_APPLY = 1036;
    protected static final int BTN_DEVICE_VERSION = 1037;
    protected static final int BTN_MENTION_ALL_MODE = 1038;
    protected static final int BTN_MENTION_ALL_LIMIT = 1039;
    protected static final int BTN_MENTION_ALL_COOLDOWN = 1040;
    protected static final int BTN_MENTION_ALL_STYLE = 1050;
    protected static final int BTN_SECTION_LINK_ASSISTANT = 1051;
    protected static final int BTN_LINK_PREVIEW_MODE = 1052;
    protected static final int BTN_LINK_PHOTO_STITCH = 1053;
    protected static final int BTN_LINK_FALLBACK_MODE = 1054;
    protected static final int BTN_LINK_CAPTION_MODE = 1055;
    protected static final int BTN_AVATAR_SHAPE = 1056;
    protected static final int BTN_CHECKMARK_STYLE = 1057;
    protected static final int BTN_ONLINE_BADGE_STYLE = 1058;
    protected static final int BTN_BUBBLE_SHADOW_MODE = 1059;
    protected static final int BTN_CALC_CURRENCY = 1060;
    protected static final int BTN_CALC_REFRESH_RATES = 1061;
    protected static final int BTN_WEB_SEARCH_PREFIX = 1062;
    protected static final int BTN_WEB_SEARCH_ENGINE = 1063;
    protected static final int BTN_SECTION_INPUT_TOOLS = 1064;
    protected static final int BTN_TYPING_MASTER = 1065;
    protected static final int BTN_TYPING_JUICY_PRESET = 1066;
    protected static final int BTN_CYLINDER_JUICY_PRESET = 1067;
    protected static final int BTN_QUOTE_AVATAR_LAYOUT = 1068;
    protected static final int BTN_LINK_QUALITY_MODE = 1069;
    protected static final int BTN_LINK_DEFAULT_FORMAT = 1070;
    protected static final int BTN_LINK_PLATFORMS = 1099;
    protected static final int BTN_VOICE_AMBIENCE = 1071;
    protected static final int BTN_VOICE_AMBIENCE_PREVIEW = 1072;
    protected static final int BTN_PLAYER_FAV_TARGET = 1073;
    protected static final int BTN_PLAYER_FAV_OPEN = 1074;
    protected static final int BTN_SWIPE_MESSAGE_ACTION = 1075;
    protected static final int BTN_DOUBLE_TAP_MESSAGE_ACTION = 1076;
    protected static final int BTN_EXTERNAL_TRANSLATOR = 1077;
    protected static final int BTN_CALC_ANGLE = 1078;
    protected static final int REQUEST_PICK_QUOTE_LOGO = 4712;
    protected static final int REQUEST_PICK_VOICE_PROFILE = 4713;
    protected static final int GROUP_VOICE = 1;
    protected static final int GROUP_MENU_MAIN = 2;
    protected static final int GROUP_MENU_CHAT = 3;
    protected static final int GROUP_HISTORY_MEDIA = 4;
    protected static final int GROUP_EFFECTS = 5;
    protected static final int GROUP_MD3 = 6;
    protected static final int GROUP_MONET = 7;
    protected static final int GROUP_SNOW = 8;
    protected static final int GROUP_TEXT = 9;
    protected static final int GROUP_SPY_ADVANCED = 10;
    protected static final int GROUP_PROFILE_ID = 11;
    protected static final int GROUP_GLASS = 12;
    protected static final int MAX_RENDERED_SEARCH_RESULTS = 60;
    protected static final int BTN_ABOUT_ROW_BASE = 8000;
    protected static final int REQUEST_PICK_BACKUP = 4711;

    protected final java.util.HashMap<String, Integer> boolIds = new java.util.HashMap<>();
    protected final ArrayList<String> boolKeys = new ArrayList<>();
    protected final ArrayList<Boolean> boolDefaults = new ArrayList<>();
    protected final int section;
    /** строка, к которой нужно прокрутить сразу после открытия раздела */
    protected final int highlightRes;
    protected int searchFallbackRes;
    protected boolean searchRevealGroups;
    protected PengramHeaderView headerView;
    /** шапка корня: тот же пингвин, но компактной карточкой */
    protected PengramHeaderView headerViewCompact;
    protected final java.util.HashSet<Integer> temporaryExpanded = new java.util.HashSet<>();
    protected ProfilePreviewView previewView;
    protected org.telegram.ui.Components.PengramMessagePreviewView previewMessages;
    protected org.telegram.ui.Components.PengramMessagePreviewView historyPreview;
    protected org.telegram.ui.Components.PengramLyricsPreviewView lyricsPreview;
    protected org.telegram.ui.Components.PengramMessagePreviewView bubbleStudioPreview;
    protected org.telegram.ui.Components.PengramDialogPreviewView appearanceDialogPreview;
    protected org.telegram.ui.Components.PengramDialogPreviewView chatInterfaceDialogPreview;
    protected org.telegram.ui.Components.PengramMD3PreviewView md3Preview;
    protected final android.util.SparseArray<CharSequence> aboutValues = new android.util.SparseArray<>();
    protected final android.util.SparseArray<BoolGetter> extraGetters = new android.util.SparseArray<>();
    protected final android.util.SparseArray<Runnable> extraToggles = new android.util.SparseArray<>();
    /** карточка-шапка раздела: цветной значок, название и зачем сюда заходить */
    protected org.telegram.ui.Components.PengramSectionHero heroView;
    /** текст в строке поиска; null — поиск закрыт */
    protected String searchQuery;
    /** локализованный заголовок → его строковый ресурс: точный прыжок к строке */
    protected java.util.HashMap<String, Integer> searchTitleRes;
    /** что сейчас показано в выдаче: разделы по номерам строк */
    protected final ArrayList<int[]> searchResults = new ArrayList<>();
    /** недавние переходы, показанные при пустом поле поиска */
    protected final ArrayList<int[]> recentSearchEntries = new ArrayList<>();
    /** поле поиска в шапке: нужно, чтобы подставить запрос из истории */
    protected ActionBarMenuItem searchItem;

    protected PengramSectionActivity(int section) {
        this(section, 0, 0);
    }

    protected PengramSectionActivity(int section, int highlightRes) {
        this(section, highlightRes, 0);
    }

    protected PengramSectionActivity(int section, int highlightRes, int groupRes) {
        this.section = section;
        this.highlightRes = highlightRes;
        this.searchFallbackRes = groupRes;
        this.searchRevealGroups = highlightRes != 0;
    }

    @Override
    protected CharSequence getTitle() {
        return PengramSettingsActivity.sectionTitle(section);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        PengramConfig.init();
        if (searchQuery != null) {
            fillSearch(items);
            return;
        }
        addSectionHero(items);
        fillSection(items);
        addResetRow(items);
        compactSectionDescriptions(items);
        for (UItem item : items) {
            if (item.viewType == UniversalAdapter.VIEW_TYPE_TEXT_CHECK
                    || item.viewType == UniversalAdapter.VIEW_TYPE_ICON_TEXT_CHECK
                    || item.viewType == UniversalAdapter.VIEW_TYPE_TEXT_SETTINGS
                    || item.viewType == UniversalAdapter.VIEW_TYPE_CHECK
                    || item.viewType == UniversalAdapter.VIEW_TYPE_CHECKRIPPLE) {
                item.adaptiveLayout = true;
            }
        }
        pengramTagRows(items);
    }

    protected abstract void fillSection(ArrayList<UItem> items);

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (handleCommonRanges(item, view)) {
            return;
        }
        if (handleResetRows(item)) {
            return;
        }
        final int switchResult = onSectionSwitch(item, view);
        if (switchResult < 0) {
            return;
        }
        if (previewView != null) {
            previewView.update();
        }
        if (previewMessages != null) {
            previewMessages.update();
        }
        if (switchResult > 0 && listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    /** Свой диапазон id у раздела: скин пингвина, голос, быстрые действия, AI. true = уже обработано. */
    protected boolean onSectionRange(UItem item, View view) {
        return false;
    }

    /**
     * Кейсы свитча кликов этого раздела. Возврат: 1 — нужен общий refresh списка,
     * 0 — просто выход из свитча, -1 — кейс завершился return'ом: хвост клика
     * (обновление превью и refresh) пропускается, как в исходном onClick.
     */
    protected abstract int onSectionSwitch(UItem item, View view);

    /** Действия сразу после переключения generic-строки (вкладки, залго, локальная копия...). */
    protected void onGenericToggled(UItem item, View view) {
    }

    private boolean handleCommonRanges(UItem item, View view) {
        // «О программе»: тап по любой строке кладёт её значение в буфер
        if (item.id >= BTN_ABOUT_ROW_BASE && aboutValues.indexOfKey(item.id) >= 0) {
            final CharSequence value = aboutValues.get(item.id);
            if (!TextUtils.isEmpty(value)) {
                AndroidUtilities.addToClipboard(value.toString());
                BulletinFactory.of(this).createCopyBulletin(getString(R.string.TextCopied)).show();
            }
            return true;
        }
        if (onSectionRange(item, view)) return true;
        if (item.id >= BTN_SEARCH_HISTORY_BASE && item.id < BTN_SEARCH_HISTORY_BASE + SEARCH_HISTORY_LIMIT) {
            final int index = item.id - BTN_SEARCH_HISTORY_BASE;
            if (index >= 0 && index < recentSearchEntries.size()) {
                pengramOpenSearchEntry(recentSearchEntries.get(index));
            }
            return true;
        }
        if (item.id == BTN_SEARCH_HISTORY_CLEAR) {
            confirmClearSearchHistory();
            return true;
        }
        if (item.id >= BTN_SEARCH_QUICK_SECTION_BASE && item.id < BTN_SEARCH_QUICK_SECTION_BASE + 100) {
            final int targetSec = item.id - BTN_SEARCH_QUICK_SECTION_BASE;
            presentFragment(PengramSettingsActivity.fragmentForSection(targetSec));
            return true;
        }
        if (item.id >= BTN_SEARCH_BASE && item.id < BTN_SEARCH_HISTORY_BASE
                && item.id - BTN_SEARCH_BASE < searchResults.size()) {
            pengramOpenSearchEntry(searchResults.get(item.id - BTN_SEARCH_BASE));
            return true;
        }
        final Runnable extraToggle = extraToggles.get(item.id);
        if (extraToggle != null) {
            extraToggle.run();
            final BoolGetter getter = extraGetters.get(item.id);
            if (view instanceof TextCheckCell && getter != null) {
                ((TextCheckCell) view).setChecked(getter.get());
            } else if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
            if (PengramConfig.isVibrationEnabled() && view != null) {
                try {
                    view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP, android.view.HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                } catch (Throwable ignore) {
                }
            }
            return true;
        }
        if (item.id >= BTN_COLLAPSE_BASE && item.id < BTN_COLLAPSE_BASE + 100) {
            searchRevealGroups = false;
            final int group = item.id - BTN_COLLAPSE_BASE;
            if (group == GROUP_MD3 || group == GROUP_MONET || group == GROUP_SNOW
                    || group == GROUP_TEXT || group == GROUP_EFFECTS || group == GROUP_SPY_ADVANCED
                    || group == GROUP_PROFILE_ID) {
                if (!temporaryExpanded.add(group)) temporaryExpanded.remove(group);
            } else {
                PengramConfig.setBool(expandedKey(group), !expanded(group));
            }
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
            return true;
        }
        if (item.id >= BTN_GENERIC_BASE && onGenericClick(item, view)) {
            onGenericToggled(item, view);
            return true;
        }
        return false;
    }

    /** ключ состояния раскрытого блока (состояние переживает выход с экрана) */
    protected static String expandedKey(int group) {
        return "uiExpandedGroup_" + group;
    }

    protected void addSectionHero(ArrayList<UItem> items) {
        // в разделах, которые и так открываются большим превью или шапкой с пингвином,
        // вторая крупная карточка подряд только мешает
        if (section == PengramSettingsActivity.SECTION_ROOT || section == PengramSettingsActivity.SECTION_PENGUIN
                || section == PengramSettingsActivity.SECTION_PROFILE
                || section == PengramSettingsActivity.SECTION_AI) {
            return;
        }
        final int info = PengramSettingsActivity.sectionInfo(section);
        if (info == 0 || getContext() == null) {
            return;
        }
        if (heroView == null) {
            final IconBackgroundColors colors = PengramSettingsActivity.sectionColors(section);
            heroView = new org.telegram.ui.Components.PengramSectionHero(getContext(),
                    PengramSettingsActivity.sectionIcon(section), PengramSettingsActivity.sectionTitle(section), getString(info), colors.top, colors.bottom);
        }
        items.add(UItem.asCustom(heroView));
        items.add(UItem.asShadow(null));
    }

    @Override
    public View createView(Context context) {
        final View view = super.createView(context);
        // Поиск прямо внутри настроек Pengram: не нужно помнить, в каком разделе лежит функция.
        final ActionBarMenu menu = actionBar.createMenu();
        PengramSearchMetadata.warmupAsync();
        searchItem = menu.addItem(BTN_SEARCH, R.drawable.outline_header_search)
                .setIsSearchField(true)
                .setActionBarMenuItemSearchListener(new ActionBarMenuItem.ActionBarMenuItemSearchListener() {
                    @Override
                    public void onSearchExpand() {
                        searchQuery = "";
                        setHeadersPausedForSearch(true);
                        updateSearchList();
                    }

                    @Override
                    public void onSearchCollapse() {
                        searchQuery = null;
                        searchResults.clear();
                        recentSearchEntries.clear();
                        setHeadersPausedForSearch(false);
                        updateSearchList();
                    }

                    @Override
                    public void onTextChanged(EditText editText) {
                        final String next = editText.getText() == null ? "" : editText.getText().toString();
                        final String prevTrim = searchQuery == null ? null : searchQuery.trim();
                        final String nextTrim = next.trim();
                        searchQuery = next;
                        if (prevTrim != null && prevTrim.equals(nextTrim)) {
                            return;
                        }
                        updateSearchList();
                    }

                    @Override
                    public void onSearchPressed(EditText editText) {
                        // Как в поиске настроек Telegram: сохраняется сам переход при выборе пункта, а не сырой текст запроса.
                        AndroidUtilities.hideKeyboard(editText);
                    }
                });
        searchItem.setSearchFieldHint(getString(R.string.Search));
        searchItem.setContentDescription(getString(R.string.Search));
        if (highlightRes != 0) {
            AndroidUtilities.runOnUIThread(() -> pengramJumpTo(highlightRes), 120);
        }
        return view;
    }

    /** прокрутить список к строке с таким заголовком и подсветить её */
    protected void pengramJumpTo(int stringRes) {
        pengramJumpTo(stringRes, 0);
    }

    /**
     * tries — сколько раз уже ждали, пока список наполнится. Сразу после
     * открытия раздела адаптер бывает пустым, и переход «в никуда» как раз
     * выглядел как «открылось не то, что выбрал».
     */
    protected void pengramJumpTo(int stringRes, int tries) {
        if (stringRes == 0) {
            return;
        }
        if (listView == null || listView.adapter == null) {
            if (tries < 12) {
                AndroidUtilities.runOnUIThread(() -> pengramJumpTo(stringRes, tries + 1), 60);
            }
            return;
        }
        final CharSequence target = getString(stringRes);
        if (TextUtils.isEmpty(target)) {
            return;
        }
        int position = -1;
        for (int i = 0; i < listView.adapter.getItemCount(); ++i) {
            final UItem item = listView.adapter.getItem(i);
            if (item != null && item.object instanceof Integer && (Integer) item.object == stringRes) {
                position = i;
                break;
            }
        }
        if (position < 0) {
            // Запасной путь — по тексту: только кликабельные строки, а не заголовки.
            for (int i = 0; i < listView.adapter.getItemCount(); ++i) {
                final UItem item = listView.adapter.getItem(i);
                if (item != null && item.id != 0 && item.text != null && TextUtils.equals(target, item.text)) {
                    position = i;
                    break;
                }
            }
        }
        if (position < 0) {
            // Совсем безымянные строки (слайдеры) ищутся по заголовку группы:
            // подсветить сам слайдер нечем, но экран уже прокручен к нему.
            for (int i = 0; i < listView.adapter.getItemCount(); ++i) {
                final UItem item = listView.adapter.getItem(i);
                if (item != null && item.text != null && TextUtils.equals(target, item.text)) {
                    position = i;
                    break;
                }
            }
        }
        if (position < 0) {
            // Раздел мог ещё не построить строки — ждём и пробуем снова.
            if (tries < 12 && listView.adapter.getItemCount() < 3) {
                AndroidUtilities.runOnUIThread(() -> pengramJumpTo(stringRes, tries + 1), 60);
                return;
            }
            // Строки нет, потому что она появляется только после включения
            // раздела. Показываем его заголовок и честно объясняем, почему.
            if (searchFallbackRes != 0 && searchFallbackRes != stringRes) {
                final int fallback = searchFallbackRes;
                searchFallbackRes = 0;
                try {
                    org.telegram.ui.Components.BulletinFactory.of(this).createSimpleBulletin(R.raw.info,
                            org.telegram.messenger.LocaleController.formatString(
                                    R.string.PengramSearchParentOff, getString(fallback))).show();
                } catch (Throwable ignore) {
                }
                pengramJumpTo(fallback, tries);
            }
            return;
        }
        final int found = position;
        if (listView.getLayoutManager() instanceof LinearLayoutManager) {
            ((LinearLayoutManager) listView.getLayoutManager()).scrollToPositionWithOffset(found, AndroidUtilities.dp(96));
        }
        // подсветка включается после прокрутки — иначе ячейки ещё нет на экране
        AndroidUtilities.runOnUIThread(() -> {
            if (listView != null) {
                listView.highlightRow(() -> found, 2000);
            }
        }, 180);
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (searchQuery != null && actionBar != null && actionBar.isSearchFieldVisible()) {
            if (invoked) {
                actionBar.closeSearchField();
            }
            return false;
        }
        return super.onBackPressed(invoked);
    }

    protected void setHeadersPausedForSearch(boolean searching) {
        final boolean pause = searching || isPaused;
        if (headerView != null) {
            headerView.setPaused(pause);
        }
        if (headerViewCompact != null) {
            headerViewCompact.setPaused(pause);
        }
    }

    protected void updateList() {
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    /** Мгновенное обновление выдачи поиска без O(N^2) DiffUtil и каскада анимаций на каждом нажатии клавиши. */
    protected void updateSearchList() {
        if (listView != null && listView.adapter != null) {
            if (listView.getItemAnimator() != null) {
                listView.getItemAnimator().endAnimations();
            }
            listView.adapter.update(false);
            listView.scrollToPosition(0);
        }
    }

    /** выдача поиска по всем разделам сразу */
    protected void fillSearch(ArrayList<UItem> items) {
        searchResults.clear();
        recentSearchEntries.clear();
        final String query = searchQuery == null ? "" : searchQuery.trim();
        if (query.length() == 0) {
            // Пустое поле — как в поиске настроек Telegram: недавние переходы (сам пункт + путь) и подсказка.
            final ArrayList<int[]> recent = PengramSearchMetadata.recentEntries();
            if (!recent.isEmpty()) {
                items.add(UItem.asHeader(getString(R.string.PengramSearchRecent)));
                final int count = Math.min(recent.size(), SEARCH_HISTORY_LIMIT);
                for (int i = 0; i < count; i++) {
                    final int[] entry = recent.get(i);
                    final String recentTitle = PengramSearchMetadata.cachedTitle(entry);
                    final UItem row = UItem.asSettingsCell(
                            BTN_SEARCH_HISTORY_BASE + recentSearchEntries.size(),
                            PengramSettingsActivity.sectionIcon(entry[1]),
                            recentTitle != null ? recentTitle : getString(entry[0]),
                            PengramSearchMetadata.emphasizedPath(entry, ""));
                    row.adaptiveLayout = true;
                    row.object = entry[0];
                    items.add(row);
                    recentSearchEntries.add(entry);
                }
                items.add(UItem.asButton(BTN_SEARCH_HISTORY_CLEAR, R.drawable.msg_clear_recent,
                        getString(R.string.PengramSearchHistoryClear)).red());
                items.add(UItem.asShadow(null));
            }
            items.add(UItem.asHeader(getString(R.string.PengramSearchQuickSections)));
            final int[] quickSections = new int[]{
                    PengramSettingsActivity.SECTION_GHOST, PengramSettingsActivity.SECTION_APPEARANCE, PengramSettingsActivity.SECTION_CHAT_MESSAGES,
                    PengramSettingsActivity.SECTION_INPUT_TOOLS, PengramSettingsActivity.SECTION_TYPING, PengramSettingsActivity.SECTION_HISTORY
            };
            for (int targetSection : quickSections) {
                items.add(UItem.asSettingsCell(
                        BTN_SEARCH_QUICK_SECTION_BASE + targetSection,
                        PengramSettingsActivity.sectionIcon(targetSection),
                        PengramSettingsActivity.sectionTitle(targetSection),
                        null));
            }
            items.add(UItem.asShadow(getString(R.string.PengramSearchHint)));
            return;
        }
        final String flippedSuggestion = PengramSearchMetadata.suggestedFlippedQuery(query);
        final String[] terms = PengramSearchMetadata.queryTerms(query);
        final ArrayList<int[]> matched = new ArrayList<>();
        final ArrayList<Integer> scores = new ArrayList<>();
        for (int[] entry : PengramSearchIndex.ITEMS) {
            final String title = PengramSearchMetadata.cachedTitle(entry);
            if (title == null) continue;
            final int score = PengramSearchMetadata.relevance(entry, terms);
            if (score <= 0) continue;
            matched.add(entry);
            scores.add(score);
        }
        if (flippedSuggestion != null && !matched.isEmpty()) {
            items.add(UItem.asHeader(LocaleController.formatString(R.string.PengramSearchFlippedHeader, flippedSuggestion)));
        }
        // Более точные совпадения — выше: заголовок важнее синонимов и описания.
        final ArrayList<Integer> order = new ArrayList<>(matched.size());
        for (int i = 0; i < matched.size(); i++) order.add(i);
        java.util.Collections.sort(order, (a, b) -> {
            final int byScore = Integer.compare(scores.get(b), scores.get(a));
            return byScore != 0 ? byScore : Integer.compare(a, b);
        });
        final int maxResults = Math.min(MAX_RENDERED_SEARCH_RESULTS, BTN_SEARCH_HISTORY_BASE - BTN_SEARCH_BASE);
        for (int index : order) {
            if (searchResults.size() >= maxResults) {
                break;
            }
            final int[] entry = matched.get(index);
            final String title = PengramSearchMetadata.cachedTitle(entry);
            final UItem result = UItem.asSettingsCell(BTN_SEARCH_BASE + searchResults.size(),
                    PengramSettingsActivity.sectionIcon(entry[1]), title != null ? title : getString(entry[0]),
                    PengramSearchMetadata.emphasizedPath(entry, query));
            result.adaptiveLayout = true; // keep the COMPLETE path legible on narrow screens
            result.object = entry[0];
            items.add(result);
            searchResults.add(entry);
        }
        if (searchResults.isEmpty()) {
            items.add(UItem.asShadow(getString(R.string.NoResult)));
        } else {
            items.add(UItem.asShadow(null));
        }
    }

    /** открыть найденный или недавний пункт настройки и сохранить сам переход (как в Telegram) */
    protected void pengramOpenSearchEntry(int[] found) {
        if (found == null || found.length < 2) {
            return;
        }
        PengramSearchMetadata.rememberEntry(found);
        if (fragmentView != null) {
            AndroidUtilities.hideKeyboard(fragmentView);
        }
        final int targetSection = found[1];
        final int targetRes = found[0];
        if (targetSection == section && (found.length < 4 || found[3] == 0)) {
            // мы уже здесь — закрываем поиск и прыгаем к самой строке
            if (actionBar != null && actionBar.isSearchFieldVisible()) {
                actionBar.closeSearchField();
            } else {
                searchQuery = null;
            }
            searchRevealGroups = true;
            searchFallbackRes = found.length > 2 ? found[2] : 0;
            updateList();
            AndroidUtilities.runOnUIThread(() -> pengramJumpTo(targetRes), 160);
        } else {
            PengramSearchMetadata.open(this, found);
        }
    }

    protected void confirmClearSearchHistory() {
        final Context context = getContext();
        if (context == null) {
            PengramConfig.clearSearchHistory();
            updateList();
            return;
        }
        final AlertDialog dialog = new AlertDialog.Builder(context, resourceProvider)
                .setTitle(getString(R.string.ClearSearchAlertTitle))
                .setMessage(getString(R.string.ClearSearchAlert))
                .setPositiveButton(getString(R.string.ClearButton), (d, which) -> {
                    PengramConfig.clearSearchHistory();
                    updateList();
                })
                .setNegativeButton(getString(R.string.Cancel), null)
                .create();
        showDialog(dialog);
        final View positive = dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
        if (positive instanceof TextView) {
            ((TextView) positive).setTextColor(Theme.getColor(Theme.key_text_RedBold, resourceProvider));
        }
    }

    /**
     * Привязать строки списка к ресурсам их заголовков. Переход из поиска тогда
     * находит ровно ту строку, которую выбрали, даже если такой же текст есть
     * в другом месте экрана.
     */
    protected void pengramTagRows(ArrayList<UItem> items) {
        if (searchTitleRes == null) {
            searchTitleRes = new java.util.HashMap<>();
            for (int[] entry : PengramSearchIndex.ITEMS) {
                if (entry.length == 0) continue;
                final String title = getString(entry[0]);
                if (!TextUtils.isEmpty(title) && !title.startsWith("LOC_ERR")
                        && !searchTitleRes.containsKey(title)) {
                    searchTitleRes.put(title, entry[0]);
                }
            }
        }
        for (UItem item : items) {
            if (item == null || item.id == 0 || item.object != null || TextUtils.isEmpty(item.text)) {
                continue;
            }
            final Integer res = searchTitleRes.get(item.text.toString());
            if (res != null) {
                item.object = res;
            }
        }
    }

    /** Compact long explanations without adding another button or an extra dialog. */
    protected static String shortDescription(String text, int max) {
        if (text.length() <= max) return text;
        int end = text.lastIndexOf(' ', max);
        if (end < max / 2) end = max;
        return text.substring(0, end).trim() + "…";
    }

    protected void compactSectionDescriptions(ArrayList<UItem> items) {
        if (section == PengramSettingsActivity.SECTION_ROOT || section == PengramSettingsActivity.SECTION_ABOUT || section == PengramSettingsActivity.SECTION_AI) return;
        for (int i = 0; i < items.size(); i++) {
            UItem item = items.get(i);
            if ((item.viewType == UniversalAdapter.VIEW_TYPE_TEXT_CHECK
                    || item.viewType == UniversalAdapter.VIEW_TYPE_ICON_TEXT_CHECK)
                    && !TextUtils.isEmpty(item.subtext) && item.subtext.length() > 48) {
                item.subtext = shortDescription(item.subtext.toString(), 40);
            }
            if (item.viewType == UniversalAdapter.VIEW_TYPE_SHADOW
                    && !TextUtils.isEmpty(item.text) && item.text.length() > 150) {
                items.set(i, UItem.asShadow(null));
            }
        }
    }

    /** красная кнопка внизу раздела: вернуть этот раздел к заводским значениям */
    protected void addResetRow(ArrayList<UItem> items) {
        if (searchQuery != null || section == PengramSettingsActivity.SECTION_ROOT || section == PengramSettingsActivity.SECTION_ABOUT) {
            return;
        }
        if (PengramSettingsActivity.sectionKeys(section) == null) {
            return;
        }
        items.add(UItem.asButton(BTN_RESET_SECTION, R.drawable.msg_reset, getString(R.string.PengramResetSection)).red());
        items.add(UItem.asShadow(getString(R.string.PengramResetSectionInfo)));
    }

    /** переключатель настройки Telegram (не Pengram) */
    protected UItem tgCheck(int id, CharSequence text, BoolGetter getter, Runnable toggle) {
        extraGetters.put(id, getter);
        extraToggles.put(id, toggle);
        return UItem.asCheck(id, text).setChecked(getter.get());
    }

    /** переключатель настройки Telegram с подписью */
    protected UItem tgCheckInfo(int id, CharSequence text, CharSequence subtext, BoolGetter getter, Runnable toggle) {
        extraGetters.put(id, getter);
        extraToggles.put(id, toggle);
        return UItem.asButtonCheck(id, text, subtext).setChecked(getter.get());
    }

    /** переключатель флага «экономии» LiteMode */
    protected UItem liteCheck(int id, int flag, CharSequence text) {
        return tgCheck(id, text, () -> LiteMode.isEnabled(flag), () -> LiteMode.toggleFlag(flag));
    }

    protected UItem check(String key, boolean def, CharSequence text) {
        Integer id = boolIds.get(key);
        if (id == null) {
            id = BTN_GENERIC_BASE + boolKeys.size();
            boolIds.put(key, id);
            boolKeys.add(key);
            boolDefaults.add(def);
        }
        return UItem.asCheck(id, text).setChecked(PengramConfig.getBool(key, def));
    }

    /** свитч с подписью — родная ячейка NotificationsCheckCell; иконка подбирается по ключу */
    protected UItem checkInfo(String key, boolean def, CharSequence text, CharSequence subtext) {
        Integer id = boolIds.get(key);
        if (id == null) {
            id = BTN_GENERIC_BASE + boolKeys.size();
            boolIds.put(key, id);
            boolKeys.add(key);
            boolDefaults.add(def);
        }
        final boolean value = PengramConfig.getBool(key, def);
        final int icon = iconForKey(key);
        if (icon != 0) {
            return UItem.asIconButtonCheck(id, icon, text, subtext).setChecked(value);
        }
        return UItem.asButtonCheck(id, text, subtext).setChecked(value);
    }

    /** свитч с подписью и явной иконкой слева */
    protected UItem checkIcon(String key, boolean def, int icon, CharSequence text, CharSequence subtext) {
        Integer id = boolIds.get(key);
        if (id == null) {
            id = BTN_GENERIC_BASE + boolKeys.size();
            boolIds.put(key, id);
            boolKeys.add(key);
            boolDefaults.add(def);
        }
        return UItem.asIconButtonCheck(id, icon, text, subtext).setChecked(PengramConfig.getBool(key, def));
    }

    /**
     * Иконка для переключателя с подписью. Без неё строки с заголовком и описанием
     * выглядят одинаковыми «кирпичами», а глазу нужна зацепка, чтобы находить нужный пункт.
     */
    protected static int iconForKey(String key) {
        if (key == null) {
            return 0;
        }
        switch (key) {
            case PengramConfig.KEY_NO_ROUNDING: return R.drawable.msg_views;
            case PengramConfig.KEY_TIME_SECONDS: return R.drawable.msg_contacts_time;
            case PengramConfig.KEY_VIBRATION: return R.drawable.msg_tone_on;
            case PengramConfig.KEY_SHOW_ACCOUNTS_SETTINGS: return R.drawable.msg_contacts;
            case PengramConfig.KEY_ZALGO: return R.drawable.msg_text_outlined;
            case PengramConfig.KEY_HIDE_SPONSORED: return R.drawable.msg_info;
            case PengramConfig.KEY_REG_TAP_TEXT: return R.drawable.msg_calendar2;
            case PengramConfig.KEY_GHOST_STORIES_WARN: return R.drawable.msg_media;
            case PengramConfig.KEY_GHOST_SEND_DELAY: return R.drawable.msg_recent;
            case PengramConfig.KEY_FORCE_SNOW: return R.drawable.msg_theme;
            case PengramConfig.KEY_PENGUIN_TIPS: return R.drawable.msg_info;
            case PengramConfig.KEY_PENGUIN_AUTO_SKIN: return R.drawable.msg_customize;
            case PengramConfig.KEY_TRACK_FORWARD_BUTTON: return R.drawable.msg_forward;
            case PengramConfig.KEY_TRACK_FORWARD_CAPTION: return R.drawable.msg_edit;
            case PengramConfig.KEY_LYRICS_AUTO: return R.drawable.msg_download;
            case PengramConfig.KEY_LYRICS_STRETCH: return R.drawable.msg_select;
            case PengramConfig.KEY_LYRICS_SMOOTH: return R.drawable.msg_speed;
            case PengramConfig.KEY_HEADER_LYRICS: return R.drawable.msg_played;
            case PengramConfig.KEY_HEADER_LYRICS_MARQUEE: return R.drawable.msg_reorder;
            case PengramConfig.KEY_FORWARD_LOCK: return R.drawable.msg_mini_lock3;
            case PengramConfig.KEY_KEEP_FORMATTING: return R.drawable.msg_copy;
            case PengramConfig.KEY_HIDE_TAIL: return R.drawable.msg_msgbubble3;
            case PengramConfig.KEY_HIDE_EDITED_LABEL: return R.drawable.msg_edit;
            case PengramConfig.KEY_FORCE_DELETE_FOR_ALL: return R.drawable.msg_delete;
            case PengramConfig.KEY_HIDE_STORIES: return R.drawable.msg_media;
            case PengramConfig.KEY_DIALOG_SENDER_AVATARS: return R.drawable.msg_openprofile;
            case PengramConfig.KEY_PENGRAM_CARD: return R.drawable.msg_settings;
            case org.telegram.messenger.PengramDeviceName.KEY_VERSION_ENABLED: return R.drawable.msg_info;
            case PengramConfig.KEY_GLASS_SHEEN: return R.drawable.msg_theme;
            case PengramConfig.KEY_GLASS_DRAG: return R.drawable.msg_reorder;
            case PengramConfig.KEY_GLASS_RIM: return R.drawable.msg_customize;
            case PengramConfig.KEY_SERVICE_JOIN_LEAVE_PROFILE: return R.drawable.msg_openprofile;
            case PengramConfig.KEY_BUBBLE_GLASS: return R.drawable.msg_theme;
            case PengramConfig.KEY_BUBBLE_RIM: return R.drawable.msg_customize;
            case PengramConfig.KEY_INLINE_CALC: return R.drawable.msg_stats;
            case PengramConfig.KEY_INLINE_CURRENCY: return R.drawable.msg_language;
            case PengramConfig.KEY_INLINE_WEB_SEARCH: return R.drawable.msg_search;
            default: return 0;
        }
    }

    /** круглая галочка внутри раскрывающегося блока */
    protected UItem subCheck(String key, boolean def, CharSequence text) {
        Integer id = boolIds.get(key);
        if (id == null) {
            id = BTN_GENERIC_BASE + boolKeys.size();
            boolIds.put(key, id);
            boolKeys.add(key);
            boolDefaults.add(def);
        }
        return UItem.asRoundCheckbox(id, text).setChecked(PengramConfig.getBool(key, def)).setPad(1);
    }

    protected int boolId(String key) {
        Integer id = boolIds.get(key);
        return id == null ? -1 : id;
    }

    /** раскрыт ли блок */
    protected boolean expanded(int group) {
        if (searchRevealGroups) return true;
        if (group == GROUP_MD3 || group == GROUP_MONET || group == GROUP_SNOW
                || group == GROUP_TEXT || group == GROUP_EFFECTS || group == GROUP_SPY_ADVANCED
                || group == GROUP_PROFILE_ID) {
            return temporaryExpanded.contains(group);
        }
        return PengramConfig.getBool(expandedKey(group), false);
    }

    /** строка-переключатель «Показать ещё ▾» / «Свернуть ▴» под блоком */
    protected UItem moreButton(int group, CharSequence moreText) {
        final boolean open = expanded(group);
        return UItem.asShadowCollapseButton(BTN_COLLAPSE_BASE + group, open ? getString(R.string.PengramShowLess) : moreText)
                .setCollapsed(!open)
                .accent();
    }

    protected UItem moreButton(int group) {
        return moreButton(group, getString(R.string.PengramShowMore));
    }

    protected boolean onGenericClick(UItem item, View view) {
        final int index = item.id - BTN_GENERIC_BASE;
        if (index < 0 || index >= boolKeys.size()) {
            return false;
        }
        final String key = boolKeys.get(index);
        final boolean value = PengramConfig.toggle(key, boolDefaults.get(index));
        if (view instanceof TextCheckCell) {
            ((TextCheckCell) view).setChecked(value);
        } else if (view instanceof org.telegram.ui.Cells.CheckBoxCell) {
            ((org.telegram.ui.Cells.CheckBoxCell) view).setChecked(value, true);
        } else if (view instanceof org.telegram.ui.Cells.NotificationsCheckCell) {
            ((org.telegram.ui.Cells.NotificationsCheckCell) view).setChecked(value);
        }
        // короткая тактильная отдача: переключение должно ощущаться, а не только выглядеть
        AndroidUtilities.vibrateCursor(view);
        // слой Material 3 меняет отрисовку чужих экранов — просим их перерисоваться
        if (org.telegram.messenger.PengramDeviceName.KEY_VERSION_ENABLED.equals(key)) {
            // версия читается при старте так же, как имя устройства
            requestDeviceRestart();
        }
        if (PengramConfig.KEY_SETTINGS_SURFACE_GLASS.equals(key)
                || PengramConfig.KEY_INPUT_GLASS.equals(key)
                || PengramConfig.KEY_HEADER_GLASS.equals(key)
                || PengramConfig.KEY_CHAT_HEADER_GLASS.equals(key)
                || PengramConfig.KEY_CHAT_PINNED_GLASS.equals(key)
                || PengramConfig.KEY_TAB_GLASS.equals(key)
                || key.startsWith("tabBarGlass")) {
            org.telegram.ui.Components.PengramGlassSkin.notifyChanged();
        }
        if (PengramConfig.KEY_TAB_GLASS.equals(key)) {
            org.telegram.ui.MainTabsActivity.refreshPengramGlass();
        } else if (PengramConfig.KEY_GLASS_SHEEN.equals(key)
                || PengramConfig.KEY_GLASS_DRAG.equals(key)
                || PengramConfig.KEY_GLASS_RIM.equals(key)) {
            // блики и кант живут в слое панели — перерисовываем её сразу,
            // без пересборки фона (она нужна только ползункам)
            org.telegram.ui.MainTabsActivity.refreshPengramGlassOverlayOnly();
        }
        if (org.telegram.messenger.PengramLocalKeep.KEY_ENABLED.equals(key)
                || org.telegram.messenger.PengramLocalKeep.KEY_LEFT_CHATS.equals(key)
                || org.telegram.messenger.PengramLocalKeep.KEY_UNAVAILABLE_CHATS.equals(key)) {
            // локальная копия меняет судьбу удалённых сообщений — открытые чаты
            // должны перекраситься сразу, без перезахода
            org.telegram.messenger.PengramHistory.notifyMarksChanged();
            org.telegram.messenger.NotificationCenter.getGlobalInstance()
                    .postNotificationName(org.telegram.messenger.NotificationCenter.dialogsNeedReload, true);
        }
        if (key.startsWith("md3")) {
            org.telegram.messenger.PengramMD3.notifyChanged();
            if (key.startsWith("md3Monet")) {
                org.telegram.messenger.PengramMonet.update(getContext());
            }
            AndroidUtilities.runOnUIThread(() -> org.telegram.messenger.NotificationCenter.getGlobalInstance()
                    .postNotificationName(org.telegram.messenger.NotificationCenter.reloadInterface));
        }
        // список перестраиваем всегда и с анимацией: зависимые пункты
        // должны выезжать/сворачиваться прямо при переключении
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
        if (previewMessages != null) {
            previewMessages.update();
        }
        if (historyPreview != null) {
            historyPreview.update();
        }
        if (lyricsPreview != null) {
            lyricsPreview.update();
        }
        if (bubbleStudioPreview != null) {
            bubbleStudioPreview.update();
        }
        if (appearanceDialogPreview != null) {
            appearanceDialogPreview.invalidate();
        }
        if (chatInterfaceDialogPreview != null) {
            chatInterfaceDialogPreview.invalidate();
        }
        if (key.startsWith("bubble") || PengramConfig.KEY_HIDE_TAIL.equals(key)
                || PengramConfig.KEY_SERVICE_JOIN_LEAVE_PROFILE.equals(key)) {
            org.telegram.messenger.NotificationCenter.getGlobalInstance()
                    .postNotificationName(org.telegram.messenger.NotificationCenter.reloadInterface);
        }
        if (md3Preview != null) {
            md3Preview.update();
        }
        return true;
    }

    /** «Вкл» / «Выкл» справа в строке раздела */
    protected CharSequence onOff(boolean value) {
        return getString(value ? R.string.PengramValueOn : R.string.PengramValueOff);
    }

    /** перерисовать список настроек (вызывается, когда дочитались фоновые счётчики) */
    protected void refreshList() {
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    /** имя устройства читается при старте приложения — предлагаем перезапуск */
    protected void requestDeviceRestart() {
        final Context context = getContext();
        if (context == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(context, getResourceProvider());
        builder.setTitle(getString(R.string.PengramDeviceRestartTitle));
        builder.setMessage(getString(R.string.PengramDeviceRestartInfo));
        builder.setPositiveButton(getString(R.string.PengramDeviceRestartButton), (d, w) ->
                org.telegram.messenger.PengramDeviceName.restartApp(
                        org.telegram.messenger.ApplicationLoader.applicationContext));
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    /** перестроить список строк: значения в подписях могли измениться */
    protected void refreshRows() {
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    protected void showChoicePicker(CharSequence title, CharSequence[] options, int selected, Utilities.Callback<Integer> onSelected) {
        showChoicePicker(title, options, null, selected, onSelected);
    }

    /**
     * Тот же выбор, но с подписью под каждой строкой — она и служит бейджем
     * устройства («iPhone · iOS 18.4»), чтобы тип заявленного девайса был
     * виден прямо в списке, а не угадывался по названию модели.
     */
    protected void showChoicePicker(CharSequence title, CharSequence[] options, CharSequence[] subtitles,
                                  int selected, Utilities.Callback<Integer> onSelected) {
        final Context context = getContext();
        if (context == null) {
            return;
        }
        final org.telegram.ui.ActionBar.BottomSheet.Builder builder =
                new org.telegram.ui.ActionBar.BottomSheet.Builder(context, false, getResourceProvider());
        builder.setTitle(title, true);

        // Прокручиваемый список: длинные перечни (модели устройства, версии)
        // раньше обрезались по нижней границе шторки — до «Своего» было не добраться.
        final org.telegram.ui.Components.PengramSheetList sheetList =
                new org.telegram.ui.Components.PengramSheetList(context);
        final org.telegram.ui.Cells.RadioColorCell[] cells = new org.telegram.ui.Cells.RadioColorCell[options.length];
        for (int a = 0; a < options.length; ++a) {
            final int index = a;
            cells[a] = new org.telegram.ui.Cells.RadioColorCell(context, getResourceProvider());
            cells[a].setPadding(dp(4), 0, dp(4), 0);
            cells[a].setCheckColor(Theme.getColor(Theme.key_radioBackground, getResourceProvider()), Theme.getColor(Theme.key_dialogRadioBackgroundChecked, getResourceProvider()));
            if (subtitles != null && a < subtitles.length && subtitles[a] != null) {
                cells[a].setTextAndText2AndValue(options[a], subtitles[a], selected == a);
            } else {
                cells[a].setTextAndValue(options[a], selected == a);
            }
            cells[a].setBackground(Theme.getSelectorDrawable(false));
            cells[a].setOnClickListener(v -> {
                for (int b = 0; b < cells.length; ++b) {
                    cells[b].setChecked(b == index, true);
                }
                // Закрываем именно этот picker до callback. Иначе callback успевает открыть
                // следующий диалог, а отложенный dismiss закрывает уже его.
                try {
                    if (visibleDialog != null) {
                        visibleDialog.dismiss();
                    }
                } catch (Throwable ignore) {}
                onSelected.run(index);
                if (listView != null && listView.adapter != null) {
                    listView.adapter.update(true);
                }
            });
            // высоту строки считает сама ячейка: у неё бывает вторая строка
            // (бейдж устройства), и фиксированные 50dp её обрезали
            sheetList.addRow(cells[a], 0);
        }
        builder.setCustomView(sheetList);
        showDialog(builder.create());
    }

    @Override
    public void onPause() {
        super.onPause();
        org.telegram.ui.Components.PengramVoiceAmbiencePlayer.stop();
        if (headerView != null) {
            headerView.setPaused(true);
        }
        if (headerViewCompact != null) {
            headerViewCompact.setPaused(true);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        final boolean searching = searchQuery != null;
        if (headerView != null) {
            headerView.setPaused(searching);
        }
        if (headerViewCompact != null) {
            headerViewCompact.setPaused(searching);
        }
        // значения справа в строках разделов могли измениться на вложенном экране
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(!searching);
        }
    }

    protected void openLink(String username) {
        if (getContext() == null) {
            return;
        }
        Browser.openUrl(getContext(), "https://t.me/" + username);
    }

    /** поделиться ссылкой через выбор чата внутри Telegram */
    protected void shareLink(String url) {
        if (getContext() == null) {
            return;
        }
        try {
            showDialog(new org.telegram.ui.Components.ShareAlert(getContext(), null, url, false, url, false));
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    protected void showTextDialog(String title, String current, String hint, Utilities.Callback<String> onDone) {
        showTextDialog(title, current, hint, getString(R.string.Save), onDone);
    }

    protected void showTextDialog(String title, String current, String hint, String button, Utilities.Callback<String> onDone) {
        final Context context = getContext();
        if (context == null) {
            return;
        }
        final EditTextBoldCursor editText = new EditTextBoldCursor(context);
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        editText.setText(current);
        editText.setHint(hint);
        editText.setSingleLine(true);
        editText.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, getResourceProvider()));
        editText.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, getResourceProvider()));
        editText.setCursorColor(Theme.getColor(Theme.key_dialogTextBlack, getResourceProvider()));
        editText.setBackgroundDrawable(null);
        editText.setPadding(dp(22), dp(8), dp(22), dp(8));
        if (current != null) {
            editText.setSelection(current.length());
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(title);
        builder.setView(editText);
        builder.setPositiveButton(button, (d, w) -> onDone.run(editText.getText().toString()));
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        onSectionActivityResult(requestCode, resultCode, data);
    }

    /** Результат выбора файла своим разделом: логотип цитаты, голосовой профиль, импорт бэкапа. */
    protected void onSectionActivityResult(int requestCode, int resultCode, android.content.Intent data) {
    }

    protected CharSequence inputAnimationName() {
        final int[] names = {R.string.PengramInputAnimNone, R.string.PengramInputAnimFade, R.string.PengramInputAnimPop,
                R.string.PengramInputAnimSlide, R.string.PengramInputAnimRise, R.string.PengramInputAnimBounce, R.string.PengramInputAnimShake};
        return getString(names[PengramConfig.getInputAnimation()]);
    }

    /** подпись режима «второе имя»: выключено / нажатие / свайп / оба */
    protected CharSequence originalNameModeName() {
        switch (org.telegram.messenger.PengramOriginalName.mode()) {
            case org.telegram.messenger.PengramOriginalName.MODE_TAP:
                return getString(R.string.PengramOriginalNameTap);
            case org.telegram.messenger.PengramOriginalName.MODE_SWIPE:
                return getString(R.string.PengramOriginalNameSwipe);
            case org.telegram.messenger.PengramOriginalName.MODE_BOTH:
                return getString(R.string.PengramOriginalNameBoth);
            default:
                return getString(R.string.PengramOriginalNameOff);
        }
    }

    protected void showOriginalNamePicker() {
        showChoicePicker(getString(R.string.PengramOriginalName), new CharSequence[]{
                getString(R.string.PengramOriginalNameOff),
                getString(R.string.PengramOriginalNameTap),
                getString(R.string.PengramOriginalNameSwipe),
                getString(R.string.PengramOriginalNameBoth)
        }, org.telegram.messenger.PengramOriginalName.mode(), value -> {
            org.telegram.messenger.PengramOriginalName.setMode(value);
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
        });
    }

    /** сколько наших кнопок в меню чата скрыто */
    protected CharSequence hiddenChatItemsValue() {
        final int count = PengramConfig.getHiddenChatItemsCount();
        return count <= 0 ? "" : LocaleController.formatPluralString("PengramHiddenItems", count);
    }

    protected CharSequence fontName(int font) {
        return org.telegram.messenger.PengramFonts.name(font);
    }

    /** строка раздела с цветной иконкой */
    protected UItem sectionRow(int id, IconBackgroundColors colors, int icon, CharSequence title, CharSequence value) {
        final UItem item;
        // Pengram: в Material 3 иконка раздела — ровный тональный кружок без градиента
        if (org.telegram.messenger.PengramMD3.settingsScreen()) {
            final int container = org.telegram.messenger.PengramMD3.surface(getResourceProvider(), 0.75f);
            item = SettingsActivity.SettingCell.Factory.of(id, container, container, icon, title, null, value);
        } else {
            item = SettingsActivity.SettingCell.Factory.of(id, colors.top, colors.bottom, icon, title, null, value);
        }
        // Pengram: правое значение этих строк — общей колонкой (SettingCell)
        item.object = SettingsActivity.SettingCell.PENGRAM_VALUE_COLUMN;
        return item;
    }

    /** переодеть оба пингвина: шапку корня и большое превью раздела */
    protected void applyPenguinSkinToHeaders() {
        if (headerView != null) {
            headerView.applySkin();
        }
        if (headerViewCompact != null) {
            headerViewCompact.applySkin();
        }
    }

    /** после сброса настроек перерисовываем всё, до чего дотягиваемся */
    protected void rebuildAfterReset() {
        applyPenguinSkinToHeaders();
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload, true);
        // общий хвост с импортом бэкапа: перезапуск сервисов, премиум-статус, бюллетень
        afterSettingsReplaced(getString(R.string.PengramResetDone));
    }

    protected void resetSettings() {
        if (getParentActivity() == null) {
            return;
        }
        final AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(getString(R.string.PengramBackupReset));
        builder.setMessage(getString(R.string.PengramBackupResetConfirm));
        builder.setPositiveButton(getString(R.string.Reset), (d, w) -> {
            PengramConfig.resetAll();
            afterSettingsReplaced(getString(R.string.PengramBackupResetDone));
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    /** после импорта/сброса: подтянуть всё, что кэшируется в других местах */
    protected void afterSettingsReplaced(CharSequence text) {
        org.telegram.messenger.PengramMD3.notifyChanged();
        try {
            getUserConfig().pengramApplyLocalPremiumStatus();
            PengramVoiceChanger.reset();
            org.telegram.messenger.PengramBackgroundService.update(getContext());
        } catch (Throwable ignore) {}
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
        BulletinFactory.of(this).createSimpleBulletin(R.raw.done, text).show();
    }

    protected void openHistoryChat(int mode) {
        PengramHistoryChatActivity archive = new PengramHistoryChatActivity(0, mode);
        archive.setCurrentAccount(currentAccount);
        presentFragment(archive);
    }

    protected boolean handleResetRows(UItem item) {
        if (item.id == BTN_RESET_SECTION) {
            final String[] keys = PengramSettingsActivity.sectionKeys(section);
            if (keys == null || getParentActivity() == null) {
                return true;
            }
            final AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
            b.setTitle(getString(R.string.PengramResetSection));
            b.setMessage(LocaleController.formatString(R.string.PengramResetSectionAsk, PengramSettingsActivity.sectionTitle(section)));
            b.setPositiveButton(getString(R.string.PengramResetButton), (d, w) -> {
                PengramConfig.resetKeys(keys);
                if (section == PengramSettingsActivity.SECTION_QUOTES && getContext() != null)
                    org.telegram.ui.Components.PengramQuoteMaker.logoFile(getContext()).delete();
                rebuildAfterReset();
            });
            b.setNegativeButton(getString(R.string.Cancel), null);
            showDialog(b.create());
            return true;
        }

        if (item.id == BTN_RESET_ALL) {
            if (getParentActivity() == null) {
                return true;
            }
            final AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
            b.setTitle(getString(R.string.PengramResetAll));
            b.setMessage(getString(R.string.PengramResetAllAsk));
            b.setPositiveButton(getString(R.string.PengramResetButton), (d, w) -> {
                PengramConfig.resetAll();
                if (getContext() != null) org.telegram.ui.Components.PengramQuoteMaker.logoFile(getContext()).delete();
                rebuildAfterReset();
            });
            b.setNegativeButton(getString(R.string.Cancel), null);
            showDialog(b.create());
            return true;
        }
        return false;
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        if (item.id >= BTN_SEARCH_HISTORY_BASE && item.id < BTN_SEARCH_HISTORY_BASE + SEARCH_HISTORY_LIMIT) {
            final int index = item.id - BTN_SEARCH_HISTORY_BASE;
            if (index >= 0 && index < recentSearchEntries.size()) {
                final int[] entry = recentSearchEntries.get(index);
                ItemOptions.makeOptions(this, view)
                        .add(R.drawable.msg_delete, getString(R.string.PengramSearchRemoveRecent), true, () -> {
                            PengramSearchMetadata.removeRecentEntry(entry);
                            updateList();
                        })
                        .add(R.drawable.msg_clear_recent, getString(R.string.PengramSearchHistoryClear), this::confirmClearSearchHistory)
                        .setGravity(android.view.Gravity.RIGHT)
                        .show();
                return true;
            }
        }
        // Долгое нажатие на строку модели — сразу ввод своего значения, без
        // пролистывания списка пресетов.
        if (onDeviceModelRow(item)) {
            return true;
        }
        final String username;
        if (item.id == BTN_LINK_CHANNEL) {
            username = PengramSettingsActivity.LINK_CHANNEL;
        } else if (item.id == BTN_LINK_AUTHOR) {
            username = PengramSettingsActivity.LINK_AUTHOR;
        } else {
            return false;
        }
        final String url = "https://t.me/" + username;
        ItemOptions.makeOptions(this, view)
                .add(R.drawable.msg_copy, getString(R.string.PengramCopyLink), () -> {
                    AndroidUtilities.addToClipboard(url);
                    BulletinFactory.of(this).createCopyLinkBulletin().show();
                })
                .add(R.drawable.msg_share, getString(R.string.PengramShareLink), () -> shareLink(url))
                .setGravity(android.view.Gravity.RIGHT)
                .show();
        return true;
    }

    protected boolean onDeviceModelRow(UItem item) {
        return false;
    }

    /** читалка состояния для переключателей чужих настроек */
    protected interface BoolGetter {
        boolean get();
    }

    /** Шапка настроек: живой 3D-пингвин, название и короткое описание */
    protected class PengramHeaderView extends LinearLayout {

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
                        if (section != PengramSettingsActivity.SECTION_PENGUIN) {
                            presentFragment(PengramSettingsActivity.fragmentForSection(PengramSettingsActivity.SECTION_PENGUIN));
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
                BulletinFactory.of(PengramSectionActivity.this).createCopyBulletin(getString(R.string.TextCopied)).show();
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
                    () -> openLink(PengramSettingsActivity.LINK_CHANNEL)), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, chipHeight, 0, 0, 4, 0));
            links.addView(linkChip(context, R.drawable.msg_openprofile, getString(R.string.PengramLinkAuthor),
                    () -> openLink(PengramSettingsActivity.LINK_AUTHOR)), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, chipHeight, 4, 0, 0, 0));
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

    protected class ProfilePreviewView extends LinearLayout {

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

    /** версия приложения — показывается под пингвином */
    protected static String getAppVersion() {
        // В шапке — своя версия форка: именно её называют в баг-репортах.
        return "Pengram " + org.telegram.messenger.PengramVersion.shortLine();
    }

    @SuppressWarnings("unused")
    protected static String getTelegramVersion() {
        String version = org.telegram.messenger.BuildVars.BUILD_VERSION_STRING;
        int code = 0;
        try {
            final android.content.pm.PackageInfo info = ApplicationLoader.applicationContext
                    .getPackageManager()
                    .getPackageInfo(ApplicationLoader.applicationContext.getPackageName(), 0);
            if (info != null) {
                if (info.versionName != null) {
                    version = info.versionName;
                }
                if (info.versionCode > 0) {
                    code = info.versionCode;
                }
            }
        } catch (Throwable ignore) {}
        if (code > 0) {
            return LocaleController.formatString(R.string.PengramHeaderVersion, version, code);
        }
        return LocaleController.formatString(R.string.PengramHeaderVersionShort, version);
    }

    protected void applyTabsNow() {
        try {
            if (getParentLayout() == null) {
                return;
            }
            final java.util.List<org.telegram.ui.ActionBar.BaseFragment> stack = getParentLayout().getFragmentStack();
            for (int a = 0; a < stack.size(); ++a) {
                final org.telegram.ui.ActionBar.BaseFragment fragment = stack.get(a);
                if (fragment instanceof MainTabsActivity) {
                    ((MainTabsActivity) fragment).checkPengramTabsVisibility();
                }
            }
        } catch (Throwable ignore) {}
    }

    protected CharSequence quickTileName(int tile) {
        switch (tile) {
            case PengramConfig.QUICK_TILE_DELETED: return getString(R.string.PengramQuickSpy);
            case PengramConfig.QUICK_TILE_ADS: return getString(R.string.PengramQuickAds);
            case PengramConfig.QUICK_TILE_PREMIUM: return getString(R.string.PengramQuickPremium);
            case PengramConfig.QUICK_TILE_GHOST:
            default: return getString(R.string.PengramQuickGhost);
        }
    }

    /** выбор плиток: несколько галочек в одном листе, применяем по кнопке */
    protected void showQuickTilesPicker() {
        final Context context = getContext();
        if (context == null) {
            return;
        }
        final org.telegram.ui.ActionBar.BottomSheet.Builder builder =
                new org.telegram.ui.ActionBar.BottomSheet.Builder(context, false, getResourceProvider());
        builder.setTitle(getString(R.string.PengramQuickTiles), true);

        final LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(LinearLayout.VERTICAL);
        final boolean[] checks = new boolean[PengramConfig.QUICK_TILE_COUNT];
        for (int a = 0; a < PengramConfig.QUICK_TILE_COUNT; ++a) {
            final int index = a;
            checks[a] = PengramConfig.isQuickTileOn(a);
            final org.telegram.ui.Cells.CheckBoxCell cell =
                    new org.telegram.ui.Cells.CheckBoxCell(context, 1, getResourceProvider());
            cell.setBackground(Theme.getSelectorDrawable(false));
            cell.setText(quickTileName(a), "", checks[a], false);
            cell.setPadding(dp(LocaleController.isRTL ? 16 : 8), 0, dp(LocaleController.isRTL ? 8 : 16), 0);
            cell.setOnClickListener(v -> {
                // применяем сразу: список под листом перестраивается на глазах,
                // и видно, как ряд появляется или исчезает
                checks[index] = !checks[index];
                ((org.telegram.ui.Cells.CheckBoxCell) v).setChecked(checks[index], true);
                PengramConfig.setQuickTileOn(index, checks[index]);
                if (listView != null && listView.adapter != null) {
                    listView.adapter.update(true);
                }
            });
            linearLayout.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 50));
        }
        builder.setCustomView(linearLayout);
        showDialog(builder.create());
    }

    /** короткое состояние обхода для строки настроек */
    protected CharSequence bypassStateName() {
        switch (org.telegram.messenger.PengramBypass.getStatus()) {
            case org.telegram.messenger.PengramBypass.STATUS_PROXY: return getString(R.string.PengramBypassStateProxy);
            case org.telegram.messenger.PengramBypass.STATUS_SEARCHING: return getString(R.string.PengramBypassStateSearching);
            case org.telegram.messenger.PengramBypass.STATUS_FAILED: return getString(R.string.PengramBypassStateFailed);
            case org.telegram.messenger.PengramBypass.STATUS_DIRECT: return getString(R.string.PengramBypassStateDirect);
            default: return getString(R.string.PengramBypassStateOff);
        }
    }
}
