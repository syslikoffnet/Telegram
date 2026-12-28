package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Настройки форка Pengram (призрак-режим, отображение ID и т.д.).
 * Хранится в отдельном файле настроек, чтобы не конфликтовать с апстримом.
 */
public class PengramConfig {

    private static final String PREFS = "pengramconfig";

    // --- стили отображения ID в профиле ---
    public static final int ID_STYLE_OFF = 0;          // не показывать
    public static final int ID_STYLE_ROW = 1;          // отдельная строка "ID" под юзернеймом
    public static final int ID_STYLE_ROW_DC = 2;       // отдельная строка "ID • DC2"
    public static final int ID_STYLE_INLINE = 3;       // дописывается к подписи юзернейма

    // --- призрак-режим ---
    public static boolean ghostMode;          // мастер-переключатель
    public static boolean hideOnline;         // не показывать онлайн / не слать updateStatus
    public static boolean dontSendRead;       // не отправлять прочтение сообщений
    public static boolean dontSendTyping;     // не отправлять "печатает"
    public static boolean dontSendStoryViews; // не отмечать просмотр историй

    // --- формат ID ---
    public static final int ID_FORMAT_HIDE = 0;        // не показывать ID вовсе
    public static final int ID_FORMAT_TELEGRAM = 1;    // как есть (Telegram API)
    public static final int ID_FORMAT_BOT = 2;         // с минусом / -100 (Bot API)

    // --- профиль ---
    public static int idStyle = ID_STYLE_ROW_DC;
    public static int idFormat = ID_FORMAT_TELEGRAM;
    public static boolean copyIdOnTap = true;

    // --- дата регистрации ---
    public static final int REG_STYLE_OFF = 0;
    public static final int REG_STYLE_DATE = 1;      // «≈ март 2021»
    public static final int REG_STYLE_DATE_AGE = 2;  // «≈ март 2021 • 4 года»
    public static final int REG_STYLE_AGE = 3;       // «4 года»
    public static final int REG_STYLE_EXACT = 4;     // «≈ 12 марта 2021»
    public static int regDateStyle = REG_STYLE_DATE_AGE;

    // где и чем показывать дату регистрации
    public static final int REG_PLACE_ROW = 0;       // отдельная строка в профиле
    public static final int REG_PLACE_ICON = 1;      // только значок рядом с ID
    public static final int REG_PLACE_BOTH = 2;      // устаревший режим: приводится к REG_PLACE_ROW
    public static final int REG_PLACE_SUBTITLE = 3;  // в подписи под именем
    public static int regDatePlace = REG_PLACE_ROW;

    // значок даты регистрации
    public static final int REG_ICON_CALENDAR = 0;
    public static final int REG_ICON_CLOCK = 1;
    public static final int REG_ICON_CAKE = 2;
    public static final int REG_ICON_STAR = 3;
    public static final int REG_ICON_INFO = 4;
    public static final int REG_ICON_PENGUIN = 5;
    public static final int REG_ICON_NONE = 6;
    public static int regDateIcon = REG_ICON_CALENDAR;

    // заголовок списка чатов
    public static final int TITLE_MODE_DEFAULT = 0;   // как в Telegram
    public static final int TITLE_MODE_PENGRAM = 1;   // «Pengram»
    public static final int TITLE_MODE_CHATS = 2;     // «Чаты»
    public static final int TITLE_MODE_NAME = 3;      // имя аккаунта
    public static final int TITLE_MODE_USERNAME = 4;  // @username
    public static final int TITLE_MODE_CUSTOM = 5;    // свой текст
    /** На новой установке бренд Pengram используется во всех местах, где Telegram показывал AppName. */
    public static int titleMode = TITLE_MODE_PENGRAM;
    public static String titleCustom = "";

    // размер нижней панели вкладок, % (70..130)
    public static int tabBarSize = 100;

    // --- история удалённых/изменённых ---
    public static boolean saveDeleted = true;
    public static boolean saveEdited = true;
    /** полная история переписки в собственной базе (не кэш Telegram) */
    public static boolean saveMessages = true;
    public static boolean saveEditedMedia = false;
    public static boolean saveOutgoing = true;       // сохранять и свои сообщения (удалённые собеседником)
    public static boolean historyRowInProfile = true;

    // --- снятие ограничений ---
    public static boolean allowScreenshots = true;      // разрешать скриншоты везде
    public static boolean noScreenshotNotify = true;    // не уведомлять о скриншотах в секретных чатах
    public static boolean allowForwards = true;         // обходить запрет пересылки/сохранения
    public static boolean keepOnceMedia = true;         // одноразовые медиа не «сгорают»
    public static boolean hideAds = true;               // убирать рекламу
    public static boolean localPremium = false;         // локальный premium

    // --- внешний вид ---
    public static final int MENU_POS_TOP = 0;
    public static final int MENU_POS_BOTTOM = 1;
    public static int chatMenuPosition = MENU_POS_TOP;  // где остров Pengram в меню чата
    public static boolean chatMenuEnabled = true;
    // Старая пара «быстрых ссылок» (quickName1/2, quickUrl1/2) удалена:
    // её заменила система getQuickActionType(i), а мёртвые ключи только мусорили в .pen.

    public static final int FONT_DEFAULT = 0;
    public static final int FONT_SYSTEM = 1;
    public static final int FONT_SERIF = 2;
    public static final int FONT_MONOSPACE = 3;
    public static int appFont = FONT_DEFAULT;

    // --- автостиль отправляемого текста ---
    public static final int SEND_STYLE_OFF = 0;
    public static final int SEND_STYLE_BOLD = 1;
    public static final int SEND_STYLE_ITALIC = 2;
    public static final int SEND_STYLE_MONO = 3;
    public static final int SEND_STYLE_STRIKE = 4;
    public static final int SEND_STYLE_UNDERLINE = 5;
    public static final int SEND_STYLE_SPOILER = 6;
    public static final int SEND_STYLE_QUOTE = 7;
    public static final int SEND_STYLE_WIDE = 8;       // ш и р о к и й  (полноширинные символы)
    public static int sendTextStyle = SEND_STYLE_OFF;
    /** применять стиль и к подписям к фото/видео */
    public static final String KEY_SEND_STYLE_CAPTIONS = "sendStyleCaptions";
    /** оставлять сообщение только из эмодзи без автоматического форматирования */
    public static final String KEY_SEND_STYLE_LARGE_EMOJI = "sendStyleLargeEmoji";

    // --- пересылка ---
    /** прятать ленту историй в списке чатов */
    public static final String KEY_HIDE_STORIES = "hideStories";
    /** показывать другие аккаунты отдельным блоком в главных настройках */
    public static final String KEY_SHOW_ACCOUNTS_SETTINGS = "showAccountsInSettings";
    /**
     * Пользовательский порядок аккаунтов: CSV слотов, например {@code "2,0,1"}.
     *
     * <p>Пустая строка — исторический порядок по времени входа. Пишется
     * перетаскиванием строки в настройках, читается каждым списком аккаунтов.
     */
    public static final String KEY_ACCOUNT_ORDER = "accountOrder";

    /** убрать «хвостик» у пузырей сообщений */
    /** скрыть круглую кнопку «Написать» в списке чатов */
    public static final String KEY_HIDE_WRITE_BUTTON = "hideWriteButton";
    /** Opt-in: export the opened chat history via the system document picker. */
    public static final String KEY_EXPORT_CHAT = "exportChatEnabled";
    /**
     * Opt-in: показать в экране выхода строку «Выгрузить сессию».
     *
     * <p>По умолчанию выключено: выгрузка отдаёт ключ авторизации, а не
     * картинку, и человек, который вышел из аккаунта, обычно не ждёт такого
     * предложения. Кто хочет — включает один раз в настройках Pengram.
     */
    public static final String KEY_SESSION_EXPORT = "sessionExportEnabled";
    /** пункт «Копировать ID сообщения» в меню сообщения */
    public static final String KEY_MENU_COPY_MESSAGE_ID = "menuCopyMessageId";
    /** пункт «Сохранить в Избранное» в меню сообщения */
    public static final String KEY_MENU_SAVE_TO_SAVED = "menuSaveToSaved";

    public static final String KEY_HIDE_TAIL = "hideBubbleTail";
    /** не писать «изменено» у времени (метка остаётся) */
    public static final String KEY_HIDE_EDITED_LABEL = "hideEditedLabel";

    // --- время поверх медиа (стикеры, кружки, фото) ---
    /** как показывать плашку времени, которая лежит поверх самого медиа */
    public static final String KEY_MEDIA_TIME_MODE = "mediaTimeMode";
    /** как в оригинальном Telegram */
    public static final int MEDIA_TIME_DEFAULT = 0;
    /** прятать у стикеров и больших эмодзи */
    public static final int MEDIA_TIME_HIDE_STICKERS = 1;
    /** прятать на любом медиа, где время рисуется поверх картинки */
    public static final int MEDIA_TIME_HIDE_MEDIA = 2;
    /** прятать и у кружков-видеосообщений */
    public static final String KEY_MEDIA_TIME_ROUND = "mediaTimeRound";
    /** пока сообщение не отправлено (часики/ошибка) — показывать всё равно */
    public static final String KEY_MEDIA_TIME_SENDING = "mediaTimeSending";
    /** тап по календарику показывает текст вместо окна */
    public static final String KEY_REG_TAP_TEXT = "regTapText";
    /** всегда идёт снег в шапке */
    public static final String KEY_FORCE_SNOW = "forceSnow";
    public static final String KEY_PARTICLE_MODE = "particleMode";
    public static final String KEY_PARTICLE_COUNT = "particleCount";
    public static final String KEY_PARTICLE_ALPHA = "particleAlpha";
    public static final String KEY_PARTICLE_SPEED = "particleSpeed";
    public static final String KEY_PARTICLE_ROTATION = "particleRotation";
    public static final String KEY_VOICE_ROUND = "voiceChangerRound";
    public static final String KEY_VOICE_CALLS = "voiceChangerCalls";
    public static final String KEY_VOICE_MESSAGES = "voiceChangerMessages";
    /** Помощник ссылок: предложение «отправить медиа вместо ссылки» (TikTok/YouTube). */
    public static final String KEY_LINK_ASSISTANT = "linkAssistant";
    /** При ошибке загрузки медиа: 0 — не отправлять ссылку, 1 — отправить ссылку, 2 — экран выбора (по умолчанию). */
    public static final String KEY_LINK_FALLBACK_MODE = "linkAssistantFallback";
    public static final int LINK_FALLBACK_NONE = 0;
    public static final int LINK_FALLBACK_SEND = 1;
    public static final int LINK_FALLBACK_ASK = 2;
    /** Если фото несколько: 0 — отправлять фотографиями, 1 — склеивать в видео, 2 — экран выбора (по умолчанию). */
    public static final String KEY_LINK_PHOTO_STITCH = "linkAssistantPhotoStitch";
    public static final int LINK_STITCH_NEVER = 0;
    public static final int LINK_STITCH_ALWAYS = 1;
    public static final int LINK_STITCH_ASK = 2;
    /** Предпросмотр контента: 0 — не показывать, 1 — только для фото (по умолчанию), 2 — только для видео, 3 — для фото и видео. */
    public static final String KEY_LINK_PREVIEW_MODE = "linkAssistantPreview";
    public static final int LINK_PREVIEW_OFF = 0;
    public static final int LINK_PREVIEW_PHOTOS = 1;
    public static final int LINK_PREVIEW_VIDEOS = 2;
    public static final int LINK_PREVIEW_ALL = 3;
    /** Подпись к отправляемому медиа: 0 — автор и описание, 1 — только автор, 2 — без подписи. */
    public static final String KEY_LINK_CAPTION_MODE = "linkAssistantCaption";
    public static final int LINK_CAPTION_FULL = 0;
    public static final int LINK_CAPTION_AUTHOR = 1;
    public static final int LINK_CAPTION_NONE = 2;
    /** Длительность одного кадра при склейке фото в видео (1..6 сек, по умолчанию 3). */
    public static final String KEY_LINK_SLIDE_SEC = "linkAssistantSlideSec";
    /** Накладывать оригинальный звук TikTok при склейке фото в видео. */
    public static final String KEY_LINK_SLIDE_AUDIO = "linkAssistantSlideAudio";
    /** Показывать на островке ссылки отдельную кнопку вызова окна предпросмотра (когда автопредпросмотр выключен). */
    public static final String KEY_LINK_ISLAND_PREVIEW_BTN = "linkAssistantIslandPreviewBtn";
    /** Индивидуальные переключатели площадок Помощника ссылок. */
    public static final String KEY_LINK_PLAT_YOUTUBE = "linkAssistantYoutube";
    public static final String KEY_LINK_PLAT_TIKTOK = "linkAssistantTiktok";
    public static final String KEY_LINK_PLAT_INSTAGRAM = "linkAssistantInstagram";
    public static final String KEY_LINK_PLAT_TWITTER = "linkAssistantTwitter";
    public static final String KEY_LINK_PLAT_PINTEREST = "linkAssistantPinterest";
    public static final String KEY_LINK_PLAT_VK = "linkAssistantVk";
    public static final String KEY_LINK_PLAT_RUTUBE = "linkAssistantRutube";
    public static final String KEY_LINK_PLAT_REDDIT = "linkAssistantReddit";
    public static final String KEY_LINK_PLAT_SOUNDCLOUD = "linkAssistantSoundcloud";
    public static final String KEY_LINK_PLAT_YANDEX = "linkAssistantYandex";
    /** Качество загрузки видео по умолчанию: 0 — Авто (до 1080p), 1 — Экономия трафика (720p/480p), 2 — Максимальное. */
    public static final String KEY_LINK_QUALITY = "linkAssistantQuality";
    public static final int LINK_QUALITY_AUTO_1080 = 0;
    public static final int LINK_QUALITY_SAVER_720 = 1;
    public static final int LINK_QUALITY_MAX = 2;
    /** Показывать чип «Отправить как аудио/музыку» в предпросмотре и быстрых действиях. */
    public static final String KEY_LINK_AUDIO_CHIP = "linkAssistantAudioChip";
    /** Формат отправки по умолчанию: 0 — медиа (видео/фото), 1 — только звук (MP3/M4A). */
    public static final String KEY_LINK_DEFAULT_FORMAT = "linkAssistantFormat";
    public static final int LINK_FORMAT_MEDIA = 0;
    public static final int LINK_FORMAT_AUDIO = 1;
    /** Входящие ссылки в чате: кнопка «⬇ Смотреть тут» у пузыря сообщения для просмотра во встроенном плеере. */
    public static final String KEY_LINK_INCOMING_WATCH = "linkAssistantIncomingWatch";
    /** Показывать кнопку «⬇ Смотреть тут» также и на собственных отправленных ссылках. */
    public static final String KEY_LINK_INCOMING_OUTGOING = "linkAssistantIncomingOnOut";
    /** Призрак: автоматически отправлять прочтение чата при отправке своего ответа в этот чат. */
    public static final String KEY_GHOST_READ_ON_REPLY = "ghostReadOnReply";
    /** Фоновый шум (Ambience / Soundboard) для голосовых, кружочков и звонков. */
    public static final String KEY_VOICE_AMBIENCE = "voiceAmbience";
    public static final String KEY_VOICE_AMBIENCE_LEVEL = "voiceAmbienceLevel";
    public static final String KEY_VOICE_AMBIENCE_DUCK = "voiceAmbienceDuck";
    public static final String KEY_VOICE_GATE = "voiceChangerGate";
    public static final String KEY_VOICE_FORMANT = "voiceChangerFormant";
    public static final String KEY_VOICE_ECHO = "voiceChangerEcho";
    public static final String KEY_VOICE_STUDIO_MIX = "voiceStudioMix";
    public static final String KEY_VOICE_STUDIO_DRIVE = "voiceStudioDrive";
    public static final String KEY_VOICE_STUDIO_ROBOT = "voiceStudioRobot";
    public static final String KEY_VOICE_GAIN_DB = "voiceGainDb"; // custom slot
    public static final String KEY_VOICE_GAIN_CLEAR_DB = "voiceGainClearDb";
    public static final String KEY_VOICE_GAIN_LOUD_DB = "voiceGainLoudDb";
    public static final String KEY_VOICE_GAIN_BATTLE_DB = "voiceGainBattleDb";
    public static final String KEY_VOICE_GAIN_OVERLOAD_DB = "voiceGainOverloadDb";
    public static final String KEY_VOICE_GAIN_CLEAR_DRIVE = "voiceGainClearDrive";
    public static final String KEY_VOICE_GAIN_LOUD_DRIVE = "voiceGainLoudDrive";
    public static final String KEY_VOICE_GAIN_BATTLE_DRIVE = "voiceGainBattleDrive";
    public static final String KEY_VOICE_GAIN_OVERLOAD_DRIVE = "voiceGainOverloadDrive";
    public static final String KEY_VOICE_GAIN_CUSTOM_DRIVE = "voiceGainCustomDrive";
    public static final String KEY_VOICE_GAIN_PRESET = "voiceGainPreset";
    public static final int VOICE_GAIN_OFF = 0;
    public static final int VOICE_GAIN_CLEAR = 1;
    public static final int VOICE_GAIN_LOUD = 2;
    public static final int VOICE_GAIN_BATTLE = 3;
    public static final int VOICE_GAIN_CUSTOM = 4;
    public static final int VOICE_GAIN_OVERLOAD = 5;
    public static final int VOICE_GAIN_MAX_DB = 60;

    /** заголовок по центру */
    public static final String KEY_TITLE_CENTER = "titleCenter";
    /** мини-аватарки отправителей в списке чатов */
    public static final String KEY_DIALOG_SENDER_AVATARS = "dialogSenderAvatars";
    public static final String KEY_DIALOG_SENDER_AVATAR_POSITION = "dialogSenderAvatarPosition";
    public static final int SENDER_AVATAR_INLINE = 0;
    public static final int SENDER_AVATAR_BOTTOM = 1;
    public static final int SENDER_AVATAR_TOP = 2;
    public static final int SENDER_AVATAR_BEFORE_NAME = 3;
    public static final int SENDER_AVATAR_AFTER_NAME = 4;
    /** всегда показывать галочку «Удалить у всех» */
    public static final String KEY_FORCE_DELETE_FOR_ALL = "forceDeleteForAll";
    /** удалённые пересылать от своего лица, без «переслано от» */
    public static final String KEY_RESEND_AS_MINE = "resendDeletedAsMine";
    /** пункты «отправить удалёнку» в меню сообщения */
    public static final String KEY_RESEND_MENU = "resendDeletedMenu";
    /** одноразовые медиа тоже можно переслать от своего лица */
    public static final String KEY_RESEND_ONCE = "resendOnceMedia";
    /** спрашивать чат перед отправкой удалёнки */
    public static final String KEY_RESEND_ASK_CHAT = "resendAskChat";
    /** подписывать копию именем автора исходного сообщения */
    public static final String KEY_COPY_SIGN_AUTHOR = "copySignAuthor";
    /** расшифровка голосовых на устройстве (своя, а не серверная Telegram) */
    public static final String KEY_LOCAL_VOICE_TRANSCRIPTION = "localVoiceTranscription";

    /** блокировать поле ввода, пока в чат идёт пересылка */
    public static final String KEY_FORWARD_LOCK = "forwardLockInput";
    /** вибрация/звук по окончании пересылки */
    public static final String KEY_FORWARD_DONE_ALERT = "forwardDoneAlert";
    /** треки пересылаются без автора и без подписи */
    public static final String KEY_MUSIC_FORWARD_CLEAN = "musicForwardClean";
    /** узнавать исполнителя из названия трека, когда тег пуст */
    public static final String KEY_MUSIC_SMART_ARTIST = "musicSmartArtist";

    // --- анимация набора текста (лёгкие transform-анимации без перерисовки glyph-ов) ---
    public static final String KEY_INPUT_ANIMATION = "inputAnimation";
    public static final String KEY_INPUT_ANIMATION_SAVED = "inputAnimationSaved";
    public static final String KEY_INPUT_ANIMATION_SPEED = "inputAnimationSpeed";
    public static final String KEY_INPUT_ANIMATION_INTENSITY = "inputAnimationIntensity";
    public static final String KEY_INPUT_ANIMATION_HAPTIC = "inputAnimationHaptic";

    /** Плавный вход в чат: проявление + лёгкий зум вместо чистого выезда. По умолчанию выключен. */
    public static final String KEY_CHAT_ENTER_ANIM = "chatEnterAnim";
    public static final String KEY_CHAT_ENTER_STYLE = "chatEnterStyle";
    public static final int CHAT_ENTER_DEPTH_CASCADE = 0;
    public static final int CHAT_ENTER_SPRING_ZOOM = 1;
    public static final int CHAT_ENTER_VERTICAL_FLOW = 2;
    public static final int CHAT_ENTER_BUBBLE_WAVE = 3;
    public static boolean isChatEnterAnim() { return getBool(KEY_CHAT_ENTER_ANIM, false); }
    public static void setChatEnterAnim(boolean value) { setBool(KEY_CHAT_ENTER_ANIM, value); }
    public static int getChatEnterStyle() { return Math.max(0, Math.min(3, getIntCached(KEY_CHAT_ENTER_STYLE, CHAT_ENTER_DEPTH_CASCADE))); }
    public static void setChatEnterStyle(int style) { setIntValue(KEY_CHAT_ENTER_STYLE, Math.max(0, Math.min(3, style))); }
    public static final String KEY_TYPING_BLUR = "typingBlur";
    public static final String KEY_TYPING_BLUR_RADIUS = "typingBlurRadius";
    public static final String KEY_TYPING_DELETE = "typingDeleteAnim";
    public static final String KEY_TYPING_DELETE_STYLE = "typingDeleteStyle";
    public static final String KEY_TYPING_DELETE_COUNT = "typingDeleteCount";
    public static final String KEY_TYPING_DELETE_SPEED = "typingDeleteSpeed";
    public static final String KEY_TYPING_DELETE_SPREAD = "typingDeleteSpread";
    public static final String KEY_TYPING_DELETE_SIZE = "typingDeleteSize";
    public static final String KEY_TYPING_CURSOR = "typingCursorSmooth";
    public static final String KEY_TYPING_CURSOR_SPEED = "typingCursorSpeed";
    public static final String KEY_TYPING_CURSOR_WIDTH = "typingCursorWidth";
    public static final String KEY_TYPING_CURSOR_LIQUID = "typingCursorLiquid";
    public static final String KEY_TYPING_CURSOR_LIQUID_SCALE = "typingCursorLiquidScale";
    public static final String KEY_TYPING_SELECTION = "typingSelectionLiquid";
    public static final String KEY_TYPING_IGNORE_SPACES = "typingIgnoreSpaces";
    public static final String KEY_TYPING_ALL_LINES = "typingAnimateAllLines";
    public static final int DELETE_PARTICLE_DUST = 0;
    public static final int DELETE_PARTICLE_SPARKS = 1;
    public static final int DELETE_PARTICLE_SNOW = 2;
    public static final int DELETE_PARTICLE_PETALS = 3;
    public static final int DELETE_PARTICLE_LETTERS = 4;
    public static final int INPUT_ANIM_NONE = 0;
    public static final int INPUT_ANIM_FADE = 1;
    public static final int INPUT_ANIM_POP = 2;
    public static final int INPUT_ANIM_SLIDE = 3;
    public static final int INPUT_ANIM_RISE = 4;
    public static final int INPUT_ANIM_BOUNCE = 5;
    public static final int INPUT_ANIM_SHAKE = 6;
    public static final int INPUT_ANIM_COUNT = 7;

    // --- сохранение медиа удалённых сообщений ---
    public static final String DEFAULT_MEDIA_FOLDER = "Pengram";
    public static final String DEFAULT_MEDIA_PATTERN = "deleted_{date}_{chat}_{id}";
    public static boolean saveDeletedMedia = false;
    public static String mediaFolder = DEFAULT_MEDIA_FOLDER;
    public static String mediaPattern = DEFAULT_MEDIA_PATTERN;

    // --- приватность локально ---
    public static boolean hidePhoneNumber = false;

    // --- история: дополнительно ---
    public static boolean saveInBots = true;
    public static boolean saveReadDate = true;
    public static boolean saveLastOnline = true;
    public static volatile int voiceChangerMode;
    public static int voiceChangerPitch;
    public static int speedBoost = 1; // BOOST_FAST
    public static int mediaMaxSizeMb = 1024;   // 0 = без лимита
    public static int historyKeepDays = 0;      // 0 = хранить всегда; удаление — только явный выбор
    /** сколько записей истории держать максимум; 0 = без лимита */
    public static int historyMaxEntries = 0;     // no silent FIFO eviction by default

    // --- скрытие кнопок ---
    public static boolean hideMenuNewGroup = false;
    public static boolean hideMenuSavedMessages = false;
    public static boolean hideMenuSettings = false;
    public static boolean hideMenuTheme = false;
    public static boolean hideChatSearch = false;
    public static boolean hideChatTranslate = false;
    public static boolean hideChatClearHistory = true;
    public static boolean hideChatWallpaper = false;
    public static boolean hideChatShortcut = false;
    public static boolean hideChatReport = false;
    public static boolean hideChatCall = false;
    public static boolean hideChatAutoDelete = false;
    /** пункт «Поделиться моим номером» в меню личного чата; по умолчанию скрыт */
    public static boolean hideChatShareMyNumber = true;

    // --- удалённые прямо в чате ---
    public static final int MARK_NONE = 0;
    public static final int MARK_TRASH = 1;
    public static final int MARK_CROSS = 2;
    public static final int MARK_EYE = 3;
    public static final int MARK_FIRE = 4;

    // --- метка изменённых сообщений ---
    public static final int MARK_EDIT_NONE = 0;
    public static final int MARK_EDIT_PENCIL = 1;
    public static final int MARK_EDIT_CLOCK = 2;
    public static final int MARK_EDIT_DOT = 3;
    public static final int MARK_EDIT_HIDDEN = 4;

    /** оставлять удалённые сообщения в чате (помечать, а не удалять) */
    public static final String KEY_KEEP_DELETED = "keepDeletedInChat";
    /** делать удалённые полупрозрачными */
    public static final String KEY_FADE_DELETED = "fadeDeleted";
    /** метка у изменённых сообщений */
    public static final String KEY_MARK_EDITED = "markEdited";
    /** галочка «сохранить у себя» включена по умолчанию */
    public static final String KEY_SAVE_FOR_MYSELF_DEFAULT = "saveForMyselfDefault";
    /** показывать подсказку «сохранить у себя» в меню удаления */
    public static final String KEY_SAVE_FOR_MYSELF_SHOW = "saveForMyselfShow";

    /** подклеивать текст удалённого сообщения цитатой при ответе в личке */
    public static final String KEY_DELETED_REPLY_QUOTE = "deletedReplyQuote";
    /** подписывать такую цитату именем автора */
    public static final String KEY_DELETED_REPLY_SIGN = "deletedReplySign";

    // --- призрак ---
    public static final String KEY_GHOST_AUTO_OFFLINE = "ghostAutoOffline";
    public static final String KEY_GHOST_STORIES_WARN = "ghostStoriesWarn";
    public static final String KEY_GHOST_SEND_DELAY = "ghostSendDelay";
    public static final String KEY_GHOST_DONT_SEND_REACTIONS = "ghostDontSendReactions";
    public static final String KEY_GHOST_DONT_SEND_VOICE_READ = "ghostDontSendVoiceRead";

    // --- полезные функции ---
    public static final String KEY_BACKGROUND_MODE = "backgroundMode";
    public static final String KEY_BACKGROUND_SILENT = "backgroundSilentIcon";
    public static final String KEY_PREMIUM_STATUS = "localPremiumStatus";

    // --- основное ---
    /** не округлять числа (1 234 567 вместо 1,2M) */
    public static final String KEY_NO_ROUNDING = "noNumberRounding";
    /** показывать время с секундами */
    public static final String KEY_TIME_SECONDS = "timeWithSeconds";
    /** вибрация внутри приложения */
    public static final String KEY_VIBRATION = "inAppVibration";
    /** фильтр Zalgo-символов */
    public static final String KEY_ZALGO = "zalgoFilter";
    /** прятать рекламные (sponsored) сообщения в каналах и ботах */
    public static final String KEY_HIDE_SPONSORED = "hideSponsoredMessages";

    // --- вкладки главного экрана ---
    public static final String KEY_TAB_CONTACTS = "hideTabContacts";
    public static final String KEY_TAB_CALLS = "hideTabCalls";
    public static final String KEY_TAB_SETTINGS = "hideTabSettings";
    public static final String KEY_TAB_PROFILE = "hideTabProfile";
    public static final String KEY_MENU_CONTACTS = "hideMenuContacts";
    public static final String KEY_MENU_CALLS = "hideMenuCalls";
    public static final String KEY_MENU_GHOST = "hideMenuGhost";
    public static final String KEY_MENU_PENGRAM = "hideMenuPengram";

    public static int deletedMark = MARK_TRASH;
    public static int editedMark = MARK_EDIT_PENCIL;

    // кеши читаются из каждого кадра отрисовки чата, поэтому они без блокировок
    private static final java.util.concurrent.ConcurrentHashMap<String, Boolean> boolCache = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<String, Integer> intCache = new java.util.concurrent.ConcurrentHashMap<>();

    /** Подписчики на изменения настроек: живые превью и полоса шапки
     * обновляются в момент записи (putInt/putBoolean/putString — единственные
     * воронки записи), а не после перезахода в настройки. */
    public interface ChangeListener {
        void onConfigChanged(String key);
    }

    private static final java.util.ArrayList<ChangeListener> changeListeners = new java.util.ArrayList<>();

    public static void addChangeListener(ChangeListener listener) {
        if (listener == null) {
            return;
        }
        synchronized (changeListeners) {
            if (!changeListeners.contains(listener)) {
                changeListeners.add(listener);
            }
        }
    }

    public static void removeChangeListener(ChangeListener listener) {
        synchronized (changeListeners) {
            changeListeners.remove(listener);
        }
    }

    /** Контракт: слушатели всегда на главном потоке, как и все вьюхи. */
    private static void notifyConfigChanged(String key) {
        final ChangeListener[] snapshot;
        synchronized (changeListeners) {
            if (changeListeners.isEmpty()) {
                return;
            }
            snapshot = changeListeners.toArray(new ChangeListener[0]);
        }
        final Runnable dispatch = () -> {
            for (ChangeListener listener : snapshot) {
                try {
                    listener.onConfigChanged(key);
                } catch (Throwable ignore) {
                }
            }
        };
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            dispatch.run();
        } else {
            AndroidUtilities.runOnUIThread(dispatch);
        }
    }
    /** сами настройки открываем один раз, а не на каждый getBool */
    private static volatile SharedPreferences prefsCache;

    /** Isolated, in-memory layout changes. Only keys used by the visual editor
     * are deferred; unrelated app settings continue to work normally. */
    public static final class VisualDraft {
        private final java.util.LinkedHashMap<String, Object> changes = new java.util.LinkedHashMap<>();
        private boolean finished;

        private VisualDraft() { }

        /** Return false without discarding the draft if preferences cannot be saved. */
        public boolean save() {
            if (finished || visualDraft != this) return false;
            SharedPreferences p = prefs();
            if (p == null) return false;
            SharedPreferences.Editor editor = p.edit();
            for (java.util.Map.Entry<String, Object> entry : changes.entrySet()) {
                Object value = entry.getValue();
                if (value instanceof Boolean) editor.putBoolean(entry.getKey(), (Boolean) value);
                else if (value instanceof Integer) editor.putInt(entry.getKey(), (Integer) value);
                else if (value instanceof String) editor.putString(entry.getKey(), (String) value);
            }
            // Never close the editor or update live fields when storage failed.
            if (!editor.commit()) return false;
            finished = true;
            visualDraft = null;
            // Only now expose staged layout fields to the live Telegram UI.
            final boolean fontChanged = changes.containsKey("appFont");
            for (java.util.Map.Entry<String, Object> entry : changes.entrySet()) {
                String key = entry.getKey();
                Object value = entry.getValue();
                if (key.equals("titleMode")) titleMode = (Integer) value;
                else if (key.equals("titleCustom")) titleCustom = (String) value;
                else if (key.equals("deletedMark")) deletedMark = (Integer) value;
                else if (key.equals("appFont")) appFont = (Integer) value;
                else if (key.equals("chatMenuPosition")) chatMenuPosition = (Integer) value;
                else if (key.equals("chatMenuEnabled")) chatMenuEnabled = (Boolean) value;
                else if (key.equals("hideMenuTheme")) hideMenuTheme = (Boolean) value;
                else if (key.equals("hideMenuNewGroup")) hideMenuNewGroup = (Boolean) value;
                else if (key.equals("hideMenuSavedMessages")) hideMenuSavedMessages = (Boolean) value;
                else if (key.equals("hideMenuSettings")) hideMenuSettings = (Boolean) value;
                boolCache.remove(key);
                intCache.remove(key);
            }
            if (fontChanged) {
                PengramFontRuntime.onFontChanged();
            }
            for (java.util.Map.Entry<String, Object> entry : changes.entrySet()) {
                notifyConfigChanged(entry.getKey());
            }
            return true;
        }

        public void discard() {
            if (finished || visualDraft != this) return;
            finished = true;
            visualDraft = null;
            // No global fields or SharedPreferences were changed by staged edits.
        }
    }

    private static VisualDraft visualDraft;

    public static VisualDraft beginVisualDraft() {
        init();
        if (visualDraft != null) return visualDraft;
        return visualDraft = new VisualDraft();
    }

    private static boolean visualKey(String key) {
        return key.startsWith("md3") || key.startsWith("hideTab")
                || key.startsWith("settingsHidden_") || key.startsWith("chatItemHidden_")
                || key.startsWith("chatItemPlace_") || key.startsWith("hideMenu")
                || key.equals("hideWriteButton") || key.equals("hideStories")
                || key.equals("dialogSenderAvatars") || key.equals("dialogSenderAvatarPosition")
                || key.equals("quoteShowName") || key.equals("quoteShowAvatar")
                || key.equals("titleCenter") || key.equals("titleMode")
                || key.equals("titleCustom") || key.equals("deletedMark")
                || key.equals("groupAvatarPos") || key.equals("dialogAvatarShape")
                || key.equals("playerStyle") || key.equals("playerBg")
                || key.equals("coverShape") || key.equals("appFont")
                || key.equals("chatMenuEnabled") || key.equals("chatMenuPosition")
                || key.equals("settingsOrder") || key.equals("settingsOrderVersion")
                || key.equals("chatItemsOrder") || key.equals("menuOrder");
    }

    private static boolean stageVisual(String key, Object value) {
        if (visualDraft == null || !visualKey(key)
                || android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) return false;
        visualDraft.changes.put(key, value);
        return true;
    }

    // Draft reads must be opt-in. The live Telegram UI shares the main thread
    // with the editor; checking only Looper would leak unsaved edits into chats.
    private static int visualPreviewDepth;

    public static void beginVisualPreviewRead() {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) visualPreviewDepth++;
    }

    public static void endVisualPreviewRead() {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            visualPreviewDepth = Math.max(0, visualPreviewDepth - 1);
        }
    }

    public static void withVisualPreview(Runnable render) {
        beginVisualPreviewRead();
        try { render.run(); } finally { endVisualPreviewRead(); }
    }

    /** True only inside the sample editor's scoped draw/measure callbacks. */
    public static boolean isVisualPreviewRead() {
        return visualDraft != null && visualPreviewDepth > 0
                && android.os.Looper.myLooper() == android.os.Looper.getMainLooper();
    }

    private static Object pendingVisual(String key) {
        return visualDraft != null && visualPreviewDepth > 0
                && android.os.Looper.myLooper() == android.os.Looper.getMainLooper()
                ? visualDraft.changes.get(key) : null;
    }

    private static String visualString(String key) {
        Object value = pendingVisual(key);
        if (value instanceof String) return (String) value;
        SharedPreferences p = prefs();
        return p == null ? "" : p.getString(key, "");
    }

    /**
     * Чтение числовой настройки без похода в SharedPreferences.
     * Настройки читаются в анимациях по многу раз за кадр, поэтому держим их в памяти.
     */
    public static int getIntCached(String key, int def) {
        init();
        Object pending = pendingVisual(key);
        if (pending instanceof Integer) return (Integer) pending;
        final Integer cached = intCache.get(key);
        if (cached != null) {
            return cached;
        }
        final SharedPreferences p = prefs();
        final int value = p != null ? p.getInt(key, def) : def;
        intCache.put(key, value);
        return value;
    }

    public static boolean getBool(String key, boolean def) {
        init();
        Object pending = pendingVisual(key);
        if (pending instanceof Boolean) return (Boolean) pending;
        final Boolean cached = boolCache.get(key);
        if (cached != null) {
            return cached;
        }
        final SharedPreferences p = prefs();
        final boolean value = p != null ? p.getBoolean(key, def) : def;
        boolCache.put(key, value);
        return value;
    }

    public static void setIntValue(String key, int value) {
        init();
        // Кэш ведёт putInt: предварительная запись сюда делала «старое»
        // значение равным новому, и notifyConfigChanged никогда не срабатывал
        // для всех сеттеров через setIntValue (стиль островка и пр.) —
        // живые превью обновлялись только после перезахода.
        putInt(key, value);
    }

    public static void setBool(String key, boolean value) {
        init();
        // Кэш ведёт putBoolean (та же причина, что в setIntValue): иначе
        // уведомления подписчикам о смене настройки не уходят никогда.
        putBoolean(key, value);
        if (KEY_ANTICRASH.equals(key)) {
            PengramAntiCrash.invalidateEnabled();   // его читают в onDraw, там свой кэш
        }
        if (KEY_TITLE_CENTER.equals(key)) {
            org.telegram.ui.ActionBar.ActionBar.refreshPengramTitleAlignment();
        }
    }

    public static boolean toggle(String key, boolean def) {
        final boolean value = !getBool(key, def);
        setBool(key, value);
        return value;
    }

    public static boolean isKeepingDeletedInChat() { return isSavingDeleted(); }
    public static boolean isKeepingDeletedInChat(int account) { return isSavingDeleted(account); }
    public static boolean isFadingDeleted() { return getBool(KEY_FADE_DELETED, true); }
    /** ответ на удалённое в личке уходит с цитатой самого удалённого текста */
    public static boolean isDeletedReplyQuote() {
        return (isSavingDeleted() || PengramLocalKeep.keepDeletedMessages()) && getBool(KEY_DELETED_REPLY_QUOTE, true);
    }
    /** и эта цитата подписана именем автора */
    public static boolean isDeletedReplySigned() { return isDeletedReplyQuote() && getBool(KEY_DELETED_REPLY_SIGN, true); }
    public static final String KEY_EDIT_HISTORY_MARK = "editHistoryOpenMark";
    public static final String KEY_EDIT_HISTORY_MENU = "editHistoryOpenMenu";
    public static boolean isEditHistoryMarkEnabled() { return true; }
    public static boolean isEditHistoryMenuEnabled() { return true; }
    public static boolean isMarkingEdited() {
        final int m = getEditedMark();
        return m == MARK_EDIT_PENCIL || m == MARK_EDIT_CLOCK || m == MARK_EDIT_DOT;
    }
    public static boolean isSaveForMyselfDefault() { return getBool(KEY_SAVE_FOR_MYSELF_DEFAULT, false); }
    public static boolean isSaveForMyselfVisible() { return getBool(KEY_SAVE_FOR_MYSELF_SHOW, true); }

    public static boolean isGhostAutoOffline() { return isGhostMode() && getGhostOption(UserConfig.selectedAccount, "autoOffline"); }
    public static boolean isGhostStoriesWarn() { return getGhostOption(UserConfig.selectedAccount, "storiesWarn"); }
    public static boolean isGhostSendDelay() { return isGhostMode() && getGhostOption(UserConfig.selectedAccount, "sendDelay"); }
    public static boolean isNotSendingReactionsRead() { return isGhostMode() && getGhostOption(UserConfig.selectedAccount, "dontSendReactions"); }
    public static boolean isNotSendingVoiceRead() { return isGhostMode() && getGhostOption(UserConfig.selectedAccount, "dontSendVoiceRead"); }

    public static boolean isNoRounding() { return getBool(KEY_NO_ROUNDING, false); }
    public static boolean isTimeWithSeconds() { return getBool(KEY_TIME_SECONDS, false); }
    public static boolean isVibrationEnabled() { return getBool(KEY_VIBRATION, true); }

    public static final String KEY_SERVICE_JOIN_LEAVE_PROFILE = "serviceJoinLeaveProfile";
    public static boolean isServiceJoinLeaveProfileOpen() {
        return getBool(KEY_SERVICE_JOIN_LEAVE_PROFILE, true);
    }
    public static void setServiceJoinLeaveProfileOpen(boolean enabled) {
        setBool(KEY_SERVICE_JOIN_LEAVE_PROFILE, enabled);
    }

    public static final String KEY_AVATAR_SHAPE = "dialogAvatarShape";
    public static final int AVATAR_SHAPE_CIRCLE = 0;
    public static final int AVATAR_SHAPE_SQUIRCLE = 1;
    public static final int AVATAR_SHAPE_SOFT_SQUARE = 2;
    public static final int AVATAR_SHAPE_HEXAGON = 3;
    public static final int AVATAR_SHAPE_COUNT = 4;

    public static final int DIALOG_AVATAR_CIRCLE = AVATAR_SHAPE_CIRCLE;
    public static final int DIALOG_AVATAR_ROUNDED = AVATAR_SHAPE_SQUIRCLE;
    public static final int DIALOG_AVATAR_SQUIRCLE = AVATAR_SHAPE_SQUIRCLE;
    public static final int DIALOG_AVATAR_SQUARE = AVATAR_SHAPE_SOFT_SQUARE;
    public static final int DIALOG_AVATAR_SOFT_SQUARE = AVATAR_SHAPE_SOFT_SQUARE;
    public static final int DIALOG_AVATAR_HEXAGON = AVATAR_SHAPE_HEXAGON;
    public static final int DIALOG_AVATAR_COUNT = AVATAR_SHAPE_COUNT;

    /** единая форма аватарок по всему приложению */
    public static int getAvatarShape() {
        Object draft = pendingVisual(KEY_AVATAR_SHAPE);
        final int value = draft instanceof Number ? ((Number) draft).intValue()
                : getIntCached(KEY_AVATAR_SHAPE, AVATAR_SHAPE_CIRCLE);
        return value < 0 || value >= AVATAR_SHAPE_COUNT ? AVATAR_SHAPE_CIRCLE : value;
    }

    public static void setAvatarShape(int value) {
        putInt(KEY_AVATAR_SHAPE, value < 0 || value >= AVATAR_SHAPE_COUNT ? AVATAR_SHAPE_CIRCLE : value);
    }

    public static int getDialogAvatarShape() {
        return getAvatarShape();
    }

    public static void setDialogAvatarShape(int value) {
        setAvatarShape(value);
    }

    public static int getDialogAvatarShapeName(int value) {
        switch (value) {
            case AVATAR_SHAPE_SQUIRCLE: return org.telegram.messenger.R.string.PengramAvatarShapeSquircle;
            case AVATAR_SHAPE_SOFT_SQUARE: return org.telegram.messenger.R.string.PengramAvatarShapeSoftSquare;
            case AVATAR_SHAPE_HEXAGON: return org.telegram.messenger.R.string.PengramAvatarShapeHexagon;
            case AVATAR_SHAPE_CIRCLE:
            default: return org.telegram.messenger.R.string.PengramAvatarShapeCircle;
        }
    }

    public static int getDialogAvatarShapeShortName(int value) {
        switch (value) {
            case AVATAR_SHAPE_SQUIRCLE: return org.telegram.messenger.R.string.PengramAvatarShapeSquircleShort;
            case AVATAR_SHAPE_SOFT_SQUARE: return org.telegram.messenger.R.string.PengramAvatarShapeSoftSquareShort;
            case AVATAR_SHAPE_HEXAGON: return org.telegram.messenger.R.string.PengramAvatarShapeHexagonShort;
            case AVATAR_SHAPE_CIRCLE:
            default: return org.telegram.messenger.R.string.PengramAvatarShapeCircle;
        }
    }

    /** радиус аватарок для потребителей roundRadius (>0 сохраняет активный контур PengramAvatarShape) */
    public static int dialogAvatarRadius(int defaultRadius) {
        switch (getAvatarShape()) {
            case AVATAR_SHAPE_SOFT_SQUARE: return Math.max(AndroidUtilities.dp(4), Math.min(defaultRadius, AndroidUtilities.dp(13)));
            default: return defaultRadius;
        }
    }

    // ------------------------------------------------------------ галочки и онлайн-индикатор

    public static final String KEY_CHECKMARK_STYLE = "checkmarkStyle";
    public static final int CHECKMARK_STANDARD = 0;
    public static final int CHECKMARK_IOS_ROUNDED = 1;
    public static final int CHECKMARK_DOUBLE_DOTS = 2;
    public static final int CHECKMARK_OUTLINE_FILL = 3;
    public static final int CHECKMARK_MINIMAL = 4;
    public static final int CHECKMARK_STYLE_COUNT = 5;

    public static int getCheckmarkStyle() {
        final int v = getIntCached(KEY_CHECKMARK_STYLE, CHECKMARK_STANDARD);
        return v < 0 || v >= CHECKMARK_STYLE_COUNT ? CHECKMARK_STANDARD : v;
    }

    public static void setCheckmarkStyle(int value) {
        putInt(KEY_CHECKMARK_STYLE, value < 0 || value >= CHECKMARK_STYLE_COUNT ? CHECKMARK_STANDARD : value);
    }

    public static int getCheckmarkStyleName(int value) {
        switch (value) {
            case CHECKMARK_IOS_ROUNDED: return org.telegram.messenger.R.string.PengramCheckmarkIosRounded;
            case CHECKMARK_DOUBLE_DOTS: return org.telegram.messenger.R.string.PengramCheckmarkDoubleDots;
            case CHECKMARK_OUTLINE_FILL: return org.telegram.messenger.R.string.PengramCheckmarkOutlineFill;
            case CHECKMARK_MINIMAL: return org.telegram.messenger.R.string.PengramCheckmarkMinimal;
            case CHECKMARK_STANDARD:
            default: return org.telegram.messenger.R.string.PengramCheckmarkStandard;
        }
    }

    public static final String KEY_ONLINE_STYLE = "onlineBadgeStyle";
    public static final int ONLINE_STANDARD = 0;
    public static final int ONLINE_RING = 1;
    public static final int ONLINE_CAPSULE = 2;
    public static final int ONLINE_DIAMOND = 3;
    public static final int ONLINE_PULSE = 4;
    public static final int ONLINE_STYLE_COUNT = 5;

    public static int getOnlineBadgeStyle() {
        final int v = getIntCached(KEY_ONLINE_STYLE, ONLINE_STANDARD);
        return v < 0 || v >= ONLINE_STYLE_COUNT ? ONLINE_STANDARD : v;
    }

    public static void setOnlineBadgeStyle(int value) {
        putInt(KEY_ONLINE_STYLE, value < 0 || value >= ONLINE_STYLE_COUNT ? ONLINE_STANDARD : value);
    }

    public static int getOnlineBadgeStyleName(int value) {
        switch (value) {
            case ONLINE_RING: return org.telegram.messenger.R.string.PengramOnlineRing;
            case ONLINE_CAPSULE: return org.telegram.messenger.R.string.PengramOnlineCapsule;
            case ONLINE_DIAMOND: return org.telegram.messenger.R.string.PengramOnlineDiamond;
            case ONLINE_PULSE: return org.telegram.messenger.R.string.PengramOnlinePulse;
            case ONLINE_STANDARD:
            default: return org.telegram.messenger.R.string.PengramOnlineStandard;
        }
    }

    // ------------------------------------------------------------ Bubble Studio

    public static final String KEY_BUBBLE_GLASS = "bubbleGlassEnabled";
    public static final String KEY_BUBBLE_GLASS_OPACITY = "bubbleGlassOpacity";
    public static final String KEY_BUBBLE_WALLPAPER_TINT = "bubbleWallpaperTint";
    public static final String KEY_BUBBLE_RIM = "bubbleRimEnabled";
    public static final String KEY_BUBBLE_RIM_STRENGTH = "bubbleRimStrength";
    public static final String KEY_BUBBLE_SHADOW_MODE = "bubbleShadowMode";
    public static final String KEY_BUBBLE_SHADOW_STRENGTH = "bubbleShadowStrength";
    public static final String KEY_BUBBLE_INNER_RADIUS = "bubbleInnerRadius";

    public static final int BUBBLE_SHADOW_NONE = 0;
    public static final int BUBBLE_SHADOW_SOFT = 1;
    public static final int BUBBLE_SHADOW_AMBIENT = 2;
    public static final int BUBBLE_SHADOW_GLOW = 3;
    public static final int BUBBLE_SHADOW_COUNT = 4;

    public static boolean isBubbleGlassEnabled() {
        return getBool(KEY_BUBBLE_GLASS, false);
    }

    public static void setBubbleGlassEnabled(boolean enabled) {
        setBool(KEY_BUBBLE_GLASS, enabled);
    }

    public static int getBubbleGlassOpacity() {
        final int v = getIntCached(KEY_BUBBLE_GLASS_OPACITY, 74);
        return Math.max(35, Math.min(95, v));
    }

    public static void setBubbleGlassOpacity(int value) {
        putInt(KEY_BUBBLE_GLASS_OPACITY, Math.max(35, Math.min(95, value)));
    }

    public static int getBubbleWallpaperTint() {
        final int v = getIntCached(KEY_BUBBLE_WALLPAPER_TINT, 35);
        return Math.max(0, Math.min(80, v));
    }

    public static void setBubbleWallpaperTint(int value) {
        putInt(KEY_BUBBLE_WALLPAPER_TINT, Math.max(0, Math.min(80, value)));
    }

    public static boolean isBubbleRimEnabled() {
        return getBool(KEY_BUBBLE_RIM, false);
    }

    public static void setBubbleRimEnabled(boolean enabled) {
        setBool(KEY_BUBBLE_RIM, enabled);
    }

    public static int getBubbleRimStrength() {
        final int v = getIntCached(KEY_BUBBLE_RIM_STRENGTH, 60);
        return Math.max(15, Math.min(100, v));
    }

    public static void setBubbleRimStrength(int value) {
        putInt(KEY_BUBBLE_RIM_STRENGTH, Math.max(15, Math.min(100, value)));
    }

    public static int getBubbleShadowMode() {
        final int v = getIntCached(KEY_BUBBLE_SHADOW_MODE, BUBBLE_SHADOW_SOFT);
        return v < 0 || v >= BUBBLE_SHADOW_COUNT ? BUBBLE_SHADOW_SOFT : v;
    }

    public static void setBubbleShadowMode(int value) {
        putInt(KEY_BUBBLE_SHADOW_MODE, value < 0 || value >= BUBBLE_SHADOW_COUNT ? BUBBLE_SHADOW_SOFT : value);
    }

    public static int getBubbleShadowModeName(int value) {
        switch (value) {
            case BUBBLE_SHADOW_NONE: return org.telegram.messenger.R.string.PengramBubbleShadowNone;
            case BUBBLE_SHADOW_AMBIENT: return org.telegram.messenger.R.string.PengramBubbleShadowAmbient;
            case BUBBLE_SHADOW_GLOW: return org.telegram.messenger.R.string.PengramBubbleShadowGlow;
            case BUBBLE_SHADOW_SOFT:
            default: return org.telegram.messenger.R.string.PengramBubbleShadowSoft;
        }
    }

    public static int getBubbleShadowStrength() {
        final int v = getIntCached(KEY_BUBBLE_SHADOW_STRENGTH, 100);
        return Math.max(20, Math.min(150, v));
    }

    public static void setBubbleShadowStrength(int value) {
        putInt(KEY_BUBBLE_SHADOW_STRENGTH, Math.max(20, Math.min(150, value)));
    }

    /** -1 = Авто (min(6, bubbleRadius)), 0..17 = явный внутренний радиус в dp */
    public static int getBubbleInnerRadius() {
        final int v = getIntCached(KEY_BUBBLE_INNER_RADIUS, -1);
        return v < 0 ? -1 : Math.min(17, v);
    }

    public static void setBubbleInnerRadius(int value) {
        putInt(KEY_BUBBLE_INNER_RADIUS, value < 0 ? -1 : Math.min(17, value));
    }

    public static int resolveBubbleInnerRadiusDp(int outerDp) {
        final int inner = getBubbleInnerRadius();
        return inner < 0 ? Math.min(6, outerDp) : inner;
    }

    public static boolean isBubbleStudioCustom() {
        return isBubbleGlassEnabled()
                || isBubbleRimEnabled()
                || getBubbleShadowMode() != BUBBLE_SHADOW_SOFT
                || getBubbleShadowStrength() != 100
                || getBubbleInnerRadius() >= 0;
    }

    public static int bubbleStudioSignature() {
        int h = isBubbleGlassEnabled() ? (1000 + getBubbleGlassOpacity() * 31 + getBubbleWallpaperTint()) : 0;
        h = h * 31 + (isBubbleRimEnabled() ? (100 + getBubbleRimStrength()) : 0);
        h = h * 31 + getBubbleShadowMode();
        h = h * 31 + getBubbleShadowStrength();
        h = h * 31 + (getBubbleInnerRadius() + 2);
        return h;
    }

    // ------------------------------------------------------------ калькулятор и живой конвертер валют

    public static final String KEY_INLINE_CALC = "inlineCalcEnabled";
    public static final String KEY_INLINE_CURRENCY = "inlineCurrencyEnabled";
    public static final String KEY_CALC_DEFAULT_CURRENCY = "inlineCalcCurrency";
    public static final String KEY_INLINE_ANGLE = "inlineAngleUnit";
    public static final int ANGLE_DEGREES = 0;
    public static final int ANGLE_RADIANS = 1;

    public static final String[] CALC_CURRENCY_CODES = new String[]{
            "AUTO", "RUB", "USD", "EUR", "UAH", "KZT", "BYN",
            "UZS", "GEL", "TRY", "CNY", "GBP", "USDT", "TON", "BTC"
    };

    public static boolean isInlineCalcEnabled() {
        return getBool(KEY_INLINE_CALC, true);
    }

    /** Единица углов инлайн-калькулятора; по умолчанию градусы. */
    public static boolean isInlineAngleDegrees() {
        return getIntCached(KEY_INLINE_ANGLE, ANGLE_DEGREES) == ANGLE_DEGREES;
    }

    public static void setInlineAngleDegrees(boolean degrees) {
        setIntValue(KEY_INLINE_ANGLE, degrees ? ANGLE_DEGREES : ANGLE_RADIANS);
    }

    public static void setInlineCalcEnabled(boolean enabled) {
        setBool(KEY_INLINE_CALC, enabled);
    }

    public static boolean isInlineCurrencyEnabled() {
        return getBool(KEY_INLINE_CURRENCY, true);
    }

    public static void setInlineCurrencyEnabled(boolean enabled) {
        setBool(KEY_INLINE_CURRENCY, enabled);
    }

    private static volatile String cachedCalcDefaultCurrency;

    public static String getCalcDefaultCurrencyPref() {
        final String cached = cachedCalcDefaultCurrency;
        if (cached != null) {
            return cached;
        }
        init();
        final SharedPreferences p = prefs();
        final String v = p == null ? "AUTO" : p.getString(KEY_CALC_DEFAULT_CURRENCY, "AUTO");
        final String normalized = (v == null || v.isEmpty()) ? "AUTO" : v.toUpperCase(java.util.Locale.US);
        cachedCalcDefaultCurrency = normalized;
        return normalized;
    }

    public static void setCalcDefaultCurrencyPref(String code) {
        final String normalized = code == null || code.isEmpty() ? "AUTO" : code.toUpperCase(java.util.Locale.US);
        cachedCalcDefaultCurrency = normalized;
        putString(KEY_CALC_DEFAULT_CURRENCY, normalized);
    }

    public static String resolveCalcDefaultCurrency() {
        final String pref = getCalcDefaultCurrencyPref();
        if (!"AUTO".equals(pref)) {
            return pref;
        }
        try {
            final java.util.Locale loc = LocaleController.getInstance().getCurrentLocale();
            final String lang = loc != null && loc.getLanguage() != null ? loc.getLanguage().toLowerCase(java.util.Locale.US) : "";
            final String country = loc != null && loc.getCountry() != null ? loc.getCountry().toUpperCase(java.util.Locale.US) : "";
            if ("ru".equals(lang) || "RU".equals(country)) return "RUB";
            if ("uk".equals(lang) || "UA".equals(country)) return "UAH";
            if ("kk".equals(lang) || "KZ".equals(country)) return "KZT";
            if ("be".equals(lang) || "BY".equals(country)) return "BYN";
            if ("uz".equals(lang) || "UZ".equals(country)) return "UZS";
            if ("ka".equals(lang) || "GE".equals(country)) return "GEL";
            if ("tr".equals(lang) || "TR".equals(country)) return "TRY";
            if ("zh".equals(lang) || "CN".equals(country)) return "CNY";
            if ("GB".equals(country)) return "GBP";
            if ("DE".equals(country) || "FR".equals(country) || "NL".equals(country)
                    || "ES".equals(country) || "IT".equals(country) || "PT".equals(country)
                    || "AT".equals(country) || "BE".equals(country) || "FI".equals(country)) {
                return "EUR";
            }
        } catch (Throwable ignore) {
        }
        return "RUB";
    }

    // ------------------------------------------------------------ быстрый поиск в сети по префиксу

    public static final String KEY_INLINE_WEB_SEARCH = "inlineWebSearchEnabled";
    public static final String KEY_INLINE_WEB_SEARCH_PREFIX = "inlineWebSearchPrefix";
    public static final String KEY_INLINE_WEB_SEARCH_ENGINE = "inlineWebSearchEngine";
    public static final String KEY_WEB_SEARCH_HISTORY_ENABLED = "webSearchHistoryEnabled";
    private static final String KEY_WEB_SEARCH_RECENT = "lastWebSearchQueries";
    public static final int WEB_SEARCH_RECENT_MAX = 12;

    public static final int WEB_ENGINE_GOOGLE = 0;
    public static final int WEB_ENGINE_YANDEX = 1;
    public static final int WEB_ENGINE_DUCKDUCKGO = 2;
    public static final int WEB_ENGINE_BRAVE = 3;
    public static final int WEB_ENGINE_COUNT = 4;

    public static final String[] WEB_SEARCH_PRESET_PREFIXES = new String[]{
            ".", "?", "??", "!", ";"
    };

    /** По умолчанию СТРОГО выключено (false). */
    public static boolean isInlineWebSearchEnabled() {
        return getBool(KEY_INLINE_WEB_SEARCH, false);
    }

    public static void setInlineWebSearchEnabled(boolean enabled) {
        setBool(KEY_INLINE_WEB_SEARCH, enabled);
    }

    public static String sanitizeWebSearchPrefix(String raw) {
        if (raw == null) {
            return null;
        }
        final String trimmed = raw.trim();
        if (trimmed.isEmpty() || trimmed.length() > 4) {
            return null;
        }
        final char first = trimmed.charAt(0);
        if (first == '/' || first == '@' || first == '#') {
            return null;
        }
        for (int i = 0; i < trimmed.length(); i++) {
            if (Character.isWhitespace(trimmed.charAt(i))) {
                return null;
            }
        }
        return trimmed;
    }

    private static volatile String cachedWebSearchPrefix;

    public static String getInlineWebSearchPrefix() {
        final String cached = cachedWebSearchPrefix;
        if (cached != null) {
            return cached;
        }
        init();
        final SharedPreferences p = prefs();
        final String raw = p == null ? "." : p.getString(KEY_INLINE_WEB_SEARCH_PREFIX, ".");
        final String clean = sanitizeWebSearchPrefix(raw);
        final String resolved = clean != null ? clean : ".";
        cachedWebSearchPrefix = resolved;
        return resolved;
    }

    public static boolean setInlineWebSearchPrefix(String raw) {
        final String clean = sanitizeWebSearchPrefix(raw);
        if (clean == null) {
            return false;
        }
        cachedWebSearchPrefix = clean;
        putString(KEY_INLINE_WEB_SEARCH_PREFIX, clean);
        return true;
    }

    public static int getInlineWebSearchEngine() {
        final int v = getIntCached(KEY_INLINE_WEB_SEARCH_ENGINE, WEB_ENGINE_GOOGLE);
        return v < 0 || v >= WEB_ENGINE_COUNT ? WEB_ENGINE_GOOGLE : v;
    }

    public static void setInlineWebSearchEngine(int engine) {
        final int clamped = engine < 0 || engine >= WEB_ENGINE_COUNT ? WEB_ENGINE_GOOGLE : engine;
        putInt(KEY_INLINE_WEB_SEARCH_ENGINE, clamped);
    }

    public static String getInlineWebSearchEngineName(int engine) {
        switch (engine) {
            case WEB_ENGINE_YANDEX: return "Яндекс";
            case WEB_ENGINE_DUCKDUCKGO: return "DuckDuckGo";
            case WEB_ENGINE_BRAVE: return "Brave Search";
            case WEB_ENGINE_GOOGLE:
            default: return "Google";
        }
    }

    public static boolean isWebSearchHistoryEnabled() {
        return getBool(KEY_WEB_SEARCH_HISTORY_ENABLED, true);
    }

    public static void setWebSearchHistoryEnabled(boolean enabled) {
        setBool(KEY_WEB_SEARCH_HISTORY_ENABLED, enabled);
        if (!enabled) {
            clearRecentWebQueries();
        }
    }

    public static java.util.ArrayList<String> getRecentWebQueries() {
        final java.util.ArrayList<String> out = new java.util.ArrayList<>();
        if (!isWebSearchHistoryEnabled()) {
            return out;
        }
        final String raw = visualString(KEY_WEB_SEARCH_RECENT);
        if (raw == null || raw.isEmpty()) {
            return out;
        }
        for (String line : raw.split("\n")) {
            final String q = line == null ? "" : line.trim();
            if (!q.isEmpty() && !out.contains(q) && out.size() < WEB_SEARCH_RECENT_MAX) {
                out.add(q);
            }
        }
        return out;
    }

    public static void rememberWebQuery(String query) {
        if (!isWebSearchHistoryEnabled() || query == null) {
            return;
        }
        final String clean = query.replace('\n', ' ').replace('\r', ' ').trim();
        if (clean.length() < 2 || clean.length() > 140) {
            return;
        }
        final java.util.ArrayList<String> list = getRecentWebQueries();
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).equalsIgnoreCase(clean)) {
                list.remove(i);
            }
        }
        list.add(0, clean);
        while (list.size() > WEB_SEARCH_RECENT_MAX) {
            list.remove(list.size() - 1);
        }
        saveRecentWebQueries(list);
    }

    public static void removeRecentWebQuery(String query) {
        if (query == null) {
            return;
        }
        final java.util.ArrayList<String> list = getRecentWebQueries();
        boolean changed = false;
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).equalsIgnoreCase(query.trim())) {
                list.remove(i);
                changed = true;
            }
        }
        if (changed) {
            saveRecentWebQueries(list);
        }
    }

    public static void clearRecentWebQueries() {
        putString(KEY_WEB_SEARCH_RECENT, "");
    }

    private static void saveRecentWebQueries(java.util.List<String> list) {
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            final String s = list.get(i);
            if (s == null || s.isEmpty()) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(s);
        }
        putString(KEY_WEB_SEARCH_RECENT, sb.toString());
    }

    // ------------------------------------------------------------ тексты песен

    public static final int LYRICS_SOURCE_AUTO = 0;
    public static final int LYRICS_SOURCE_FILE = 1;
    public static final int LYRICS_SOURCE_LRCLIB = 2;
    public static final int LYRICS_SOURCE_MUSIXMATCH = 3;
    public static final int LYRICS_SOURCE_GENIUS = 4;
    public static final int LYRICS_SOURCE_BETTERLYRICS = 5;
    public static final int LYRICS_SOURCE_COUNT = 6;

    /** откуда брать текст песни */
    public static int getLyricsSource() {
        if (isLyricsAuto()) {
            return LYRICS_SOURCE_AUTO;   // в авто-режиме спрашиваем сразу всех
        }
        final int value = getIntCached("lyricsSource", LYRICS_SOURCE_AUTO);
        return value < 0 || value >= LYRICS_SOURCE_COUNT ? LYRICS_SOURCE_AUTO : value;
    }

    /** выбранный вручную источник (для экрана настроек) */
    public static int getLyricsSourceRaw() {
        final int value = getIntCached("lyricsSource", LYRICS_SOURCE_AUTO);
        return value < 0 || value >= LYRICS_SOURCE_COUNT ? LYRICS_SOURCE_AUTO : value;
    }

    public static void setLyricsSource(int value) {
        putInt("lyricsSource", value < 0 || value >= LYRICS_SOURCE_COUNT ? LYRICS_SOURCE_AUTO : value);
    }

    public static int getLyricsSourceName(int value) {
        switch (value) {
            case LYRICS_SOURCE_FILE: return R.string.PengramLyricsSourceFile;
            case LYRICS_SOURCE_LRCLIB: return R.string.PengramLyricsSourceLrclib;
            case LYRICS_SOURCE_MUSIXMATCH: return R.string.PengramLyricsSourceMusixmatch;
            case LYRICS_SOURCE_GENIUS: return R.string.PengramLyricsSourceGenius;
            case LYRICS_SOURCE_BETTERLYRICS: return R.string.PengramLyricsSourceBetterLyrics;
            default: return R.string.PengramLyricsSourceAuto;
        }
    }

    public static int getLyricsSourceInfo(int value) {
        switch (value) {
            case LYRICS_SOURCE_FILE: return R.string.PengramLyricsSourceFileInfo;
            case LYRICS_SOURCE_LRCLIB: return R.string.PengramLyricsSourceLrclibInfo;
            case LYRICS_SOURCE_MUSIXMATCH: return R.string.PengramLyricsSourceMusixmatchInfo;
            case LYRICS_SOURCE_GENIUS: return R.string.PengramLyricsSourceGeniusInfo;
            case LYRICS_SOURCE_BETTERLYRICS: return R.string.PengramLyricsSourceBetterLyricsInfo;
            default: return R.string.PengramLyricsSourceAutoInfo;
        }
    }

    /** общий сдвиг текста относительно звука, мс (−5000…5000) */
    public static int getLyricsOffset() {
        return Math.max(-5000, Math.min(5000, getIntCached("lyricsOffset", 0)));
    }

    public static void setLyricsOffset(int value) {
        putInt("lyricsOffset", Math.max(-5000, Math.min(5000, value)));
    }

    /** подгонять таймкоды под реальную длительность трека (ускоренные версии) */
    // ------------------------------------------------------- эффекты удаления

    // 17 пунктов включая NONE: убраны почти-дубли Shatter (=Осколки),
    // Dissolve (бледная копия Dust) и Implode (=Портал по ощущению).
    public static final int DELETE_EFFECT_NONE = 0;
    public static final int DELETE_EFFECT_DUST = 1;
    public static final int DELETE_EFFECT_BURN = 2;
    public static final int DELETE_EFFECT_COLLAPSE = 3;
    public static final int DELETE_EFFECT_SLIDE = 4;
    public static final int DELETE_EFFECT_PIXELATE = 5;
    public static final int DELETE_EFFECT_PUZZLE = 6;
    public static final int DELETE_EFFECT_SHARDS = 7;
    public static final int DELETE_EFFECT_TNT = 8;
    public static final int DELETE_EFFECT_PORTAL = 9;
    public static final int DELETE_EFFECT_GHOST = 10;
    public static final int DELETE_EFFECT_GLITCH = 11;
    public static final int DELETE_EFFECT_SWEEP = 12;
    public static final int DELETE_EFFECT_PORTAL_BLOCKS = 13;
    public static final int DELETE_EFFECT_VOXELS = 14;
    public static final int DELETE_EFFECT_PORTAL_GUN = 15;
    public static final int DELETE_EFFECT_VORONOI = 16;
    public static final int DELETE_EFFECT_COUNT = 17;

    public static int getDeleteEffect() {
        // Одноразовая миграция со старой нумерации (было 20 эффектов):
        // выбор пользователя уезжает к ближайшему оставшемуся эффекту —
        // Shatter в Осколки, Dissolve в Пыль, Implode в Портал, — а
        // остальные сдвигаются следом за убранными. Без флага миграция
        // применилась бы повторно уже к новым значениям.
        if (!getBool("deleteEffectMigrated", false)) {
            final int old = getIntCached("deleteEffect", DELETE_EFFECT_DUST);
            putInt("deleteEffect", mapOldDeleteEffect(old));
            putBoolean("deleteEffectMigrated", true);
        }
        final int value = getIntCached("deleteEffect", DELETE_EFFECT_DUST);
        return value < 0 || value >= DELETE_EFFECT_COUNT ? DELETE_EFFECT_DUST : value;
    }

    private static int mapOldDeleteEffect(int old) {
        switch (old) {
            case 3: return DELETE_EFFECT_SHARDS;          // Shatter -> Осколки
            case 4: return DELETE_EFFECT_COLLAPSE;
            case 5: return DELETE_EFFECT_DUST;            // Dissolve -> Пыль
            case 6: return DELETE_EFFECT_SLIDE;
            case 7: return DELETE_EFFECT_PORTAL;          // Implode -> Портал
            case 8: return DELETE_EFFECT_PIXELATE;
            case 9: return DELETE_EFFECT_PUZZLE;
            case 10: return DELETE_EFFECT_SHARDS;
            case 11: return DELETE_EFFECT_TNT;
            case 12: return DELETE_EFFECT_PORTAL;
            case 13: return DELETE_EFFECT_GHOST;
            case 14: return DELETE_EFFECT_GLITCH;
            case 15: return DELETE_EFFECT_SWEEP;
            case 16: return DELETE_EFFECT_PORTAL_BLOCKS;
            case 17: return DELETE_EFFECT_VOXELS;
            case 18: return DELETE_EFFECT_PORTAL_GUN;
            case 19: return DELETE_EFFECT_VORONOI;
            default:
                return old >= 0 && old < DELETE_EFFECT_COUNT ? old : DELETE_EFFECT_DUST;
        }
    }

    public static void setDeleteEffect(int value) {
        putInt("deleteEffect", value < 0 || value >= DELETE_EFFECT_COUNT ? DELETE_EFFECT_DUST : value);
    }

    /** играть эффект и когда сообщение удалил собеседник */
    public static final String KEY_DELETE_EFFECT_INCOMING = "deleteEffectIncoming";

    public static boolean isDeleteEffectIncoming() { return getBool(KEY_DELETE_EFFECT_INCOMING, true); }

    public static int getDeleteEffectName(int value) {
        switch (value) {
            case DELETE_EFFECT_DUST: return org.telegram.messenger.R.string.PengramDeleteEffectDust;
            case DELETE_EFFECT_BURN: return org.telegram.messenger.R.string.PengramDeleteEffectBurn;
            case DELETE_EFFECT_COLLAPSE: return org.telegram.messenger.R.string.PengramDeleteEffectCollapse;
            case DELETE_EFFECT_SLIDE: return org.telegram.messenger.R.string.PengramDeleteEffectSlide;
            case DELETE_EFFECT_PIXELATE: return org.telegram.messenger.R.string.PengramDeleteEffectPixelate;
            case DELETE_EFFECT_PUZZLE: return org.telegram.messenger.R.string.PengramDeleteEffectPuzzle;
            case DELETE_EFFECT_SHARDS: return org.telegram.messenger.R.string.PengramDeleteEffectShards;
            case DELETE_EFFECT_TNT: return org.telegram.messenger.R.string.PengramDeleteEffectTnt;
            case DELETE_EFFECT_PORTAL: return org.telegram.messenger.R.string.PengramDeleteEffectPortal;
            case DELETE_EFFECT_GHOST: return org.telegram.messenger.R.string.PengramDeleteEffectGhost;
            case DELETE_EFFECT_GLITCH: return org.telegram.messenger.R.string.PengramDeleteEffectGlitch;
            case DELETE_EFFECT_SWEEP: return org.telegram.messenger.R.string.PengramDeleteEffectSweep;
            case DELETE_EFFECT_PORTAL_BLOCKS: return org.telegram.messenger.R.string.PengramDeleteEffectPortal2;
            case DELETE_EFFECT_VOXELS: return org.telegram.messenger.R.string.PengramDeleteEffectVoxels;
            case DELETE_EFFECT_PORTAL_GUN: return org.telegram.messenger.R.string.PengramDeleteEffectPortalGun;
            case DELETE_EFFECT_VORONOI: return org.telegram.messenger.R.string.PengramDeleteEffectVoronoi;
            default: return org.telegram.messenger.R.string.PengramDeleteEffectNone;
        }
    }

    public static int getDeleteEffectInfo(int value) {
        switch (value) {
            case DELETE_EFFECT_DUST: return org.telegram.messenger.R.string.PengramDeleteEffectDustInfo;
            case DELETE_EFFECT_BURN: return org.telegram.messenger.R.string.PengramDeleteEffectBurnInfo;
            case DELETE_EFFECT_COLLAPSE: return org.telegram.messenger.R.string.PengramDeleteEffectCollapseInfo;
            case DELETE_EFFECT_SLIDE: return org.telegram.messenger.R.string.PengramDeleteEffectSlideInfo;
            case DELETE_EFFECT_PIXELATE: return org.telegram.messenger.R.string.PengramDeleteEffectPixelateInfo;
            case DELETE_EFFECT_PUZZLE: return org.telegram.messenger.R.string.PengramDeleteEffectPuzzleInfo;
            case DELETE_EFFECT_SHARDS: return org.telegram.messenger.R.string.PengramDeleteEffectShardsInfo;
            case DELETE_EFFECT_TNT: return org.telegram.messenger.R.string.PengramDeleteEffectTntInfo;
            case DELETE_EFFECT_PORTAL: return org.telegram.messenger.R.string.PengramDeleteEffectPortalInfo;
            case DELETE_EFFECT_GHOST: return org.telegram.messenger.R.string.PengramDeleteEffectGhostInfo;
            case DELETE_EFFECT_GLITCH: return org.telegram.messenger.R.string.PengramDeleteEffectGlitchInfo;
            case DELETE_EFFECT_SWEEP: return org.telegram.messenger.R.string.PengramDeleteEffectSweepInfo;
            case DELETE_EFFECT_PORTAL_BLOCKS: return org.telegram.messenger.R.string.PengramDeleteEffectPortal2Info;
            case DELETE_EFFECT_VOXELS: return org.telegram.messenger.R.string.PengramDeleteEffectVoxelsInfo;
            case DELETE_EFFECT_PORTAL_GUN: return org.telegram.messenger.R.string.PengramDeleteEffectPortalGunInfo;
            case DELETE_EFFECT_VORONOI: return org.telegram.messenger.R.string.PengramDeleteEffectVoronoiInfo;
            default: return org.telegram.messenger.R.string.PengramDeleteEffectNoneInfo;
        }
    }

    // ------------------------------------------------------------ антикраш

    /** защита от сообщений, собранных специально чтобы уронить клиент */
    public static final String KEY_HIDE_SHARE_PHONE_OPTION = "hideSharePhoneOption";
    public static final String KEY_SHARE_PHONE_DEFAULT = "sharePhoneDefault";
    public static final String KEY_ANTICRASH_JOURNAL = "antiCrashJournalEnabled";

    public static final String KEY_ANTICRASH = "antiCrash";
    /** показывать плашку на месте обезвреженного куска */
    public static final String KEY_ANTICRASH_MARK = "antiCrashMark";

    public static boolean isAntiCrash() { return getBool(KEY_ANTICRASH, true); }

    public static boolean isAntiCrashMark() { return getBool(KEY_ANTICRASH_MARK, true); }
    public static boolean isAntiCrashJournalEnabled() { return getBool(KEY_ANTICRASH_JOURNAL, false); }
    // ------------------------------------------------------------ мой номер в контактах

    /** номер не уходит никогда — заводское поведение Pengram */
    public static final int SHARE_PHONE_NEVER = 0;
    /** спрашивать галочкой, как в оригинальном клиенте */
    public static final int SHARE_PHONE_ASK = 1;
    /** галочка включена заранее */
    public static final int SHARE_PHONE_ALWAYS = 2;

    public static final String KEY_SHARE_PHONE_MODE = "sharePhoneMode";

    /**
     * Что делать с моим номером при добавлении контакта.
     *
     * По умолчанию — не отдавать. Галочка «показать мой номер» в оригинале
     * стоит прямо над кнопкой «Готово», и нажать её случайно проще простого,
     * а обратно номер уже не заберёшь. Значение читается из старых ключей,
     * если пользователь успел их выставить: прятал галочку — значит «никогда»,
     * включал заранее — значит «всегда».
     */
    public static int getSharePhoneMode() {
        init();
        final SharedPreferences p = prefs();
        if (p == null) {
            return SHARE_PHONE_NEVER;
        }
        if (p.contains(KEY_SHARE_PHONE_MODE)) {
            final int value = p.getInt(KEY_SHARE_PHONE_MODE, SHARE_PHONE_NEVER);
            return value < SHARE_PHONE_NEVER || value > SHARE_PHONE_ALWAYS ? SHARE_PHONE_NEVER : value;
        }
        if (p.getBoolean(KEY_HIDE_SHARE_PHONE_OPTION, false)) {
            return SHARE_PHONE_NEVER;
        }
        if (p.getBoolean(KEY_SHARE_PHONE_DEFAULT, false)) {
            return SHARE_PHONE_ALWAYS;
        }
        if (p.contains(KEY_SHARE_PHONE_DEFAULT) || p.contains(KEY_HIDE_SHARE_PHONE_OPTION)) {
            return SHARE_PHONE_ASK;
        }
        return SHARE_PHONE_NEVER;
    }

    public static void setSharePhoneMode(int mode) {
        setIntValue(KEY_SHARE_PHONE_MODE, mode);
    }

    /** номер нельзя отдать ни при каких нажатиях */
    public static boolean isSharePhoneBlocked() { return getSharePhoneMode() == SHARE_PHONE_NEVER; }

    /** галочка в карточке контакта вообще не показывается */
    public static boolean isSharePhoneOptionHidden() { return getSharePhoneMode() == SHARE_PHONE_NEVER; }

    /** галочка включена заранее */
    public static boolean isSharePhoneDefault() { return getSharePhoneMode() == SHARE_PHONE_ALWAYS; }

    public static int getAntiCrashBlocked() { return getIntCached("antiCrashBlocked", 0); }

    public static String getAntiCrashJournal() { init(); SharedPreferences p = prefs(); return p == null ? "" : p.getString("antiCrashJournal", ""); }

    public static void setAntiCrashJournal(String value) { putString("antiCrashJournal", value == null ? "" : value); }

    public static void setAntiCrashBlocked(int value) { putInt("antiCrashBlocked", Math.max(0, value)); }

    /** всё, что связано с текстами, приложение делает само */
    public static final String KEY_LYRICS_AUTO = "lyricsAuto";

    public static boolean isLyricsAuto() { return getBool(KEY_LYRICS_AUTO, true); }

    public static final String KEY_LYRICS_STRETCH = "lyricsStretch";
    public static boolean isLyricsStretch() { return getBool(KEY_LYRICS_STRETCH, true); }

    /** плавная подсветка между обновлениями прогресса плеера */
    public static final String KEY_LYRICS_SMOOTH = "lyricsSmooth";
    public static boolean isLyricsSmooth() { return getBool(KEY_LYRICS_SMOOTH, true); }

    // ------------------------------------------------------------ бегущая строка

    /** строка уезжает вбок, когда не помещается */
    public static final String KEY_HEADER_LYRICS_MARQUEE = "headerLyricsMarquee";
    public static final String KEY_HEADER_LYRICS_BOLD = "headerLyricsBold";
    public static final String KEY_HEADER_LYRICS_WORDS = "headerLyricsWords";
    public static final String KEY_HEADER_LYRICS_ARTIST = "headerLyricsArtist";

    public static int getHeaderLyricsSpeed() {
        return Math.max(40, Math.min(250, getIntCached("headerLyricsSpeed", 100)));
    }

    public static void setHeaderLyricsSpeed(int value) {
        putInt("headerLyricsSpeed", Math.max(40, Math.min(250, value)));
    }

    /** класть сохранённые копии в системную галерею (по умолчанию нет) */
    public static final String KEY_MEDIA_GALLERY = "mediaToGallery";
    public static boolean isMediaToGallery() { return getBool(KEY_MEDIA_GALLERY, false); }

    public static final String KEY_HEADER_LYRICS = "headerLyrics";

    /** строка песни прямо в шапке чата, поверх мини-плеера */
    public static boolean isHeaderLyrics() { return getBool(KEY_HEADER_LYRICS, true); }

    /** анимация строки в шапке: -1 — как в плеере */
    public static int getHeaderLyricsAnim() {
        final int value = getIntCached("headerLyricsAnim", -1);
        return value < -1 || value >= LYRICS_ANIM_COUNT ? -1 : value;
    }

    public static void setHeaderLyricsAnim(int value) {
        putInt("headerLyricsAnim", value < -1 || value >= LYRICS_ANIM_COUNT ? -1 : value);
    }

    public static int getHeaderLyricsSize() {
        return Math.max(11, Math.min(20, getIntCached("headerLyricsSize", 14)));
    }

    public static void setHeaderLyricsSize(int value) {
        putInt("headerLyricsSize", Math.max(11, Math.min(20, value)));
    }

    // Подложка островка со строкой песни в шапке (свёрнутый плеер).
    // По умолчанию — «стекло»: полупрозрачная плита, а не глухая тёмная плашка.
    public static final String KEY_HEADER_ISLAND_STYLE = "headerIslandStyle";
    public static final int HEADER_ISLAND_THEME = 0;
    public static final int HEADER_ISLAND_GLASS = 1;
    public static final int HEADER_ISLAND_COVER_BLUR = 2;
    public static final int HEADER_ISLAND_COVER_GRADIENT = 3;
    public static final int HEADER_ISLAND_NONE = 4;
    /** Матовое стекло поверх размытой обложки */
    public static final int HEADER_ISLAND_FROSTED = 5;
    public static final int HEADER_ISLAND_COUNT = 6;

    public static int getHeaderIslandStyle() {
        init();
        final int value = getIntCached(KEY_HEADER_ISLAND_STYLE, HEADER_ISLAND_GLASS);
        return value < 0 || value >= HEADER_ISLAND_COUNT ? HEADER_ISLAND_GLASS : value;
    }

    public static void setHeaderIslandStyle(int value) {
        setIntValue(KEY_HEADER_ISLAND_STYLE, value < 0 || value >= HEADER_ISLAND_COUNT ? HEADER_ISLAND_GLASS : value);
    }

    public static int getHeaderIslandStyleName(int value) {
        switch (value) {
            case HEADER_ISLAND_GLASS: return org.telegram.messenger.R.string.PengramHeaderIslandGlass;
            case HEADER_ISLAND_COVER_BLUR: return org.telegram.messenger.R.string.PengramHeaderIslandCoverBlur;
            case HEADER_ISLAND_COVER_GRADIENT: return org.telegram.messenger.R.string.PengramHeaderIslandCoverGradient;
            case HEADER_ISLAND_NONE: return org.telegram.messenger.R.string.PengramHeaderIslandNone;
            case HEADER_ISLAND_FROSTED: return org.telegram.messenger.R.string.PengramHeaderIslandFrosted;
            case HEADER_ISLAND_THEME:
            default: return org.telegram.messenger.R.string.PengramHeaderIslandTheme;
        }
    }

    public static final String KEY_KEEP_FORMATTING = "keepFormatting";

    /** продолжать оформление (жирный, курсив…) при наборе и при правке сообщения */
    public static boolean isKeepFormatting() { return getBool(KEY_KEEP_FORMATTING, true); }
    public static boolean isZalgoFilter() { return getBool(KEY_ZALGO, false); }

    /** прятать ли sponsored-сообщения; по умолчанию — как в стоке */
    public static boolean isHideSponsoredMessages() { return getBool(KEY_HIDE_SPONSORED, false); }

    /** включена ли выгрузка сессии в экране выхода из аккаунта */
    public static boolean isSessionExportEnabled() { return getBool(KEY_SESSION_EXPORT, false); }

    /**
     * Фильтр Zalgo по поведению: трогаем только длинные цепочки комбинируемых
     * знаков (только Mn/Me — как взрослые фильтры; Mc — легальные гласные
     * письменностей Indic и в цепочку не входят). Короткие цепочки — нормальные
     * языки (разложенные й/ё, тональные знаки вьетнамского, зачёркивание,
     * клавиша 1️⃣), их не трогаем вовсе. Длинная цепочка сносится целиком:
     * больше 2 знаков в диакритических блоках и больше 4 в остальных
     * письменностях; для смешанной цепочки лимит — минимум по всем её знакам.
     * Подсчёт — по код-поинтам: supplementary-знаки вне BMP считаются одним
     * знаком, а не двумя суррогатами. Подделка направления текста
     * (U+202A–202E, U+2066–2069) убирается всегда; U+200E/U+200F/U+061C
     * не трогаем — они нужны ивриту и арабскому.
     */
    public static CharSequence filterZalgo(CharSequence text) {
        if (text == null || text.length() == 0 || !isZalgoFilter()) {
            return text;
        }
        if (text instanceof android.text.Spannable) {
            return filterZalgoSpannable(text);
        }
        StringBuilder sb = null;
        int runLength = 0;
        int runStart = -1;
        int runLimit = 4;
        boolean dropping = false;
        for (int i = 0; i < text.length(); ) {
            final int cp = Character.codePointAt(text, i);
            final int cc = Character.charCount(cp);
            if (isBidiOverrideChar(cp)) {
                if (sb == null) {
                    sb = new StringBuilder(text.length());
                    sb.append(text, 0, i);
                }
            } else if (isZalgoMark(cp)) {
                if (sb == null) {
                    sb = new StringBuilder(text.length());
                    sb.append(text, 0, i);
                }
                if (runLength == 0) {
                    runStart = sb.length();
                    runLimit = zalgoRunLimit(cp);
                } else {
                    runLimit = Math.min(runLimit, zalgoRunLimit(cp));
                }
                runLength++;
                if (runLength > runLimit) {
                    if (!dropping) {
                        sb.setLength(runStart);
                        dropping = true;
                    }
                } else if (!dropping) {
                    sb.appendCodePoint(cp);
                }
            } else {
                if (sb != null) {
                    sb.append(text, i, i + cc);
                }
                runLength = 0;
                dropping = false;
                runLimit = 4;
            }
            i += cc;
        }
        return sb == null ? text : sb.toString();
    }

    public static String filterZalgo(String text) {
        if (text == null || text.length() == 0 || !isZalgoFilter()) {
            return text;
        }
        return filterZalgo((CharSequence) text).toString();
    }

    /** то же, но длина строки сохраняется — важно, чтобы не поехали entity-смещения */
    public static String filterZalgoKeepLength(String text) {
        if (text == null || text.length() == 0 || !isZalgoFilter()) {
            return text;
        }
        char[] chars = null;
        int runLength = 0;
        int runStart = -1;
        int runLimit = 4;
        boolean dropping = false;
        for (int i = 0; i < text.length(); ) {
            final int cp = Character.codePointAt(text, i);
            final int cc = Character.charCount(cp);
            if (isBidiOverrideChar(cp)) {
                if (chars == null) {
                    chars = text.toCharArray();
                }
                for (int k = 0; k < cc; k++) {
                    chars[i + k] = '\u200C';
                }
            } else if (isZalgoMark(cp)) {
                if (chars == null) {
                    chars = text.toCharArray();
                }
                if (runLength == 0) {
                    runStart = i;
                    runLimit = zalgoRunLimit(cp);
                } else {
                    runLimit = Math.min(runLimit, zalgoRunLimit(cp));
                }
                runLength++;
                if (runLength > runLimit) {
                    final int from = dropping ? i : runStart;
                    for (int k = from; k < i + cc; k++) {
                        chars[k] = '\u200C';
                    }
                    dropping = true;
                }
            } else {
                runLength = 0;
                dropping = false;
                runLimit = 4;
            }
            i += cc;
        }
        return chars == null ? text : new String(chars);
    }

    /**
     * Фильтр по Spannable на месте: длинные цепочки заменяются на U+200C той же
     * длины, spans и смещения остаются на месте (в отличие от toString()+обратно).
     */
    public static CharSequence filterZalgoSpannable(CharSequence text) {
        if (text == null || text.length() == 0 || !isZalgoFilter()) {
            return text;
        }
        if (!(text instanceof android.text.Spannable)) {
            return filterZalgoKeepLength(text.toString());
        }
        final android.text.SpannableStringBuilder sb = text instanceof android.text.SpannableStringBuilder
                ? (android.text.SpannableStringBuilder) text
                : new android.text.SpannableStringBuilder(text);
        int runLength = 0;
        int runStart = -1;
        int runLimit = 4;
        boolean dropping = false;
        for (int i = 0; i < sb.length(); ) {
            final int cp = Character.codePointAt(sb, i);
            final int cc = Character.charCount(cp);
            if (isBidiOverrideChar(cp)) {
                sb.replace(i, i + cc, zwnjFill(cc));
            } else if (isZalgoMark(cp)) {
                if (runLength == 0) {
                    runStart = i;
                    runLimit = zalgoRunLimit(cp);
                } else {
                    runLimit = Math.min(runLimit, zalgoRunLimit(cp));
                }
                runLength++;
                if (runLength > runLimit) {
                    if (!dropping) {
                        sb.replace(runStart, i + cc, zwnjFill(i + cc - runStart));
                        dropping = true;
                    } else {
                        sb.replace(i, i + cc, zwnjFill(cc));
                    }
                }
            } else {
                runLength = 0;
                dropping = false;
                runLimit = 4;
            }
            i += cc;
        }
        return sb;
    }

    private static String zwnjFill(int count) {
        final StringBuilder fill = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            fill.append('\u200C');
        }
        return fill.toString();
    }

    /** только Mn/Me: Mc (гласные Indic и т.п.) не zalgo-вектор и не считается */
    private static boolean isZalgoMark(int codePoint) {
        if (codePoint < 0x0300) {
            return false;
        }
        final int type = Character.getType(codePoint);
        return type == Character.NON_SPACING_MARK
                || type == Character.ENCLOSING_MARK;
    }

    /** диакритические блоки, где цепочка из 3+ знаков уже не язык, а zalgo */
    private static boolean isZalgoRangeMark(int codePoint) {
        return (codePoint >= 0x0300 && codePoint <= 0x036F)    // Combining Diacritical Marks
                || (codePoint >= 0x1AB0 && codePoint <= 0x1AFF) // Extended
                || (codePoint >= 0x1DC0 && codePoint <= 0x1DFF) // Supplement
                || (codePoint >= 0x20D0 && codePoint <= 0x20FF) // Combining for symbols (вкл. U+20E3)
                || (codePoint >= 0xFE20 && codePoint <= 0xFE2F); // Half marks
    }

    private static int zalgoRunLimit(int codePoint) {
        return isZalgoRangeMark(codePoint) ? 2 : 4;
    }

    /** явная подделка направления текста; U+200E/U+200F/U+061C сюда не входят */
    private static boolean isBidiOverrideChar(int codePoint) {
        return (codePoint >= 0x202A && codePoint <= 0x202E) || (codePoint >= 0x2066 && codePoint <= 0x2069);
    }

    public static boolean isBackgroundMode() { return getBool(KEY_BACKGROUND_MODE, false); }

    /** фоновый режим живёт в тихом канале уведомлений и не висит заметной строкой */
    public static boolean isBackgroundSilent() { return getBool(KEY_BACKGROUND_SILENT, true); }
    public static boolean isPremiumStatusLocal() { return isLocalPremium() && getBool(KEY_PREMIUM_STATUS, true); }

    public static int getDeletedMark() { init(); return getIntCached("deletedMark", deletedMark); }

    public static void setDeletedMark(int mark) {
        init();
        if (stageVisual("deletedMark", mark)) return;
        deletedMark = mark;
        putInt("deletedMark", mark);
    }

    public static int getEditedMark() {
        init();
        return getIntCached("editedMark", editedMark);
    }

    public static void setEditedMark(int mark) {
        init();
        if (mark < MARK_EDIT_NONE || mark > MARK_EDIT_HIDDEN) {
            mark = MARK_EDIT_PENCIL;
        }
        if (stageVisual("editedMark", mark)) return;
        editedMark = mark;
        putInt("editedMark", mark);
        final boolean hideWord = mark != MARK_EDIT_NONE;
        setBool(KEY_HIDE_EDITED_LABEL, hideWord);
        setBool(KEY_MARK_EDITED, mark == MARK_EDIT_PENCIL || mark == MARK_EDIT_CLOCK || mark == MARK_EDIT_DOT);
    }

    /** ресурс значка для метки удалённого сообщения */
    public static int getMarkIcon(int mark) {
        switch (mark) {
            case MARK_TRASH: return R.drawable.pengram_mark_trash;
            case MARK_CROSS: return R.drawable.pengram_mark_cross;
            case MARK_EYE: return R.drawable.pengram_mark_eye;
            case MARK_FIRE: return R.drawable.pengram_mark_fire;
            default: return 0;
        }
    }

    /** ресурс значка для метки изменённого сообщения */
    public static int getEditedMarkIcon(int mark) {
        switch (mark) {
            case MARK_EDIT_PENCIL: return R.drawable.pengram_mark_pencil;
            case MARK_EDIT_CLOCK: return R.drawable.pengram_mark_clock;
            case MARK_EDIT_DOT: return R.drawable.pengram_mark_dot;
            default: return 0;
        }
    }

    /** значок удалённого сообщения с учётом настроек (0 — метки нет) */
    public static int getDeletedMarkIcon() {
        return getMarkIcon(getDeletedMark());
    }

    /** значок сожжённого одноразового медиа: тот же огонь, что на кнопке «Сжечь» */
    public static int getBurnedMarkIcon() {
        return R.drawable.pengram_mark_fire;
    }

    /**
     * Pengram: отпечаток всего, что ячейка сообщения читает при отрисовке —
     * метки, «изменено», хвост пузыря, аватарка у ника, время поверх медиа.
     *
     * <p>Чат сравнивает отпечаток при каждом возвращении на экран и, если он
     * изменился, пересобирает сообщения. Раньше так работали только метки:
     * переключатель «скрыть хвост» или «убрать изменено» применялся лишь после
     * перезахода в чат, потому что ячейка уже была построена со старым видом.
     *
     * <p>Считается по кэшам, без похода в SharedPreferences, поэтому вызывать
     * его можно свободно.
     */
    public static int chatLookSignature(int account) {
        int v = isHidingBubbleTail() ? 1 : 0;
        v = v * 31 + (shouldHideEditedLabel() ? 1 : 0);
        v = v * 31 + getMediaTimeMode();
        v = v * 31 + (isMediaTimeRoundHidden() ? 1 : 0);
        v = v * 31 + (isMediaTimeKeptWhileSending() ? 1 : 0);
        v = v * 31 + getGroupAvatarPos();
        v = v * 31 + (isNoRounding() ? 1 : 0);
        v = v * 31 + (isTimeWithSeconds() ? 1 : 0);
        v = v * 31 + getDeletedMark();
        v = v * 31 + getEditedMarkIconRes();
        v = v * 31 + (isFadingDeleted() ? 1 : 0);
        v = v * 31 + (isKeepingDeletedInChat(account) ? 1 : 0);
        v = v * 31 + (isSavingDeleted(account) ? 1 : 0);
        v = v * 31 + (PengramLocalKeep.keepDeletedMessages() ? 1 : 0);
        v = v * 31 + (isDeletedReplyQuote() ? 1 : 0);
        v = v * 31 + (isDeletedReplySigned() ? 1 : 0);
        // размер шрифта и радиус пузыря тоже вид сообщения: их меняют в «Оформлении»
        // и в нашем редакторе, а открытый чат должен переехать сразу, а не после
        // повторного входа
        v = v * 31 + SharedConfig.fontSize;
        v = v * 31 + SharedConfig.bubbleRadius;
        v = v * 31 + getAvatarShape();
        v = v * 31 + getCheckmarkStyle();
        v = v * 31 + getOnlineBadgeStyle();
        v = v * 31 + (isServiceJoinLeaveProfileOpen() ? 1 : 0);
        v = v * 31 + bubbleStudioSignature();
        return v;
    }

    /** значок изменённого сообщения с учётом настроек (0 — метки нет) */
    public static int getEditedMarkIconRes() {
        final int mark = getEditedMark();
        if (mark == MARK_EDIT_NONE || mark == MARK_EDIT_HIDDEN) {
            return 0;
        }
        final int icon = getEditedMarkIcon(mark);
        return icon != 0 ? icon : (isEditHistoryMarkEnabled() ? R.drawable.pengram_mark_pencil : 0);
    }

    private static boolean loaded;

    public static void init() {
        if (loaded) return;
        synchronized (PengramConfig.class) {
            if (loaded) return;
            SharedPreferences p = prefs();
            if (p == null) return;
            ghostMode = p.getBoolean("ghostMode", false);
            hideOnline = p.getBoolean("hideOnline", true);
            dontSendRead = p.getBoolean("dontSendRead", true);
            dontSendTyping = p.getBoolean("dontSendTyping", true);
            dontSendStoryViews = p.getBoolean("dontSendStoryViews", true);
            idStyle = p.getInt("idStyle", ID_STYLE_ROW_DC);
            idFormat = p.getInt("idFormat", ID_FORMAT_TELEGRAM);
            copyIdOnTap = p.getBoolean("copyIdOnTap", true);
            regDateStyle = p.getInt("regDateStyle", REG_STYLE_DATE_AGE);
            regDatePlace = p.getInt("regDatePlace", REG_PLACE_ROW);
            if (regDatePlace == REG_PLACE_BOTH) {
                regDatePlace = REG_PLACE_ROW;
            }
            regDateIcon = p.getInt("regDateIcon", REG_ICON_CALENDAR);
            titleMode = p.getInt("titleMode", TITLE_MODE_PENGRAM);
            titleCustom = p.getString("titleCustom", "");
            tabBarSize = p.getInt("tabBarSize", 100);
            saveDeleted = p.getBoolean("saveDeleted", true);
            saveEdited = p.getBoolean("saveEdited", true);
            saveMessages = p.getBoolean("saveMessages", true);
            saveEditedMedia = p.getBoolean("saveEditedMedia", false);
            saveOutgoing = p.getBoolean("saveOutgoing2", true);
            historyRowInProfile = p.getBoolean("historyRowInProfile", true);
            allowScreenshots = p.getBoolean("allowScreenshots", true);
            noScreenshotNotify = p.getBoolean("noScreenshotNotify", true);
            allowForwards = p.getBoolean("allowForwards", true);
            keepOnceMedia = p.getBoolean("keepOnceMedia", true);
            hideAds = p.getBoolean("hideAds", true);
            localPremium = p.getBoolean("localPremium", false);
            chatMenuPosition = p.getInt("chatMenuPosition", MENU_POS_TOP);
            chatMenuEnabled = p.getBoolean("chatMenuEnabled", true);
            appFont = p.getInt("appFont", FONT_DEFAULT);
            sendTextStyle = p.getInt("sendTextStyle", SEND_STYLE_OFF);
            saveDeletedMedia = p.getBoolean("saveDeletedMedia", false);
            mediaFolder = p.getString("mediaFolder", DEFAULT_MEDIA_FOLDER);
            mediaPattern = p.getString("mediaPattern", DEFAULT_MEDIA_PATTERN);
            hidePhoneNumber = p.getBoolean("hidePhoneNumber", false);
            saveInBots = p.getBoolean("saveInBots", true);
            saveReadDate = p.getBoolean("saveReadDate", true);
            saveLastOnline = p.getBoolean("saveLastOnline", true);
            mediaMaxSizeMb = p.getInt("mediaMaxSizeMb", 1024);
            historyKeepDays = p.getInt("historyKeepDays", 0);
            historyMaxEntries = p.getInt("historyMaxEntries", 0);
            voiceChangerMode = p.getInt("voiceChangerMode", 0);
            voiceChangerPitch = p.getInt("voiceChangerPitch", 0);
            speedBoost = p.getInt("speedBoost", BOOST_FAST);
            hideMenuNewGroup = p.getBoolean("hideMenuNewGroup", false);
            hideMenuSavedMessages = p.getBoolean("hideMenuSavedMessages", false);
            hideMenuSettings = p.getBoolean("hideMenuSettings", false);
            hideMenuTheme = p.getBoolean("hideMenuTheme", false);
            hideChatSearch = p.getBoolean("hideChatSearch", false);
            hideChatTranslate = p.getBoolean("hideChatTranslate", false);
            hideChatClearHistory = p.getBoolean("hideChatClearHistory", true);
            hideChatWallpaper = p.getBoolean("hideChatWallpaper", false);
            hideChatShortcut = p.getBoolean("hideChatShortcut", false);
            hideChatReport = p.getBoolean("hideChatReport", false);
            hideChatCall = p.getBoolean("hideChatCall", false);
            hideChatAutoDelete = p.getBoolean("hideChatAutoDelete", false);
            hideChatShareMyNumber = p.getBoolean("hideChatShareMyNumber", true);
            deletedMark = p.getInt("deletedMark", MARK_TRASH);
            editedMark = p.getInt("editedMark", MARK_EDIT_PENCIL);
            if (editedMark < MARK_EDIT_NONE || editedMark > MARK_EDIT_HIDDEN) {
                editedMark = MARK_EDIT_PENCIL;
            }
            if (!p.getBoolean("migrMenuReadAllOff", false)) {
                p.edit().putBoolean(KEY_MENU_READ_ALL, true).putBoolean("migrMenuReadAllOff", true).apply();
                boolCache.put(KEY_MENU_READ_ALL, Boolean.TRUE);
            }
            // Раньше островок по умолчанию появлялся сверху. У тех, кто его
            // открывал, в prefs осталось явное «0», поэтому одного нового
            // значения по умолчанию мало — один раз переносим полосу вниз.
            if (!p.getBoolean("migrIslandBottom", false)) {
                if (p.contains(KEY_MESSAGE_ISLAND_POSITION)
                        && p.getInt(KEY_MESSAGE_ISLAND_POSITION, MESSAGE_ISLAND_POSITION_TOP)
                        == MESSAGE_ISLAND_POSITION_TOP) {
                    p.edit().putInt(KEY_MESSAGE_ISLAND_POSITION, MESSAGE_ISLAND_POSITION_BOTTOM).apply();
                    intCache.remove(KEY_MESSAGE_ISLAND_POSITION);
                }
                p.edit().putBoolean("migrIslandBottom", true).apply();
            }
            // В beta 10 анимации ввода и цилиндр-прокрутка по базе строго выключены,
            // но при первом включении сразу запускают самый сочный пресет.
            if (!p.getBoolean("migrBeta10TypingCylinderOff", false)) {
                final SharedPreferences.Editor ed = p.edit();
                ed.putBoolean(KEY_CYLINDER_SCROLL, false);
                boolCache.put(KEY_CYLINDER_SCROLL, Boolean.FALSE);
                final int prevAnim = p.getInt(KEY_INPUT_ANIMATION, INPUT_ANIM_NONE);
                if (prevAnim > INPUT_ANIM_NONE && prevAnim != INPUT_ANIM_FADE) {
                    ed.putInt(KEY_INPUT_ANIMATION_SAVED, prevAnim);
                    intCache.put(KEY_INPUT_ANIMATION_SAVED, prevAnim);
                }
                ed.putInt(KEY_INPUT_ANIMATION, INPUT_ANIM_NONE);
                intCache.put(KEY_INPUT_ANIMATION, INPUT_ANIM_NONE);
                ed.putBoolean(KEY_TYPING_CURSOR, false);
                boolCache.put(KEY_TYPING_CURSOR, Boolean.FALSE);
                ed.putBoolean("migrBeta10TypingCylinderOff", true);
                ed.apply();
            }
            loaded = true;
        }
    }

    private static SharedPreferences prefs() {
        SharedPreferences p = prefsCache;
        if (p != null) {
            return p;
        }
        if (ApplicationLoader.applicationContext == null) return null;
        p = ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        prefsCache = p;
        return p;
    }

    private static void putBoolean(String key, boolean value) {
        if (stageVisual(key, value)) return;
        // Прямые писатели (setGhostMode, MENU_ITEM_*, setSpyOption и пр.) идут
        // мимо setBool: кэш ОБЯЗАН следовать за каждой реальной записью — иначе
        // getBool отдаёт устаревшее значение, список настроек пересобирается со
        // старым чеком, и тумблер «слетает» в выключенное после скролла.
        // Симметрично putInt, который уже обновляет intCache.
        final Boolean old = boolCache.get(key);
        boolCache.put(key, value);
        SharedPreferences p = prefs();
        if (p != null) p.edit().putBoolean(key, value).apply();
        if (old == null || old.booleanValue() != value) {
            notifyConfigChanged(key);
        }
    }

    public static String getQuoteFakeName() {
        SharedPreferences p = prefs();
        return p == null ? "" : p.getString("quoteFakeName", "");
    }

    public static void setQuoteFakeName(String name) {
        putString("quoteFakeName", name == null ? "" : name.trim().substring(0, Math.min(50, name.trim().length())));
    }

    public static String getQuoteWatermarkText() {
        SharedPreferences p = prefs();
        return p == null ? "" : p.getString("quoteWatermarkText", "");
    }

    public static void setQuoteWatermarkText(String text) {
        putString("quoteWatermarkText", text == null ? "" : text.trim().substring(0, Math.min(80, text.trim().length())));
    }

    private static void putString(String key, String value) {
        if (stageVisual(key, value)) return;
        SharedPreferences p = prefs();
        final String old = p != null ? p.getString(key, null) : null;
        if (p != null) p.edit().putString(key, value).apply();
        if (value == null ? old != null : !value.equals(old)) {
            notifyConfigChanged(key);
        }
    }

    /** строковая настройка: нужна подмене имени устройства и другим текстовым полям */
    public static String getStringValue(String key, String def) {
        SharedPreferences p = prefs();
        return p == null ? def : p.getString(key, def);
    }

    public static void setStringValue(String key, String value) {
        putString(key, value == null ? "" : value);
    }

    private static void putInt(String key, int value) {
        if (stageVisual(key, value)) return;
        final Integer old = intCache.get(key);
        intCache.put(key, value);
        SharedPreferences p = prefs();
        if (p != null) p.edit().putInt(key, value).apply();
        if (old == null || old.intValue() != value) {
            notifyConfigChanged(key);
        }
    }

    public static void setGhostMode(boolean value) {
        init();
        if (ghostMode == value) {
            return;
        }
        ghostMode = value;
        putBoolean("ghostMode", ghostMode);
    }

    public static void toggleGhostMode() {
        init();
        ghostMode = !ghostMode;
        putBoolean("ghostMode", ghostMode);
    }

    public static void toggleHideOnline() {
        init();
        hideOnline = !hideOnline;
        putBoolean("hideOnline", hideOnline);
    }

    // Ghost profile: global by default; an account profile overrides only explicitly set flags.
    // Same contract as spy collection: account slot IDs, never user IDs.
    private static String ghostProfileKey(int account) { return "ghostProfile_" + account; }
    private static String ghostKey(int account, String key) { return "ghostAccount_" + account + "_" + key; }

    public static boolean hasGhostProfile(int account) {
        return account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT
                && getBool(ghostProfileKey(account), false);
    }

    public static void setGhostProfile(int account, boolean enabled) {
        if (account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT) setBool(ghostProfileKey(account), enabled);
    }

    /** Account slot reuse must never inherit a previous user's ghost preferences. */
    public static void clearGhostProfile(int account) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) return;
        final String[] keys = {"ghostMode", "hideOnline", "dontSendRead", "dontSendTyping", "dontSendStoryViews",
                "autoOffline", "dontSendVoiceRead", "dontSendReactions", "storiesWarn", "sendDelay", "readOnReply"};
        final SharedPreferences p = prefs();
        if (p == null) return;
        SharedPreferences.Editor editor = p.edit().remove(ghostProfileKey(account));
        boolCache.remove(ghostProfileKey(account));
        for (String key : keys) {
            boolCache.remove(ghostKey(account, key));
            editor.remove(ghostKey(account, key));
        }
        editor.apply();
    }

    /** Сырое (общее) значение флага призрака: кэшированное поле или ключ настроек. */
    public static boolean getGhostGlobalValue(String key) {
        init();
        switch (key) {
            case "ghostMode": return ghostMode;
            case "hideOnline": return hideOnline;
            case "dontSendRead": return dontSendRead;
            case "dontSendTyping": return dontSendTyping;
            case "dontSendStoryViews": return dontSendStoryViews;
            case "autoOffline": return getBool(KEY_GHOST_AUTO_OFFLINE, true);
            case "dontSendVoiceRead": return getBool(KEY_GHOST_DONT_SEND_VOICE_READ, true);
            case "dontSendReactions": return getBool(KEY_GHOST_DONT_SEND_REACTIONS, false);
            case "storiesWarn": return getBool(KEY_GHOST_STORIES_WARN, false);
            case "sendDelay": return getBool(KEY_GHOST_SEND_DELAY, false);
            case "readOnReply": return getBool(KEY_GHOST_READ_ON_REPLY, true);
            default: throw new IllegalArgumentException("Unknown ghost option");
        }
    }

    public static void setGhostGlobalValue(String key, boolean value) {
        init();
        switch (key) {
            case "ghostMode": setGhostMode(value); break;
            case "hideOnline": if (hideOnline != value) toggleHideOnline(); break;
            case "dontSendRead": if (dontSendRead != value) toggleDontSendRead(); break;
            case "dontSendTyping": if (dontSendTyping != value) toggleDontSendTyping(); break;
            case "dontSendStoryViews": setDontSendStoryViews(value); break;
            case "autoOffline": setBool(KEY_GHOST_AUTO_OFFLINE, value); break;
            case "dontSendVoiceRead": setBool(KEY_GHOST_DONT_SEND_VOICE_READ, value); break;
            case "dontSendReactions": setBool(KEY_GHOST_DONT_SEND_REACTIONS, value); break;
            case "storiesWarn": setBool(KEY_GHOST_STORIES_WARN, value); break;
            case "sendDelay": setBool(KEY_GHOST_SEND_DELAY, value); break;
            case "readOnReply": setBool(KEY_GHOST_READ_ON_REPLY, value); break;
            default: throw new IllegalArgumentException("Unknown ghost option");
        }
    }

    public static boolean getGhostOption(int account, String key) {
        init();
        final boolean global = getGhostGlobalValue(key);
        return hasGhostProfile(account) ? getBool(ghostKey(account, key), global) : global;
    }

    public static void setGhostOption(int account, String key, boolean enabled) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || !hasGhostProfile(account)) return;
        // Validate the option before writing any preference.
        getGhostGlobalValue(key);
        setBool(ghostKey(account, key), enabled);
    }

    /** Действующий режим призрака для выбранного аккаунта (свой профиль или общий). */
    public static boolean isGhostMode() {
        return getGhostOption(UserConfig.selectedAccount, "ghostMode");
    }

    /** Включить/выключить призрак именно для текущего аккаунта (профиль или общий). */
    public static void setGhostModeForCurrentAccount(boolean value) {
        final int account = UserConfig.selectedAccount;
        if (hasGhostProfile(account)) {
            setGhostOption(account, "ghostMode", value);
        } else {
            setGhostMode(value);
        }
    }

    public static void setDontSendStoryViewsForCurrentAccount(boolean value) {
        final int account = UserConfig.selectedAccount;
        if (hasGhostProfile(account)) {
            setGhostOption(account, "dontSendStoryViews", value);
        } else {
            setDontSendStoryViews(value);
        }
    }

    public static void toggleDontSendRead() {
        init();
        dontSendRead = !dontSendRead;
        putBoolean("dontSendRead", dontSendRead);
    }

    public static void toggleDontSendTyping() {
        init();
        dontSendTyping = !dontSendTyping;
        putBoolean("dontSendTyping", dontSendTyping);
    }

    public static void setDontSendStoryViews(boolean value) {
        init();
        dontSendStoryViews = value;
        putBoolean("dontSendStoryViews", dontSendStoryViews);
    }

    public static void toggleDontSendStoryViews() {
        init();
        dontSendStoryViews = !dontSendStoryViews;
        putBoolean("dontSendStoryViews", dontSendStoryViews);
    }

    public static void toggleCopyIdOnTap() {
        init();
        copyIdOnTap = !copyIdOnTap;
        putBoolean("copyIdOnTap", copyIdOnTap);
    }

    public static void setRegDateStyle(int style) {
        init();
        regDateStyle = style;
        putInt("regDateStyle", style);
    }

    public static void toggleSaveDeleted() {
        init();
        saveDeleted = !saveDeleted;
        putBoolean("saveDeleted", saveDeleted);
    }

    public static boolean isSavingEditedMedia(int account) {
        return isSavingEdited(account) && getSpyOption(account, "saveEditedMedia");
    }

    public static void toggleSaveEditedMedia() {
        init();
        saveEditedMedia = !saveEditedMedia;
        putBoolean("saveEditedMedia", saveEditedMedia);
    }

    public static void toggleSaveEdited() {
        init();
        saveEdited = !saveEdited;
        putBoolean("saveEdited", saveEdited);
    }

    public static void toggleSaveMessages() {
        init();
        saveMessages = !saveMessages;
        putBoolean("saveMessages", saveMessages);
    }

    public static void toggleSaveOutgoing() {
        init();
        saveOutgoing = !saveOutgoing;
        putBoolean("saveOutgoing2", saveOutgoing);
    }

    public static void toggleHistoryRowInProfile() {
        init();
        historyRowInProfile = !historyRowInProfile;
        putBoolean("historyRowInProfile", historyRowInProfile);
    }

    // Spy collection: global by default; an account profile overrides only explicitly set flags.
    // Use account slot IDs, never a user ID, so a logged-out account cannot leak its settings.
    private static String spyProfileKey(int account) { return "spyProfile_" + account; }
    private static String spyKey(int account, String key) { return "spyAccount_" + account + "_" + key; }

    public static boolean hasSpyProfile(int account) {
        return account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT
                && getBool(spyProfileKey(account), false);
    }

    public static void setSpyProfile(int account, boolean enabled) {
        if (account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT) setBool(spyProfileKey(account), enabled);
    }

    /** Account slot reuse must never inherit a previous user's spy collection preferences. */
    public static void clearSpyProfile(int account) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) return;
        final String[] keys = {"saveDeleted", "saveEdited", "saveMessages", "saveEditedMedia", "saveOutgoing2", "saveInBots",
                "saveReadDate", "saveLastOnline"};
        final SharedPreferences p = prefs();
        if (p == null) return;
        SharedPreferences.Editor editor = p.edit().remove(spyProfileKey(account));
        boolCache.remove(spyProfileKey(account));
        for (String key : keys) {
            boolCache.remove(spyKey(account, key));
            editor.remove(spyKey(account, key));
        }
        editor.apply();
    }

    public static boolean getSpyOption(int account, String key) {
        init();
        final boolean global;
        switch (key) {
            case "saveDeleted": global = saveDeleted; break;
            case "saveEdited": global = saveEdited; break;
            case "saveMessages": global = saveMessages; break;
            case "saveEditedMedia": global = saveEditedMedia; break;
            case "saveOutgoing2": global = saveOutgoing; break;
            case "saveInBots": global = saveInBots; break;
            case "saveReadDate": global = saveReadDate; break;
            case "saveLastOnline": global = saveLastOnline; break;
            default: throw new IllegalArgumentException("Unknown spy option");
        }
        return hasSpyProfile(account) ? getBool(spyKey(account, key), global) : global;
    }

    public static void setSpyOption(int account, String key, boolean enabled) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || !hasSpyProfile(account)) return;
        // Validate the option before writing any preference.
        getSpyOption(account, key);
        setBool(spyKey(account, key), enabled);
    }

    public static boolean isSavingDeleted(int account) { return getSpyOption(account, "saveDeleted"); }
    public static boolean isSavingEdited(int account) { return getSpyOption(account, "saveEdited"); }
    public static boolean isSavingMessages(int account) { return getSpyOption(account, "saveMessages"); }
    public static boolean isSavingOutgoing(int account) { return getSpyOption(account, "saveOutgoing2"); }
    public static boolean isSavingInBots(int account) { return getSpyOption(account, "saveInBots"); }
    public static boolean isSavingReadDate(int account) { return getSpyOption(account, "saveReadDate"); }
    public static boolean isSavingLastOnline(int account) { return getSpyOption(account, "saveLastOnline"); }
    public static boolean isSavingDeletedMedia(int account) { return isSavingDeleted(account) && saveDeletedMedia; }

    public static boolean isSavingDeleted() {
        init();
        return saveDeleted;
    }

    public static boolean isSavingEdited() {
        init();
        return saveEdited;
    }

    /** сохранять ли полную историю переписки в собственной базе */
    public static boolean isSavingMessages() {
        init();
        return saveMessages;
    }

    /**
     * Сохранять ли в истории свои сообщения (удалённые собеседником или изменённые).
     * Выключено — Pengram ведёт журнал только по чужим сообщениям; отдельные свои
     * можно оставить через «сохранить у себя» в меню сообщения.
     */
    public static boolean isSavingOutgoing() {
        init();
        return saveOutgoing;
    }

    public static int getRegDateStyle() {
        init();
        return regDateStyle;
    }

    public static boolean isRegDateVisible() {
        return getRegDateStyle() != REG_STYLE_OFF;
    }

    public static int getRegDatePlace() {
        init();
        return regDatePlace == REG_PLACE_BOTH ? REG_PLACE_ROW : regDatePlace;
    }
    public static void setRegDatePlace(int place) {
        init();
        final int normalized = place == REG_PLACE_BOTH ? REG_PLACE_ROW : place;
        regDatePlace = normalized;
        putInt("regDatePlace", normalized);
    }
    /** нужна ли отдельная строка «дата регистрации» в профиле */
    public static boolean isRegDateRowVisible() {
        if (!isRegDateVisible()) return false;
        final int place = getRegDatePlace();
        if (place == REG_PLACE_SUBTITLE) return false;
        if (place == REG_PLACE_ROW) return true;
        // режим «только значок»: без отдельной строки ID значок вешать некуда,
        // поэтому дату показываем строкой
        return !isIdSeparateRow();
    }
    /** нужен ли значок рядом со строкой ID (никогда не дублируется, если включена отдельная строка под дату) */
    public static boolean isRegDateIconVisible() {
        if (!isRegDateVisible() || isRegDateRowVisible()) return false;
        if (getRegDateIcon() == REG_ICON_NONE) return false;
        return getRegDatePlace() == REG_PLACE_ICON && isIdSeparateRow();
    }
    /** дописывать ли дату регистрации в подпись под именем */
    public static boolean isRegDateInSubtitle() {
        return isRegDateVisible() && getRegDatePlace() == REG_PLACE_SUBTITLE;
    }

    public static int getRegDateIcon() { init(); return regDateIcon; }
    public static void setRegDateIcon(int icon) { init(); regDateIcon = icon; putInt("regDateIcon", icon); }
    /** ресурс значка даты регистрации (0 — без значка) */
    public static int getRegDateIconRes() {
        switch (getRegDateIcon()) {
            case REG_ICON_CLOCK: return org.telegram.messenger.R.drawable.menu_premium_clock;
            case REG_ICON_CAKE: return org.telegram.messenger.R.drawable.menu_birthday;
            case REG_ICON_STAR: return org.telegram.messenger.R.drawable.msg_premium_liststar;
            case REG_ICON_INFO: return org.telegram.messenger.R.drawable.msg_info;
            case REG_ICON_PENGUIN: return org.telegram.messenger.R.drawable.pengram_penguin_glyph;
            case REG_ICON_NONE: return 0;
            case REG_ICON_CALENDAR:
            default: return org.telegram.messenger.R.drawable.msg_calendar2;
        }
    }

    public static int getTitleMode() { init(); Object pending = pendingVisual("titleMode"); return pending instanceof Integer ? (Integer) pending : titleMode; }
    public static void setTitleMode(int mode) {
        init();
        int value = Math.max(TITLE_MODE_DEFAULT, Math.min(TITLE_MODE_CUSTOM, mode));
        if (stageVisual("titleMode", value)) return;
        titleMode = value;
        putInt("titleMode", value);
    }
    public static String getTitleCustom() {
        init();
        Object pending = pendingVisual("titleCustom");
        return pending instanceof String ? (String) pending : titleCustom == null ? "" : titleCustom;
    }

    /** Единый источник бренда для шапок, диалогов, уведомлений и accessibility. */
    public static String resolveAppTitle(String telegramTitle) {
        return resolveAppTitle(telegramTitle, UserConfig.selectedAccount);
    }

    /** Resolve the brand for the account owning the actual header, not whichever account is selected globally. */
    public static String resolveAppTitle(String telegramTitle, int account) {
        init();
        switch (titleMode) {
            case TITLE_MODE_PENGRAM:
                return "Pengram";
            case TITLE_MODE_CHATS:
                try { return ApplicationLoader.applicationContext.getString(R.string.PengramTitleChats); } catch (Throwable ignore) { return "Chats"; }
            case TITLE_MODE_NAME: {
                final org.telegram.tgnet.TLRPC.User user = UserConfig.getInstance(account).getCurrentUser();
                final String name = user == null ? null : ContactsController.formatName(user.first_name, user.last_name);
                return android.text.TextUtils.isEmpty(name) ? "Pengram" : name;
            }
            case TITLE_MODE_USERNAME: {
                final org.telegram.tgnet.TLRPC.User user = UserConfig.getInstance(account).getCurrentUser();
                final String username = user == null ? null : UserObject.getPublicUsername(user);
                return android.text.TextUtils.isEmpty(username) ? "Pengram" : "@" + username;
            }
            case TITLE_MODE_CUSTOM:
                return android.text.TextUtils.isEmpty(titleCustom) ? "Pengram" : titleCustom;
            default:
                // свежая база/«как в Telegram»: показываем бренд Pengram —
                // на новой установке везде стоит Pengram
                return "Pengram";
        }
    }
    public static void setTitleCustom(String text) {
        init();
        String value = text == null ? "" : text;
        if (stageVisual("titleCustom", value)) return;
        titleCustom = value;
        putString("titleCustom", value);
    }
    public static boolean isTitleCentered() { return getBool(KEY_TITLE_CENTER, false); }

    public static int getTabBarSize() { init(); return Math.max(70, Math.min(130, tabBarSize)); }
    public static void setTabBarSize(int percent) { init(); tabBarSize = Math.max(70, Math.min(130, percent)); putInt("tabBarSize", tabBarSize); }
    /** множитель размеров нижней панели */
    public static float getTabBarScale() { return getTabBarSize() / 100f; }

    /**
     * «Жидкое стекло» для нижней панели: преломление и блики поверх размытия.
     * В обычном Telegram эффект включается только на мощных устройствах
     * (LiteMode); здесь его можно включить принудительно.
     */
    public static final String KEY_TAB_GLASS = "tabBarLiquidGlass";

    public static boolean isTabBarLiquidGlass() {
        return getBool(KEY_TAB_GLASS, false);
    }

    public static void setTabBarLiquidGlass(boolean value) {
        setBool(KEY_TAB_GLASS, value);
    }

    public static final String KEY_SETTINGS_SURFACE_GLASS = "settingsSurfaceLiquidGlass";
    public static boolean isSettingsSurfaceGlass() { return getBool(KEY_SETTINGS_SURFACE_GLASS, false); }
    public static void setSettingsSurfaceGlass(boolean value) {
        setBool(KEY_SETTINGS_SURFACE_GLASS, value);
        org.telegram.ui.Components.PengramGlassSkin.notifyChanged();
    }

    public static final String KEY_INPUT_GLASS = "inputBarLiquidGlass";
    public static final String KEY_HEADER_GLASS = "chatListHeaderGlass";
    public static final String KEY_CHAT_HEADER_GLASS = "chatHeaderLiquidGlass";

    public static boolean isInputGlass() { return getBool(KEY_INPUT_GLASS, false); }
    public static void setInputGlass(boolean value) {
        setBool(KEY_INPUT_GLASS, value);
        org.telegram.ui.Components.PengramGlassSkin.notifyChanged();
    }
    public static boolean isChatListHeaderGlass() { return getBool(KEY_HEADER_GLASS, false); }
    public static void setChatListHeaderGlass(boolean value) {
        setBool(KEY_HEADER_GLASS, value);
        org.telegram.ui.Components.PengramGlassSkin.notifyChanged();
    }
    public static boolean isChatHeaderGlass() { return getBool(KEY_CHAT_HEADER_GLASS, true); }
    public static void setChatHeaderGlass(boolean value) {
        setBool(KEY_CHAT_HEADER_GLASS, value);
        org.telegram.ui.Components.PengramGlassSkin.notifyChanged();
    }

    /** Анимации в стиле Material 3: emphasized-кривые открытия/закрытия шитов. */
    public static final String KEY_MATERIAL_MOTION = "materialMotion";
    public static boolean isMaterialMotion() { return getBool(KEY_MATERIAL_MOTION, true); }
    public static void setMaterialMotion(boolean value) { setBool(KEY_MATERIAL_MOTION, value); }

    /** Прокрутка-цилиндр в чате: по умолчанию выключена, но при включении сразу ставит самый сочный пресет. */
    public static final String KEY_CYLINDER_SCROLL = "chatCylinderScroll";
    public static boolean isCylinderScroll() { return getBool(KEY_CYLINDER_SCROLL, false); }
    public static void setCylinderScroll(boolean value) {
        init();
        final SharedPreferences p = prefs();
        if (value && p != null) {
            if (!p.contains(KEY_CYLINDER_STRENGTH)) {
                setCylinderScrollStrength(100);
            }
            if (!p.contains(KEY_CYLINDER_TO_BARS)) {
                setCylinderScrollToBars(true);
            }
        }
        setBool(KEY_CYLINDER_SCROLL, value);
    }

    public static void applyJuicyCylinderPreset() {
        setCylinderScrollStrength(100);
        setCylinderScrollToBars(true);
        setBool(KEY_CYLINDER_SCROLL, true);
    }

    /** сила цилиндра, %: 100 — самый сочный (валик уже, изгиб заметнее) */
    public static final String KEY_CYLINDER_STRENGTH = "cylinderScrollStrength";
    public static int getCylinderScrollStrength() {
        return Math.max(0, Math.min(100, getIntCached(KEY_CYLINDER_STRENGTH, 100)));
    }
    public static void setCylinderScrollStrength(int percent) {
        setIntValue(KEY_CYLINDER_STRENGTH, Math.max(0, Math.min(100, percent)));
    }

    /**
     * Тумблер «изгиб до шапки и поля ввода»: валики привязываются к внутренним
     * краям баров — сообщения гнутся вплоть до шапки/ввода и уходят за бары.
     * Выключен по умолчанию — прежняя геометрия по краям экрана.
     */
    public static final String KEY_CYLINDER_TO_BARS = "chatCylinderToBars";
    public static boolean isCylinderScrollToBars() { return getBool(KEY_CYLINDER_TO_BARS, false); }
    public static void setCylinderScrollToBars(boolean value) { setBool(KEY_CYLINDER_TO_BARS, value); }

    /** Локальный эмодзи-статус (картинка только на этом устройстве): Base64 TL-объекта. */
    public static final String KEY_LOCAL_EMOJI_STATUS = "localEmojiStatus";

    /** Тестовый слой стекла на плашке закреплённого сообщения в чате. */
    public static final String KEY_CHAT_PINNED_GLASS = "chatPinnedGlass";
    public static boolean isChatPinnedGlass() { return getBool(KEY_CHAT_PINNED_GLASS, false); }
    public static void setChatPinnedGlass(boolean value) {
        setBool(KEY_CHAT_PINNED_GLASS, value);
        org.telegram.ui.Components.PengramGlassSkin.notifyChanged();
    }

    // ---- тонкая настройка «жидкого стекла» ----------------------------------
    // Стекло — это не один тумблер: кому-то нужна почти прозрачная плёнка,
    // кому-то плотная плитка с толстой линзой. Значения читаются в отрисовке
    // по многу раз за кадр, поэтому идут через кэш, а не через prefs.

    /** насколько плотно стекло закрашивает размытие, 20…90 % */
    public static final String KEY_GLASS_OPACITY = "tabBarGlassOpacity";
    /** толщина линзы преломления, 4…30 dp */
    public static final String KEY_GLASS_THICKNESS = "tabBarGlassThickness";
    /** сила преломления, 0…150 % */
    public static final String KEY_GLASS_INTENSITY = "tabBarGlassIntensity";
    /** яркость блика под пальцем и при переключении, 0…150 % */
    public static final String KEY_GLASS_GLOW = "tabBarGlassGlow";
    /** бегущий блик при смене вкладки */
    public static final String KEY_GLASS_SHEEN = "tabBarGlassSheen";
    /** блик тянется за пальцем */
    public static final String KEY_GLASS_DRAG = "tabBarGlassDrag";
    /** светлый кант по кромке стекла */
    public static final String KEY_GLASS_RIM = "tabBarGlassRim";

    public static int getGlassOpacity() {
        return Math.max(20, Math.min(90, getIntCached(KEY_GLASS_OPACITY, 56)));
    }

    public static void setGlassOpacity(int percent) {
        setIntValue(KEY_GLASS_OPACITY, Math.max(20, Math.min(90, percent)));
    }

    public static int getGlassThicknessDp() {
        return Math.max(4, Math.min(30, getIntCached(KEY_GLASS_THICKNESS, 20)));
    }

    public static void setGlassThicknessDp(int dp) {
        setIntValue(KEY_GLASS_THICKNESS, Math.max(4, Math.min(30, dp)));
    }

    public static int getGlassIntensity() {
        return Math.max(0, Math.min(150, getIntCached(KEY_GLASS_INTENSITY, 120)));
    }

    public static void setGlassIntensity(int percent) {
        setIntValue(KEY_GLASS_INTENSITY, Math.max(0, Math.min(150, percent)));
    }

    public static int getGlassGlow() {
        return Math.max(0, Math.min(150, getIntCached(KEY_GLASS_GLOW, 130)));
    }

    public static void setGlassGlow(int percent) {
        setIntValue(KEY_GLASS_GLOW, Math.max(0, Math.min(150, percent)));
    }

    public static boolean isGlassSheenEnabled() {
        return getBool(KEY_GLASS_SHEEN, true);
    }

    public static boolean isGlassDragEnabled() {
        return getBool(KEY_GLASS_DRAG, true);
    }

    public static boolean isGlassRimEnabled() {
        return getBool(KEY_GLASS_RIM, true);
    }

    /** Максимально выразительное, но всё ещё прозрачное стекло на всех Pengram-поверхностях. */
    public static void applyJuicyGlassPreset() {
        setTabBarLiquidGlass(true);
        setInputGlass(true);
        setChatListHeaderGlass(true);
        setChatHeaderGlass(true);
        setChatPinnedGlass(true);
        setGlassOpacity(62);
        setGlassThicknessDp(30);
        setGlassIntensity(150);
        setGlassGlow(150);
        setBool(KEY_GLASS_SHEEN, true);
        setBool(KEY_GLASS_DRAG, true);
        setBool(KEY_GLASS_RIM, true);
    }

    // ------------------------------- пункты экрана «Настройки» -------------------------------

    public static final int SETTINGS_ITEM_NOTIFICATIONS = 1;
    public static final int SETTINGS_ITEM_PENGRAM = 2;
    public static final int SETTINGS_ITEM_ACCOUNT = 3;
    public static final int SETTINGS_ITEM_CHAT = 4;
    public static final int SETTINGS_ITEM_PRIVACY = 5;
    public static final int SETTINGS_ITEM_DATA = 6;
    public static final int SETTINGS_ITEM_FOLDERS = 7;
    public static final int SETTINGS_ITEM_DEVICES = 8;
    public static final int SETTINGS_ITEM_POWER = 9;
    public static final int SETTINGS_ITEM_LANGUAGE = 10;

    /** порядок по умолчанию: Pengram, уведомления, дальше как в Telegram */
    private static final int[] SETTINGS_ITEMS_DEFAULT = new int[]{
            SETTINGS_ITEM_PENGRAM,
            SETTINGS_ITEM_NOTIFICATIONS,
            SETTINGS_ITEM_ACCOUNT,
            SETTINGS_ITEM_CHAT,
            SETTINGS_ITEM_PRIVACY,
            SETTINGS_ITEM_DATA,
            SETTINGS_ITEM_FOLDERS,
            SETTINGS_ITEM_DEVICES,
            SETTINGS_ITEM_POWER,
            SETTINGS_ITEM_LANGUAGE
    };

    /** сохранённый порядок пунктов экрана «Настройки» (всегда полный список) */
    /** версия раскладки «Настроек»: растёт, когда меняется порядок по умолчанию */
    private static final int SETTINGS_ORDER_VERSION = 2;

    public static java.util.ArrayList<Integer> getSettingsOrder() {
        init();
        final java.util.ArrayList<Integer> result = new java.util.ArrayList<>();
        if (getIntCached("settingsOrderVersion", 1) < SETTINGS_ORDER_VERSION) {
            // раскладка по умолчанию поменялась — старый сохранённый порядок больше не актуален
            putString("settingsOrder", "");
            putInt("settingsOrderVersion", SETTINGS_ORDER_VERSION);
        }
        final String saved = visualString("settingsOrder");
        if (saved != null && saved.length() > 0) {
            for (String part : saved.split(",")) {
                try {
                    final int id = Integer.parseInt(part.trim());
                    boolean known = false;
                    for (int def : SETTINGS_ITEMS_DEFAULT) {
                        if (def == id) {
                            known = true;
                            break;
                        }
                    }
                    if (known && !result.contains(id)) {
                        result.add(id);
                    }
                } catch (Exception ignore) {
                }
            }
        }
        for (int def : SETTINGS_ITEMS_DEFAULT) {
            if (!result.contains(def)) {
                result.add(def);
            }
        }
        return result;
    }

    public static void setSettingsOrder(java.util.List<Integer> order) {
        init();
        final StringBuilder sb = new StringBuilder();
        for (int id : order) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(id);
        }
        putString("settingsOrder", sb.toString());
        putInt("settingsOrderVersion", SETTINGS_ORDER_VERSION);
    }

    private static String settingsItemKey(int id) {
        return "settingsHidden_" + id;
    }

    public static boolean isSettingsItemHidden(int id) {
        return getBool(settingsItemKey(id), false);
    }

    public static void setSettingsItemHidden(int id, boolean hidden) {
        setBool(settingsItemKey(id), hidden);
    }

    public static int getHiddenSettingsItemsCount() {
        int count = 0;
        for (int id : SETTINGS_ITEMS_DEFAULT) {
            if (isSettingsItemHidden(id)) {
                count++;
            }
        }
        return count;
    }

    /** строка-название пункта экрана «Настройки» */
    public static int getSettingsItemTitle(int id) {
        switch (id) {
            case SETTINGS_ITEM_NOTIFICATIONS: return org.telegram.messenger.R.string.SettingsNotifications;
            case SETTINGS_ITEM_PENGRAM: return org.telegram.messenger.R.string.PengramSettings;
            case SETTINGS_ITEM_ACCOUNT: return org.telegram.messenger.R.string.SettingsAccount;
            case SETTINGS_ITEM_CHAT: return org.telegram.messenger.R.string.SettingsChat;
            case SETTINGS_ITEM_PRIVACY: return org.telegram.messenger.R.string.SettingsPrivacySecurity;
            case SETTINGS_ITEM_DATA: return org.telegram.messenger.R.string.SettingsData;
            case SETTINGS_ITEM_FOLDERS: return org.telegram.messenger.R.string.SettingsFolders;
            case SETTINGS_ITEM_DEVICES: return org.telegram.messenger.R.string.SettingsDevices;
            case SETTINGS_ITEM_POWER: return org.telegram.messenger.R.string.SettingsPowerSaving;
            case SETTINGS_ITEM_LANGUAGE:
            default: return org.telegram.messenger.R.string.SettingsLanguage;
        }
    }

    public static int getSettingsItemIcon(int id) {
        switch (id) {
            case SETTINGS_ITEM_NOTIFICATIONS: return org.telegram.messenger.R.drawable.settings_sounds;
            case SETTINGS_ITEM_PENGRAM: return org.telegram.messenger.R.drawable.settings_features;
            case SETTINGS_ITEM_ACCOUNT: return org.telegram.messenger.R.drawable.settings_account;
            case SETTINGS_ITEM_CHAT: return org.telegram.messenger.R.drawable.settings_chat;
            case SETTINGS_ITEM_PRIVACY: return org.telegram.messenger.R.drawable.settings_privacy;
            case SETTINGS_ITEM_DATA: return org.telegram.messenger.R.drawable.settings_data;
            case SETTINGS_ITEM_FOLDERS: return org.telegram.messenger.R.drawable.settings_folders;
            case SETTINGS_ITEM_DEVICES: return org.telegram.messenger.R.drawable.settings_devices;
            case SETTINGS_ITEM_POWER: return org.telegram.messenger.R.drawable.settings_power;
            case SETTINGS_ITEM_LANGUAGE:
            default: return org.telegram.messenger.R.drawable.settings_language;
        }
    }

    /** «зальгофицированный» пример текста — чтобы было видно, что именно вырезает фильтр */
    public static CharSequence zalgoSample(CharSequence text) {
        if (text == null) {
            return "";
        }
        final char[] above = new char[]{'\u0301', '\u0308', '\u030A', '\u0352', '\u0360'};
        final char[] below = new char[]{'\u0323', '\u0330', '\u032C'};
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); ++i) {
            final char c = text.charAt(i);
            sb.append(c);
            if (Character.isLetterOrDigit(c)) {
                sb.append(above[i % above.length]);
                sb.append(above[(i + 2) % above.length]);
                sb.append(below[i % below.length]);
            }
        }
        return sb.toString();
    }

    /** зальгофицировать только одно слово внутри строки (для подписей в настройках) */
    public static CharSequence zalgoWord(CharSequence text, String word) {
        if (text == null) {
            return "";
        }
        if (word == null || word.length() == 0) {
            return text;
        }
        if (isZalgoFilter()) {
            // Фильтр включён — он обязан чистить текст и у себя в описании тоже:
            // слово показываем обычными символами. Выключат — снова «сломаем».
            return filterZalgo(text);
        }
        final String src = text.toString();
        final int index = src.indexOf(word);
        if (index < 0) {
            return text;
        }
        return src.substring(0, index) + zalgoSample(word) + src.substring(index + word.length());
    }

    /** подходит ли ID под поисковый запрос (для поиска людей и чатов по номеру) */
    public static boolean idMatches(long id, String query) {
        if (query == null) {
            return false;
        }
        final String q = query.trim();
        if (q.length() < 3) {
            return false;
        }
        for (int a = 0; a < q.length(); ++a) {
            final char c = q.charAt(a);
            if (a == 0 && (c == '-' || c == '+')) {
                continue;
            }
            if (c < '0' || c > '9') {
                return false;
            }
        }
        String needle = q;
        if (needle.startsWith("-") || needle.startsWith("+")) {
            needle = needle.substring(1);
        }
        if (needle.length() < 3) {
            return false;
        }
        final String digits = String.valueOf(Math.abs(id));
        if (needle.startsWith("100") && needle.length() > 3) {
            // Bot API id канала: -100xxxxxxxxxx
            if (digits.startsWith(needle.substring(3))) {
                return true;
            }
        }
        if (digits.startsWith(needle)) {
            return true;
        }
        // хвост ID помнится чаще начала — ищем вхождение, но только для длинных запросов
        return needle.length() >= 5 && digits.contains(needle);
    }

    /** разобрать строку в peer id: принимаем 123, -100123, @name отбрасываем */
    public static long parsePeerId(String query) {
        // разбор живёт в PengramPeerId: он понимает и «id: 123», и tg://user?id=123, и -100…
        return PengramPeerId.parse(query);
    }

    // ------------------------------- пересылка трека -------------------------------

    /** спросить при нажатии */
    public static final int TRACK_FORWARD_ASK = 0;
    /** переслать как своё сообщение, без «переслано от …» */
    public static final int TRACK_FORWARD_AS_ME = 1;
    /** обычная пересылка с именем отправителя */
    public static final int TRACK_FORWARD_WITH_AUTHOR = 2;

    public static final String KEY_TRACK_FORWARD_BUTTON = "trackForwardButton";
    public static final String KEY_TRACK_FORWARD_CAPTION = "trackForwardCaption";

    /** показывать ли кнопку пересылки в плеере */
    public static boolean isTrackForwardButton() { return getBool(KEY_TRACK_FORWARD_BUTTON, true); }

    /** добавлять ли отдельным сообщением подпись «исполнитель — название» */
    public static boolean isTrackForwardCaption() { return getBool(KEY_TRACK_FORWARD_CAPTION, false); }

    public static int getTrackForwardMode() {
        final int value = getIntCached("trackForwardMode", TRACK_FORWARD_ASK);
        return value < TRACK_FORWARD_ASK || value > TRACK_FORWARD_WITH_AUTHOR ? TRACK_FORWARD_ASK : value;
    }

    public static void setTrackForwardMode(int mode) {
        putInt("trackForwardMode", mode < TRACK_FORWARD_ASK || mode > TRACK_FORWARD_WITH_AUTHOR ? TRACK_FORWARD_ASK : mode);
    }

    // The share-card button sends to the currently open writable chat only.
    public static final String KEY_TRACK_CARD_FORMAT = "trackCardFormat";
    public static final String KEY_TRACK_CARD_LINK = "trackCardLink";
    public static final String KEY_TRACK_CARD_BRAND = "trackCardBrand";
    public static final int TRACK_CARD_IMAGE = 0;
    public static final int TRACK_CARD_TEXT = 1;
    public static int getTrackCardFormat() {
        return getIntCached(KEY_TRACK_CARD_FORMAT, TRACK_CARD_IMAGE) == TRACK_CARD_TEXT ? TRACK_CARD_TEXT : TRACK_CARD_IMAGE;
    }
    public static void setTrackCardFormat(int format) {
        putInt(KEY_TRACK_CARD_FORMAT, format == TRACK_CARD_TEXT ? TRACK_CARD_TEXT : TRACK_CARD_IMAGE);
    }
    public static boolean isTrackCardLink() { return getBool(KEY_TRACK_CARD_LINK, true); }
    public static boolean isTrackCardBrand() { return getBool(KEY_TRACK_CARD_BRAND, true); }

    // ------------------------------- пункты меню чата -------------------------------

    public static final int CHAT_ITEM_PENGRAM = 1;
    public static final int CHAT_ITEM_TO_BEGINNING = 2;
    public static final int CHAT_ITEM_COPY_ID = 3;
    public static final int CHAT_ITEM_SAVED_MEDIA = 4;
    public static final int CHAT_ITEM_VIEW_DELETED = 5;
    public static final int CHAT_ITEM_DELETE_MY_MESSAGES = 6;
    public static final int CHAT_ITEM_CHAT_MUSIC = 7;

    /**
     * Всё, что вообще можно расставить в «трёх точках» и в острове.
     *
     * <p>Раньше порядок сверялся только со старым списком по умолчанию, где не
     * было музыки чата: пункт сохранялся в настройках, но при чтении отбрасывался
     * — включить его было нельзя, а после любого перетаскивания он исчезал.
     * {@link #CHAT_ITEM_PENGRAM} сюда не входит: это legacy-идентификатор без
     * действия, ему нечего делать в редакторе меню.
     */
    private static final int[] CHAT_ITEMS_ALL = new int[]{
            CHAT_ITEM_VIEW_DELETED, CHAT_ITEM_TO_BEGINNING, CHAT_ITEM_COPY_ID, CHAT_ITEM_SAVED_MEDIA,
            CHAT_ITEM_DELETE_MY_MESSAGES, CHAT_ITEM_CHAT_MUSIC
    };

    /** где живёт пункт: в самом меню «три точки» или внутри острова Pengram */
    public static final int CHAT_PLACE_MAIN = 0;
    public static final int CHAT_PLACE_ISLAND = 1;

    /** куда помещён пункт меню чата */
    public static int getChatItemPlacement(int id) {
        init();
        final int def = (id == CHAT_ITEM_VIEW_DELETED || id == CHAT_ITEM_DELETE_MY_MESSAGES) ? CHAT_PLACE_ISLAND : CHAT_PLACE_MAIN;
        final int value = getIntCached("chatItemPlace_" + id, def);
        return value == CHAT_PLACE_ISLAND ? CHAT_PLACE_ISLAND : CHAT_PLACE_MAIN;
    }

    public static void setChatItemPlacement(int id, int place) {
        putInt("chatItemPlace_" + id, place == CHAT_PLACE_ISLAND ? CHAT_PLACE_ISLAND : CHAT_PLACE_MAIN);
    }

    /** пункты, которые нужно показать в острове Pengram (в выбранном порядке) */
    public static java.util.ArrayList<Integer> getChatIslandItems() {
        final java.util.ArrayList<Integer> result = new java.util.ArrayList<>();
        for (int id : getChatItemsOrder()) {
            if (!isChatItemHidden(id) && getChatItemPlacement(id) == CHAT_PLACE_ISLAND) {
                result.add(id);
            }
        }
        return result;
    }

    /** пункты, которые идут прямо в «три точки» чата */
    public static java.util.ArrayList<Integer> getChatMainItems() {
        final java.util.ArrayList<Integer> result = new java.util.ArrayList<>();
        for (int id : getChatItemsOrder()) {
            if (!isChatItemHidden(id) && getChatItemPlacement(id) == CHAT_PLACE_MAIN) {
                result.add(id);
            }
        }
        return result;
    }

    /** порядок наших пунктов в «трёх точках» чата */
    public static java.util.ArrayList<Integer> getChatItemsOrder() {
        init();
        final java.util.ArrayList<Integer> result = new java.util.ArrayList<>();
        final String saved = visualString("chatItemsOrder");
        if (saved != null && !saved.isEmpty()) {
            for (String part : saved.split(",")) {
                try {
                    final int id = Integer.parseInt(part.trim());
                    if (knownChatItem(id) && !result.contains(id)) {
                        result.add(id);
                    }
                } catch (Throwable ignore) {
                }
            }
        }
        for (int known : CHAT_ITEMS_ALL) {
            if (!result.contains(known)) {
                result.add(known);
            }
        }
        return result;
    }

    private static boolean knownChatItem(int id) {
        for (int known : CHAT_ITEMS_ALL) {
            if (known == id) {
                return true;
            }
        }
        return false;
    }

    public static void setChatItemsOrder(java.util.List<Integer> order) {
        if (order == null) {
            return;
        }
        final StringBuilder sb = new StringBuilder();
        for (int a = 0; a < order.size(); ++a) {
            final int id = order.get(a);
            if (!knownChatItem(id)) {
                continue;
            }
            if (sb.length() > 0) sb.append(',');
            sb.append(id);
        }
        putString("chatItemsOrder", sb.toString());
    }

    public static boolean isChatItemHidden(int id) {
        // музыка чата — новый пункт: пока его не включили в редакторе меню,
        // «три точки» выглядят как раньше
        return getBool("chatItemHidden_" + id, id == CHAT_ITEM_COPY_ID
                || id == CHAT_ITEM_SAVED_MEDIA || id == CHAT_ITEM_CHAT_MUSIC);
    }

    public static void setChatItemHidden(int id, boolean hidden) {
        setBool("chatItemHidden_" + id, hidden);
    }

    public static int getHiddenChatItemsCount() {
        int count = 0;
        for (int id : CHAT_ITEMS_ALL) {
            if (isChatItemHidden(id)) {
                count++;
            }
        }
        return count;
    }

    /**
     * Отпечаток меню «три точки»: включено ли оно, где живут наши пункты, что
     * скрыто, в каком они порядке и какие быстрые действия к ним добавлены.
     * Всё это меняется в настройках, пока чат открыт, поэтому по изменению
     * отпечатка меню пересобирается на месте — без перезахода в чат.
     */
    public static int chatMenuSignature() {
        int hash = 17;
        hash = hash * 31 + (isChatMenuEnabled() ? 1 : 0);
        hash = hash * 31 + getChatMenuPosition();
        for (int id : getChatItemsOrder()) {
            hash = hash * 31 + id;
            hash = hash * 31 + (isChatItemHidden(id) ? 1 : 0);
            hash = hash * 31 + getChatItemPlacement(id);
        }
        final int quickCount = getQuickActionCount();
        hash = hash * 31 + quickCount;
        for (int a = 0; a < quickCount; ++a) {
            hash = hash * 31 + getQuickActionType(a);
            final String name = getQuickActionName(a);
            hash = hash * 31 + (name == null ? 0 : name.hashCode());
            final String value = getQuickActionValue(a);
            hash = hash * 31 + (value == null ? 0 : value.hashCode());
        }
        return hash;
    }

    public static int getChatItemTitle(int id) {
        switch (id) {
            case CHAT_ITEM_TO_BEGINNING: return org.telegram.messenger.R.string.PengramJumpToBeginning;
            case CHAT_ITEM_COPY_ID: return org.telegram.messenger.R.string.PengramCopyChatId;
            case CHAT_ITEM_SAVED_MEDIA: return org.telegram.messenger.R.string.PengramChatItemSavedMedia;
            case CHAT_ITEM_VIEW_DELETED: return org.telegram.messenger.R.string.PengramViewDeleted;
            case CHAT_ITEM_DELETE_MY_MESSAGES: return org.telegram.messenger.R.string.PengramDeleteMyMessages;
            case CHAT_ITEM_CHAT_MUSIC: return org.telegram.messenger.R.string.PengramChatMusicTitle;
            case CHAT_ITEM_PENGRAM:
            default: return org.telegram.messenger.R.string.PengramMenuTitle;
        }
    }

    public static int getChatItemIcon(int id) {
        switch (id) {
            case CHAT_ITEM_TO_BEGINNING: return org.telegram.messenger.R.drawable.msg_go_up;
            case CHAT_ITEM_COPY_ID: return org.telegram.messenger.R.drawable.msg_copy;
            case CHAT_ITEM_SAVED_MEDIA: return org.telegram.messenger.R.drawable.msg_saved;
            case CHAT_ITEM_VIEW_DELETED: return org.telegram.messenger.R.drawable.msg_delete;
            case CHAT_ITEM_DELETE_MY_MESSAGES: return org.telegram.messenger.R.drawable.msg_delete;
            case CHAT_ITEM_CHAT_MUSIC: return org.telegram.messenger.R.drawable.msg_played;
            case CHAT_ITEM_PENGRAM:
            default: return org.telegram.messenger.R.drawable.msg_viewchats;
        }
    }

    // ------------------------------- островок действий сообщения -------------------------------

    /*
     * Действия в меню сообщения по умолчанию длинным списком идут сверху вниз.
     * Островок — горизонтальная полоса с самыми частыми кнопками, прикреплённая
     * к тому же поповеру: выбранные действия уезжают из списка в островок, и
     * меню становится короче. Идентификаторы стабильны: на них завязаны и
     * порядок, и «где живёт кнопка», поэтому менять числа нельзя.
     */

    public static final int MSG_ACTION_REPLY = 1;
    public static final int MSG_ACTION_COPY = 2;
    public static final int MSG_ACTION_COPY_LINK = 3;
    public static final int MSG_ACTION_FORWARD = 4;
    public static final int MSG_ACTION_EDIT = 5;
    public static final int MSG_ACTION_PIN = 6;
    public static final int MSG_ACTION_UNPIN = 7;
    public static final int MSG_ACTION_SAVE = 8;
    public static final int MSG_ACTION_SHARE = 9;
    public static final int MSG_ACTION_QUOTE = 10;
    public static final int MSG_ACTION_ARCHIVE = 11;
    public static final int MSG_ACTION_COPY_ID = 12;
    public static final int MSG_ACTION_AI = 13;
    public static final int MSG_ACTION_RESEND = 14;
    /**
     * Служебное действие: не настраивается в редакторе, а подставляется в
     * слот «Скопировать ссылку», когда ссылки у сообщения нет (личный чат).
     * Так на месте бесполезной кнопки оказывается удаление.
     */
    public static final int MSG_ACTION_DELETE = 15;

    /** служебное значение жеста: ничего не делать */
    public static final int MSG_ACTION_NONE = 0;
    /** служебное значение двойного тапа: стандартная реакция по сообщению */
    public static final int MSG_ACTION_REACTION = 16;
    /** перевод сообщения (доступен свайпу/даблтапу; в островке не выставляется) */
    public static final int MSG_ACTION_TRANSLATE = 17;

    /** действия, доступные жестам по сообщению: свайпу и двойному тапу */
    public static final int[] GESTURE_MESSAGE_ACTIONS = new int[]{
            MSG_ACTION_NONE, MSG_ACTION_REPLY, MSG_ACTION_REACTION, MSG_ACTION_COPY,
            MSG_ACTION_COPY_LINK, MSG_ACTION_FORWARD, MSG_ACTION_EDIT, MSG_ACTION_DELETE,
            MSG_ACTION_SAVE, MSG_ACTION_ARCHIVE, MSG_ACTION_TRANSLATE
    };

    /** внешний переводчик чатов: 0 — только Telegram (нужен Premium), 1 — Google без Premium, 2 — Yandex без Premium, 3 — Microsoft без Premium, 4 — авто: цепочка Microsoft → Yandex → Google до первого успеха */
    public static final int EXTERNAL_TRANSLATOR_TELEGRAM = 0;
    public static final int EXTERNAL_TRANSLATOR_GOOGLE = 1;
    public static final int EXTERNAL_TRANSLATOR_YANDEX = 2;
    public static final int EXTERNAL_TRANSLATOR_MICROSOFT = 3;
    public static final int EXTERNAL_TRANSLATOR_AUTO = 4;
    public static final String KEY_EXTERNAL_TRANSLATOR = "externalTranslator";

    /** больше шести кнопок в одной полосе уже не читаются — и не попадают пальцем */
    public static final int MESSAGE_ISLAND_LIMIT = 6;

    public static final int[] MESSAGE_ISLAND_ACTIONS = new int[]{
            MSG_ACTION_REPLY, MSG_ACTION_COPY, MSG_ACTION_COPY_LINK, MSG_ACTION_FORWARD,
            MSG_ACTION_EDIT, MSG_ACTION_PIN, MSG_ACTION_UNPIN, MSG_ACTION_SAVE,
            MSG_ACTION_SHARE, MSG_ACTION_QUOTE, MSG_ACTION_ARCHIVE, MSG_ACTION_COPY_ID,
            MSG_ACTION_AI, MSG_ACTION_RESEND
    };

    /** по умолчанию в островке стоит ровно то, что просили: ответить, копировать, ссылка, переслать */
    private static final int[] MESSAGE_ISLAND_DEFAULT = new int[]{
            MSG_ACTION_REPLY, MSG_ACTION_COPY, MSG_ACTION_COPY_LINK, MSG_ACTION_FORWARD
    };

    public static final String KEY_MESSAGE_ISLAND = "messageIslandEnabled";
    public static final String KEY_MESSAGE_ISLAND_LABELS = "messageIslandLabels";
    public static final String KEY_MESSAGE_ISLAND_COMPACT = "messageIslandCompact";
    public static final String KEY_MESSAGE_ISLAND_HAPTIC = "messageIslandHaptic";
    public static final String KEY_MESSAGE_ISLAND_POSITION = "messageIslandPosition";
    public static final String KEY_MESSAGE_ISLAND_TINT = "messageIslandTint";
    /** оформление островка в стиле Material 3 (формы, типографика, state layer) */
    public static final String KEY_MESSAGE_ISLAND_MD3 = "messageIslandMd3";
    /** вместо недоступной ссылки показывать удаление */
    public static final String KEY_MESSAGE_ISLAND_LINK_TRASH = "messageIslandLinkTrash";
    public static final String KEY_SWIPE_MESSAGE_ACTION = "swipeMessageAction";
    public static final String KEY_DOUBLE_TAP_MESSAGE_ACTION = "doubleTapMessageAction";

    public static final int MESSAGE_ISLAND_POSITION_TOP = 0;
    public static final int MESSAGE_ISLAND_POSITION_BOTTOM = 1;

    public static final int MESSAGE_ISLAND_TINT_PLAIN = 0;
    public static final int MESSAGE_ISLAND_TINT_SOFT = 1;
    public static final int MESSAGE_ISLAND_TINT_ACCENT = 2;

    /** островок выключен по умолчанию: база должна выглядеть как раньше */
    public static boolean isMessageIslandEnabled() {
        return getBool(KEY_MESSAGE_ISLAND, false);
    }

    public static void setMessageIslandEnabled(boolean value) {
        setBool(KEY_MESSAGE_ISLAND, value);
    }

    /** действие свайпа по сообщению; по умолчанию — ответ, как в стоке */
    public static int getSwipeMessageAction() {
        int value = getIntCached(KEY_SWIPE_MESSAGE_ACTION, MSG_ACTION_REPLY);
        return isGestureMessageAction(value) ? value : MSG_ACTION_NONE;
    }

    public static void setSwipeMessageAction(int value) {
        setIntValue(KEY_SWIPE_MESSAGE_ACTION, isGestureMessageAction(value) ? value : MSG_ACTION_NONE);
    }

    /** действие двойного тапа по сообщению; по умолчанию — реакция, как в стоке */
    public static int getDoubleTapMessageAction() {
        int value = getIntCached(KEY_DOUBLE_TAP_MESSAGE_ACTION, MSG_ACTION_REACTION);
        return isGestureMessageAction(value) ? value : MSG_ACTION_REACTION;
    }

    public static void setDoubleTapMessageAction(int value) {
        setIntValue(KEY_DOUBLE_TAP_MESSAGE_ACTION, isGestureMessageAction(value) ? value : MSG_ACTION_REACTION);
    }

    /** внешний переводчик чатов; по умолчанию — только Telegram */
    public static int getExternalTranslator() {
        // Pengram: по умолчанию Auto-цепочка внешних провайдеров, чтобы перевод
        // чатов работал без Premium из коробки. Явно выбранный Telegram (для
        // Premium) или конкретный провайдер сохраняются как есть.
        int value = getIntCached(KEY_EXTERNAL_TRANSLATOR, EXTERNAL_TRANSLATOR_AUTO);
        return value == EXTERNAL_TRANSLATOR_GOOGLE || value == EXTERNAL_TRANSLATOR_YANDEX
                || value == EXTERNAL_TRANSLATOR_MICROSOFT || value == EXTERNAL_TRANSLATOR_AUTO
                ? value : EXTERNAL_TRANSLATOR_TELEGRAM;
    }

    public static void setExternalTranslator(int value) {
        setIntValue(KEY_EXTERNAL_TRANSLATOR,
                value == EXTERNAL_TRANSLATOR_GOOGLE || value == EXTERNAL_TRANSLATOR_YANDEX
                        || value == EXTERNAL_TRANSLATOR_MICROSOFT || value == EXTERNAL_TRANSLATOR_AUTO
                        ? value : EXTERNAL_TRANSLATOR_TELEGRAM);
    }

    public static boolean isGestureMessageAction(int action) {
        for (int gestureAction : GESTURE_MESSAGE_ACTIONS) {
            if (gestureAction == action) {
                return true;
            }
        }
        return false;
    }

    public static boolean isMessageIslandLabels() {
        return getBool(KEY_MESSAGE_ISLAND_LABELS, true);
    }

    public static boolean isMessageIslandCompact() {
        return getBool(KEY_MESSAGE_ISLAND_COMPACT, false);
    }

    /** вибрация островка уважает и общий переключатель тактильной отдачи */
    public static boolean isMessageIslandHaptic() {
        return getBool(KEY_MESSAGE_ISLAND_HAPTIC, true) && isVibrationEnabled();
    }

    /** по умолчанию островок снизу — ближе к пальцу, меню раскрывается вверх */
    public static int getMessageIslandPosition() {
        return getIntCached(KEY_MESSAGE_ISLAND_POSITION, MESSAGE_ISLAND_POSITION_BOTTOM)
                == MESSAGE_ISLAND_POSITION_TOP
                ? MESSAGE_ISLAND_POSITION_TOP : MESSAGE_ISLAND_POSITION_BOTTOM;
    }

    public static void setMessageIslandPosition(int value) {
        setIntValue(KEY_MESSAGE_ISLAND_POSITION, value == MESSAGE_ISLAND_POSITION_BOTTOM
                ? MESSAGE_ISLAND_POSITION_BOTTOM : MESSAGE_ISLAND_POSITION_TOP);
    }

    /**
     * Островок — часть того же всплывающего меню, поэтому и стиль у них общий:
     * один переключатель Material 3 на всё меню (строки + островок), а не два
     * разных тумблера в разных разделах настроек.
     */
    public static boolean isMessageIslandMd3() {
        return org.telegram.messenger.PengramMD3.menus();
    }

    /** оставлено для совместимости: пишем и общий флаг меню, и старый ключ */
    public static void setMessageIslandMd3(boolean value) {
        setBool(KEY_MESSAGE_ISLAND_MD3, value);
        setBool(org.telegram.messenger.PengramMD3.KEY_MENUS, value);
    }

    /** пустой слот ссылки превращается в корзину — выключить можно настройкой */
    public static boolean isMessageIslandLinkTrash() {
        return getBool(KEY_MESSAGE_ISLAND_LINK_TRASH, true);
    }

    public static final String KEY_DELETE_FOR_PEER_DEFAULT = "deleteForPeerDefault";
    /** Галочка «также удалить у собеседника» в диалоге удаления стартует включённой */
    public static boolean isDeleteForPeerDefault() {
        return getBool(KEY_DELETE_FOR_PEER_DEFAULT, false);
    }

    public static int getMessageIslandTint() {
        final int value = getIntCached(KEY_MESSAGE_ISLAND_TINT, MESSAGE_ISLAND_TINT_SOFT);
        return value < 0 || value > MESSAGE_ISLAND_TINT_ACCENT ? MESSAGE_ISLAND_TINT_SOFT : value;
    }

    public static void setMessageIslandTint(int value) {
        setIntValue(KEY_MESSAGE_ISLAND_TINT, value < 0 || value > MESSAGE_ISLAND_TINT_ACCENT
                ? MESSAGE_ISLAND_TINT_SOFT : value);
    }

    /** порядок всех действий: и тех, что в островке, и тех, что остались в меню */
    public static java.util.ArrayList<Integer> getMessageIslandOrder() {
        init();
        final java.util.ArrayList<Integer> result = new java.util.ArrayList<>();
        final String saved = visualString("messageIslandOrder");
        if (saved != null && !saved.isEmpty()) {
            for (String part : saved.split(",")) {
                try {
                    final int id = Integer.parseInt(part.trim());
                    if (knownMessageAction(id) && !result.contains(id)) {
                        result.add(id);
                    }
                } catch (Throwable ignore) {
                }
            }
        }
        for (int known : MESSAGE_ISLAND_ACTIONS) {
            if (!result.contains(known)) {
                result.add(known);
            }
        }
        return result;
    }

    public static void setMessageIslandOrder(java.util.List<Integer> order) {
        if (order == null) {
            return;
        }
        final StringBuilder sb = new StringBuilder();
        for (int a = 0; a < order.size(); ++a) {
            final int id = order.get(a);
            if (!knownMessageAction(id)) {
                continue;
            }
            if (sb.length() > 0) sb.append(',');
            sb.append(id);
        }
        putString("messageIslandOrder", sb.toString());
    }

    private static boolean knownMessageAction(int id) {
        for (int known : MESSAGE_ISLAND_ACTIONS) {
            if (known == id) {
                return true;
            }
        }
        return false;
    }

    /** кнопка стоит в островке (true) или осталась строкой в меню (false) */
    public static boolean isMessageIslandItem(int id) {
        init();
        boolean def = false;
        for (int known : MESSAGE_ISLAND_DEFAULT) {
            if (known == id) {
                def = true;
                break;
            }
        }
        return getBool("messageIslandPlace_" + id, def);
    }

    public static void setMessageIslandItem(int id, boolean inIsland) {
        if (!knownMessageAction(id)) {
            return;
        }
        setBool("messageIslandPlace_" + id, inIsland);
    }

    /** итоговый набор островка в выбранном порядке, не больше лимита */
    public static java.util.ArrayList<Integer> getMessageIslandItems() {
        final java.util.ArrayList<Integer> result = new java.util.ArrayList<>();
        for (int id : getMessageIslandOrder()) {
            if (isMessageIslandItem(id)) {
                result.add(id);
                if (result.size() >= MESSAGE_ISLAND_LIMIT) {
                    break;
                }
            }
        }
        return result;
    }

    public static int getMessageIslandItemsCount() {
        int count = 0;
        for (int id : getMessageIslandOrder()) {
            if (isMessageIslandItem(id)) {
                count++;
            }
        }
        // Старые prefs могли сохранить больше кнопок, чем влезает в полосу.
        return Math.min(count, MESSAGE_ISLAND_LIMIT);
    }

    public static int getMessageIslandItemTitle(int id) {
        switch (id) {
            case MSG_ACTION_REPLY: return org.telegram.messenger.R.string.Reply;
            case MSG_ACTION_COPY: return org.telegram.messenger.R.string.Copy;
            case MSG_ACTION_COPY_LINK: return org.telegram.messenger.R.string.CopyLink;
            case MSG_ACTION_FORWARD: return org.telegram.messenger.R.string.Forward;
            case MSG_ACTION_EDIT: return org.telegram.messenger.R.string.Edit;
            case MSG_ACTION_PIN: return org.telegram.messenger.R.string.PinMessage;
            case MSG_ACTION_UNPIN: return org.telegram.messenger.R.string.UnpinMessage;
            case MSG_ACTION_SAVE: return org.telegram.messenger.R.string.SaveToGallery;
            case MSG_ACTION_SHARE: return org.telegram.messenger.R.string.ShareFile;
            case MSG_ACTION_QUOTE: return org.telegram.messenger.R.string.PengramQuoteMenu;
            case MSG_ACTION_ARCHIVE: return org.telegram.messenger.R.string.PengramMenuSaveToSaved;
            case MSG_ACTION_COPY_ID: return org.telegram.messenger.R.string.PengramMenuCopyMessageId;
            case MSG_ACTION_AI: return org.telegram.messenger.R.string.PengramAIMenu;
            case MSG_ACTION_RESEND: return org.telegram.messenger.R.string.PengramResendHere;
            case MSG_ACTION_DELETE: return org.telegram.messenger.R.string.Delete;
            default: return org.telegram.messenger.R.string.Reply;
        }
    }

    /**
     * Короткая подпись для кнопки островка: полные строки меню в узкую
     * колонку не влезают («Скопировать ссылку» превращается в «Скопирова…»).
     */
    public static int getMessageIslandItemShortTitle(int id) {
        switch (id) {
            case MSG_ACTION_REPLY: return org.telegram.messenger.R.string.PengramIslandBtnReply;
            case MSG_ACTION_COPY: return org.telegram.messenger.R.string.PengramIslandBtnCopy;
            case MSG_ACTION_COPY_LINK: return org.telegram.messenger.R.string.PengramIslandBtnCopyLink;
            case MSG_ACTION_FORWARD: return org.telegram.messenger.R.string.PengramIslandBtnForward;
            case MSG_ACTION_EDIT: return org.telegram.messenger.R.string.PengramIslandBtnEdit;
            case MSG_ACTION_PIN: return org.telegram.messenger.R.string.PengramIslandBtnPin;
            case MSG_ACTION_UNPIN: return org.telegram.messenger.R.string.PengramIslandBtnUnpin;
            case MSG_ACTION_SAVE: return org.telegram.messenger.R.string.PengramIslandBtnSave;
            case MSG_ACTION_SHARE: return org.telegram.messenger.R.string.PengramIslandBtnShare;
            case MSG_ACTION_QUOTE: return org.telegram.messenger.R.string.PengramIslandBtnQuote;
            case MSG_ACTION_ARCHIVE: return org.telegram.messenger.R.string.PengramIslandBtnSaved;
            case MSG_ACTION_COPY_ID: return org.telegram.messenger.R.string.PengramIslandBtnCopyId;
            case MSG_ACTION_AI: return org.telegram.messenger.R.string.PengramIslandBtnAi;
            case MSG_ACTION_RESEND: return org.telegram.messenger.R.string.PengramIslandBtnResend;
            case MSG_ACTION_DELETE: return org.telegram.messenger.R.string.PengramIslandBtnDelete;
            default: return org.telegram.messenger.R.string.PengramIslandBtnReply;
        }
    }

    public static int getMessageIslandItemIcon(int id) {
        switch (id) {
            case MSG_ACTION_REPLY: return org.telegram.messenger.R.drawable.menu_reply;
            case MSG_ACTION_COPY: return org.telegram.messenger.R.drawable.msg_copy;
            case MSG_ACTION_COPY_LINK: return org.telegram.messenger.R.drawable.msg_link;
            case MSG_ACTION_FORWARD: return org.telegram.messenger.R.drawable.msg_forward;
            case MSG_ACTION_EDIT: return org.telegram.messenger.R.drawable.msg_edit;
            case MSG_ACTION_PIN: return org.telegram.messenger.R.drawable.msg_pin;
            case MSG_ACTION_UNPIN: return org.telegram.messenger.R.drawable.msg_unpin;
            case MSG_ACTION_SAVE: return org.telegram.messenger.R.drawable.msg_gallery;
            case MSG_ACTION_SHARE: return org.telegram.messenger.R.drawable.msg_shareout;
            case MSG_ACTION_QUOTE: return org.telegram.messenger.R.drawable.filled_reply_quote;
            case MSG_ACTION_ARCHIVE: return org.telegram.messenger.R.drawable.msg_saved;
            case MSG_ACTION_COPY_ID: return org.telegram.messenger.R.drawable.msg_copy;
            case MSG_ACTION_AI: return org.telegram.messenger.R.drawable.msg_bot;
            case MSG_ACTION_RESEND: return org.telegram.messenger.R.drawable.msg_send;
            case MSG_ACTION_DELETE: return org.telegram.messenger.R.drawable.msg_delete;
            default: return org.telegram.messenger.R.drawable.msg_copy;
        }
    }

    // ------------------------------- история поиска -------------------------------

    /** ключ: недавние переходы по настройкам Pengram (стабильные ID пунктов, как в поиске Telegram) */
    private static final String KEY_SEARCH_RECENT = "settingsSearchRecentEntries";
    /** устаревший ключ текстовых запросов — очищается автоматически */
    private static final String KEY_SEARCH_HISTORY_LEGACY = "settingsSearchHistory";
    public static final int SEARCH_HISTORY_MAX = 20;

    /**
     * Недавние переходы в поиске по настройкам Pengram — сохраняется сам целевой
     * пункт настройки (стабильный ID из PengramSearchIndex.IDS), а не сырой текст запроса.
     */
    public static java.util.ArrayList<Integer> getRecentSearchIds() {
        final java.util.ArrayList<Integer> result = new java.util.ArrayList<>();
        if (!visualString(KEY_SEARCH_HISTORY_LEGACY).isEmpty()) {
            putString(KEY_SEARCH_HISTORY_LEGACY, "");
        }
        final String saved = visualString(KEY_SEARCH_RECENT);
        if (saved == null || saved.isEmpty()) {
            return result;
        }
        for (String part : saved.split("[,\\n]")) {
            final String token = part.trim();
            if (token.isEmpty()) {
                continue;
            }
            try {
                final int id = Integer.parseInt(token);
                if (id > 0 && !result.contains(id) && result.size() < SEARCH_HISTORY_MAX) {
                    result.add(id);
                }
            } catch (NumberFormatException ignore) {
            }
        }
        return result;
    }

    public static void addRecentSearchId(int stableId) {
        if (stableId <= 0) {
            return;
        }
        final java.util.ArrayList<Integer> history = getRecentSearchIds();
        history.remove(Integer.valueOf(stableId));
        history.add(0, stableId);
        while (history.size() > SEARCH_HISTORY_MAX) {
            history.remove(history.size() - 1);
        }
        saveRecentSearchIds(history);
    }

    public static void removeRecentSearchId(int stableId) {
        if (stableId <= 0) {
            return;
        }
        final java.util.ArrayList<Integer> history = getRecentSearchIds();
        if (history.remove(Integer.valueOf(stableId))) {
            saveRecentSearchIds(history);
        }
    }

    private static void saveRecentSearchIds(java.util.List<Integer> ids) {
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            final Integer id = ids.get(i);
            if (id == null || id <= 0) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(id.intValue());
        }
        putString(KEY_SEARCH_RECENT, sb.toString());
        if (!visualString(KEY_SEARCH_HISTORY_LEGACY).isEmpty()) {
            putString(KEY_SEARCH_HISTORY_LEGACY, "");
        }
    }

    public static void clearSearchHistory() {
        putString(KEY_SEARCH_RECENT, "");
        putString(KEY_SEARCH_HISTORY_LEGACY, "");
    }

    // ------------------------------- скины пингвина -------------------------------

    public static final int SKIN_NONE = 0;
    public static final int SKIN_SANTA = 1;
    public static final int SKIN_SCARF = 2;
    public static final int SKIN_CAP = 3;
    public static final int SKIN_GLASSES = 4;
    public static final int SKIN_CROWN = 5;
    public static final int SKIN_HEADPHONES = 6;
    public static final int SKIN_BOWTIE = 7;
    public static final int SKIN_WIZARD = 8;
    public static final int SKIN_COUNT = 9;

    // --- поведение пингвина (он не только крутится, но и полезен) ---
    public static final String KEY_PENGUIN_TIPS = "penguinTips";
    public static final String KEY_PENGUIN_DANCE_MUSIC = "penguinDanceMusic";
    public static final String KEY_PENGUIN_AUTO_SKIN = "penguinAutoSkin";
    public static final String KEY_PENGUIN_SLEEP_GHOST = "penguinSleepGhost";

    public static boolean isPenguinTips() { return getBool(KEY_PENGUIN_TIPS, true); }
    public static boolean isPenguinDanceMusic() { return getBool(KEY_PENGUIN_DANCE_MUSIC, true); }
    public static boolean isPenguinAutoSkin() { return getBool(KEY_PENGUIN_AUTO_SKIN, true); }
    public static boolean isPenguinSleepGhost() { return getBool(KEY_PENGUIN_SLEEP_GHOST, true); }

    /** размер пингвина в процентах, 70…120 */
    public static int getPenguinSize() {
        return Math.max(70, Math.min(120, getIntCached("penguinSize", 100)));
    }

    public static void setPenguinSize(int percent) {
        putInt("penguinSize", Math.max(70, Math.min(120, percent)));
    }

    public static int getPenguinSkin() {
        init();
        final int skin = getIntCached("penguinSkin", SKIN_NONE);
        return skin < 0 || skin >= SKIN_COUNT ? SKIN_NONE : skin;
    }

    public static void setPenguinSkin(int skin) {
        putInt("penguinSkin", skin < 0 || skin >= SKIN_COUNT ? SKIN_NONE : skin);
    }

    public static int getPenguinSkinName(int skin) {
        switch (skin) {
            case SKIN_SANTA: return org.telegram.messenger.R.string.PengramSkinSanta;
            case SKIN_SCARF: return org.telegram.messenger.R.string.PengramSkinScarf;
            case SKIN_CAP: return org.telegram.messenger.R.string.PengramSkinCap;
            case SKIN_GLASSES: return org.telegram.messenger.R.string.PengramSkinGlasses;
            case SKIN_CROWN: return org.telegram.messenger.R.string.PengramSkinCrown;
            case SKIN_HEADPHONES: return org.telegram.messenger.R.string.PengramSkinHeadphones;
            case SKIN_BOWTIE: return org.telegram.messenger.R.string.PengramSkinBowtie;
            case SKIN_WIZARD: return org.telegram.messenger.R.string.PengramSkinWizard;
            case SKIN_NONE:
            default: return org.telegram.messenger.R.string.PengramSkinNone;
        }
    }

    // ------------------------------- пункты верхнего меню -------------------------------

    public static final int MENU_ITEM_PENGRAM = 1;
    public static final int MENU_ITEM_GHOST = 2;
    public static final int MENU_ITEM_THEME = 3;
    public static final int MENU_ITEM_NEW_GROUP = 4;
    public static final int MENU_ITEM_NEW_CHANNEL = 5;
    public static final int MENU_ITEM_SAVED = 6;
    public static final int MENU_ITEM_CONTACTS = 7;
    public static final int MENU_ITEM_CALLS = 8;
    public static final int MENU_ITEM_PROFILE = 9;
    public static final int MENU_ITEM_SETTINGS = 10;
    public static final int MENU_ITEM_CLOSE_APP = 11;
    public static final int MENU_ITEM_READ_ALL = 12;
    public static final int MENU_ITEM_ARCHIVE = 13;

    public static final int[] MENU_ITEMS_DEFAULT = new int[]{
            MENU_ITEM_PENGRAM, MENU_ITEM_GHOST, MENU_ITEM_THEME, MENU_ITEM_READ_ALL,
            MENU_ITEM_NEW_GROUP, MENU_ITEM_NEW_CHANNEL, MENU_ITEM_SAVED, MENU_ITEM_ARCHIVE,
            MENU_ITEM_CONTACTS, MENU_ITEM_CALLS,
            MENU_ITEM_PROFILE, MENU_ITEM_SETTINGS, MENU_ITEM_CLOSE_APP
    };

    /** порядок пунктов меню, с добавлением новых в конец */
    public static int[] getMenuOrder() {
        init();
        final String saved = visualString("menuOrder");
        final java.util.ArrayList<Integer> result = new java.util.ArrayList<>();
        if (saved != null && !saved.isEmpty()) {
            for (String part : saved.split(",")) {
                try {
                    final int id = Integer.parseInt(part.trim());
                    for (int known : MENU_ITEMS_DEFAULT) {
                        if (known == id && !result.contains(id)) {
                            result.add(id);
                            break;
                        }
                    }
                } catch (Throwable ignore) {
                }
            }
        }
        for (int known : MENU_ITEMS_DEFAULT) {
            if (!result.contains(known)) {
                result.add(known);
            }
        }
        final int[] out = new int[result.size()];
        for (int a = 0; a < out.length; a++) {
            out[a] = result.get(a);
        }
        return out;
    }

    public static void setMenuOrder(java.util.List<Integer> order) {
        if (order == null) {
            return;
        }
        final StringBuilder sb = new StringBuilder();
        for (int a = 0; a < order.size(); a++) {
            if (a > 0) sb.append(',');
            sb.append(order.get(a));
        }
        putString("menuOrder", sb.toString());
    }

    public static final String KEY_MENU_READ_ALL = "hideMenuReadAll";
    public static final String KEY_MENU_ARCHIVE = "hideMenuArchive";

    private static String menuItemKey(int id) {
        switch (id) {
            case MENU_ITEM_PENGRAM: return KEY_MENU_PENGRAM;
            case MENU_ITEM_GHOST: return KEY_MENU_GHOST;
            case MENU_ITEM_THEME: return "hideMenuTheme";
            case MENU_ITEM_NEW_GROUP: return "hideMenuNewGroup";
            case MENU_ITEM_NEW_CHANNEL: return "hideMenuChannel";
            case MENU_ITEM_SAVED: return "hideMenuSavedMessages";
            case MENU_ITEM_CONTACTS: return KEY_MENU_CONTACTS;
            case MENU_ITEM_CALLS: return KEY_MENU_CALLS;
            case MENU_ITEM_PROFILE: return "hideMenuProfile";
            case MENU_ITEM_SETTINGS: return "hideMenuSettings";
            case MENU_ITEM_CLOSE_APP: return "hideMenuCloseApp";
            case MENU_ITEM_READ_ALL: return KEY_MENU_READ_ALL;
            case MENU_ITEM_ARCHIVE: return KEY_MENU_ARCHIVE;
            default: return "hideMenuUnknown" + id;
        }
    }

    /** по умолчанию прячем «дополнительные» и опасные пункты (включая «Прочитать все»), чтобы случайно не нажать */
    private static boolean menuItemHiddenDefault(int id) {
        switch (id) {
            case MENU_ITEM_NEW_CHANNEL:
            case MENU_ITEM_CONTACTS:
            case MENU_ITEM_CALLS:
            case MENU_ITEM_PROFILE:
            case MENU_ITEM_CLOSE_APP:
            case MENU_ITEM_ARCHIVE:
            case MENU_ITEM_READ_ALL:
                return true;
            default:
                return false;
        }
    }

    public static boolean isReadAllMenuShown() {
        return !isMenuItemHidden(MENU_ITEM_READ_ALL);
    }

    public static void setReadAllMenuShown(boolean shown) {
        setMenuItemHidden(MENU_ITEM_READ_ALL, !shown);
    }

    public static boolean isMenuItemHidden(int id) {
        final String key = menuItemKey(id);
        final boolean def = menuItemHiddenDefault(id);
        Object draftValue = pendingVisual(key);
        if (draftValue instanceof Boolean) return (Boolean) draftValue;
        switch (id) {
            case MENU_ITEM_THEME: init(); return hideMenuTheme;
            case MENU_ITEM_NEW_GROUP: init(); return hideMenuNewGroup;
            case MENU_ITEM_SAVED: init(); return hideMenuSavedMessages;
            case MENU_ITEM_SETTINGS: init(); return hideMenuSettings;
            default: return getBool(key, def);
        }
    }

    public static void setMenuItemHidden(int id, boolean hidden) {
        String key = menuItemKey(id);
        if (stageVisual(key, hidden)) return;
        switch (id) {
            case MENU_ITEM_THEME: init(); hideMenuTheme = hidden; putBoolean("hideMenuTheme", hidden); break;
            case MENU_ITEM_NEW_GROUP: init(); hideMenuNewGroup = hidden; putBoolean("hideMenuNewGroup", hidden); break;
            case MENU_ITEM_SAVED: init(); hideMenuSavedMessages = hidden; putBoolean("hideMenuSavedMessages", hidden); break;
            case MENU_ITEM_SETTINGS: init(); hideMenuSettings = hidden; putBoolean("hideMenuSettings", hidden); break;
            default: setBool(menuItemKey(id), hidden); break;
        }
    }

    public static int getMenuItemTitle(int id) {
        switch (id) {
            case MENU_ITEM_PENGRAM: return org.telegram.messenger.R.string.PengramSettings;
            case MENU_ITEM_GHOST: return org.telegram.messenger.R.string.PengramGhostToggle;
            case MENU_ITEM_THEME: return org.telegram.messenger.R.string.PengramMenuThemeItem;
            case MENU_ITEM_NEW_GROUP: return org.telegram.messenger.R.string.NewGroup;
            case MENU_ITEM_NEW_CHANNEL: return org.telegram.messenger.R.string.NewChannel;
            case MENU_ITEM_SAVED: return org.telegram.messenger.R.string.SavedMessages;
            case MENU_ITEM_CONTACTS: return org.telegram.messenger.R.string.Contacts;
            case MENU_ITEM_CALLS: return org.telegram.messenger.R.string.Calls;
            case MENU_ITEM_PROFILE: return org.telegram.messenger.R.string.PengramMenuMyProfile;
            case MENU_ITEM_SETTINGS: return org.telegram.messenger.R.string.Settings;
            case MENU_ITEM_CLOSE_APP: return org.telegram.messenger.R.string.PengramMenuCloseApp;
            case MENU_ITEM_READ_ALL: return org.telegram.messenger.R.string.MarkAllAsRead;
            case MENU_ITEM_ARCHIVE: return org.telegram.messenger.R.string.ArchivedChats;
            default: return org.telegram.messenger.R.string.AppName;
        }
    }

    public static int getMenuItemIcon(int id) {
        switch (id) {
            case MENU_ITEM_PENGRAM: return org.telegram.messenger.R.drawable.settings_features;
            case MENU_ITEM_GHOST: return org.telegram.messenger.R.drawable.msg_secret;
            case MENU_ITEM_THEME: return org.telegram.messenger.R.drawable.menu_night_mode_24;
            case MENU_ITEM_NEW_GROUP: return org.telegram.messenger.R.drawable.outline_groups_24;
            case MENU_ITEM_NEW_CHANNEL: return org.telegram.messenger.R.drawable.msg_channel;
            case MENU_ITEM_SAVED: return org.telegram.messenger.R.drawable.outline_saved_24;
            case MENU_ITEM_CONTACTS: return org.telegram.messenger.R.drawable.msg_contacts;
            case MENU_ITEM_CALLS: return org.telegram.messenger.R.drawable.msg_calls;
            case MENU_ITEM_PROFILE: return org.telegram.messenger.R.drawable.settings_account;
            case MENU_ITEM_SETTINGS: return org.telegram.messenger.R.drawable.msg_settings_old;
            case MENU_ITEM_CLOSE_APP: return org.telegram.messenger.R.drawable.msg_leave;
            case MENU_ITEM_READ_ALL: return org.telegram.messenger.R.drawable.msg_markread;
            case MENU_ITEM_ARCHIVE: return org.telegram.messenger.R.drawable.msg_archive;
            default: return org.telegram.messenger.R.drawable.msg_settings_old;
        }
    }

    /** сколько пунктов меню сейчас скрыто */
    public static int getHiddenMenuItemsCount() {
        int count = 0;
        for (int id : MENU_ITEMS_DEFAULT) {
            if (isMenuItemHidden(id)) {
                count++;
            }
        }
        return count;
    }

    public static boolean isHidingBubbleTail() { return getBool(KEY_HIDE_TAIL, false); }
    public static boolean isHidingWriteButton() { return getBool(KEY_HIDE_WRITE_BUTTON, false); }
    public static boolean isMenuCopyMessageId() { return getBool(KEY_MENU_COPY_MESSAGE_ID, true); }
    public static boolean isMenuSaveToSaved() { return getBool(KEY_MENU_SAVE_TO_SAVED, true); }
    public static boolean isHidingEditedLabel() {
        Object draft = pendingVisual("editedMark");
        if (draft instanceof Integer) {
            return ((Integer) draft) != MARK_EDIT_NONE;
        }
        final SharedPreferences p = prefs();
        if (p != null && p.contains("editedMark")) {
            return getEditedMark() != MARK_EDIT_NONE;
        }
        if (p != null && p.contains(KEY_HIDE_EDITED_LABEL)) {
            return getBool(KEY_HIDE_EDITED_LABEL, false);
        }
        return getEditedMark() != MARK_EDIT_NONE;
    }

    /** режим плашки времени поверх медиа */
    public static int getMediaTimeMode() {
        return Math.max(MEDIA_TIME_DEFAULT, Math.min(MEDIA_TIME_HIDE_MEDIA, getIntCached(KEY_MEDIA_TIME_MODE, MEDIA_TIME_DEFAULT)));
    }

    public static void setMediaTimeMode(int mode) {
        setIntValue(KEY_MEDIA_TIME_MODE, Math.max(MEDIA_TIME_DEFAULT, Math.min(MEDIA_TIME_HIDE_MEDIA, mode)));
    }

    /** прячем ли время у кружков-видеосообщений */
    public static boolean isMediaTimeRoundHidden() { return getBool(KEY_MEDIA_TIME_ROUND, false); }

    /** показывать время, пока сообщение ещё отправляется или не ушло */
    public static boolean isMediaTimeKeptWhileSending() { return getBool(KEY_MEDIA_TIME_SENDING, true); }
    /**
     * Настройка «скрывать метку изменено» теперь честная: слово убирается всегда,
     * когда переключатель включён — и со значком вместо него, и совсем без значка.
     */
    public static boolean shouldHideEditedLabel() { return isHidingEditedLabel(); }
    /** по нажатию на календарик показывать текст, а не открывать окно */
    public static boolean isRegTapText() { return getBool(KEY_REG_TAP_TEXT, true); }
    public static boolean isForcedSnow() { return getBool(KEY_FORCE_SNOW, false); }
    /** Stable stored IDs: 0 snow, 1 sakura, 2 matrix, 3 rain, 4 leaves, 5 sunwheel, 6 solar cross. */
    public static final int PARTICLE_SUNWHEEL = 5;
    public static final int PARTICLE_SOLAR_CROSS = 6;
    public static int getParticleMode() { return Math.max(0, Math.min(PARTICLE_SOLAR_CROSS, getIntCached(KEY_PARTICLE_MODE, 0))); }
    public static int getParticleCount() { return Math.max(20, Math.min(300, getIntCached(KEY_PARTICLE_COUNT, 100))); }
    public static int getParticleAlpha() { return Math.max(10, Math.min(100, getIntCached(KEY_PARTICLE_ALPHA, 100))); }
    // Stored as tenths to keep sliders and backups deterministic.
    public static float getParticleSpeed() { return Math.max(2, Math.min(30, getIntCached(KEY_PARTICLE_SPEED, 10))) / 10f; }
    public static float getParticleRotation() { return Math.max(2, Math.min(30, getIntCached(KEY_PARTICLE_ROTATION, 10))) / 10f; }
    public static boolean isVoiceMessagesEnabled() { return getBool(KEY_VOICE_MESSAGES, true); }
    public static boolean isVoiceRoundEnabled() { return getBool(KEY_VOICE_ROUND, true); }
    public static boolean isVoiceCallsEnabled() { return getBool(KEY_VOICE_CALLS, true); }

    /** Помощник ссылок включён: бар-предложение над полем ввода при вставке TikTok/YouTube. */
    public static boolean isLinkAssistantEnabled() { return getBool(KEY_LINK_ASSISTANT, true); }
    public static void setLinkAssistantEnabled(boolean value) { setBool(KEY_LINK_ASSISTANT, value); }
    public static int getLinkFallbackMode() { return Math.max(LINK_FALLBACK_NONE, Math.min(LINK_FALLBACK_ASK, getIntCached(KEY_LINK_FALLBACK_MODE, LINK_FALLBACK_ASK))); }
    public static void setLinkFallbackMode(int mode) { setIntValue(KEY_LINK_FALLBACK_MODE, Math.max(LINK_FALLBACK_NONE, Math.min(LINK_FALLBACK_ASK, mode))); }
    public static int getLinkPhotoStitchMode() { return Math.max(LINK_STITCH_NEVER, Math.min(LINK_STITCH_ASK, getIntCached(KEY_LINK_PHOTO_STITCH, LINK_STITCH_ASK))); }
    public static void setLinkPhotoStitchMode(int mode) { setIntValue(KEY_LINK_PHOTO_STITCH, Math.max(LINK_STITCH_NEVER, Math.min(LINK_STITCH_ASK, mode))); }
    public static int getLinkPreviewMode() { return Math.max(LINK_PREVIEW_OFF, Math.min(LINK_PREVIEW_ALL, getIntCached(KEY_LINK_PREVIEW_MODE, LINK_PREVIEW_PHOTOS))); }
    public static void setLinkPreviewMode(int mode) { setIntValue(KEY_LINK_PREVIEW_MODE, Math.max(LINK_PREVIEW_OFF, Math.min(LINK_PREVIEW_ALL, mode))); }
    public static int getLinkCaptionMode() { return Math.max(LINK_CAPTION_FULL, Math.min(LINK_CAPTION_NONE, getIntCached(KEY_LINK_CAPTION_MODE, LINK_CAPTION_FULL))); }
    public static void setLinkCaptionMode(int mode) { setIntValue(KEY_LINK_CAPTION_MODE, Math.max(LINK_CAPTION_FULL, Math.min(LINK_CAPTION_NONE, mode))); }
    public static int getLinkSlideSeconds() { return Math.max(1, Math.min(6, getIntCached(KEY_LINK_SLIDE_SEC, 3))); }
    public static void setLinkSlideSeconds(int seconds) { setIntValue(KEY_LINK_SLIDE_SEC, Math.max(1, Math.min(6, seconds))); }
    public static boolean isLinkSlideAudioEnabled() { return getBool(KEY_LINK_SLIDE_AUDIO, true); }
    public static void setLinkSlideAudioEnabled(boolean value) { setBool(KEY_LINK_SLIDE_AUDIO, value); }
    public static boolean isLinkIslandPreviewButtonEnabled() { return getBool(KEY_LINK_ISLAND_PREVIEW_BTN, true); }
    public static void setLinkIslandPreviewButtonEnabled(boolean value) { setBool(KEY_LINK_ISLAND_PREVIEW_BTN, value); }
    public static boolean isLinkPlatformYoutubeEnabled() { return getBool(KEY_LINK_PLAT_YOUTUBE, true); }
    public static boolean isLinkPlatformTiktokEnabled() { return getBool(KEY_LINK_PLAT_TIKTOK, true); }
    public static boolean isLinkPlatformInstagramEnabled() { return getBool(KEY_LINK_PLAT_INSTAGRAM, true); }
    public static boolean isLinkPlatformTwitterEnabled() { return getBool(KEY_LINK_PLAT_TWITTER, true); }
    public static boolean isLinkPlatformPinterestEnabled() { return getBool(KEY_LINK_PLAT_PINTEREST, true); }
    public static boolean isLinkPlatformVkEnabled() { return getBool(KEY_LINK_PLAT_VK, true); }
    public static boolean isLinkPlatformRutubeEnabled() { return getBool(KEY_LINK_PLAT_RUTUBE, true); }
    public static boolean isLinkPlatformRedditEnabled() { return getBool(KEY_LINK_PLAT_REDDIT, true); }
    public static boolean isLinkPlatformSoundcloudEnabled() { return getBool(KEY_LINK_PLAT_SOUNDCLOUD, true); }
    public static boolean isLinkPlatformYandexEnabled() { return getBool(KEY_LINK_PLAT_YANDEX, true); }
    public static int getLinkQualityMode() { return Math.max(LINK_QUALITY_AUTO_1080, Math.min(LINK_QUALITY_MAX, getIntCached(KEY_LINK_QUALITY, LINK_QUALITY_AUTO_1080))); }
    public static void setLinkQualityMode(int mode) { setIntValue(KEY_LINK_QUALITY, Math.max(LINK_QUALITY_AUTO_1080, Math.min(LINK_QUALITY_MAX, mode))); }
    public static int getLinkMaxVideoHeight() {
        switch (getLinkQualityMode()) {
            case LINK_QUALITY_SAVER_720: return 720;
            case LINK_QUALITY_MAX: return 4320;
            case LINK_QUALITY_AUTO_1080:
            default: return 1080;
        }
    }
    public static boolean isLinkAudioChipEnabled() { return getBool(KEY_LINK_AUDIO_CHIP, true); }
    public static void setLinkAudioChipEnabled(boolean value) { setBool(KEY_LINK_AUDIO_CHIP, value); }
    public static int getLinkDefaultFormat() { return Math.max(LINK_FORMAT_MEDIA, Math.min(LINK_FORMAT_AUDIO, getIntCached(KEY_LINK_DEFAULT_FORMAT, LINK_FORMAT_MEDIA))); }
    public static void setLinkDefaultFormat(int format) { setIntValue(KEY_LINK_DEFAULT_FORMAT, Math.max(LINK_FORMAT_MEDIA, Math.min(LINK_FORMAT_AUDIO, format))); }
    public static boolean isLinkIncomingWatchEnabled() { return getBool(KEY_LINK_INCOMING_WATCH, true); }
    public static void setLinkIncomingWatchEnabled(boolean value) { setBool(KEY_LINK_INCOMING_WATCH, value); }
    public static boolean isLinkIncomingOutgoingEnabled() { return getBool(KEY_LINK_INCOMING_OUTGOING, false); }
    public static void setLinkIncomingOutgoingEnabled(boolean value) { setBool(KEY_LINK_INCOMING_OUTGOING, value); }
    public static boolean isGhostReadOnReply() { return getGhostOption(UserConfig.selectedAccount, "readOnReply"); }
    public static void setGhostReadOnReply(boolean value) { setGhostGlobalValue("readOnReply", value); }
    public static int getVoiceAmbience() { return Math.max(0, Math.min(6, getIntCached(KEY_VOICE_AMBIENCE, 0))); }
    public static void setVoiceAmbience(int mode) { setIntValue(KEY_VOICE_AMBIENCE, Math.max(0, Math.min(6, mode))); }
    public static int getVoiceAmbienceLevel() { return Math.max(5, Math.min(100, getIntCached(KEY_VOICE_AMBIENCE_LEVEL, 24))); }
    public static void setVoiceAmbienceLevel(int pct) { setIntValue(KEY_VOICE_AMBIENCE_LEVEL, Math.max(5, Math.min(100, pct))); }
    public static boolean isVoiceAmbienceDuck() { return getBool(KEY_VOICE_AMBIENCE_DUCK, true); }
    public static void setVoiceAmbienceDuck(boolean value) { setBool(KEY_VOICE_AMBIENCE_DUCK, value); }
    public static int getVoiceGate() { return Math.max(0, Math.min(3, getIntCached(KEY_VOICE_GATE, 0))); }
    public static int getVoiceFormant() { return Math.max(-6, Math.min(6, getIntCached(KEY_VOICE_FORMANT, 0))); }
    public static int getVoiceEcho() { return Math.max(0, Math.min(5, getIntCached(KEY_VOICE_ECHO, 0))); }
    public static int getVoiceStudioMix() { return Math.max(0, Math.min(100, getIntCached(KEY_VOICE_STUDIO_MIX, 100))); }
    public static int getVoiceStudioDrive() { return Math.max(0, Math.min(6, getIntCached(KEY_VOICE_STUDIO_DRIVE, 0))); }
    public static int getVoiceStudioRobot() { return Math.max(0, Math.min(6, getIntCached(KEY_VOICE_STUDIO_ROBOT, 0))); }
    /** Saved boost and saturation per slot; Original always passes through unchanged. */
    public static int getVoiceGainPreset() { return Math.max(VOICE_GAIN_OFF, Math.min(VOICE_GAIN_OVERLOAD, getIntCached(KEY_VOICE_GAIN_PRESET, VOICE_GAIN_OFF))); }
    public static int getVoiceGainDbForPreset(int preset) {
        switch (preset) {
            case VOICE_GAIN_CLEAR: return Math.max(0, Math.min(VOICE_GAIN_MAX_DB, getIntCached(KEY_VOICE_GAIN_CLEAR_DB, 9)));
            case VOICE_GAIN_LOUD: return Math.max(0, Math.min(VOICE_GAIN_MAX_DB, getIntCached(KEY_VOICE_GAIN_LOUD_DB, 18)));
            case VOICE_GAIN_BATTLE: return Math.max(0, Math.min(VOICE_GAIN_MAX_DB, getIntCached(KEY_VOICE_GAIN_BATTLE_DB, 30)));
            case VOICE_GAIN_CUSTOM: return Math.max(0, Math.min(VOICE_GAIN_MAX_DB, getIntCached(KEY_VOICE_GAIN_DB, 0)));
            case VOICE_GAIN_OVERLOAD: return Math.max(0, Math.min(VOICE_GAIN_MAX_DB, getIntCached(KEY_VOICE_GAIN_OVERLOAD_DB, VOICE_GAIN_MAX_DB)));
            default: return 0;
        }
    }
    public static int getVoiceGainDriveForPreset(int preset) {
        switch (preset) {
            case VOICE_GAIN_CLEAR: return Math.max(0, Math.min(100, getIntCached(KEY_VOICE_GAIN_CLEAR_DRIVE, 0)));
            case VOICE_GAIN_LOUD: return Math.max(0, Math.min(100, getIntCached(KEY_VOICE_GAIN_LOUD_DRIVE, 0)));
            case VOICE_GAIN_BATTLE: return Math.max(0, Math.min(100, getIntCached(KEY_VOICE_GAIN_BATTLE_DRIVE, 0)));
            case VOICE_GAIN_CUSTOM: return Math.max(0, Math.min(100, getIntCached(KEY_VOICE_GAIN_CUSTOM_DRIVE, 0)));
            case VOICE_GAIN_OVERLOAD: return Math.max(0, Math.min(100, getIntCached(KEY_VOICE_GAIN_OVERLOAD_DRIVE, 100)));
            default: return 0;
        }
    }
    public static int getVoiceGainDb() { return getVoiceGainDbForPreset(getVoiceGainPreset()); }
    public static int getVoiceGainDrive() { return getVoiceGainDriveForPreset(getVoiceGainPreset()); }
    private static int editableVoiceGainPreset() {
        int selected = getVoiceGainPreset();
        return selected == VOICE_GAIN_OFF ? VOICE_GAIN_CUSTOM : selected;
    }
    public static void setVoiceGainDb(int db) {
        final int preset = editableVoiceGainPreset();
        final String key = preset == VOICE_GAIN_CLEAR ? KEY_VOICE_GAIN_CLEAR_DB
                : preset == VOICE_GAIN_LOUD ? KEY_VOICE_GAIN_LOUD_DB
                : preset == VOICE_GAIN_BATTLE ? KEY_VOICE_GAIN_BATTLE_DB
                : preset == VOICE_GAIN_OVERLOAD ? KEY_VOICE_GAIN_OVERLOAD_DB : KEY_VOICE_GAIN_DB;
        setIntValue(key, Math.max(0, Math.min(VOICE_GAIN_MAX_DB, db)));
        setIntValue(KEY_VOICE_GAIN_PRESET, preset);
    }
    public static void setVoiceGainDrive(int drive) {
        final int preset = editableVoiceGainPreset();
        final String key = preset == VOICE_GAIN_CLEAR ? KEY_VOICE_GAIN_CLEAR_DRIVE
                : preset == VOICE_GAIN_LOUD ? KEY_VOICE_GAIN_LOUD_DRIVE
                : preset == VOICE_GAIN_BATTLE ? KEY_VOICE_GAIN_BATTLE_DRIVE
                : preset == VOICE_GAIN_OVERLOAD ? KEY_VOICE_GAIN_OVERLOAD_DRIVE : KEY_VOICE_GAIN_CUSTOM_DRIVE;
        setIntValue(key, Math.max(0, Math.min(100, drive)));
        setIntValue(KEY_VOICE_GAIN_PRESET, preset);
    }
    public static void setVoiceGainPreset(int preset) {
        setIntValue(KEY_VOICE_GAIN_PRESET, Math.max(VOICE_GAIN_OFF, Math.min(VOICE_GAIN_OVERLOAD, preset)));
    }

    public static boolean isDialogSenderAvatars() { return getBool(KEY_DIALOG_SENDER_AVATARS, false); }
    public static int getDialogSenderAvatarPosition() { return Math.max(SENDER_AVATAR_INLINE, Math.min(SENDER_AVATAR_AFTER_NAME, getIntCached(KEY_DIALOG_SENDER_AVATAR_POSITION, SENDER_AVATAR_INLINE))); }
    public static void setDialogSenderAvatarPosition(int value) { putInt(KEY_DIALOG_SENDER_AVATAR_POSITION, Math.max(SENDER_AVATAR_INLINE, Math.min(SENDER_AVATAR_AFTER_NAME, value))); }
    public static boolean isForceDeleteForAll() { return getBool(KEY_FORCE_DELETE_FOR_ALL, true); }
    /** Базовое поведение пересылки удалённых, одноразовых и защищённых сообщений включено всегда. */
    public static boolean isResendDeletedAsMine() { return true; }
    public static boolean isResendMenuVisible() { return true; }
    public static boolean isResendOnceMedia() { return true; }
    public static boolean isResendAskChat() { return true; }
    /** подпись автора в копиях; по умолчанию выключена — она раскрывает собеседника */
    public static boolean isCopySignAuthor() { return getBool(KEY_COPY_SIGN_AUTHOR, true); }

    /** Своя расшифровка голосовых на устройстве: серверной Telegram не верим —
     *  * она требует Premium и регулярно врёт с языком. */
    public static boolean isLocalVoiceTranscription() { return getBool(KEY_LOCAL_VOICE_TRANSCRIPTION, true); }

    public static void toggleAllowScreenshots() { init(); allowScreenshots = !allowScreenshots; putBoolean("allowScreenshots", allowScreenshots); }
    public static void toggleNoScreenshotNotify() { init(); noScreenshotNotify = !noScreenshotNotify; putBoolean("noScreenshotNotify", noScreenshotNotify); }
    public static void toggleAllowForwards() { init(); allowForwards = !allowForwards; putBoolean("allowForwards", allowForwards); }
    public static void toggleKeepOnceMedia() { init(); keepOnceMedia = !keepOnceMedia; putBoolean("keepOnceMedia", keepOnceMedia); }
    public static void toggleHideAds() {
        init();
        hideAds = !hideAds;
        putBoolean("hideAds", hideAds);
        // применяем сразу: убираем (или возвращаем) спонсорский канал прокси в списке чатов
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            try {
                if (UserConfig.getInstance(a).isClientActivated()) {
                    MessagesController.getInstance(a).checkPromoInfo(true);
                }
            } catch (Throwable ignore) {
            }
        }
    }
    public static void toggleLocalPremium() { init(); localPremium = !localPremium; putBoolean("localPremium", localPremium); }
    public static void toggleChatMenu() {
        init();
        boolean enabled = !isChatMenuEnabled();
        if (stageVisual("chatMenuEnabled", enabled)) return;
        chatMenuEnabled = enabled;
        putBoolean("chatMenuEnabled", enabled);
    }
    public static void setChatMenuPosition(int pos) {
        init();
        if (stageVisual("chatMenuPosition", pos)) return;
        chatMenuPosition = pos;
        putInt("chatMenuPosition", pos);
    }
    public static void setAppFont(int font) {
        init();
        if (stageVisual("appFont", font)) return;
        if (font < PengramFonts.DEFAULT || font > PengramFonts.PIXEL) {
            font = PengramFonts.DEFAULT;
        }
        if (appFont == font) return;
        appFont = font;
        putInt("appFont", font);
        PengramFontRuntime.onFontChanged();
    }
    public static int getSendTextStyle() { init(); return sendTextStyle; }
    public static void setSendTextStyle(int style) { init(); sendTextStyle = style; putInt("sendTextStyle", style); }
    public static boolean isSendStyleForCaptions() { return getBool(KEY_SEND_STYLE_CAPTIONS, true); }
    public static boolean isSendStyleLargeEmoji() { return getBool(KEY_SEND_STYLE_LARGE_EMOJI, true); }
    public static boolean isForwardLockEnabled() { return getBool(KEY_FORWARD_LOCK, true); }
    public static boolean isHidingStories() { return getBool(KEY_HIDE_STORIES, false); }
    public static boolean isForwardDoneAlert() { return getBool(KEY_FORWARD_DONE_ALERT, true); }
    public static boolean isMusicForwardClean() { return getBool(KEY_MUSIC_FORWARD_CLEAN, true); }
    public static boolean isMusicSmartArtist() { return getBool(KEY_MUSIC_SMART_ARTIST, true); }
    public static boolean isPlayerSwipe() { return getBool(KEY_PLAYER_SWIPE, true); }
    public static int getInputAnimation() { return Math.max(0, Math.min(INPUT_ANIM_COUNT - 1, getIntCached(KEY_INPUT_ANIMATION, INPUT_ANIM_NONE))); }
    public static void setInputAnimation(int value) {
        final int clamped = Math.max(0, Math.min(INPUT_ANIM_COUNT - 1, value));
        final int prev = getInputAnimation();
        if (clamped != INPUT_ANIM_NONE) {
            putInt(KEY_INPUT_ANIMATION_SAVED, clamped);
            if (prev == INPUT_ANIM_NONE) {
                ensureJuicyTypingSubDefaults();
            }
        }
        putInt(KEY_INPUT_ANIMATION, clamped);
    }
    public static int getInputAnimationSpeed() { return Math.max(0, Math.min(2, getIntCached(KEY_INPUT_ANIMATION_SPEED, 1))); }
    public static void setInputAnimationSpeed(int value) { putInt(KEY_INPUT_ANIMATION_SPEED, Math.max(0, Math.min(2, value))); }
    public static int getInputAnimationIntensity() { return Math.max(1, Math.min(3, getIntCached(KEY_INPUT_ANIMATION_INTENSITY, 3))); }
    public static void setInputAnimationIntensity(int value) { putInt(KEY_INPUT_ANIMATION_INTENSITY, Math.max(1, Math.min(3, value))); }

    // ------------------------------------------------- анимация ввода: детали (по базе выкл, при включении — сразу сочный пресет)
    public static boolean isTypingBlur() { return getBool(KEY_TYPING_BLUR, true); }
    public static int getTypingBlurRadius() { return Math.max(0, Math.min(30, getIntCached(KEY_TYPING_BLUR_RADIUS, 6))); }
    public static boolean isTypingDeleteAnim() { return getBool(KEY_TYPING_DELETE, true); }
    public static int getTypingDeleteStyle() { return Math.max(DELETE_PARTICLE_DUST, Math.min(DELETE_PARTICLE_LETTERS, getIntCached(KEY_TYPING_DELETE_STYLE, DELETE_PARTICLE_SPARKS))); }
    public static int getTypingDeleteCount() { return Math.max(0, Math.min(12, getIntCached(KEY_TYPING_DELETE_COUNT, 7))); }
    public static int getTypingDeleteSpeed() { return Math.max(0, Math.min(120, getIntCached(KEY_TYPING_DELETE_SPEED, 68))); }
    public static int getTypingDeleteSpread() { return Math.max(0, Math.min(120, getIntCached(KEY_TYPING_DELETE_SPREAD, 65))); }
    public static int getTypingDeleteSize() { return Math.max(10, Math.min(120, getIntCached(KEY_TYPING_DELETE_SIZE, 62))); }
    public static boolean isTypingCursorSmooth() { return getBool(KEY_TYPING_CURSOR, false); }
    public static int getTypingCursorSpeed() { return Math.max(1, Math.min(60, getIntCached(KEY_TYPING_CURSOR_SPEED, 32))); }
    public static int getTypingCursorWidth() { return Math.max(1, Math.min(12, getIntCached(KEY_TYPING_CURSOR_WIDTH, 2))); }
    public static boolean isTypingCursorLiquid() { return getBool(KEY_TYPING_CURSOR_LIQUID, true); }
    public static int getTypingCursorLiquidScale() { return Math.max(0, Math.min(40, getIntCached(KEY_TYPING_CURSOR_LIQUID_SCALE, 22))); }
    public static boolean isTypingSelectionLiquid() { return getBool(KEY_TYPING_SELECTION, true); }
    public static boolean isTypingIgnoreSpaces() { return getBool(KEY_TYPING_IGNORE_SPACES, true); }
    public static boolean isTypingAnimateAllLines() { return getBool(KEY_TYPING_ALL_LINES, true); }
    public static boolean isInputAnimationHaptic() { return getBool(KEY_INPUT_ANIMATION_HAPTIC, false); }

    public static boolean isTypingEffectsActive() {
        return getInputAnimation() != INPUT_ANIM_NONE || isTypingCursorSmooth();
    }

    private static void ensureJuicyTypingSubDefaults() {
        init();
        final SharedPreferences p = prefs();
        if (p == null) {
            return;
        }
        if (!p.contains(KEY_INPUT_ANIMATION_SPEED)) setInputAnimationSpeed(1);
        if (!p.contains(KEY_INPUT_ANIMATION_INTENSITY)) setInputAnimationIntensity(3);
        if (!p.contains(KEY_TYPING_BLUR)) setBool(KEY_TYPING_BLUR, true);
        if (!p.contains(KEY_TYPING_BLUR_RADIUS)) putInt(KEY_TYPING_BLUR_RADIUS, 6);
        if (!p.contains(KEY_TYPING_ALL_LINES)) setBool(KEY_TYPING_ALL_LINES, true);
        if (!p.contains(KEY_TYPING_DELETE)) setBool(KEY_TYPING_DELETE, true);
        if (!p.contains(KEY_TYPING_DELETE_STYLE)) putInt(KEY_TYPING_DELETE_STYLE, DELETE_PARTICLE_SPARKS);
        if (!p.contains(KEY_TYPING_DELETE_COUNT)) putInt(KEY_TYPING_DELETE_COUNT, 7);
        if (!p.contains(KEY_TYPING_DELETE_SPEED)) putInt(KEY_TYPING_DELETE_SPEED, 68);
        if (!p.contains(KEY_TYPING_DELETE_SPREAD)) putInt(KEY_TYPING_DELETE_SPREAD, 65);
        if (!p.contains(KEY_TYPING_DELETE_SIZE)) putInt(KEY_TYPING_DELETE_SIZE, 62);
        if (!p.contains(KEY_TYPING_CURSOR_SPEED)) putInt(KEY_TYPING_CURSOR_SPEED, 32);
        if (!p.contains(KEY_TYPING_CURSOR_WIDTH)) putInt(KEY_TYPING_CURSOR_WIDTH, 2);
        if (!p.contains(KEY_TYPING_CURSOR_LIQUID)) setBool(KEY_TYPING_CURSOR_LIQUID, true);
        if (!p.contains(KEY_TYPING_CURSOR_LIQUID_SCALE)) putInt(KEY_TYPING_CURSOR_LIQUID_SCALE, 22);
        if (!p.contains(KEY_TYPING_SELECTION)) setBool(KEY_TYPING_SELECTION, true);
    }

    public static void setTypingEffectsMaster(boolean enabled) {
        if (enabled) {
            ensureJuicyTypingSubDefaults();
            int saved = getIntCached(KEY_INPUT_ANIMATION_SAVED, INPUT_ANIM_POP);
            if (saved <= INPUT_ANIM_NONE || saved >= INPUT_ANIM_COUNT) {
                saved = INPUT_ANIM_POP;
            }
            putInt(KEY_INPUT_ANIMATION, saved);
            setBool(KEY_TYPING_CURSOR, true);
        } else {
            final int cur = getInputAnimation();
            if (cur != INPUT_ANIM_NONE) {
                putInt(KEY_INPUT_ANIMATION_SAVED, cur);
            }
            putInt(KEY_INPUT_ANIMATION, INPUT_ANIM_NONE);
            setBool(KEY_TYPING_CURSOR, false);
        }
    }

    public static void applyJuicyTypingPreset() {
        putInt(KEY_INPUT_ANIMATION, INPUT_ANIM_POP);
        putInt(KEY_INPUT_ANIMATION_SAVED, INPUT_ANIM_POP);
        setInputAnimationSpeed(1);
        setInputAnimationIntensity(3);
        setBool(KEY_TYPING_BLUR, true);
        putInt(KEY_TYPING_BLUR_RADIUS, 6);
        setBool(KEY_TYPING_IGNORE_SPACES, true);
        setBool(KEY_TYPING_ALL_LINES, true);
        setBool(KEY_TYPING_DELETE, true);
        putInt(KEY_TYPING_DELETE_STYLE, DELETE_PARTICLE_SPARKS);
        putInt(KEY_TYPING_DELETE_COUNT, 7);
        putInt(KEY_TYPING_DELETE_SPEED, 68);
        putInt(KEY_TYPING_DELETE_SPREAD, 65);
        putInt(KEY_TYPING_DELETE_SIZE, 62);
        setBool(KEY_TYPING_CURSOR, true);
        putInt(KEY_TYPING_CURSOR_SPEED, 32);
        putInt(KEY_TYPING_CURSOR_WIDTH, 2);
        setBool(KEY_TYPING_CURSOR_LIQUID, true);
        putInt(KEY_TYPING_CURSOR_LIQUID_SCALE, 22);
        setBool(KEY_TYPING_SELECTION, true);
    }

    /** true — FLAG_SECURE ставить нельзя, скриншоты разрешены */
    public static boolean screenshotsAllowed() {
        init();
        return allowScreenshots;
    }

    public static boolean isNoScreenshotNotify() { init(); return allowScreenshots && noScreenshotNotify; }
    public static boolean isBypassingForwardRestrictions() { init(); return allowForwards; }
    public static boolean isKeepingOnceMedia() { init(); return keepOnceMedia; }
    public static boolean isHidingAds() { init(); return hideAds; }
    public static boolean isLocalPremium() { init(); return localPremium; }
    public static int getChatMenuPosition() {
        init();
        Object pending = pendingVisual("chatMenuPosition");
        return pending instanceof Integer ? (Integer) pending : chatMenuPosition;
    }
    public static boolean isChatMenuEnabled() {
        init();
        Object pending = pendingVisual("chatMenuEnabled");
        return pending instanceof Boolean ? (Boolean) pending : chatMenuEnabled;
    }
    public static boolean isValidQuickUrl(String value) { return value != null && value.trim().matches("(?i)^(?:https://)?t\\.me/[A-Za-z0-9_]+/[0-9]+/?(?:\\?.*)?$"); }

    // Настраиваемые быстрые действия. Новая установка начинается с пустого списка.
    public static final int QUICK_ACTION_LIMIT = 5;
    public static final int QUICK_ACTION_FORWARD = 0;
    public static final int QUICK_ACTION_TEXT = 1;
    public static int getQuickActionCount() { return Math.max(0, Math.min(QUICK_ACTION_LIMIT, getIntCached("quickActionCount", 0))); }
    public static void setQuickActionCount(int count) { putInt("quickActionCount", Math.max(0, Math.min(QUICK_ACTION_LIMIT, count))); }
    public static String getQuickActionName(int index) {
        init();
        final SharedPreferences p = prefs();
        final String fallback = "Action " + (index + 1);
        final String value = p == null ? fallback : p.getString("quickActionName" + index, fallback);
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }
    public static String getQuickActionValue(int index) { init(); SharedPreferences p = prefs(); return p == null ? "" : p.getString("quickActionValue" + index, ""); }
    public static int getQuickActionType(int index) { return getIntCached("quickActionType" + index, QUICK_ACTION_TEXT) == QUICK_ACTION_FORWARD ? QUICK_ACTION_FORWARD : QUICK_ACTION_TEXT; }
    public static void setQuickAction(int index, String name, String value, int type) {
        if (index < 0 || index >= QUICK_ACTION_LIMIT) return;
        putString("quickActionName" + index, name == null ? "" : name.trim());
        // Для текстового действия сохраняем переносы и пробелы пользователя; URL нормализуем при выполнении.
        putString("quickActionValue" + index, value == null ? "" : value);
        putInt("quickActionType" + index, type == QUICK_ACTION_FORWARD ? QUICK_ACTION_FORWARD : QUICK_ACTION_TEXT);
    }
    public static void removeQuickAction(int index) {
        final int count = getQuickActionCount();
        for (int i = index; i + 1 < count; i++) setQuickAction(i, getQuickActionName(i + 1), getQuickActionValue(i + 1), getQuickActionType(i + 1));
        setQuickAction(count - 1, "", "", QUICK_ACTION_TEXT);
        setQuickActionCount(count - 1);
    }
    public static int getAppFont() {
        init();
        Object pending = pendingVisual("appFont");
        return pending instanceof Integer ? (Integer) pending : appFont;
    }

    public static void toggleSaveDeletedMedia() { init(); saveDeletedMedia = !saveDeletedMedia; putBoolean("saveDeletedMedia", saveDeletedMedia); }

    public static void setMediaFolder(String folder) {
        init();
        folder = sanitizeFolder(folder);
        mediaFolder = folder;
        putString("mediaFolder", folder);
    }

    /**
     * Папка для сохранённых медиа уходит в MediaStore как RELATIVE_PATH:
     * «..», двоеточия и прочие спецсимволы там роняют запись, причём молча.
     * Поэтому чистим каждый сегмент и оставляем только безопасные символы.
     */
    public static String sanitizeFolder(String folder) {
        if (folder == null) {
            return DEFAULT_MEDIA_FOLDER;
        }
        final StringBuilder out = new StringBuilder();
        for (String part : folder.split("/")) {
            final String cleaned = part.trim()
                    .replaceAll("[^\\p{L}\\p{N} ._()\\-]", "")
                    .replaceAll("^\\.+", "")
                    .trim();
            if (cleaned.isEmpty()) {
                continue;
            }
            if (out.length() > 0) {
                out.append('/');
            }
            out.append(cleaned.length() > 48 ? cleaned.substring(0, 48) : cleaned);
            if (out.length() > 120) {
                break;
            }
        }
        return out.length() == 0 ? DEFAULT_MEDIA_FOLDER : out.toString();
    }

    public static void setMediaPattern(String pattern) {
        init();
        if (pattern == null || pattern.trim().isEmpty()) pattern = DEFAULT_MEDIA_PATTERN;
        mediaPattern = pattern.trim();
        putString("mediaPattern", mediaPattern);
    }

    public static boolean isSavingDeletedMedia() { init(); return saveDeleted && saveDeletedMedia; }
    public static String getMediaFolder() { init(); return mediaFolder == null || mediaFolder.isEmpty() ? DEFAULT_MEDIA_FOLDER : mediaFolder; }
    public static String getMediaPattern() { init(); return mediaPattern == null || mediaPattern.isEmpty() ? DEFAULT_MEDIA_PATTERN : mediaPattern; }

    public static final int BOOST_OFF = 0;
    public static final int BOOST_FAST = 1;
    public static final int BOOST_EXTREME = 2;

    public static void toggleHidePhoneNumber() { init(); hidePhoneNumber = !hidePhoneNumber; putBoolean("hidePhoneNumber", hidePhoneNumber); }
    public static void toggleSaveInBots() { init(); saveInBots = !saveInBots; putBoolean("saveInBots", saveInBots); }
    public static void toggleSaveReadDate() { init(); saveReadDate = !saveReadDate; putBoolean("saveReadDate", saveReadDate); }
    public static void toggleSaveLastOnline() { init(); saveLastOnline = !saveLastOnline; putBoolean("saveLastOnline", saveLastOnline); }
    public static void setMediaMaxSizeMb(int mb) { init(); mediaMaxSizeMb = mb; putInt("mediaMaxSizeMb", mb); }

    // ------------------------------------------------------- срок хранения истории

    /** сколько дней держать сохранённые удалённые/изменённые; 0 — бессрочно */
    public static int getHistoryKeepDays() { init(); return historyKeepDays; }

    public static void setHistoryKeepDays(int days) {
        init();
        historyKeepDays = days;
        putInt("historyKeepDays", days);
    }

    /** потолок по числу записей журнала: старое вытесняется новым */
    public static int getHistoryMaxEntries() { init(); return historyMaxEntries; }

    public static void setHistoryMaxEntries(int count) {
        init();
        historyMaxEntries = count;
        putInt("historyMaxEntries", count);
    }

    // ------------------------------------------------------- резервная копия настроек

    /** все настройки Pengram одним JSON — чтобы перенести на другое устройство */
    /** версия схемы .pen: 1 — старый дамп «всё подряд», 2 — только настройки по белому списку */
    public static final int BACKUP_SCHEMA = 2;

    /**
     * Служебные ключи, которым нечего делать в бэкапе и тем более в чужом устройстве:
     * состояние раскрытых групп, счётчики показанных подсказок, кэши и временные метки.
     */
    /** потолки на импорт: защита от раздутого или собранного вручную файла */
    private static final int MAX_IMPORT_KEYS = 4000;
    private static final int MAX_IMPORT_VALUE = 65536;

    private static final String[] NOT_EXPORTABLE_PREFIXES = {
            "ui", "shown", "seen", "hint", "tip", "cache", "last", "tmp", "temp",
            "crash", "stat", "counter", "firstRun", "migr", "pending", "session",
            "nativeExit", "antiCrashBlocked", "localPremiumStatusApplied", "netBypassRetired",
            "settingsSearchHistory", "settingsSearchRecentEntries"
    };

    /**
     * Полный белый список всех настроек и вложенных параметров Pengram, которые ездят в .pen / JSON.
     */
    private static final java.util.HashSet<String> EXPORTABLE_NAMES = new java.util.HashSet<>(java.util.Arrays.asList(
            "accountOrder", "allowForwards", "allowScreenshots", "antiCrash", "antiCrashJournal",
            "antiCrashJournalEnabled", "antiCrashMark", "appFont",
            "autoCooldown", "autoDelayV2", "autoEnabled", "autoQuietEnd", "autoQuietStart",
            "autoRecentContext", "autoRecentContextLimit", "autoRules", "autoSpamPauseMinutes",
            "autoSpamThreshold", "autoStyle",
            "backgroundMode", "backgroundSilentIcon", "bypassEnabled",
            "chatCylinderScroll", "chatCylinderToBars", "chatEnterAnim", "chatEnterStyle", "chatHeaderLiquidGlass",
            "chatItemsOrder", "chatListHeaderGlass", "chatMenuEnabled", "chatMenuPosition", "chatPinnedGlass",
            "copyIdOnTap", "copySignAuthor", "copyToClipboard", "coverShape", "cylinderScrollStrength",
            "deleteForPeerDefault", "deleteEffect", "deleteEffectIncoming", "deletedMark", "deletedReplyQuote", "deletedReplySign",
            "deviceNameSpoof", "deviceNameValue", "deviceVersionSpoof", "deviceVersionValue",
            "dialogAvatarShape", "dialogSenderAvatarPosition", "dialogSenderAvatars", "materialMotion",
            "dontSendRead", "dontSendStoryViews", "dontSendTyping",
            "editHistoryOpenMark", "editHistoryOpenMenu", "editedMark", "exportChatEnabled",
            "fadeDeleted", "forceDeleteForAll", "forceSnow", "forwardDoneAlert", "forwardLockInput",
            "ghostAutoOffline", "ghostDontSendReactions", "ghostDontSendVoiceRead",
            "ghostMode", "ghostReadOnReply", "ghostSendDelay", "ghostStoriesWarn", "groupAvatarPos", "localVoiceTranscription",
            "headerIslandAlpha", "headerIslandHeight", "headerLyrics", "headerLyricsAnim", "headerLyricsArtist", "headerLyricsBold", "headerLyricsShadow",
            "headerLyricsMarquee", "headerLyricsSize", "headerLyricsSpeed", "headerLyricsWords", "headerIslandStyle",
            "hideAds", "hideBubbleTail", "hideChatAutoDelete", "hideChatCall", "hideChatClearHistory",
            "hideChatReport", "hideChatSearch", "hideChatShareMyNumber", "hideChatShortcut",
            "hideChatTranslate", "hideChatWallpaper", "hideEditedLabel",
            "hideMenuArchive", "hideMenuCalls", "hideMenuChannel", "hideMenuCloseApp",
            "hideMenuContacts", "hideMenuGhost", "hideMenuNewGroup", "hideMenuPengram",
            "hideMenuProfile", "hideMenuReadAll", "hideMenuSavedMessages", "hideMenuSettings",
            "hideMenuTheme", "hideOnline", "hidePhoneNumber", "hideSharePhoneOption",
            "hideStories", "hideTabCalls", "hideTabContacts", "hideTabProfile",
            "hideTabSettings", "hideWriteButton",
            "historyKeepDays", "historyMaxEntries", "historyRowInProfile", "idFormat", "idStyle",
            "inAppVibration", "inputAnimation", "inputAnimationHaptic",
            "inputAnimationIntensity", "inputAnimationSaved", "inputAnimationSpeed", "inputBarLiquidGlass",
            "keepDeletedInChat", "keepFormatting", "keepOnceMedia",
            "linkAssistant", "linkAssistantAudioChip", "linkAssistantCaption", "linkAssistantFallback",
            "linkAssistantFormat", "linkAssistantIncomingOnOut", "linkAssistantIncomingWatch",
            "linkAssistantInstagram", "linkAssistantIslandPreviewBtn", "linkAssistantPhotoStitch",
            "linkAssistantPinterest", "linkAssistantPreview", "linkAssistantQuality",
            "linkAssistantReddit", "linkAssistantRutube", "linkAssistantSlideAudio",
            "linkAssistantSlideSec", "linkAssistantSoundcloud", "linkAssistantTiktok",
            "linkAssistantTwitter", "linkAssistantVk", "linkAssistantYandex", "linkAssistantYoutube",
            "localKeep", "localKeepLeftChats", "localKeepUnavailableChats", "localPremium", "localPremiumStatus", "localEmojiStatus",
            "lyricsAlign", "lyricsAnim", "lyricsAuto", "lyricsAutoScroll", "lyricsBold",
            "lyricsDim", "lyricsOffset", "lyricsShadow", "lyricsSize",
            "lyricsSmooth", "lyricsSource", "lyricsSpeed", "lyricsStretch",
            "markEdited",
            "md3Alerts", "md3Dialogs", "md3Enabled", "md3Fab", "md3Menus",
            "md3Monet", "md3MonetMessages", "md3MonetStrength", "md3NoDividers", "md3Screens",
            "md3SearchBar", "md3SearchShadow", "md3Settings", "md3Sheets", "md3TonalUnread",
            "mediaFolder", "mediaMaxSizeMb", "mediaPattern",
            "mediaTimeMode", "mediaTimeRound", "mediaTimeSending", "mediaToGallery",
            "mentionAllCooldown", "mentionAllEnabled", "mentionAllLimit",
            "mentionAllMode", "mentionAllStyle", "mentionByName",
            "menuCopyMessageId", "menuOrder", "menuSaveToSaved",
            "messageIslandCompact", "messageIslandEnabled", "messageIslandHaptic",
            "messageIslandLabels", "messageIslandLinkTrash", "messageIslandMd3",
            "messageIslandOrder", "messageIslandPosition", "messageIslandTint",
            "messageMenuAskAI", "messageMenuResendHere", "messageMenuResendTo",
            "musicForwardClean", "musicSmartArtist",
            "externalTranslator", "swipeMessageAction", "doubleTapMessageAction", "netBypass", "netDelay", "netFake", "netFakeTtl", "netFirstPackets",
            "netIpStrategy", "netNoDelay", "netOob", "netProfile",
            "netSplit1", "netSplit2", "netSplit3", "netSplitRandom",
            "newPlayer", "noNumberRounding", "noScreenshotNotify", "notificationIconStyle",
            "originalName",
            "particleAlpha", "particleCount", "particleMode", "particleRotation", "particleSpeed",
            "pengramCardOnTop", "penguinAutoSkin", "penguinDanceMusic",
            "penguinSize", "penguinSkin", "penguinSleepGhost", "penguinTips",
            "playerAccent", "playerAccentColor", "playerBeat", "playerBg", "playerBlur",
            "playerEmptyCover", "playerPenguinDance",
            "playerRotate", "playerSeekStyle", "playerScrubPreview", "playerStyle", "playerSwipe", "playerTracksView", "playerWave",
            "profileHistoryAvatars", "profileHistoryBio", "profileHistoryCloudFormat",
            "profileHistoryEnabled", "profileHistoryLimitDays", "profileHistoryLimitMb",
            "profileHistoryScope", "profileHistoryStorage",
            "quickActionCount", "quickTiles",
            "quoteAccentStyle", "quoteActionMode", "quoteAlignOutgoing", "quoteAnonMentions",
            "quoteAvatarGap", "quoteAvatarLayout", "quoteAvatarRounded", "quoteAvatarSize",
            "quoteBackground", "quoteBackgroundColor", "quoteChatMode", "quoteBubbleTail", "quoteDarkCard",
            "quoteDateInTime", "quoteFakeName", "quoteFollowChatTheme", "quoteIncludeMedia",
            "quoteJpegQuality", "quoteLogoSize", "quotePadding", "quotePeerNameColor",
            "quoteRadius", "quoteScale", "quoteShowAvatar", "quoteShowBadges",
            "quoteShowForward", "quoteShowName", "quoteShowReactions", "quoteShowReply",
            "quoteShowTime", "quoteStickerTransparent", "quoteUseJpeg",
            "quoteWatermarkEnabled", "quoteWatermarkOpacity", "quoteWatermarkPosition", "quoteWatermarkText",
            "regDateIcon", "regDatePlace", "regDateStyle", "regTapText",
            "resendAskChat", "resendDeletedAsMine", "resendDeletedMenu", "resendOnceMedia",
            "saveDeleted", "saveDeletedMedia", "saveEdited", "saveEditedMedia",
            "saveForMyselfDefault", "saveForMyselfShow", "saveInBots",
            "saveLastOnline", "saveMessages", "saveOutgoing2", "saveReadDate",
            "selectionLimit", "sendStyleCaptions", "sendStyleLargeEmoji", "sendTextStyle",
            "sessionExportEnabled", "settingsOrder", "settingsOrderVersion",
            "settingsSurfaceLiquidGlass", "sharePhoneDefault", "sharePhoneMode",
            "showAccountsInSettings", "speedBoost",
            "tabBarGlassDrag", "tabBarGlassGlow", "tabBarGlassIntensity",
            "tabBarGlassOpacity", "tabBarGlassRim", "tabBarGlassSheen",
            "tabBarGlassThickness", "tabBarLiquidGlass", "tabBarSize",
            "timeWithSeconds", "titleCenter", "titleCustom", "titleMode",
            "trackCardBrand", "trackCardFormat", "trackCardLink",
            "trackForwardButton", "trackForwardCaption", "trackForwardMode",
            "typingAnimateAllLines", "typingBlur", "typingBlurRadius",
            "typingCursorLiquid", "typingCursorLiquidScale", "typingCursorSmooth",
            "typingCursorSpeed", "typingCursorWidth",
            "typingDeleteAnim", "typingDeleteCount", "typingDeleteSize",
            "typingDeleteSpeed", "typingDeleteSpread", "typingDeleteStyle",
            "typingIgnoreSpaces", "typingSelectionLiquid", "typingStatsBadge", "typingStatsEnabled",
            "voiceAmbience", "voiceAmbienceDuck", "voiceAmbienceLevel",
            "voiceChangerCalls", "voiceChangerEcho", "voiceChangerFormant", "voiceChangerGate",
            "voiceChangerMessages", "voiceChangerMode", "voiceChangerPitch", "voiceChangerRound",
            "voiceGainBattleDb", "voiceGainBattleDrive", "voiceGainClearDb", "voiceGainClearDrive",
            "voiceGainCustomDrive", "voiceGainDb", "voiceGainLoudDb", "voiceGainLoudDrive",
            "voiceGainOverloadDb", "voiceGainOverloadDrive", "voiceGainPreset",
            "voiceStudioDrive", "voiceStudioMix", "voiceStudioRobot",
            "zalgoFilter", "hideSponsoredMessages",
            "serviceJoinLeaveProfile",
            "checkmarkStyle", "onlineBadgeStyle",
            "bubbleGlassEnabled", "bubbleGlassOpacity", "bubbleWallpaperTint",
            "bubbleRimEnabled", "bubbleRimStrength",
            "bubbleShadowMode", "bubbleShadowStrength", "bubbleInnerRadius",
            "inlineCalcEnabled", "inlineCurrencyEnabled", "inlineCalcCurrency", "inlineAngleUnit",
            "inlineWebSearchEnabled", "inlineWebSearchPrefix", "inlineWebSearchEngine",
            "webSearchHistoryEnabled",
            "linkLivePhotos", "classicProfileMusic", "disableVoiceProximity",
            "miniPlayerQueueBtn", "playerFavoritesEnabled", "playerFavShowFullPlayer",
            "playerFavShowMiniPlayer", "playerFavShowChatList", "playerFavShowNotification",
            "playerFavTargetMode", "playerFavRichCaption", "playerFavLikedSet", "smartTrackRecognition", "playerHeartSide",
            "callRecording", "callRecordingOwn", "callRecordingLimitMb", "callRecordingAuto", "callRecordingButton", "callRecordingFormat"
    ));

    private static final java.util.HashSet<String> EXPORTABLE_AI_KEYS = new java.util.HashSet<>(java.util.Arrays.asList(
            "services", "activeService", "roles", "activeRole",
            "aiStream", "aiOnlyAnswer", "aiAsQuote", "aiHistory", "aiHistoryDepth"
    ));

    /** семейства ключей с именем, которое зависит от чата, аккаунта или элемента меню */
    private static boolean isDynamicExportableKey(String key) {
        if (key.startsWith("chatItemHidden_") || key.startsWith("chatItemPlace_")
                || key.startsWith("messageIslandPlace_")
                || key.startsWith("quickAction") || key.startsWith("settingsOrder")
                || key.startsWith("spyProfile_") || key.startsWith("spy_")
                || key.startsWith("linkAssistantChat_") || key.startsWith("autoRulesOwner_")
                || key.startsWith("hideMenu")) {
            return true;
        }
        final String tail;
        if (key.startsWith("regDate")) {
            tail = key.substring(7);
        } else if (key.startsWith("id")) {
            tail = key.substring(2);
        } else {
            return false;
        }
        if (tail.isEmpty()) {
            return false;
        }
        for (int i = 0; i < tail.length(); i++) {
            if (!Character.isDigit(tail.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    /** Ручные правки синхронизации текстов: личные сдвиги (off_*), отказы (rej_*)
     *  и итог обучения. Сами тексты песен — кеш, токен сервиса — секрет:
     *  они в бэкап не едут, только поправки пользователя. */
    private static boolean isLyricsFixKey(String key) {
        return key.startsWith("off_") || key.startsWith("rej_")
                || "learned_offset".equals(key) || "learned_count".equals(key);
    }

    private static boolean isWellFormedSettingKey(String key) {
        if (key == null || key.isEmpty() || key.length() > 128) {
            return false;
        }
        final char first = key.charAt(0);
        if (!((first >= 'a' && first <= 'z') || (first >= 'A' && first <= 'Z'))) {
            return false;
        }
        for (int i = 1; i < key.length(); i++) {
            final char c = key.charAt(i);
            final boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '_' || c == '-' || c == '.';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    /** можно ли класть ключ в .pen и принимать его оттуда (в том числе на новом устройстве) */
    public static boolean isExportableKey(String key) {
        if (!isWellFormedSettingKey(key)) {
            return false;
        }
        if ("sessionExportEnabled".equals(key)) {
            return true;
        }
        for (String prefix : NOT_EXPORTABLE_PREFIXES) {
            if (key.startsWith(prefix)) {
                return false;
            }
        }
        if (EXPORTABLE_NAMES.contains(key) || isDynamicExportableKey(key)) {
            return true;
        }
        // неизвестный ключ в файл не кладём: белый список обязан отсекать,
        // иначе любая новая служебная запись (кеш, счётчик, отметка) уедет
        // в бэкап и вернётся на другом устройстве как чужая настройка.
        return false;
    }

    /**
     * Сброс настроек: ключи с указанными именами или префиксами («ghost*»).
     * Возвращает, сколько ключей реально удалили.
     */
    public static int resetKeys(String... patterns) {
        final SharedPreferences p = prefs();
        if (p == null || patterns == null || patterns.length == 0) {
            return 0;
        }
        int removed = 0;
        try {
            final SharedPreferences.Editor editor = p.edit();
            for (String key : new java.util.ArrayList<>(p.getAll().keySet())) {
                for (String pattern : patterns) {
                    if (pattern == null || pattern.isEmpty()) {
                        continue;
                    }
                    final boolean match = pattern.endsWith("*")
                            ? key.startsWith(pattern.substring(0, pattern.length() - 1))
                            : key.equals(pattern);
                    if (match) {
                        editor.remove(key);
                        ++removed;
                        break;
                    }
                }
            }
            editor.apply();
        } catch (Throwable e) {
            FileLog.e(e);
            return 0;
        }
        reload();
        return removed;
    }

    private static int putTypedJsonEntry(org.json.JSONObject target, org.json.JSONObject types, String key, Object v) throws org.json.JSONException {
        if (v instanceof Boolean || v instanceof Integer) {
            target.put(key, v);
            return 1;
        }
        if (v instanceof Long) {
            target.put(key, v);
            types.put(key, "long");
            return 1;
        }
        if (v instanceof Float) {
            final float fv = (Float) v;
            if (!Float.isNaN(fv) && !Float.isInfinite(fv)) {
                target.put(key, (double) fv);
                types.put(key, "float");
                return 1;
            }
            return 0;
        }
        if (v instanceof String) {
            final String s = (String) v;
            if (s.length() <= MAX_IMPORT_VALUE) {
                target.put(key, s);
                return 1;
            }
            return 0;
        }
        if (v instanceof java.util.Set) {
            final org.json.JSONArray arr = new org.json.JSONArray();
            for (Object item : (java.util.Set<?>) v) {
                if (item instanceof String && ((String) item).length() <= MAX_IMPORT_VALUE) {
                    arr.put(item);
                }
            }
            target.put(key, arr);
            types.put(key, "set");
            return 1;
        }
        return 0;
    }

    private static void applyTypedJsonEntry(SharedPreferences.Editor editor, String key, Object v, String declaredType) throws org.json.JSONException {
        if (v instanceof Boolean) {
            editor.putBoolean(key, (Boolean) v);
        } else if ("long".equals(declaredType) && v instanceof Number) {
            editor.putLong(key, ((Number) v).longValue());
        } else if ("float".equals(declaredType) && v instanceof Number) {
            editor.putFloat(key, ((Number) v).floatValue());
        } else if ("set".equals(declaredType) || v instanceof org.json.JSONArray) {
            if (v instanceof org.json.JSONArray) {
                final org.json.JSONArray arr = (org.json.JSONArray) v;
                final java.util.HashSet<String> set = new java.util.HashSet<>();
                final int len = Math.min(arr.length(), 512);
                for (int i = 0; i < len; i++) {
                    final String item = arr.optString(i, null);
                    if (item != null && item.length() <= MAX_IMPORT_VALUE) {
                        set.add(item);
                    }
                }
                editor.putStringSet(key, set);
            }
        } else if (v instanceof Integer) {
            editor.putInt(key, (Integer) v);
        } else if (v instanceof Long) {
            final long lv = (Long) v;
            if (lv < Integer.MIN_VALUE || lv > Integer.MAX_VALUE) {
                editor.putLong(key, lv);
            } else {
                editor.putInt(key, (int) lv);
            }
        } else if (v instanceof Double) {
            final double dv = (Double) v;
            if (Math.abs(dv - Math.rint(dv)) > 1e-6) {
                editor.putFloat(key, (float) dv);
            } else {
                editor.putInt(key, (int) Math.round(dv));
            }
        } else if (v instanceof String) {
            final String value = (String) v;
            if (value.length() <= MAX_IMPORT_VALUE) {
                editor.putString(key, value);
            }
        }
    }

    /** сколько настроек Pengram сейчас уедет в экспорт / .pen */
    public static int countExportableEntries(java.util.Set<String> extraSkipPrefixes, boolean includeAi) {
        init();
        final SharedPreferences p = prefs();
        if (p == null) {
            return 0;
        }
        int count = 0;
        for (java.util.Map.Entry<String, ?> entry : p.getAll().entrySet()) {
            final String key = entry.getKey();
            if (!isExportableKey(key)) {
                continue;
            }
            if (extraSkipPrefixes != null) {
                boolean skipped = false;
                for (String pfx : extraSkipPrefixes) {
                    if (key.startsWith(pfx)) {
                        skipped = true;
                        break;
                    }
                }
                if (skipped) {
                    continue;
                }
            }
            count++;
        }
        if (ApplicationLoader.applicationContext != null) {
            if (includeAi) {
                final SharedPreferences aiPrefs = ApplicationLoader.applicationContext.getSharedPreferences(PengramAI.PREFS, Context.MODE_PRIVATE);
                for (String key : aiPrefs.getAll().keySet()) {
                    if (EXPORTABLE_AI_KEYS.contains(key)) {
                        count++;
                    }
                }
            }
            final SharedPreferences bypassPrefs = ApplicationLoader.applicationContext.getSharedPreferences("pengram_bypass", Context.MODE_PRIVATE);
            if (bypassPrefs.contains("manual")) {
                count++;
            }
            final SharedPreferences mainPrefs = ApplicationLoader.applicationContext.getSharedPreferences("mainconfig", Context.MODE_PRIVATE);
            if (mainPrefs.contains("bubbleRadius")) count++;
            if (mainPrefs.contains("fons_size")) count++;
            if (mainPrefs.contains("useSystemEmoji")) count++;
            if (mainPrefs.contains("view_animations")) count++;
            count += ApplicationLoader.applicationContext.getSharedPreferences("pengram_music_favorites", Context.MODE_PRIVATE).getAll().size();
            final SharedPreferences lyricsCountPrefs = ApplicationLoader.applicationContext.getSharedPreferences("pengram_lyrics", Context.MODE_PRIVATE);
            for (String key : lyricsCountPrefs.getAll().keySet()) {
                if (isLyricsFixKey(key)) {
                    count++;
                }
            }
        }
        return count;
    }

    public static String exportToJson() {
        // JSON в буфер обмена — не файл с паролем: ключи ИИ туда не кладутся.
        return exportToJsonInternal(null, true, false);
    }

    static String exportToJsonInternal(java.util.Set<String> extraSkipPrefixes, boolean pretty, boolean includeAi) {
        init();
        final SharedPreferences p = prefs();
        if (p == null) {
            return null;
        }
        try {
            final org.json.JSONObject root = new org.json.JSONObject();
            root.put("pengram", BACKUP_SCHEMA);
            root.put("schema", BACKUP_SCHEMA);
            root.put("version", BuildVars.BUILD_VERSION_STRING);
            root.put("created", System.currentTimeMillis() / 1000L);
            final org.json.JSONObject values = new org.json.JSONObject();
            final org.json.JSONObject types = new org.json.JSONObject();
            int count = 0;
            for (java.util.Map.Entry<String, ?> entry : p.getAll().entrySet()) {
                final String key = entry.getKey();
                if (!isExportableKey(key)) {
                    continue;
                }
                if (extraSkipPrefixes != null) {
                    boolean skipped = false;
                    for (String pfx : extraSkipPrefixes) {
                        if (key.startsWith(pfx)) {
                            skipped = true;
                            break;
                        }
                    }
                    if (skipped) {
                        continue;
                    }
                }
                count += putTypedJsonEntry(values, types, key, entry.getValue());
            }
            root.put("values", values);
            if (types.length() > 0) {
                root.put("types", types);
            }
            if (ApplicationLoader.applicationContext != null) {
                if (includeAi) {
                    final SharedPreferences aiPrefs = ApplicationLoader.applicationContext.getSharedPreferences(PengramAI.PREFS, Context.MODE_PRIVATE);
                    final org.json.JSONObject aiObj = new org.json.JSONObject();
                    final org.json.JSONObject aiTypes = new org.json.JSONObject();
                    for (java.util.Map.Entry<String, ?> entry : aiPrefs.getAll().entrySet()) {
                        if (EXPORTABLE_AI_KEYS.contains(entry.getKey())) {
                            count += putTypedJsonEntry(aiObj, aiTypes, entry.getKey(), entry.getValue());
                        }
                    }
                    if (aiObj.length() > 0) {
                        root.put("ai", aiObj);
                        if (aiTypes.length() > 0) {
                            root.put("aiTypes", aiTypes);
                        }
                    }
                }
                final SharedPreferences bypassPrefs = ApplicationLoader.applicationContext.getSharedPreferences("pengram_bypass", Context.MODE_PRIVATE);
                final String manualNode = bypassPrefs.getString("manual", null);
                if (manualNode != null && !manualNode.isEmpty() && manualNode.length() <= 256) {
                    final org.json.JSONObject bypassObj = new org.json.JSONObject();
                    bypassObj.put("manual", manualNode);
                    root.put("bypass", bypassObj);
                    count++;
                }
                final SharedPreferences mainPrefs = ApplicationLoader.applicationContext.getSharedPreferences("mainconfig", Context.MODE_PRIVATE);
                final org.json.JSONObject visualObj = new org.json.JSONObject();
                if (mainPrefs.contains("bubbleRadius")) {
                    visualObj.put("bubbleRadius", mainPrefs.getInt("bubbleRadius", SharedConfig.bubbleRadius));
                    count++;
                }
                if (mainPrefs.contains("fons_size")) {
                    visualObj.put("fons_size", mainPrefs.getInt("fons_size", SharedConfig.fontSize));
                    count++;
                }
                if (mainPrefs.contains("useSystemEmoji")) {
                    visualObj.put("useSystemEmoji", mainPrefs.getBoolean("useSystemEmoji", SharedConfig.useSystemEmoji));
                    count++;
                }
                if (mainPrefs.contains("view_animations")) {
                    visualObj.put("view_animations", mainPrefs.getBoolean("view_animations", SharedConfig.animationsEnabled()));
                    count++;
                }
                if (visualObj.length() > 0) {
                    root.put("visual", visualObj);
                }
                final SharedPreferences favoritesPrefs = ApplicationLoader.applicationContext.getSharedPreferences("pengram_music_favorites", Context.MODE_PRIVATE);
                final org.json.JSONObject favoritesObj = new org.json.JSONObject();
                final org.json.JSONObject favoritesTypes = new org.json.JSONObject();
                for (java.util.Map.Entry<String, ?> entry : favoritesPrefs.getAll().entrySet()) {
                    if (isWellFormedSettingKey(entry.getKey())) {
                        count += putTypedJsonEntry(favoritesObj, favoritesTypes, entry.getKey(), entry.getValue());
                    }
                }
                if (favoritesObj.length() > 0) {
                    root.put("musicFavorites", favoritesObj);
                    root.put("musicFavoritesTypes", favoritesTypes);
                }
                final SharedPreferences lyricsPrefs = ApplicationLoader.applicationContext.getSharedPreferences("pengram_lyrics", Context.MODE_PRIVATE);
                final org.json.JSONObject lyricsObj = new org.json.JSONObject();
                final org.json.JSONObject lyricsTypes = new org.json.JSONObject();
                for (java.util.Map.Entry<String, ?> entry : lyricsPrefs.getAll().entrySet()) {
                    if (isLyricsFixKey(entry.getKey())) {
                        count += putTypedJsonEntry(lyricsObj, lyricsTypes, entry.getKey(), entry.getValue());
                    }
                }
                if (lyricsObj.length() > 0) {
                    root.put("lyricsFixes", lyricsObj);
                    root.put("lyricsFixesTypes", lyricsTypes);
                }
            }
            root.put("count", count);
            return pretty ? root.toString(1) : root.toString();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    /**
     * Можно ли принять импортное значение под ключ, у которого уже есть сохранённое.
     * Тип сверяется с хранимым, а не с объявленным в файле: иначе файл с
     * "bubbleRadius": 9999 или строкой вместо числа молча меняет тип настройки
     * и ломает читающий код. Диапазоны значений по-прежнему держат сами геттеры.
     */
    private static boolean isCompatibleImportValue(Object existing, Object v, String declaredType) {
        if (v == null || v == org.json.JSONObject.NULL) {
            return false;
        }
        if (v instanceof Double) {
            final double dv = (Double) v;
            if (Double.isNaN(dv) || Double.isInfinite(dv)) {
                return false;
            }
        }
        if (existing == null) {
            // ключа ещё не было: принимаем как есть, длину и размер набора
            // ограничивает applyTypedJsonEntry
            return true;
        }
        if (existing instanceof Boolean) {
            return v instanceof Boolean;
        }
        if (existing instanceof String) {
            return v instanceof String;
        }
        if (existing instanceof java.util.Set) {
            return v instanceof org.json.JSONArray;
        }
        if (existing instanceof Float) {
            return "float".equals(declaredType) && v instanceof Number;
        }
        if (existing instanceof Long) {
            return v instanceof Integer || v instanceof Long
                    || ("long".equals(declaredType) && v instanceof Number);
        }
        if (existing instanceof Integer) {
            if (!(v instanceof Number) || "float".equals(declaredType)) {
                return false;
            }
            if (v instanceof Double) {
                final double dv = (Double) v;
                return dv == Math.rint(dv) && dv >= Integer.MIN_VALUE && dv <= Integer.MAX_VALUE;
            }
            final long lv = ((Number) v).longValue();
            return lv >= Integer.MIN_VALUE && lv <= Integer.MAX_VALUE;
        }
        return false;
    }

    /** Сводка импорта для диалога подтверждения: группы изменений и пропуски.
     *  Значения целиком не отдаём наружу: секреты (ключи ИИ-сервисов внутри
     *  "services") показываем только флагом secretChanged. */
    public static class ImportPreview {
        public boolean valid;
        public int changed;
        public int aiChanged;
        public int skipped;
        public boolean secretChanged;
    }

    public static ImportPreview importPreview(String json) {
        final ImportPreview preview = new ImportPreview();
        if (json == null) {
            return preview;
        }
        final SharedPreferences p = prefs();
        if (p == null) {
            return preview;
        }
        try {
            final org.json.JSONObject root = new org.json.JSONObject(json.trim());
            if (!root.has("pengram") || !root.has("values")) {
                return preview;
            }
            final org.json.JSONObject values = root.getJSONObject("values");
            if (values.length() > MAX_IMPORT_KEYS) {
                return preview;
            }
            final org.json.JSONObject types = root.optJSONObject("types");
            final java.util.Map<String, ?> currentValues = p.getAll();
            final java.util.Iterator<String> keys = values.keys();
            while (keys.hasNext()) {
                final String key = keys.next();
                if (!isExportableKey(key)) {
                    preview.skipped++;
                    continue;
                }
                final String declaredType = types != null ? types.optString(key, null) : null;
                final Object importedValue = values.get(key);
                if (!isCompatibleImportValue(currentValues.get(key), importedValue, declaredType)) {
                    preview.skipped++;
                    continue;
                }
                if (!importedValueEqualsCurrent(currentValues.get(key), importedValue, declaredType)) {
                    preview.changed++;
                }
            }
            if (ApplicationLoader.applicationContext != null) {
                final org.json.JSONObject aiObj = root.optJSONObject("ai");
                if (aiObj != null && aiObj.length() <= 64) {
                    final org.json.JSONObject aiTypes = root.optJSONObject("aiTypes");
                    final java.util.Map<String, ?> currentAiValues = ApplicationLoader.applicationContext
                            .getSharedPreferences(PengramAI.PREFS, Context.MODE_PRIVATE).getAll();
                    final java.util.Iterator<String> aiKeys = aiObj.keys();
                    while (aiKeys.hasNext()) {
                        final String k = aiKeys.next();
                        if (!EXPORTABLE_AI_KEYS.contains(k)) {
                            preview.skipped++;
                            continue;
                        }
                        final String dt = aiTypes != null ? aiTypes.optString(k, null) : null;
                        final Object importedAiValue = aiObj.get(k);
                        if (!isCompatibleImportValue(currentAiValues.get(k), importedAiValue, dt)) {
                            preview.skipped++;
                            continue;
                        }
                        if (!importedValueEqualsCurrent(currentAiValues.get(k), importedAiValue, dt)) {
                            preview.aiChanged++;
                            if (k.equals("services") || k.toLowerCase(java.util.Locale.ROOT).contains("key")) {
                                preview.secretChanged = true;
                            }
                        }
                    }
                }
                final org.json.JSONObject favoritesObj = root.optJSONObject("musicFavorites");
                if (favoritesObj != null && favoritesObj.length() <= MAX_IMPORT_KEYS) {
                    final org.json.JSONObject favoritesTypes = root.optJSONObject("musicFavoritesTypes");
                    final java.util.Map<String, ?> currentFavorites = ApplicationLoader.applicationContext
                            .getSharedPreferences("pengram_music_favorites", Context.MODE_PRIVATE).getAll();
                    final java.util.Iterator<String> favoriteKeys = favoritesObj.keys();
                    while (favoriteKeys.hasNext()) {
                        final String k = favoriteKeys.next();
                        if (!isWellFormedSettingKey(k)) {
                            preview.skipped++;
                            continue;
                        }
                        final String dt = favoritesTypes != null ? favoritesTypes.optString(k, null) : null;
                        final Object importedValue = favoritesObj.get(k);
                        if (!isCompatibleImportValue(currentFavorites.get(k), importedValue, dt)) {
                            preview.skipped++;
                            continue;
                        }
                        if (!importedValueEqualsCurrent(currentFavorites.get(k), importedValue, dt)) {
                            preview.changed++;
                        }
                    }
                }
                final org.json.JSONObject lyricsObj = root.optJSONObject("lyricsFixes");
                if (lyricsObj != null && lyricsObj.length() <= MAX_IMPORT_KEYS) {
                    final org.json.JSONObject lyricsTypes = root.optJSONObject("lyricsFixesTypes");
                    final java.util.Map<String, ?> currentLyrics = ApplicationLoader.applicationContext
                            .getSharedPreferences("pengram_lyrics", Context.MODE_PRIVATE).getAll();
                    final java.util.Iterator<String> lyricsKeys = lyricsObj.keys();
                    while (lyricsKeys.hasNext()) {
                        final String k = lyricsKeys.next();
                        if (!isLyricsFixKey(k)) {
                            preview.skipped++;
                            continue;
                        }
                        final String dt = lyricsTypes != null ? lyricsTypes.optString(k, null) : null;
                        final Object importedValue = lyricsObj.get(k);
                        if (!isCompatibleImportValue(currentLyrics.get(k), importedValue, dt)) {
                            preview.skipped++;
                            continue;
                        }
                        if (!importedValueEqualsCurrent(currentLyrics.get(k), importedValue, dt)) {
                            preview.changed++;
                        }
                    }
                }
            }
            preview.valid = true;
            return preview;
        } catch (Throwable e) {
            return new ImportPreview();
        }
    }

    /**
     * Сколько настроек реально изменится при импорте этого JSON — для честного
     * диалога подтверждения — поверх нашего белого списка и проверки типов.
     * -1 — не наш бэкап / битый JSON; 0 — совпадает.
     * AI ключи тоже считаются: они перезапишутся, если есть в файле.
     */
    public static int countImportDifferences(String json) {
        if (json == null) {
            return -1;
        }
        final SharedPreferences p = prefs();
        if (p == null) {
            return -1;
        }
        try {
            final org.json.JSONObject root = new org.json.JSONObject(json.trim());
            if (!root.has("pengram") || !root.has("values")) {
                return -1;
            }
            final org.json.JSONObject values = root.getJSONObject("values");
            if (values.length() > MAX_IMPORT_KEYS) {
                return -1;
            }
            final org.json.JSONObject types = root.optJSONObject("types");
            final java.util.Map<String, ?> currentValues = p.getAll();
            int diff = 0;
            final java.util.Iterator<String> keys = values.keys();
            while (keys.hasNext()) {
                final String key = keys.next();
                if (!isExportableKey(key)) {
                    continue;
                }
                final String declaredType = types != null ? types.optString(key, null) : null;
                final Object importedValue = values.get(key);
                if (!isCompatibleImportValue(currentValues.get(key), importedValue, declaredType)) {
                    continue;
                }
                if (!importedValueEqualsCurrent(currentValues.get(key), importedValue, declaredType)) {
                    diff++;
                }
            }
            if (ApplicationLoader.applicationContext != null) {
                final org.json.JSONObject aiObj = root.optJSONObject("ai");
                if (aiObj != null && aiObj.length() <= 64) {
                    final org.json.JSONObject aiTypes = root.optJSONObject("aiTypes");
                    final java.util.Map<String, ?> currentAiValues = ApplicationLoader.applicationContext
                            .getSharedPreferences(PengramAI.PREFS, Context.MODE_PRIVATE).getAll();
                    final java.util.Iterator<String> aiKeys = aiObj.keys();
                    while (aiKeys.hasNext()) {
                        final String k = aiKeys.next();
                        if (!EXPORTABLE_AI_KEYS.contains(k)) {
                            continue;
                        }
                        final String dt = aiTypes != null ? aiTypes.optString(k, null) : null;
                        final Object importedAiValue = aiObj.get(k);
                        if (!isCompatibleImportValue(currentAiValues.get(k), importedAiValue, dt)) {
                            continue;
                        }
                        if (!importedValueEqualsCurrent(currentAiValues.get(k), importedAiValue, dt)) {
                            diff++;
                        }
                    }
                }
                final org.json.JSONObject favoritesObj = root.optJSONObject("musicFavorites");
                if (favoritesObj != null && favoritesObj.length() <= MAX_IMPORT_KEYS) {
                    final org.json.JSONObject favoritesTypes = root.optJSONObject("musicFavoritesTypes");
                    final java.util.Map<String, ?> currentFavorites = ApplicationLoader.applicationContext
                            .getSharedPreferences("pengram_music_favorites", Context.MODE_PRIVATE).getAll();
                    final java.util.Iterator<String> favoriteKeys = favoritesObj.keys();
                    while (favoriteKeys.hasNext()) {
                        final String k = favoriteKeys.next();
                        if (!isWellFormedSettingKey(k)) {
                            continue;
                        }
                        final String dt = favoritesTypes != null ? favoritesTypes.optString(k, null) : null;
                        final Object importedValue = favoritesObj.get(k);
                        if (!isCompatibleImportValue(currentFavorites.get(k), importedValue, dt)) {
                            continue;
                        }
                        if (!importedValueEqualsCurrent(currentFavorites.get(k), importedValue, dt)) {
                            diff++;
                        }
                    }
                }
                final org.json.JSONObject lyricsObj = root.optJSONObject("lyricsFixes");
                if (lyricsObj != null && lyricsObj.length() <= MAX_IMPORT_KEYS) {
                    final org.json.JSONObject lyricsTypes = root.optJSONObject("lyricsFixesTypes");
                    final java.util.Map<String, ?> currentLyrics = ApplicationLoader.applicationContext
                            .getSharedPreferences("pengram_lyrics", Context.MODE_PRIVATE).getAll();
                    final java.util.Iterator<String> lyricsKeys = lyricsObj.keys();
                    while (lyricsKeys.hasNext()) {
                        final String k = lyricsKeys.next();
                        if (!isLyricsFixKey(k)) {
                            continue;
                        }
                        final String dt = lyricsTypes != null ? lyricsTypes.optString(k, null) : null;
                        final Object importedValue = lyricsObj.get(k);
                        if (!isCompatibleImportValue(currentLyrics.get(k), importedValue, dt)) {
                            continue;
                        }
                        if (!importedValueEqualsCurrent(currentLyrics.get(k), importedValue, dt)) {
                            diff++;
                        }
                    }
                }
            }
            return diff;
        } catch (Throwable e) {
            return -1;
        }
    }

    private static boolean importedValueEqualsCurrent(Object current, Object imported, String declaredType) {
        if (current == null || imported == null || imported == org.json.JSONObject.NULL) {
            return false;
        }
        if (current instanceof Boolean) {
            return imported instanceof Boolean && current.equals(imported);
        }
        if (current instanceof String) {
            return imported instanceof String && current.equals(imported);
        }
        if (current instanceof Float) {
            return imported instanceof Number
                    && Float.compare((Float) current, ((Number) imported).floatValue()) == 0;
        }
        if (current instanceof Long || current instanceof Integer) {
            return imported instanceof Number
                    && ((Number) current).longValue() == ((Number) imported).longValue();
        }
        if (current instanceof java.util.Set) {
            if (!(imported instanceof org.json.JSONArray)) {
                return false;
            }
            final org.json.JSONArray arr = (org.json.JSONArray) imported;
            final java.util.Set<?> currentSet = (java.util.Set<?>) current;
            if (arr.length() != currentSet.size()) {
                return false;
            }
            for (int i = 0; i < arr.length(); i++) {
                final String item = arr.optString(i, null);
                if (item == null || !currentSet.contains(item)) {
                    return false;
                }
            }
            return true;
        }
        return String.valueOf(current).equals(String.valueOf(imported));
    }

    /** принимает JSON из exportToJson() / .pen; false — если это не наши настройки.
     *  Сбой посреди применения откатывает главные и ИИ-настройки по снапшоту,
     *  сделанному до правок: импорт либо проходит целиком, либо не трогает ничего. */
    public static boolean importFromJson(String json) {
        if (json == null) {
            return false;
        }
        final SharedPreferences p = prefs();
        if (p == null) {
            return false;
        }
        java.util.Map<String, Object> importMainSnapshot = null;
        java.util.ArrayList<String> importMainRemovable = null;
        java.util.Map<String, Object> importAiSnapshot = null;
        SharedPreferences importAiPrefs = null;
        java.util.Map<String, Object> importFavoritesSnapshot = null;
        java.util.ArrayList<String> importFavoritesRemovable = null;
        SharedPreferences importFavoritesPrefs = null;
        java.util.Map<String, Object> importLyricsSnapshot = null;
        java.util.ArrayList<String> importLyricsRemovable = null;
        SharedPreferences importLyricsPrefs = null;
        try {
            final org.json.JSONObject root = new org.json.JSONObject(json.trim());
            if (!root.has("pengram") || !root.has("values")) {
                return false;
            }
            final org.json.JSONObject values = root.getJSONObject("values");
            if (values.length() > MAX_IMPORT_KEYS) {
                return false;
            }
            final org.json.JSONObject types = root.optJSONObject("types");
            final SharedPreferences.Editor editor = p.edit();
            for (String old : new java.util.ArrayList<>(p.getAll().keySet())) {
                if (isExportableKey(old)) {
                    editor.remove(old);
                }
            }
            final java.util.Map<String, ?> currentValues = p.getAll();
            importMainSnapshot = new java.util.HashMap<>();
            importMainRemovable = new java.util.ArrayList<>();
            for (java.util.Map.Entry<String, ?> entry : currentValues.entrySet()) {
                if (isExportableKey(entry.getKey())) {
                    importMainSnapshot.put(entry.getKey(), copyPrefValue(entry.getValue()));
                    importMainRemovable.add(entry.getKey());
                }
            }
            final java.util.Iterator<String> keys = values.keys();
            while (keys.hasNext()) {
                final String key = keys.next();
                if (!isExportableKey(key)) {
                    continue;
                }
                final String declaredType = types != null ? types.optString(key, null) : null;
                final Object importedValue = values.get(key);
                if (!isCompatibleImportValue(currentValues.get(key), importedValue, declaredType)) {
                    continue;
                }
                applyTypedJsonEntry(editor, key, importedValue, declaredType);
            }
            editor.apply();

            if (ApplicationLoader.applicationContext != null) {
                final org.json.JSONObject aiObj = root.optJSONObject("ai");
                if (aiObj != null && aiObj.length() <= 64) {
                    final org.json.JSONObject aiTypes = root.optJSONObject("aiTypes");
                    final SharedPreferences aiPrefs = ApplicationLoader.applicationContext.getSharedPreferences(PengramAI.PREFS, Context.MODE_PRIVATE);
                    importAiPrefs = aiPrefs;
                    importAiSnapshot = new java.util.HashMap<>();
                    for (java.util.Map.Entry<String, ?> entry : aiPrefs.getAll().entrySet()) {
                        if (EXPORTABLE_AI_KEYS.contains(entry.getKey())) {
                            importAiSnapshot.put(entry.getKey(), copyPrefValue(entry.getValue()));
                        }
                    }
                    final SharedPreferences.Editor aiEdit = aiPrefs.edit();
                    for (String k : EXPORTABLE_AI_KEYS) {
                        aiEdit.remove(k);
                    }
                    final java.util.Map<String, ?> currentAiValues = aiPrefs.getAll();
                    final java.util.Iterator<String> aiKeys = aiObj.keys();
                    while (aiKeys.hasNext()) {
                        final String k = aiKeys.next();
                        if (!EXPORTABLE_AI_KEYS.contains(k)) {
                            continue;
                        }
                        final String dt = aiTypes != null ? aiTypes.optString(k, null) : null;
                        final Object importedAiValue = aiObj.get(k);
                        if (!isCompatibleImportValue(currentAiValues.get(k), importedAiValue, dt)) {
                            continue;
                        }
                        applyTypedJsonEntry(aiEdit, k, importedAiValue, dt);
                    }
                    aiEdit.apply();
                }

                final org.json.JSONObject bypassObj = root.optJSONObject("bypass");
                if (bypassObj != null) {
                    final String manual = bypassObj.optString("manual", null);
                    if (manual != null && manual.length() <= 256) {
                        ApplicationLoader.applicationContext.getSharedPreferences("pengram_bypass", Context.MODE_PRIVATE)
                                .edit().putString("manual", manual).apply();
                    }
                }

                final org.json.JSONObject visualObj = root.optJSONObject("visual");
                if (visualObj != null) {
                    final SharedPreferences mainPrefs = ApplicationLoader.applicationContext.getSharedPreferences("mainconfig", Context.MODE_PRIVATE);
                    final SharedPreferences.Editor mainEdit = mainPrefs.edit();
                    boolean visualChanged = false;
                    if (visualObj.has("bubbleRadius")) {
                        final int radius = Math.max(0, Math.min(17, visualObj.optInt("bubbleRadius", SharedConfig.bubbleRadius)));
                        SharedConfig.bubbleRadius = radius;
                        mainEdit.putInt("bubbleRadius", radius);
                        visualChanged = true;
                    }
                    if (visualObj.has("fons_size")) {
                        final int fontSize = Math.max(12, Math.min(30, visualObj.optInt("fons_size", SharedConfig.fontSize)));
                        SharedConfig.fontSize = fontSize;
                        mainEdit.putInt("fons_size", fontSize);
                        visualChanged = true;
                    }
                    if (visualObj.has("useSystemEmoji")) {
                        SharedConfig.useSystemEmoji = visualObj.optBoolean("useSystemEmoji", SharedConfig.useSystemEmoji);
                        mainEdit.putBoolean("useSystemEmoji", SharedConfig.useSystemEmoji);
                        visualChanged = true;
                    }
                    if (visualObj.has("view_animations")) {
                        final boolean animations = visualObj.optBoolean("view_animations", SharedConfig.animationsEnabled());
                        SharedConfig.setAnimationsEnabled(animations);
                        mainEdit.putBoolean("view_animations", animations);
                        visualChanged = true;
                    }
                    if (visualChanged) {
                        mainEdit.apply();
                    }
                }
                final org.json.JSONObject favoritesObj = root.optJSONObject("musicFavorites");
                if (favoritesObj != null && favoritesObj.length() <= MAX_IMPORT_KEYS) {
                    final org.json.JSONObject favoritesTypes = root.optJSONObject("musicFavoritesTypes");
                    final SharedPreferences favoritesPrefs = ApplicationLoader.applicationContext.getSharedPreferences("pengram_music_favorites", Context.MODE_PRIVATE);
                    importFavoritesPrefs = favoritesPrefs;
                    importFavoritesSnapshot = new java.util.HashMap<>();
                    for (java.util.Map.Entry<String, ?> entry : favoritesPrefs.getAll().entrySet()) {
                        importFavoritesSnapshot.put(entry.getKey(), copyPrefValue(entry.getValue()));
                    }
                    importFavoritesRemovable = new java.util.ArrayList<>();
                    final SharedPreferences.Editor favoritesEdit = favoritesPrefs.edit();
                    final java.util.Map<String, ?> currentFavorites = favoritesPrefs.getAll();
                    final java.util.Iterator<String> favoriteKeys = favoritesObj.keys();
                    while (favoriteKeys.hasNext()) {
                        final String k = favoriteKeys.next();
                        if (!isWellFormedSettingKey(k)) {
                            continue;
                        }
                        importFavoritesRemovable.add(k);
                        favoritesEdit.remove(k);
                        final String dt = favoritesTypes != null ? favoritesTypes.optString(k, null) : null;
                        final Object importedValue = favoritesObj.get(k);
                        if (!isCompatibleImportValue(currentFavorites.get(k), importedValue, dt)) {
                            continue;
                        }
                        applyTypedJsonEntry(favoritesEdit, k, importedValue, dt);
                    }
                    favoritesEdit.apply();
                }
                final org.json.JSONObject lyricsObj = root.optJSONObject("lyricsFixes");
                if (lyricsObj != null && lyricsObj.length() <= MAX_IMPORT_KEYS) {
                    final org.json.JSONObject lyricsTypes = root.optJSONObject("lyricsFixesTypes");
                    final SharedPreferences lyricsPrefs = ApplicationLoader.applicationContext.getSharedPreferences("pengram_lyrics", Context.MODE_PRIVATE);
                    importLyricsPrefs = lyricsPrefs;
                    importLyricsSnapshot = new java.util.HashMap<>();
                    for (java.util.Map.Entry<String, ?> entry : lyricsPrefs.getAll().entrySet()) {
                        if (isLyricsFixKey(entry.getKey())) {
                            importLyricsSnapshot.put(entry.getKey(), copyPrefValue(entry.getValue()));
                        }
                    }
                    importLyricsRemovable = new java.util.ArrayList<>();
                    final SharedPreferences.Editor lyricsEdit = lyricsPrefs.edit();
                    final java.util.Map<String, ?> currentLyrics = lyricsPrefs.getAll();
                    final java.util.Iterator<String> lyricsKeys = lyricsObj.keys();
                    while (lyricsKeys.hasNext()) {
                        final String k = lyricsKeys.next();
                        if (!isLyricsFixKey(k)) {
                            continue;
                        }
                        importLyricsRemovable.add(k);
                        lyricsEdit.remove(k);
                        final String dt = lyricsTypes != null ? lyricsTypes.optString(k, null) : null;
                        final Object importedValue = lyricsObj.get(k);
                        if (!isCompatibleImportValue(currentLyrics.get(k), importedValue, dt)) {
                            continue;
                        }
                        applyTypedJsonEntry(lyricsEdit, k, importedValue, dt);
                    }
                    lyricsEdit.apply();
                }
            }

            reload();
            PengramAntiCrash.invalidateEnabled();
            try {
                PengramHistory.notifyMarksChanged();
            } catch (Throwable ignore) {
            }
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewTheme, false);
                } catch (Throwable ignore) {
                }
            });
            return true;
        } catch (Throwable e) {
            FileLog.e(e);
            try {
                if (importMainSnapshot != null) {
                    restorePrefsSnapshot(p, importMainRemovable, importMainSnapshot);
                }
                if (importAiSnapshot != null && importAiPrefs != null) {
                    restorePrefsSnapshot(importAiPrefs,
                            new java.util.ArrayList<>(EXPORTABLE_AI_KEYS), importAiSnapshot);
                }
                if (importFavoritesSnapshot != null && importFavoritesPrefs != null) {
                    restorePrefsSnapshot(importFavoritesPrefs,
                            importFavoritesRemovable, importFavoritesSnapshot);
                }
                if (importLyricsSnapshot != null && importLyricsPrefs != null) {
                    restorePrefsSnapshot(importLyricsPrefs,
                            importLyricsRemovable, importLyricsSnapshot);
                }
                if (importMainSnapshot != null) {
                    reload();
                }
            } catch (Throwable rollbackError) {
                FileLog.e(rollbackError);
            }
            return false;
        }
    }

    private static Object copyPrefValue(Object value) {
        if (value instanceof java.util.Set) {
            return new java.util.HashSet<>((java.util.Set<?>) value);
        }
        return value;
    }

    /** Откат импорта: убрать все подлежащие замене ключи и вернуть снапшот. */
    private static void restorePrefsSnapshot(SharedPreferences prefs, java.util.List<String> removableKeys,
                                             java.util.Map<String, ?> snapshot) {
        if (prefs == null || removableKeys == null || snapshot == null) {
            return;
        }
        final SharedPreferences.Editor editor = prefs.edit();
        for (String key : removableKeys) {
            editor.remove(key);
        }
        for (java.util.Map.Entry<String, ?> entry : snapshot.entrySet()) {
            putTypedPrefValue(editor, entry.getKey(), entry.getValue());
        }
        editor.apply();
    }

    private static void putTypedPrefValue(SharedPreferences.Editor editor, String key, Object value) {
        if (value instanceof Boolean) {
            editor.putBoolean(key, (Boolean) value);
        } else if (value instanceof String) {
            editor.putString(key, (String) value);
        } else if (value instanceof Integer) {
            editor.putInt(key, (Integer) value);
        } else if (value instanceof Long) {
            editor.putLong(key, (Long) value);
        } else if (value instanceof Float) {
            editor.putFloat(key, (Float) value);
        } else if (value instanceof java.util.Set) {
            @SuppressWarnings("unchecked")
            final java.util.Set<String> strings = (java.util.Set<String>) value;
            editor.putStringSet(key, strings);
        }
    }

    /** вернуть всё к заводским значениям форка */
    /** полный сброс: Pengram становится таким, каким был сразу после установки */
    public static void resetAll() {
        final SharedPreferences p = prefs();
        if (p != null) {
            p.edit().clear().apply();
        }
        reload();
    }

    /** перечитать настройки из хранилища (после импорта/сброса) */
    private static void reload() {
        synchronized (PengramConfig.class) {
            loaded = false;
        }
        intCache.clear();
        boolCache.clear();
        cachedCalcDefaultCurrency = null;
        cachedWebSearchPrefix = null;
        init();
    }

    public static boolean toggleBoolean(String key) {
        init();
        switch (key) {
            case "hideMenuNewGroup": hideMenuNewGroup = !hideMenuNewGroup; putBoolean(key, hideMenuNewGroup); return hideMenuNewGroup;
            case "hideMenuSavedMessages": hideMenuSavedMessages = !hideMenuSavedMessages; putBoolean(key, hideMenuSavedMessages); return hideMenuSavedMessages;
            case "hideMenuSettings": hideMenuSettings = !hideMenuSettings; putBoolean(key, hideMenuSettings); return hideMenuSettings;
            case "hideMenuTheme": hideMenuTheme = !hideMenuTheme; putBoolean(key, hideMenuTheme); return hideMenuTheme;
            case "hideChatSearch": hideChatSearch = !hideChatSearch; putBoolean(key, hideChatSearch); return hideChatSearch;
            case "hideChatTranslate": hideChatTranslate = !hideChatTranslate; putBoolean(key, hideChatTranslate); return hideChatTranslate;
            case "hideChatClearHistory": hideChatClearHistory = !hideChatClearHistory; putBoolean(key, hideChatClearHistory); return hideChatClearHistory;
            case "hideChatWallpaper": hideChatWallpaper = !hideChatWallpaper; putBoolean(key, hideChatWallpaper); return hideChatWallpaper;
            case "hideChatShortcut": hideChatShortcut = !hideChatShortcut; putBoolean(key, hideChatShortcut); return hideChatShortcut;
            case "hideChatReport": hideChatReport = !hideChatReport; putBoolean(key, hideChatReport); return hideChatReport;
            case "hideChatCall": hideChatCall = !hideChatCall; putBoolean(key, hideChatCall); return hideChatCall;
            case "hideChatAutoDelete": hideChatAutoDelete = !hideChatAutoDelete; putBoolean(key, hideChatAutoDelete); return hideChatAutoDelete;
            case "hideChatShareMyNumber": hideChatShareMyNumber = !hideChatShareMyNumber; putBoolean(key, hideChatShareMyNumber); return hideChatShareMyNumber;
        }
        return false;
    }

    public static void setVoiceChangerMode(int mode) { init(); voiceChangerMode = Math.max(0, Math.min(PengramVoiceChanger.MODE_MAX, mode)); putInt("voiceChangerMode", voiceChangerMode); }
    public static void setVoiceChangerPitch(int semitones) { init(); voiceChangerPitch = Math.max(-12, Math.min(12, semitones)); putInt("voiceChangerPitch", voiceChangerPitch); }
    public static int getVoiceChangerMode() { init(); return voiceChangerMode < 0 || voiceChangerMode > PengramVoiceChanger.MODE_MAX ? 0 : voiceChangerMode; }
    public static int getVoiceChangerPitch() { init(); return Math.max(-12, Math.min(12, voiceChangerPitch)); }

    public static void setSpeedBoost(int level) {
        init();
        speedBoost = level;
        putInt("speedBoost", level);
        pushSpeedBoostToNative();
    }

    private static void pushSpeedBoostToNative() {
        try {
            final int multiplier = getSpeedBoostMultiplier();
            for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                if (UserConfig.getInstance(a).getClientUserId() != 0) {
                    org.telegram.tgnet.ConnectionsManager.native_pengramSetDownloadBoost(a, multiplier);
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /** Откат ускорения при FLOOD_WAIT: сервер прямо говорит, что параллелизма многовато. */
    public static void rollbackSpeedBoostOnFloodWait() {
        init();
        final int lowered = speedBoost == BOOST_EXTREME ? BOOST_FAST
                : speedBoost == BOOST_FAST ? BOOST_OFF : speedBoost;
        if (lowered == speedBoost) {
            return;
        }
        FileLog.d("pengram: FLOOD_WAIT on boosted download, speedBoost " + speedBoost + " -> " + lowered);
        setSpeedBoost(lowered);
    }
    public static int getSpeedBoost() { init(); return speedBoost; }
    /** множитель параллельных запросов: 0 — как в оригинале */
    public static int getSpeedBoostMultiplier() {
        init();
        switch (speedBoost) {
            case BOOST_FAST: return 2;
            case BOOST_EXTREME: return 4;
            default: return 1;
        }
    }

    public static boolean isHidingPhoneNumber() { init(); return hidePhoneNumber; }
    public static boolean isSavingInBots() { init(); return saveInBots; }
    public static boolean isSavingReadDate() { init(); return saveReadDate; }
    public static boolean isSavingLastOnline() { init(); return saveLastOnline; }
    public static int getMediaMaxSizeMb() { init(); return mediaMaxSizeMb; }

    public static boolean isHistoryRowVisible() {
        return false; // строку истории в профиле убрали — всё живёт в настройках Pengram
    }

    private static boolean isHistoryRowVisibleLegacy() {
        init();
        return historyRowInProfile && (saveDeleted || saveEdited);
    }

    public static void setIdFormat(int format) {
        init();
        idFormat = format;
        putInt("idFormat", format);
    }

    public static int getIdFormat() {
        init();
        return idFormat;
    }

    /**
     * ID так, как его нужно показать: Telegram API — как есть,
     * Bot API — с минусом у групп и -100 у супергрупп/каналов.
     */
    public static String formatId(long id, boolean isChat, boolean isChannelOrSupergroup) {
        if (getIdFormat() == ID_FORMAT_BOT && isChat && id > 0) {
            return isChannelOrSupergroup ? ("-100" + id) : ("-" + id);
        }
        return String.valueOf(id);
    }

    public static void setIdStyle(int style) {
        init();
        idStyle = style;
        putInt("idStyle", style);
    }

    // ---- то, что спрашивает остальной код ----

    public static boolean isHidingOnline() {
        init();
        return isGhostMode() && getGhostOption(UserConfig.selectedAccount, "hideOnline");
    }

    public static boolean isNotSendingRead() {
        init();
        return isGhostMode() && getGhostOption(UserConfig.selectedAccount, "dontSendRead");
    }

    public static boolean isNotSendingTyping() {
        init();
        return isGhostMode() && getGhostOption(UserConfig.selectedAccount, "dontSendTyping");
    }

    public static boolean isNotSendingStoryViews() {
        init();
        return isGhostMode() && getGhostOption(UserConfig.selectedAccount, "dontSendStoryViews");
    }

    public static int getIdStyle() {
        init();
        return idStyle;
    }

    public static boolean isIdVisible() {
        return getIdFormat() != ID_FORMAT_HIDE && getIdStyle() != ID_STYLE_OFF;
    }

    public static boolean isIdSeparateRow() {
        if (!isIdVisible()) {
            return false;
        }
        final int s = getIdStyle();
        return s == ID_STYLE_ROW || s == ID_STYLE_ROW_DC;
    }

    public static boolean isShowingDc() {
        return isIdVisible() && getIdStyle() == ID_STYLE_ROW_DC;
    }

    // ------------------------------- выделение и пересылка -------------------------------

    /** варианты лимита выделения сообщений */
    public static final int[] SELECTION_LIMITS = new int[]{100, 200, 300, 500, 1000, 1500, 2000, 3000};

    /** сколько сообщений разрешаем выделить за раз (по умолчанию как в оригинале — 100) */
    public static int getSelectionLimit() {
        init();
        final int value = getIntCached("selectionLimit", 100);
        return value < 100 ? 100 : Math.min(value, 3000);
    }

    public static void setSelectionLimit(int value) {
        putInt("selectionLimit", value < 100 ? 100 : Math.min(value, 3000));
    }

    /**
     * Пачки по 100 сообщений уходят на сервер с небольшой задержкой друг за другом,
     * иначе большие пересылки ловят флуд-вейт и подвешивают интерфейс.
     */
    public static int forwardChunkDelay(int chunkIndex) {
        if (chunkIndex <= 0) {
            return 0;
        }
        return Math.min(chunkIndex * 260, 30000);
    }

    // ------------------------------- аватарки авторов в чате -------------------------------

    public static final int AVATAR_POS_LEFT = 0;
    public static final int AVATAR_POS_RIGHT = 1;
    public static final int AVATAR_POS_HIDE = 2;
    /** маленькая аватарка прямо перед ником внутри сообщения */
    public static final int AVATAR_POS_BEFORE_NAME = 3;
    /** маленькая аватарка сразу после ника */
    public static final int AVATAR_POS_AFTER_NAME = 4;
    public static final int AVATAR_POS_COUNT = 5;

    /** порядок, в котором позиции показываются в визуальном редакторе */
    public static final int[] AVATAR_POS_ORDER = new int[]{
            AVATAR_POS_LEFT, AVATAR_POS_BEFORE_NAME, AVATAR_POS_AFTER_NAME, AVATAR_POS_RIGHT, AVATAR_POS_HIDE
    };

    public static int getGroupAvatarPos() {
        init();
        final int value = getIntCached("groupAvatarPos", AVATAR_POS_LEFT);
        return value < 0 || value >= AVATAR_POS_COUNT ? AVATAR_POS_LEFT : value;
    }

    public static void setGroupAvatarPos(int value) {
        putInt("groupAvatarPos", value < 0 || value >= AVATAR_POS_COUNT ? AVATAR_POS_LEFT : value);
    }

    /** рисуем ли маленькую аватарку рядом с ником */
    public static boolean isInlineAvatar() {
        final int pos = getGroupAvatarPos();
        return pos == AVATAR_POS_BEFORE_NAME || pos == AVATAR_POS_AFTER_NAME;
    }

    public static int getGroupAvatarPosName(int value) {
        switch (value) {
            case AVATAR_POS_RIGHT: return org.telegram.messenger.R.string.PengramAvatarPosRight;
            case AVATAR_POS_HIDE: return org.telegram.messenger.R.string.PengramAvatarPosHide;
            case AVATAR_POS_BEFORE_NAME: return org.telegram.messenger.R.string.PengramAvatarPosBeforeName;
            case AVATAR_POS_AFTER_NAME: return org.telegram.messenger.R.string.PengramAvatarPosAfterName;
            case AVATAR_POS_LEFT:
            default: return org.telegram.messenger.R.string.PengramAvatarPosLeft;
        }
    }

    // ------------------------------- экран настроек -------------------------------

    /** Pengram отдельной плашкой над всеми пунктами настроек */
    public static boolean isPengramCardOnTop() {
        return getBool(KEY_PENGRAM_CARD, true);
    }

    public static final String KEY_PENGRAM_CARD = "pengramCardOnTop";

    // ------------------------------- музыкальный плеер -------------------------------

    public static final String KEY_NEW_PLAYER = "newPlayer";
    public static final String KEY_PLAYER_BLUR = "playerBlur";
    /** смена трека свайпом по свёрнутому плееру в шапке */
    public static final String KEY_PLAYER_SWIPE = "playerSwipe";
    public static final String KEY_PLAYER_ROTATE = "playerRotate";
    public static final String KEY_PLAYER_WAVE = "playerWave";
    public static final String KEY_PLAYER_SEEK_STYLE = "playerSeekStyle";
    public static final int PLAYER_SEEK_STYLE_CLASSIC = 0;
    public static final int PLAYER_SEEK_STYLE_THIN = 1;
    public static final int PLAYER_SEEK_STYLE_GLOW = 2;
    public static final int PLAYER_SEEK_STYLE_DOTS = 3;
    public static final int PLAYER_SEEK_STYLE_SEGMENTED = 4;
    public static final int PLAYER_SEEK_STYLE_GRADIENT = 5;
    public static final int PLAYER_SEEK_STYLE_PILL = 6;
    /** живая переливающаяся волна-градиент (аврора) */
    public static final int PLAYER_SEEK_STYLE_AURORA = 7;
    /** «дыхание»: мягкое пульсирующее свечение у линии прогресса */
    public static final int PLAYER_SEEK_STYLE_PULSE = 8;
    /** живая лента-синус, бегущая по ходу трека */
    public static final int PLAYER_SEEK_STYLE_WAVE = 9;
    /** улучшенная «капсула»: круглые торцы и стеклянный блик */
    public static final int PLAYER_SEEK_STYLE_BUBBLE = 10;
    /** бегущая радуга по линии прогресса */
    public static final int PLAYER_SEEK_STYLE_RAINBOW = 11;
    public static final int PLAYER_SEEK_STYLE_COUNT = 12;
    public static final String KEY_LYRICS_AUTOSCROLL = "lyricsAutoScroll";
    public static final String KEY_LYRICS_BOLD = "lyricsBold";
    public static final String KEY_LYRICS_SHADOW = "lyricsShadow";

    /** стили плеера */
    public static final int PLAYER_STYLE_ORIGINAL = 0;
    public static final int PLAYER_STYLE_FULL = 1;
    public static final int PLAYER_STYLE_LYRICS = 2;
    public static final int PLAYER_STYLE_COMPACT = 3;
    public static final int PLAYER_STYLE_MINI_LYRICS = 4;
    public static final int PLAYER_STYLE_COUNT = 5;

    /** виды списка треков внутри плеера: очередь и музыка чата */
    public static final int TRACKS_VIEW_LIST = 0;
    public static final int TRACKS_VIEW_COMPACT = 1;
    public static final int TRACKS_VIEW_TITLES = 2;
    public static final int TRACKS_VIEW_GRID = 3;
    public static final int TRACKS_VIEW_CARDS = 4;
    public static final int TRACKS_VIEW_COUNT = 5;

    public static int getTracksView() {
        init();
        final int value = getIntCached("playerTracksView", TRACKS_VIEW_LIST);
        return value < 0 || value >= TRACKS_VIEW_COUNT ? TRACKS_VIEW_LIST : value;
    }

    public static void setTracksView(int value) {
        putInt("playerTracksView", value < 0 || value >= TRACKS_VIEW_COUNT ? TRACKS_VIEW_LIST : value);
    }

    // ------------------------------------------------------------ единый список треков
    // Один-единственный дизайн строки списка (обложка, название, исполнитель,
    // длительность, сердечко, эквалайзер у играющего) — и в чатовом списке из
    // свёрнутого плеера, и в очередях открытого плеера. Настройки — две
    // независимые поверхности по точке входа: MINI = открыли из свёрнутого
    // плеера (кнопка-«три полоски» в чате / меню чата), PLAYER = из открытого.
    public static final int TRACK_LIST_MINI = 0;
    public static final int TRACK_LIST_PLAYER = 1;
    public static final int TRACK_LIST_COUNT = 2;

    private static String trackListPrefix(int surface) {
        return surface == TRACK_LIST_PLAYER ? "trackListPlayer" : "trackListMini";
    }

    /** Ключ настройки поверхности списка: суффиксы RowH/Cover/CoverR/Title/Sub/Dur/Fav. */
    public static String trackListKey(int surface, String suffix) {
        return trackListPrefix(surface) + suffix;
    }

    /** дизайны списка треков: пользователь выбирает сам, отдельно для каждой поверхности */
    public static final int TRACK_LIST_FULL = 0;
    public static final int TRACK_LIST_COMPACT = 1;
    public static final int TRACK_LIST_TITLES = 2;
    public static final int TRACK_LIST_GRID = 3;
    public static final int TRACK_LIST_CARDS = 4;
    public static final int TRACK_LIST_VARIANT_COUNT = 5;

    /** Настройки внешнего вида одного ряда списка треков. */
    public static final class TrackListStyle {
        /** выбранный дизайн: FULL/COMPACT/TITLES — ряды, GRID/CARDS — плитки */
        public int variant;
        public int rowHeightDp;
        public int coverDp;
        public int coverRadiusDp;
        public int titleSizeSp;
        public boolean subtitle;
        public boolean duration;
        public boolean favorite;
    }

    public static TrackListStyle trackListStyle(int surface) {
        init();
        final String prefix = trackListPrefix(surface);
        final TrackListStyle style = new TrackListStyle();
        style.variant = clampInt(getIntCached(prefix + "Variant", TRACK_LIST_FULL), 0, TRACK_LIST_VARIANT_COUNT - 1);
        style.rowHeightDp = clampInt(getIntCached(prefix + "RowH", 64), 52, 92);
        style.coverDp = clampInt(getIntCached(prefix + "Cover", 48), 32, 64);
        style.coverRadiusDp = clampInt(getIntCached(prefix + "CoverR", 10), 0, 20);
        style.titleSizeSp = clampInt(getIntCached(prefix + "Title", 15), 12, 19);
        style.subtitle = getBool(prefix + "Sub", true);
        style.duration = getBool(prefix + "Dur", true);
        style.favorite = getBool(prefix + "Fav", true);
        return style;
    }

    private static int clampInt(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }

    public static void setTrackListVariant(int surface, int value) {
        putInt(trackListKey(surface, "Variant"), clampInt(value, 0, TRACK_LIST_VARIANT_COUNT - 1));
    }

    public static int getTrackListVariantName(int value) {
        switch (value) {
            case TRACK_LIST_COMPACT: return org.telegram.messenger.R.string.PengramTracksViewCompact;
            case TRACK_LIST_TITLES: return org.telegram.messenger.R.string.PengramTracksViewTitles;
            case TRACK_LIST_GRID: return org.telegram.messenger.R.string.PengramTracksViewGrid;
            case TRACK_LIST_CARDS: return org.telegram.messenger.R.string.PengramTracksViewCards;
            case TRACK_LIST_FULL:
            default: return org.telegram.messenger.R.string.PengramTracksViewList;
        }
    }

    public static void setTrackListRowHeight(int surface, int value) {
        putInt(trackListKey(surface, "RowH"), clampInt(value, 52, 92));
    }

    public static void setTrackListCover(int surface, int value) {
        putInt(trackListKey(surface, "Cover"), clampInt(value, 32, 64));
    }

    public static void setTrackListCoverRadius(int surface, int value) {
        putInt(trackListKey(surface, "CoverR"), clampInt(value, 0, 20));
    }

    public static void setTrackListTitleSize(int surface, int value) {
        putInt(trackListKey(surface, "Title"), clampInt(value, 12, 19));
    }

    public static int getTracksViewName(int value) {
        switch (value) {
            case TRACKS_VIEW_COMPACT: return org.telegram.messenger.R.string.PengramTracksViewCompact;
            case TRACKS_VIEW_TITLES: return org.telegram.messenger.R.string.PengramTracksViewTitles;
            case TRACKS_VIEW_GRID: return org.telegram.messenger.R.string.PengramTracksViewGrid;
            case TRACKS_VIEW_CARDS: return org.telegram.messenger.R.string.PengramTracksViewCards;
            case TRACKS_VIEW_LIST:
            default: return org.telegram.messenger.R.string.PengramTracksViewList;
        }
    }

    // ------------------------------------------------------------ пустая обложка

    /** вместо пустого квадрата — пингвин, живущий под музыку */
    public static final int EMPTY_COVER_PENGUIN = 0;
    /** блок обложки просто убирается: экран не держит пустое место */
    public static final int EMPTY_COVER_HIDE = 1;
    /** как в оригинале — ровная полупрозрачная заливка */
    public static final int EMPTY_COVER_PLAIN = 2;
    private static final int EMPTY_COVER_COUNT = 3;

    public static final String KEY_EMPTY_COVER = "playerEmptyCover";
    public static final String KEY_PENGUIN_DANCE = "playerPenguinDance";

    /**
     * Что показывать, когда у трека нет обложки.
     *
     * Пустой серый квадрат размером в треть экрана — худшее из возможного,
     * поэтому по умолчанию там живёт пингвин. Кому он мешает — есть «скрыть»
     * (блок схлопывается, текст песни занимает всё место) и «как в оригинале».
     */
    public static int getEmptyCoverMode() {
        init();
        final int value = getIntCached(KEY_EMPTY_COVER, EMPTY_COVER_PENGUIN);
        return value < 0 || value >= EMPTY_COVER_COUNT ? EMPTY_COVER_PENGUIN : value;
    }

    public static void setEmptyCoverMode(int value) {
        setIntValue(KEY_EMPTY_COVER, value < 0 || value >= EMPTY_COVER_COUNT ? EMPTY_COVER_PENGUIN : value);
    }

    public static int getEmptyCoverName(int value) {
        switch (value) {
            case EMPTY_COVER_HIDE: return org.telegram.messenger.R.string.PengramEmptyCoverHide;
            case EMPTY_COVER_PLAIN: return org.telegram.messenger.R.string.PengramEmptyCoverPlain;
            case EMPTY_COVER_PENGUIN:
            default: return org.telegram.messenger.R.string.PengramEmptyCoverPenguin;
        }
    }

    public static boolean isEmptyCoverPenguin() { return getEmptyCoverMode() == EMPTY_COVER_PENGUIN; }
    public static boolean isEmptyCoverHidden() { return getEmptyCoverMode() == EMPTY_COVER_HIDE; }

    /** пингвин пританцовывает, пока идёт музыка, и засыпает на паузе */
    public static boolean isPenguinDancing() { return getBool(KEY_PENGUIN_DANCE, true); }

    public static int getPlayerSeekStyle() {
        init();
        final int value = getIntCached(KEY_PLAYER_SEEK_STYLE, PLAYER_SEEK_STYLE_CLASSIC);
        return value < 0 || value >= PLAYER_SEEK_STYLE_COUNT ? PLAYER_SEEK_STYLE_CLASSIC : value;
    }

    public static void setPlayerSeekStyle(int value) {
        setIntValue(KEY_PLAYER_SEEK_STYLE, value < 0 || value >= PLAYER_SEEK_STYLE_COUNT ? PLAYER_SEEK_STYLE_CLASSIC : value);
    }

    public static int getPlayerSeekStyleName(int value) {
        switch (value) {
            case PLAYER_SEEK_STYLE_THIN: return org.telegram.messenger.R.string.PengramPlayerSeekStyleThin;
            case PLAYER_SEEK_STYLE_GLOW: return org.telegram.messenger.R.string.PengramPlayerSeekStyleGlow;
            case PLAYER_SEEK_STYLE_DOTS: return org.telegram.messenger.R.string.PengramPlayerSeekStyleDots;
            case PLAYER_SEEK_STYLE_SEGMENTED: return org.telegram.messenger.R.string.PengramPlayerSeekStyleSegmented;
            case PLAYER_SEEK_STYLE_GRADIENT: return org.telegram.messenger.R.string.PengramPlayerSeekStyleGradient;
            case PLAYER_SEEK_STYLE_PILL: return org.telegram.messenger.R.string.PengramPlayerSeekStylePill;
            case PLAYER_SEEK_STYLE_AURORA: return org.telegram.messenger.R.string.PengramPlayerSeekStyleAurora;
            case PLAYER_SEEK_STYLE_PULSE: return org.telegram.messenger.R.string.PengramPlayerSeekStylePulse;
            case PLAYER_SEEK_STYLE_WAVE: return org.telegram.messenger.R.string.PengramPlayerSeekStyleWave;
            case PLAYER_SEEK_STYLE_BUBBLE: return org.telegram.messenger.R.string.PengramPlayerSeekStyleBubble;
            case PLAYER_SEEK_STYLE_RAINBOW: return org.telegram.messenger.R.string.PengramPlayerSeekStyleRainbow;
            case PLAYER_SEEK_STYLE_CLASSIC:
            default: return org.telegram.messenger.R.string.PengramPlayerSeekStyleClassic;
        }
    }

    /** Непрозрачность подложки островка, % (20..100) */
    public static final String KEY_HEADER_ISLAND_ALPHA = "headerIslandAlpha";

    public static int getHeaderIslandAlpha() {
        init();
        return Math.max(20, Math.min(100, getIntCached(KEY_HEADER_ISLAND_ALPHA, 100)));
    }

    public static void setHeaderIslandAlpha(int value) {
        putInt(KEY_HEADER_ISLAND_ALPHA, Math.max(20, Math.min(100, value)));
    }

    /** Высота полосы островка, dp (32..52) */
    public static final String KEY_HEADER_ISLAND_HEIGHT = "headerIslandHeight";

    public static int getHeaderIslandHeight() {
        init();
        return Math.max(32, Math.min(52, getIntCached(KEY_HEADER_ISLAND_HEIGHT, 36)));
    }

    public static void setHeaderIslandHeight(int value) {
        putInt(KEY_HEADER_ISLAND_HEIGHT, Math.max(32, Math.min(52, value)));
    }

    /** Ключи подложки островка: по ним живьём перерисовывается полоса шапки. */
    public static boolean isHeaderIslandBackingKey(String key) {
        return KEY_HEADER_ISLAND_STYLE.equals(key)
                || KEY_HEADER_ISLAND_ALPHA.equals(key)
                || KEY_HEADER_ISLAND_HEIGHT.equals(key);
    }

    /** Тень под текстом строки песни в шапке (важна на прозрачном стекле/обложках) */
    public static final String KEY_HEADER_LYRICS_SHADOW = "headerLyricsShadow";

    public static boolean isHeaderLyricsShadow() {
        init();
        return getBool(KEY_HEADER_LYRICS_SHADOW, true);
    }

    public static final String KEY_PLAYER_SCRUB_PREVIEW = "playerScrubPreview";

    /** Пузырь с обложкой и временем поверх линии перемотки при зажатии.
     *  По умолчанию выключен: чёрная плашка посреди плеера раздражает. */
    public static boolean isPlayerScrubPreview() {
        init();
        return getBool(KEY_PLAYER_SCRUB_PREVIEW, false);
    }

    public static int getPlayerStyle() {
        init();
        // по умолчанию — наш вариант с текстом песни: караоке «буква в букву»
        final int value = getIntCached("playerStyle", PLAYER_STYLE_LYRICS);
        return value < 0 || value >= PLAYER_STYLE_COUNT ? PLAYER_STYLE_FULL : value;
    }

    public static void setPlayerStyle(int value) {
        putInt("playerStyle", value < 0 || value >= PLAYER_STYLE_COUNT ? PLAYER_STYLE_FULL : value);
    }

    public static int getPlayerStyleName(int value) {
        switch (value) {
            case PLAYER_STYLE_ORIGINAL: return org.telegram.messenger.R.string.PengramPlayerStyleOriginal;
            case PLAYER_STYLE_LYRICS: return org.telegram.messenger.R.string.PengramPlayerStyleLyrics;
            case PLAYER_STYLE_COMPACT: return org.telegram.messenger.R.string.PengramPlayerStyleCompact;
            case PLAYER_STYLE_MINI_LYRICS: return org.telegram.messenger.R.string.PengramPlayerStyleMini;
            case PLAYER_STYLE_FULL:
            default: return org.telegram.messenger.R.string.PengramPlayerStyleFull;
        }
    }

    public static int getPlayerStyleInfo(int value) {
        switch (value) {
            case PLAYER_STYLE_ORIGINAL: return org.telegram.messenger.R.string.PengramPlayerStyleOriginalInfo;
            case PLAYER_STYLE_LYRICS: return org.telegram.messenger.R.string.PengramPlayerStyleLyricsInfo;
            case PLAYER_STYLE_COMPACT: return org.telegram.messenger.R.string.PengramPlayerStyleCompactInfo;
            case PLAYER_STYLE_MINI_LYRICS: return org.telegram.messenger.R.string.PengramPlayerStyleMiniInfo;
            case PLAYER_STYLE_FULL:
            default: return org.telegram.messenger.R.string.PengramPlayerStyleFullInfo;
        }
    }

    /** показывает ли выбранный стиль текст песни */
    public static boolean playerStyleHasLyrics(int style) {
        return style == PLAYER_STYLE_FULL || style == PLAYER_STYLE_LYRICS || style == PLAYER_STYLE_MINI_LYRICS;
    }

    public static boolean isNewPlayer() {
        return getPlayerStyle() != PLAYER_STYLE_ORIGINAL;
    }

    /** анимации текста песни */
    public static final int LYRICS_ANIM_KARAOKE = 0;
    public static final int LYRICS_ANIM_LETTERS = 1;
    public static final int LYRICS_ANIM_WAVE = 2;
    public static final int LYRICS_ANIM_BOUNCE = 3;
    public static final int LYRICS_ANIM_TYPEWRITER = 4;
    public static final int LYRICS_ANIM_PULSE = 5;
    public static final int LYRICS_ANIM_NEON = 6;
    public static final int LYRICS_ANIM_RAINBOW = 7;
    public static final int LYRICS_ANIM_BLUR = 8;
    public static final int LYRICS_ANIM_NONE = 9;
    public static final int LYRICS_ANIM_GRADIENT = 10;
    public static final int LYRICS_ANIM_SHAKE = 11;
    public static final int LYRICS_ANIM_DROP = 12;
    public static final int LYRICS_ANIM_FLIP = 13;
    public static final int LYRICS_ANIM_SWEEP = 14;
    public static final int LYRICS_ANIM_MAGNIFY = 15;
    public static final int LYRICS_ANIM_COUNT = 16;

    public static int getLyricsAnim() {
        init();
        final int value = getIntCached("lyricsAnim", LYRICS_ANIM_KARAOKE);
        return value < 0 || value >= LYRICS_ANIM_COUNT ? LYRICS_ANIM_KARAOKE : value;
    }

    public static void setLyricsAnim(int value) {
        putInt("lyricsAnim", value < 0 || value >= LYRICS_ANIM_COUNT ? LYRICS_ANIM_KARAOKE : value);
    }

    // --- быстрые плитки на главном экране настроек ---
    // По умолчанию их нет: пустой верх экрана выглядит опрятнее, а кому нужно —
    // собирает свой набор сам. Хранится битовой маской, чтобы порядок был всегда один.
    public static final int QUICK_TILE_GHOST = 0;
    public static final int QUICK_TILE_DELETED = 1;
    public static final int QUICK_TILE_ADS = 2;
    public static final int QUICK_TILE_PREMIUM = 3;
    public static final int QUICK_TILE_COUNT = 4;

    public static int getQuickTilesMask() {
        init();
        final int mask = getIntCached("quickTiles", 0);
        return mask & ((1 << QUICK_TILE_COUNT) - 1);
    }

    public static boolean isQuickTileOn(int index) {
        return index >= 0 && index < QUICK_TILE_COUNT && (getQuickTilesMask() & (1 << index)) != 0;
    }

    public static void setQuickTileOn(int index, boolean on) {
        if (index < 0 || index >= QUICK_TILE_COUNT) {
            return;
        }
        final int mask = getQuickTilesMask();
        putInt("quickTiles", on ? mask | (1 << index) : mask & ~(1 << index));
    }

    public static int getQuickTilesCount() {
        return Integer.bitCount(getQuickTilesMask());
    }

    public static int getLyricsAnimName(int value) {
        switch (value) {
            case LYRICS_ANIM_LETTERS: return org.telegram.messenger.R.string.PengramLyricsAnimLetters;
            case LYRICS_ANIM_WAVE: return org.telegram.messenger.R.string.PengramLyricsAnimWave;
            case LYRICS_ANIM_BOUNCE: return org.telegram.messenger.R.string.PengramLyricsAnimBounce;
            case LYRICS_ANIM_TYPEWRITER: return org.telegram.messenger.R.string.PengramLyricsAnimTypewriter;
            case LYRICS_ANIM_PULSE: return org.telegram.messenger.R.string.PengramLyricsAnimPulse;
            case LYRICS_ANIM_NEON: return org.telegram.messenger.R.string.PengramLyricsAnimNeon;
            case LYRICS_ANIM_RAINBOW: return org.telegram.messenger.R.string.PengramLyricsAnimRainbow;
            case LYRICS_ANIM_BLUR: return org.telegram.messenger.R.string.PengramLyricsAnimBlur;
            case LYRICS_ANIM_NONE: return org.telegram.messenger.R.string.PengramLyricsAnimNone;
            case LYRICS_ANIM_GRADIENT: return org.telegram.messenger.R.string.PengramLyricsAnimGradient;
            case LYRICS_ANIM_SHAKE: return org.telegram.messenger.R.string.PengramLyricsAnimShake;
            case LYRICS_ANIM_DROP: return org.telegram.messenger.R.string.PengramLyricsAnimDrop;
            case LYRICS_ANIM_FLIP: return org.telegram.messenger.R.string.PengramLyricsAnimFlip;
            case LYRICS_ANIM_SWEEP: return org.telegram.messenger.R.string.PengramLyricsAnimSweep;
            case LYRICS_ANIM_MAGNIFY: return org.telegram.messenger.R.string.PengramLyricsAnimMagnify;
            case LYRICS_ANIM_KARAOKE:
            default: return org.telegram.messenger.R.string.PengramLyricsAnimKaraoke;
        }
    }

    /** выравнивание текста песни */
    public static final int LYRICS_ALIGN_LEFT = 0;
    public static final int LYRICS_ALIGN_CENTER = 1;
    public static final int LYRICS_ALIGN_RIGHT = 2;

    public static int getLyricsAlign() {
        init();
        final int value = getIntCached("lyricsAlign", LYRICS_ALIGN_LEFT);
        return value < 0 || value > LYRICS_ALIGN_RIGHT ? LYRICS_ALIGN_LEFT : value;
    }

    public static void setLyricsAlign(int value) {
        putInt("lyricsAlign", value < 0 || value > LYRICS_ALIGN_RIGHT ? LYRICS_ALIGN_LEFT : value);
    }

    public static int getLyricsAlignName(int value) {
        switch (value) {
            case LYRICS_ALIGN_CENTER: return org.telegram.messenger.R.string.PengramLyricsAlignCenter;
            case LYRICS_ALIGN_RIGHT: return org.telegram.messenger.R.string.PengramLyricsAlignRight;
            case LYRICS_ALIGN_LEFT:
            default: return org.telegram.messenger.R.string.PengramLyricsAlignLeft;
        }
    }

    /** размер текста песни, dp */
    public static int getLyricsSize() {
        init();
        final int value = getIntCached("lyricsSize", 22);
        return value < 14 ? 14 : Math.min(value, 40);
    }

    public static void setLyricsSize(int value) {
        putInt("lyricsSize", value < 14 ? 14 : Math.min(value, 40));
    }

    /** прозрачность неактивных строк, % */
    public static int getLyricsDim() {
        init();
        final int value = getIntCached("lyricsDim", 35);
        return value < 5 ? 5 : Math.min(value, 100);
    }

    public static void setLyricsDim(int value) {
        putInt("lyricsDim", value < 5 ? 5 : Math.min(value, 100));
    }

    /** скорость анимации текста, % от обычной */
    public static int getLyricsSpeed() {
        init();
        final int value = getIntCached("lyricsSpeed", 100);
        return value < 25 ? 25 : Math.min(value, 300);
    }

    public static void setLyricsSpeed(int value) {
        putInt("lyricsSpeed", value < 25 ? 25 : Math.min(value, 300));
    }

    /** фон плеера */
    // ------------------------------------------------------------ цвет плеера

    /** акцент берётся из обложки — как было всегда */
    public static final int PLAYER_ACCENT_COVER = 0;
    /** акцент темы Telegram: плеер живёт в одной гамме с остальным приложением */
    public static final int PLAYER_ACCENT_THEME = 1;
    /** Material You: цвет снимается с обоев системы (Android 12+) */
    public static final int PLAYER_ACCENT_MONET = 2;
    /** выбранный вручную цвет */
    public static final int PLAYER_ACCENT_CUSTOM = 3;
    private static final int PLAYER_ACCENT_COUNT = 4;

    public static final String KEY_PLAYER_ACCENT = "playerAccent";
    public static final String KEY_PLAYER_ACCENT_COLOR = "playerAccentColor";
    /** цвет по умолчанию для «своего» варианта — фирменная зелёная вода Pengram */
    public static final int PLAYER_ACCENT_DEFAULT_COLOR = 0xFF5FD0A0;

    public static int getPlayerAccentMode() {
        init();
        final int value = getIntCached(KEY_PLAYER_ACCENT, PLAYER_ACCENT_COVER);
        return value < 0 || value >= PLAYER_ACCENT_COUNT ? PLAYER_ACCENT_COVER : value;
    }

    public static void setPlayerAccentMode(int value) {
        setIntValue(KEY_PLAYER_ACCENT, value < 0 || value >= PLAYER_ACCENT_COUNT ? PLAYER_ACCENT_COVER : value);
    }

    public static int getPlayerAccentColor() {
        return getIntCached(KEY_PLAYER_ACCENT_COLOR, PLAYER_ACCENT_DEFAULT_COLOR);
    }

    public static void setPlayerAccentColor(int color) {
        setIntValue(KEY_PLAYER_ACCENT_COLOR, color);
    }

    public static int getPlayerAccentName(int value) {
        switch (value) {
            case PLAYER_ACCENT_THEME: return org.telegram.messenger.R.string.PengramPlayerAccentTheme;
            case PLAYER_ACCENT_MONET: return org.telegram.messenger.R.string.PengramPlayerAccentMonet;
            case PLAYER_ACCENT_CUSTOM: return org.telegram.messenger.R.string.PengramPlayerAccentCustom;
            case PLAYER_ACCENT_COVER:
            default: return org.telegram.messenger.R.string.PengramPlayerAccentCover;
        }
    }

    // ---- реакция плеера на музыку -----------------------------------------

    /** пингвин и сияние не реагируют на звук */
    public static final int PLAYER_BEAT_OFF = 0;
    /** еле заметное покачивание — для тех, кого отвлекает движение */
    public static final int PLAYER_BEAT_SOFT = 1;
    /** обычный режим: пингвин подпрыгивает, вокруг расходятся кольца */
    public static final int PLAYER_BEAT_NORMAL = 2;
    /** всё по максимуму: высокие прыжки, яркое свечение, искры */
    public static final int PLAYER_BEAT_JUICY = 3;
    private static final int PLAYER_BEAT_COUNT = 4;

    public static final String KEY_PLAYER_BEAT = "playerBeat";

    public static int getPlayerBeatMode() {
        final int value = getIntCached(KEY_PLAYER_BEAT, PLAYER_BEAT_NORMAL);
        return value < 0 || value >= PLAYER_BEAT_COUNT ? PLAYER_BEAT_NORMAL : value;
    }

    public static void setPlayerBeatMode(int value) {
        setIntValue(KEY_PLAYER_BEAT, value < 0 || value >= PLAYER_BEAT_COUNT ? PLAYER_BEAT_NORMAL : value);
    }

    /** множитель размаха анимаций; 0 — реакция выключена целиком */
    public static float getPlayerBeatIntensity() {
        switch (getPlayerBeatMode()) {
            case PLAYER_BEAT_OFF: return 0f;
            case PLAYER_BEAT_SOFT: return 0.5f;
            case PLAYER_BEAT_JUICY: return 1.55f;
            case PLAYER_BEAT_NORMAL:
            default: return 1f;
        }
    }

    public static int getPlayerBeatName(int value) {
        switch (value) {
            case PLAYER_BEAT_OFF: return org.telegram.messenger.R.string.PengramPlayerBeatOff;
            case PLAYER_BEAT_SOFT: return org.telegram.messenger.R.string.PengramPlayerBeatSoft;
            case PLAYER_BEAT_JUICY: return org.telegram.messenger.R.string.PengramPlayerBeatJuicy;
            case PLAYER_BEAT_NORMAL:
            default: return org.telegram.messenger.R.string.PengramPlayerBeatNormal;
        }
    }

    public static final int PLAYER_BG_COVER = 0;
    public static final int PLAYER_BG_GRADIENT = 1;
    public static final int PLAYER_BG_DARK = 2;
    public static final int PLAYER_BG_THEME = 3;

    public static int getPlayerBg() {
        init();
        final int value = getIntCached("playerBg", PLAYER_BG_COVER);
        return value < 0 || value > PLAYER_BG_THEME ? PLAYER_BG_COVER : value;
    }

    public static void setPlayerBg(int value) {
        putInt("playerBg", value < 0 || value > PLAYER_BG_THEME ? PLAYER_BG_COVER : value);
    }

    public static int getPlayerBgName(int value) {
        switch (value) {
            case PLAYER_BG_GRADIENT: return org.telegram.messenger.R.string.PengramPlayerBgGradient;
            case PLAYER_BG_DARK: return org.telegram.messenger.R.string.PengramPlayerBgDark;
            case PLAYER_BG_THEME: return org.telegram.messenger.R.string.PengramPlayerBgTheme;
            case PLAYER_BG_COVER:
            default: return org.telegram.messenger.R.string.PengramPlayerBgCover;
        }
    }

    /** форма обложки */
    public static final int COVER_SHAPE_ROUNDED = 0;
    public static final int COVER_SHAPE_CIRCLE = 1;
    public static final int COVER_SHAPE_SQUARE = 2;

    public static int getCoverShape() {
        init();
        final int value = getIntCached("coverShape", COVER_SHAPE_ROUNDED);
        return value < 0 || value > COVER_SHAPE_SQUARE ? COVER_SHAPE_ROUNDED : value;
    }

    public static void setCoverShape(int value) {
        putInt("coverShape", value < 0 || value > COVER_SHAPE_SQUARE ? COVER_SHAPE_ROUNDED : value);
    }

    public static int getCoverShapeName(int value) {
        switch (value) {
            case COVER_SHAPE_CIRCLE: return org.telegram.messenger.R.string.PengramCoverCircle;
            case COVER_SHAPE_SQUARE: return org.telegram.messenger.R.string.PengramCoverSquare;
            case COVER_SHAPE_ROUNDED:
            default: return org.telegram.messenger.R.string.PengramCoverRounded;
        }
    }

    // ------------------------------------------------------- beta 11+ медиа, профиль и голосовые

    /** живые / анимированные фото в каруселях TikTok (по умолчанию включено) */
    public static final String KEY_LINK_LIVE_PHOTOS = "linkLivePhotos";

    public static boolean isLinkLivePhotos() {
        return getBool(KEY_LINK_LIVE_PHOTOS, true);
    }

    public static void setLinkLivePhotos(boolean enabled) {
        setBool(KEY_LINK_LIVE_PHOTOS, enabled);
    }

    /** классическая полноразмерная плашка музыки в профиле как в старых версиях Telegram */
    public static final String KEY_CLASSIC_PROFILE_MUSIC = "classicProfileMusic";

    public static boolean isClassicProfileMusic() {
        return getBool(KEY_CLASSIC_PROFILE_MUSIC, false);
    }

    public static void setClassicProfileMusic(boolean enabled) {
        setBool(KEY_CLASSIC_PROFILE_MUSIC, enabled);
    }

    /** блокировать датчик приближения при прослушивании ГС и кружков (по базе ВКЛЮЧЕНО!) */
    public static final String KEY_DISABLE_VOICE_PROXIMITY = "disableVoiceProximity";

    public static boolean isDisableVoiceProximity() {
        return getBool(KEY_DISABLE_VOICE_PROXIMITY, true);
    }

    public static void setDisableVoiceProximity(boolean enabled) {
        setBool(KEY_DISABLE_VOICE_PROXIMITY, enabled);
        try {
            MediaController.getInstance().onPengramProximitySettingChanged();
        } catch (Throwable ignore) {
        }
    }

    /** кнопка плейлиста треков чата прямо в кастомном мини-плеере */
    public static final String KEY_MINI_PLAYER_QUEUE_BTN = "miniPlayerQueueBtn";

    public static boolean isMiniPlayerQueueButton() {
        return getBool(KEY_MINI_PLAYER_QUEUE_BTN, true);
    }

    public static boolean isMiniPlayerQueueBtn() {
        return isMiniPlayerQueueButton();
    }

    public static void setMiniPlayerQueueButton(boolean enabled) {
        setBool(KEY_MINI_PLAYER_QUEUE_BTN, enabled);
    }

    /** кнопка «❤️» в уведомлении и плеере с сохранением в отдельный музыкальный канал/чат (строго по тумблеру в настройках плеера) */
    public static final String KEY_PLAYER_FAVORITES = "playerFavoritesEnabled";

    public static final int FAV_TARGET_AUTO_CHANNEL = 0;
    public static final int FAV_TARGET_AUTO_GROUP = 1;
    public static final int FAV_TARGET_SAVED = 2;
    public static final int FAV_TARGET_CUSTOM = 3;
    public static final int FAV_TARGET_COUNT = 4;

    public static final String KEY_PLAYER_FAV_SHOW_FULL_PLAYER = "playerFavShowFullPlayer";
    public static final String KEY_PLAYER_FAV_SHOW_MINI_PLAYER = "playerFavShowMiniPlayer";
    public static final String KEY_PLAYER_FAV_SHOW_CHAT_LIST = "playerFavShowChatList";
    public static final String KEY_PLAYER_FAV_SHOW_NOTIFICATION = "playerFavShowNotification";
    public static final String KEY_PLAYER_FAV_TARGET_MODE = "playerFavTargetMode";
    public static final String KEY_PLAYER_FAV_CAPTION = "playerFavRichCaption";
    public static final String KEY_SMART_TRACK_RECOGNITION = "smartTrackRecognition";
    public static final String KEY_PLAYER_HEART_SIDE = "playerHeartSide";
    public static final int PLAYER_HEART_RIGHT = 0;
    public static final int PLAYER_HEART_LEFT = 1;
    public static final int PLAYER_HEART_SIDE_COUNT = 2;

    public static boolean isPlayerFavoritesEnabled() {
        return getBool(KEY_PLAYER_FAVORITES, false);
    }

    public static void setPlayerFavoritesEnabled(boolean enabled) {
        setBool(KEY_PLAYER_FAVORITES, enabled);
        PengramMusicFavorites.notifyServiceChanged();
    }

    public static boolean isPlayerFavShowFullPlayer() {
        return getBool(KEY_PLAYER_FAV_SHOW_FULL_PLAYER, true);
    }

    public static boolean isPlayerFavShowMiniPlayer() {
        return getBool(KEY_PLAYER_FAV_SHOW_MINI_PLAYER, true);
    }

    public static boolean isPlayerFavShowChatList() {
        return getBool(KEY_PLAYER_FAV_SHOW_CHAT_LIST, true);
    }

    public static boolean isPlayerFavShowNotification() {
        return getBool(KEY_PLAYER_FAV_SHOW_NOTIFICATION, true);
    }

    public static int getPlayerFavTargetMode() {
        init();
        final int v = getIntCached(KEY_PLAYER_FAV_TARGET_MODE, FAV_TARGET_AUTO_CHANNEL);
        return v < 0 || v >= FAV_TARGET_COUNT ? FAV_TARGET_AUTO_CHANNEL : v;
    }

    public static void setPlayerFavTargetMode(int mode) {
        putInt(KEY_PLAYER_FAV_TARGET_MODE, mode < 0 || mode >= FAV_TARGET_COUNT ? FAV_TARGET_AUTO_CHANNEL : mode);
    }

    /** Pengram: сторона сердечка в медиа-уведомлении (шторке телефона) (по умолчанию справа) */
    public static int getPlayerHeartSide() {
        init();
        final int value = getIntCached(KEY_PLAYER_HEART_SIDE, PLAYER_HEART_RIGHT);
        return value < 0 || value >= PLAYER_HEART_SIDE_COUNT ? PLAYER_HEART_RIGHT : value;
    }

    public static void setPlayerHeartSide(int value) {
        setIntValue(KEY_PLAYER_HEART_SIDE, value < 0 || value >= PLAYER_HEART_SIDE_COUNT ? PLAYER_HEART_RIGHT : value);
    }

    public static int getPlayerHeartSideName(int value) {
        return value == PLAYER_HEART_LEFT
                ? org.telegram.messenger.R.string.PengramPlayerHeartLeft
                : org.telegram.messenger.R.string.PengramPlayerHeartRight;
    }

    public static boolean isPlayerHeartRight() {
        return getPlayerHeartSide() != PLAYER_HEART_LEFT;
    }

    // ------------------------------------------------- локальная запись звонков
    public static final String KEY_CALL_RECORDING = "callRecording";
    public static final String KEY_CALL_RECORDING_AUTO = "callRecordingAuto";
    public static final String KEY_CALL_RECORDING_BUTTON = "callRecordingButton";
    public static final String KEY_CALL_RECORDING_OWN = "callRecordingOwn";
    public static final String KEY_CALL_RECORDING_LIMIT_MB = "callRecordingLimitMb";
    public static final String KEY_CALL_RECORDING_FORMAT = "callRecordingFormat";
    public static final int[] CALL_RECORDING_LIMITS_MB = {100, 250, 500, 1000, 2000};
    // Формат экспорта записей: 0 = Opus в .ogg, 1 = AAC в .m4a. WAV не
    // предлагается намеренно: Telegram не играет его инлайн, а конвертеры
    // его не узнают. Оба формата Telegram показывает аудиофайлом с плеером.
    public static final int CALL_RECORDING_FORMAT_OPUS = 0;
    public static final int CALL_RECORDING_FORMAT_AAC = 1;

    public static boolean isCallRecordingEnabled() {
        return getBool(KEY_CALL_RECORDING, false);
    }

    public static boolean isCallRecordingAuto() {
        // По умолчанию запись выключена полностью: старт — только кнопкой
        // в меню звонка (или явным включением авторежима в настройках).
        return getBool(KEY_CALL_RECORDING_AUTO, false);
    }

    public static boolean isCallRecordingButtonShown() {
        return getBool(KEY_CALL_RECORDING_BUTTON, true);
    }

    public static boolean isCallRecordingOwn() {
        return getBool(KEY_CALL_RECORDING_OWN, true);
    }

    public static int getCallRecordingFormat() {
        final int value = getIntCached(KEY_CALL_RECORDING_FORMAT, CALL_RECORDING_FORMAT_OPUS);
        return value == CALL_RECORDING_FORMAT_AAC ? CALL_RECORDING_FORMAT_AAC : CALL_RECORDING_FORMAT_OPUS;
    }

    public static void setCallRecordingFormat(int format) {
        setIntValue(KEY_CALL_RECORDING_FORMAT,
                format == CALL_RECORDING_FORMAT_AAC ? CALL_RECORDING_FORMAT_AAC : CALL_RECORDING_FORMAT_OPUS);
    }

    public static int getCallRecordingLimitMb() {
        final int value = getIntCached(KEY_CALL_RECORDING_LIMIT_MB, 500);
        for (int mb : CALL_RECORDING_LIMITS_MB) {
            if (mb == value) {
                return value;
            }
        }
        return 500;
    }

    public static void setCallRecordingLimitMb(int value) {
        setIntValue(KEY_CALL_RECORDING_LIMIT_MB, value);
    }

    public static boolean isPlayerFavRichCaption() {
        return getBool(KEY_PLAYER_FAV_CAPTION, true);
    }

    public static void setPlayerFavRichCaption(boolean enabled) {
        setBool(KEY_PLAYER_FAV_CAPTION, enabled);
    }

    /** умное распознавание и очистка метаданных треков (ID3/MP4/FLAC + каталог + качество) */
    public static boolean isSmartTrackRecognition() {
        return getBool(KEY_SMART_TRACK_RECOGNITION, true);
    }

    public static void setSmartTrackRecognition(boolean enabled) {
        setBool(KEY_SMART_TRACK_RECOGNITION, enabled);
    }
}
