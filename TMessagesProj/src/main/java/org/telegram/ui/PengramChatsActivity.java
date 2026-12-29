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
 * Экраны Pengram про чаты: сообщения, меню, действия и интерфейс чата.
 */
public class PengramChatsActivity extends PengramSectionActivity {

    public PengramChatsActivity(int section) {
        super(section);
    }

    public PengramChatsActivity(int section, int highlightRes) {
        super(section, highlightRes);
    }

    public PengramChatsActivity(int section, int highlightRes, int groupRes) {
        super(section, highlightRes, groupRes);
    }

    private FrameLayout islandPreviewRow;

    private PengramMessageIslandView islandPreview;

    private boolean islandPreviewMd3;

    private boolean islandPreviewCompact;

    private boolean islandPreviewLabels;

    private final Runnable notifyBubbleStudioReload = () ->
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);

    /** Pengram: мгновенно применяем скрытие вкладок к главному экрану */
    private org.telegram.ui.Components.PengramTabsMockView tabsMockView;

    @Override
    protected void fillSection(ArrayList<UItem> items) {
        switch (section) {
            case PengramSettingsActivity.SECTION_CHAT_MESSAGES: fillChatMessages(items); break;
            case PengramSettingsActivity.SECTION_CHAT_MENUS: fillChatMenus(items); break;
            case PengramSettingsActivity.SECTION_CHAT_ACTIONS: fillChatActions(items); break;
            case PengramSettingsActivity.SECTION_CHAT_INTERFACE: fillChatInterface(items); break;
            default: break;
        }
    }

    @Override
    protected boolean onSectionRange(UItem item, View view) {
        if (item.id >= BTN_QUICK_ACTION_BASE && item.id < BTN_QUICK_ACTION_BASE + PengramConfig.QUICK_ACTION_LIMIT) {
            editQuickAction(item.id - BTN_QUICK_ACTION_BASE, false);
            return true;
        }
        return false;
    }

    @Override
    protected int onSectionSwitch(UItem item, View view) {
        boolean updateAll = false;
        switch (item.id) {
            case BTN_QUICK_ADD: {
                final int index = PengramConfig.getQuickActionCount();
                if (index < PengramConfig.QUICK_ACTION_LIMIT) {
                    // Не создаём пустую кнопку заранее: отмена любого диалога оставляет список неизменным.
                    editQuickAction(index, true);
                }
                return -1;
            }
            case BTN_SENDER_AVATAR_POSITION: {
                final CharSequence[] options = new CharSequence[]{
                        getString(R.string.PengramSenderAvatarInline),
                        getString(R.string.PengramSenderAvatarBottom),
                        getString(R.string.PengramSenderAvatarTop),
                        getString(R.string.PengramSenderAvatarBeforeName),
                        getString(R.string.PengramSenderAvatarAfterName)
                };
                showChoicePicker(getString(R.string.PengramSenderAvatarPosition), options,
                        PengramConfig.getDialogSenderAvatarPosition(), value -> {
                            PengramConfig.setDialogSenderAvatarPosition(value);
                            if (appearanceDialogPreview != null) appearanceDialogPreview.invalidate();
                            if (chatInterfaceDialogPreview != null) chatInterfaceDialogPreview.invalidate();
                            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload, true);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            }
            case BTN_EXTERNAL_TRANSLATOR: {
                final CharSequence[] options = new CharSequence[]{
                        getString(R.string.PengramExternalTranslatorTelegram),
                        getString(R.string.PengramExternalTranslatorGoogle),
                        getString(R.string.PengramExternalTranslatorYandex),
                        getString(R.string.PengramExternalTranslatorMicrosoft),
                        getString(R.string.PengramExternalTranslatorAuto)
                };
                final int provider = PengramConfig.getExternalTranslator();
                final int selectedIdx = provider == PengramConfig.EXTERNAL_TRANSLATOR_GOOGLE ? 1
                        : provider == PengramConfig.EXTERNAL_TRANSLATOR_YANDEX ? 2
                        : provider == PengramConfig.EXTERNAL_TRANSLATOR_MICROSOFT ? 3
                        : provider == PengramConfig.EXTERNAL_TRANSLATOR_AUTO ? 4 : 0;
                showChoicePicker(getString(R.string.PengramExternalTranslator), options, selectedIdx, value -> {
                    if (value < 0 || value > 4) {
                        return -1;
                    }
                    // индекс в пикере совпадает со значением EXTERNAL_TRANSLATOR_*
                    PengramConfig.setExternalTranslator(value);
                    if (value == 0) {
                        getMessagesController().getTranslateController().cancelAllExternalTranslations();
                    }
                });
                return -1;
            }
            case BTN_SWIPE_MESSAGE_ACTION: {
                showMessageGestureActionPicker(true);
                return -1;
            }
            case BTN_DOUBLE_TAP_MESSAGE_ACTION: {
                showMessageGestureActionPicker(false);
                return -1;
            }
            case BTN_AVATAR_SHAPE: {
                final CharSequence[] options = new CharSequence[PengramConfig.AVATAR_SHAPE_COUNT];
                for (int i = 0; i < options.length; i++) {
                    options[i] = getString(PengramConfig.getDialogAvatarShapeName(i));
                }
                showChoicePicker(getString(R.string.PengramAvatarShape), options,
                        PengramConfig.getAvatarShape(), value -> {
                            PengramConfig.setAvatarShape(value);
                            if (appearanceDialogPreview != null) appearanceDialogPreview.invalidate();
                            if (chatInterfaceDialogPreview != null) chatInterfaceDialogPreview.invalidate();
                            if (bubbleStudioPreview != null) bubbleStudioPreview.update();
                            if (previewMessages != null) previewMessages.update();
                            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
                            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload, true);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            }
            case BTN_BUBBLE_SHADOW_MODE: {
                final CharSequence[] options = new CharSequence[PengramConfig.BUBBLE_SHADOW_COUNT];
                for (int i = 0; i < options.length; i++) {
                    options[i] = getString(PengramConfig.getBubbleShadowModeName(i));
                }
                showChoicePicker(getString(R.string.PengramBubbleShadowMode), options,
                        PengramConfig.getBubbleShadowMode(), value -> {
                            PengramConfig.setBubbleShadowMode(value);
                            refreshBubbleStudioPreview();
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            }
            case BTN_MENU_ITEMS:
                presentFragment(new PengramMenuItemsActivity(PengramMenuItemsActivity.MODE_MENU));
                return -1;
            case BTN_MENU_READ_ALL:
                PengramConfig.setReadAllMenuShown(!PengramConfig.isReadAllMenuShown());
                if (listView != null && listView.adapter != null) {
                    listView.adapter.update(true);
                }
                return -1;
            case BTN_SWIPE_ACTION: {
                final int[] actions = new int[]{
                        SwipeGestureSettingsView.SWIPE_GESTURE_ARCHIVE,
                        SwipeGestureSettingsView.SWIPE_GESTURE_READ,
                        SwipeGestureSettingsView.SWIPE_GESTURE_PIN,
                        SwipeGestureSettingsView.SWIPE_GESTURE_MUTE,
                        SwipeGestureSettingsView.SWIPE_GESTURE_DELETE,
                        SwipeGestureSettingsView.SWIPE_GESTURE_FOLDERS
                };
                final CharSequence[] options = new CharSequence[actions.length];
                int selected = 0;
                final int current = SharedConfig.getChatSwipeAction(currentAccount);
                for (int a = 0; a < actions.length; ++a) {
                    options[a] = swipeActionName(actions[a]);
                    if (actions[a] == current) {
                        selected = a;
                    }
                }
                showChoicePicker(getString(R.string.PengramSwipeAction), options, selected, value -> {
                    SharedConfig.updateChatListSwipeSetting(actions[value]);
                });
                return -1;
            }
            case BTN_SETTINGS_ITEMS:
                presentFragment(new PengramMenuItemsActivity(PengramMenuItemsActivity.MODE_SETTINGS));
                return -1;
            case BTN_CHAT_ITEMS:
                presentFragment(new PengramMenuItemsActivity(PengramMenuItemsActivity.MODE_CHAT));
                return -1;
            case BTN_MENTION_ALL_MODE:
                showChoicePicker(getString(R.string.PengramMentionAllMode), new CharSequence[]{
                                getString(R.string.PengramMentionAllEveryone),
                                getString(R.string.PengramMentionAllAdmins)},
                        org.telegram.messenger.PengramMentionAll.mode(), value -> {
                            org.telegram.messenger.PengramMentionAll.setMode(value);
                            // список участников зависит от режима — старый кэш не годится
                            org.telegram.messenger.PengramMentionAll.resetCache();
                            refreshRows();
                        });
                return -1;
            case BTN_MENTION_ALL_LIMIT:
                showMentionAllLimitPicker();
                return -1;
            case BTN_MENTION_ALL_STYLE:
                showChoicePicker(getString(R.string.PengramMentionAllStyle), new CharSequence[]{
                                getString(R.string.PengramMentionAllStyleFull),
                                getString(R.string.PengramMentionAllStyleUsernames),
                                getString(R.string.PengramMentionAllStyleHidden)},
                        org.telegram.messenger.PengramMentionAll.style(),
                        value -> {
                            org.telegram.messenger.PengramMentionAll.setStyle(value);
                            refreshRows();
                        });
                return -1;
            case BTN_MENTION_ALL_COOLDOWN:
                showChoicePicker(getString(R.string.PengramMentionAllCooldown),
                        mentionAllCooldownNames(),
                        mentionAllCooldownIndex(),
                        value -> {
                            org.telegram.messenger.PengramMentionAll.setCooldownMinutes(
                                    org.telegram.messenger.PengramMentionAll.COOLDOWNS[value]);
                            refreshRows();
                        });
                return -1;
            case BTN_MESSAGE_ISLAND_ITEMS:
                presentFragment(new PengramMenuItemsActivity(PengramMenuItemsActivity.MODE_MESSAGE));
                return -1;
            case BTN_MESSAGE_ISLAND_POSITION:
                showChoicePicker(getString(R.string.PengramMessageIslandPosition), new CharSequence[]{
                                getString(R.string.PengramMessageIslandPositionTop),
                                getString(R.string.PengramMessageIslandPositionBottom)},
                        PengramConfig.getMessageIslandPosition() == PengramConfig.MESSAGE_ISLAND_POSITION_BOTTOM ? 1 : 0,
                        value -> {
                            PengramConfig.setMessageIslandPosition(value == 1
                                    ? PengramConfig.MESSAGE_ISLAND_POSITION_BOTTOM
                                    : PengramConfig.MESSAGE_ISLAND_POSITION_TOP);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            case BTN_MESSAGE_ISLAND_TINT:
                showChoicePicker(getString(R.string.PengramMessageIslandTint), new CharSequence[]{
                                getString(R.string.PengramMessageIslandTintPlain),
                                getString(R.string.PengramMessageIslandTintSoft),
                                getString(R.string.PengramMessageIslandTintAccent)},
                        PengramConfig.getMessageIslandTint(),
                        value -> {
                            PengramConfig.setMessageIslandTint(value);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            case BTN_CHAT_LOOK:
            case BTN_MEDIA_TIME_DEFAULT:
            case BTN_MEDIA_TIME_STICKERS:
            case BTN_MEDIA_TIME_MEDIA:
                PengramConfig.setMediaTimeMode(item.id - BTN_MEDIA_TIME_DEFAULT);
                updateAll = true;
                break;
            case BTN_HIDE_CHAT_SEARCH:
            case BTN_HIDE_CHAT_TRANSLATE:
            case BTN_HIDE_CHAT_CLEAR:
            case BTN_HIDE_CHAT_WALLPAPER:
            case BTN_HIDE_CHAT_SHORTCUT:
            case BTN_HIDE_CHAT_REPORT:
            case BTN_HIDE_CHAT_CALL:
            case BTN_HIDE_CHAT_AUTODELETE:
            case BTN_HIDE_CHAT_SHARE_NUMBER:
                toggleHideFlag(item.id, view);
                break;
            case BTN_CHAT_MENU:
                PengramConfig.toggleChatMenu();
                updateAll = true;
                break;
            case BTN_CHAT_MENU_TOP:
                PengramConfig.setChatMenuPosition(PengramConfig.MENU_POS_TOP);
                updateAll = true;
                break;
            case BTN_CHAT_MENU_BOTTOM:
                PengramConfig.setChatMenuPosition(PengramConfig.MENU_POS_BOTTOM);
                updateAll = true;
                break;
        }
        return updateAll ? 1 : 0;
    }

    @Override
    protected void onGenericToggled(UItem item, View view) {
        if (item.id == boolId(PengramConfig.KEY_DIALOG_SENDER_AVATARS)) {
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload, true);
        }
    }

    private void refreshBubbleStudioPreview() {
        if (bubbleStudioPreview != null) {
            bubbleStudioPreview.invalidate();
        }
        if (previewMessages != null) {
            previewMessages.invalidate();
        }
        AndroidUtilities.cancelRunOnUIThread(notifyBubbleStudioReload);
        // 80 мс было мало: reloadInterface пересобирает фрагменты (clearViews),
        // и пауза пальца на ползунке дольше 80 мс убивала перетаскивание
        // посреди жеста. Полсекунды тишины после последнего тика — жест уже
        // отпущен или пользователь читает результат.
        AndroidUtilities.runOnUIThread(notifyBubbleStudioReload, 500);
    }

    /** название действия свайпа в списке чатов */
    private CharSequence swipeActionName(int action) {
        switch (action) {
            case SwipeGestureSettingsView.SWIPE_GESTURE_PIN: return getString(R.string.SwipeSettingsPin);
            case SwipeGestureSettingsView.SWIPE_GESTURE_READ: return getString(R.string.SwipeSettingsRead);
            case SwipeGestureSettingsView.SWIPE_GESTURE_MUTE: return getString(R.string.SwipeSettingsMute);
            case SwipeGestureSettingsView.SWIPE_GESTURE_DELETE: return getString(R.string.SwipeSettingsDelete);
            case SwipeGestureSettingsView.SWIPE_GESTURE_FOLDERS: return getString(R.string.SwipeSettingsFolders);
            case SwipeGestureSettingsView.SWIPE_GESTURE_ARCHIVE:
            default: return getString(R.string.SwipeSettingsArchive);
        }
    }

    /** сколько разделов настроек скрыто */
    private CharSequence hiddenSettingsValue() {
        final int hidden = PengramConfig.getHiddenSettingsItemsCount();
        if (hidden <= 0) {
            return getString(R.string.PengramMenuItemsAll);
        }
        return LocaleController.formatString(R.string.PengramMenuItemsHidden, hidden);
    }

    /** сколько пунктов меню скрыто */
    private CharSequence hiddenMenuValue() {
        final int hidden = PengramConfig.getHiddenMenuItemsCount();
        if (hidden <= 0) {
            return getString(R.string.PengramMenuItemsAll);
        }
        return LocaleController.formatString(R.string.PengramMenuItemsHidden, hidden);
    }

    /** потолок упоминаний: жёсткий лимит, поэтому только 25/50/100 */
    private void showMentionAllLimitPicker() {
        final int[] limits = org.telegram.messenger.PengramMentionAll.LIMITS;
        final CharSequence[] options = new CharSequence[limits.length];
        int selected = 0;
        for (int a = 0; a < limits.length; ++a) {
            options[a] = LocaleController.formatString(R.string.PengramMentionAllPeople, limits[a]);
            if (limits[a] == org.telegram.messenger.PengramMentionAll.limit()) {
                selected = a;
            }
        }
        showChoicePicker(getString(R.string.PengramMentionAllLimit), options, selected, value -> {
            org.telegram.messenger.PengramMentionAll.setLimit(limits[value]);
            refreshRows();
        });
    }

    private CharSequence[] mentionAllCooldownNames() {
        final int[] values = org.telegram.messenger.PengramMentionAll.COOLDOWNS;
        final CharSequence[] names = new CharSequence[values.length];
        for (int a = 0; a < values.length; ++a) {
            names[a] = LocaleController.formatString(R.string.PengramMentionAllMinutes, values[a]);
        }
        return names;
    }

    private int mentionAllCooldownIndex() {
        final int[] values = org.telegram.messenger.PengramMentionAll.COOLDOWNS;
        for (int a = 0; a < values.length; ++a) {
            if (values[a] == org.telegram.messenger.PengramMentionAll.cooldownMinutes()) {
                return a;
            }
        }
        return 1;
    }

    private static int externalTranslatorNameRes(int provider) {
        switch (provider) {
            case PengramConfig.EXTERNAL_TRANSLATOR_GOOGLE: return R.string.PengramExternalTranslatorGoogle;
            case PengramConfig.EXTERNAL_TRANSLATOR_YANDEX: return R.string.PengramExternalTranslatorYandex;
            case PengramConfig.EXTERNAL_TRANSLATOR_MICROSOFT: return R.string.PengramExternalTranslatorMicrosoft;
            case PengramConfig.EXTERNAL_TRANSLATOR_AUTO: return R.string.PengramExternalTranslatorAuto;
            default: return R.string.PengramExternalTranslatorTelegram;
        }
    }

    private static int pengramGestureActionNameRes(int action) {
        switch (action) {
            case PengramConfig.MSG_ACTION_NONE: return R.string.PengramGestureNone;
            case PengramConfig.MSG_ACTION_REPLY: return R.string.Reply;
            case PengramConfig.MSG_ACTION_REACTION: return R.string.Reactions;
            case PengramConfig.MSG_ACTION_COPY: return R.string.Copy;
            case PengramConfig.MSG_ACTION_COPY_LINK: return R.string.PengramGestureCopyLink;
            case PengramConfig.MSG_ACTION_FORWARD: return R.string.Forward;
            case PengramConfig.MSG_ACTION_EDIT: return R.string.Edit;
            case PengramConfig.MSG_ACTION_DELETE: return R.string.Delete;
            case PengramConfig.MSG_ACTION_SAVE: return R.string.Save;
            case PengramConfig.MSG_ACTION_ARCHIVE: return R.string.PengramGestureArchive;
            case PengramConfig.MSG_ACTION_TRANSLATE: return R.string.TranslateMessage;
            default: return R.string.PengramGestureNone;
        }
    }

    private void showMessageGestureActionPicker(boolean swipe) {
        final CharSequence[] options = new CharSequence[PengramConfig.GESTURE_MESSAGE_ACTIONS.length];
        final int current = swipe ? PengramConfig.getSwipeMessageAction() : PengramConfig.getDoubleTapMessageAction();
        int selectedIdx = 0;
        for (int i = 0; i < PengramConfig.GESTURE_MESSAGE_ACTIONS.length; i++) {
            options[i] = getString(pengramGestureActionNameRes(PengramConfig.GESTURE_MESSAGE_ACTIONS[i]));
            if (PengramConfig.GESTURE_MESSAGE_ACTIONS[i] == current) {
                selectedIdx = i;
            }
        }
        showChoicePicker(getString(swipe ? R.string.PengramSwipeMessageAction : R.string.PengramDoubleTapMessageAction), options, selectedIdx, value -> {
            if (value < 0 || value >= PengramConfig.GESTURE_MESSAGE_ACTIONS.length) {
                return;
            }
            if (swipe) {
                PengramConfig.setSwipeMessageAction(PengramConfig.GESTURE_MESSAGE_ACTIONS[value]);
            } else {
                PengramConfig.setDoubleTapMessageAction(PengramConfig.GESTURE_MESSAGE_ACTIONS[value]);
            }
        });
    }

    private void fillChatActions(ArrayList<UItem> items) {
        items.add(UItem.asHeader(getString(R.string.PengramQuickActions)));
        final int quickCount = PengramConfig.getQuickActionCount();
        for (int i = 0; i < quickCount; i++) {
            final String type = getString(PengramConfig.getQuickActionType(i) == PengramConfig.QUICK_ACTION_FORWARD
                    ? R.string.PengramQuickTypeForward : R.string.PengramQuickTypeText);
            items.add(UItem.asSettingsCell(BTN_QUICK_ACTION_BASE + i,
                    PengramConfig.getQuickActionType(i) == PengramConfig.QUICK_ACTION_FORWARD ? R.drawable.msg_forward : R.drawable.msg_message,
                    PengramConfig.getQuickActionName(i), type));
        }
        if (quickCount < PengramConfig.QUICK_ACTION_LIMIT) {
            items.add(UItem.asButton(BTN_QUICK_ADD, R.drawable.msg_add, getString(R.string.PengramQuickAdd)));
        }
        items.add(UItem.asShadow(getString(R.string.PengramQuickActionsInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramMessageGesturesHeader)));
        items.add(UItem.asSettingsCell(BTN_SWIPE_MESSAGE_ACTION, R.drawable.menu_reply,
                getString(R.string.PengramSwipeMessageAction), getString(pengramGestureActionNameRes(PengramConfig.getSwipeMessageAction()))));
        items.add(UItem.asSettingsCell(BTN_DOUBLE_TAP_MESSAGE_ACTION, R.drawable.filled_reactions,
                getString(R.string.PengramDoubleTapMessageAction), getString(pengramGestureActionNameRes(PengramConfig.getDoubleTapMessageAction()))));
        items.add(UItem.asShadow(getString(R.string.PengramGesturesInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramDeletedSendHeader)));
        // Отправка удалённых, одноразовых и защищённых сообщений копией всегда включена.
        items.add(checkInfo(PengramConfig.KEY_COPY_SIGN_AUTHOR, true,
                getString(R.string.PengramCopySignAuthor), getString(R.string.PengramCopySignAuthorInfo)));
        items.add(UItem.asShadow(getString(R.string.PengramResendAlwaysOnInfo)));
        items.add(UItem.asHeader(getString(R.string.PengramForwardHeader)));
        items.add(checkInfo(PengramConfig.KEY_FORWARD_LOCK, true, getString(R.string.PengramForwardLock), getString(R.string.PengramForwardLockInfo)));
        if (PengramConfig.isForwardLockEnabled()) items.add(check(PengramConfig.KEY_FORWARD_DONE_ALERT, true, getString(R.string.PengramForwardDoneAlert)));
        items.add(UItem.asShadow(getString(R.string.PengramForwardInfo)));
    }

    private void fillChatMessages(ArrayList<UItem> items) {
        items.add(UItem.asHeader(getString(R.string.PengramMessagesHeader)));
        items.add(UItem.asSettingsCell(BTN_CHAT_LOOK, R.drawable.msg_openprofile, getString(R.string.PengramChatLook), getString(PengramConfig.getGroupAvatarPosName(PengramConfig.getGroupAvatarPos()))));
        items.add(checkInfo(PengramConfig.KEY_SERVICE_JOIN_LEAVE_PROFILE, true,
                getString(R.string.PengramServiceJoinLeaveProfile),
                getString(R.string.PengramServiceJoinLeaveProfileInfo)));
        items.add(checkInfo(PengramConfig.KEY_KEEP_FORMATTING, true, getString(R.string.PengramKeepFormatting), getString(R.string.PengramKeepFormattingInfo)));
        items.add(UItem.asShadow(getString(R.string.PengramChatLookInfo)));

        // --- Студия пузырей (Bubble Studio): стекло под обои, блик грани, тень и раздельные углы ---
        items.add(UItem.asHeader(getString(R.string.PengramBubbleStudioHeader)));
        if (bubbleStudioPreview == null && getContext() != null) {
            bubbleStudioPreview = new org.telegram.ui.Components.PengramMessagePreviewView(getContext(), getResourceProvider());
        }
        if (bubbleStudioPreview != null) {
            bubbleStudioPreview.update();
            items.add(UItem.asCustom(bubbleStudioPreview));
        }
        items.add(checkInfo(PengramConfig.KEY_BUBBLE_GLASS, false,
                getString(R.string.PengramBubbleGlass), getString(R.string.PengramBubbleGlassInfo)));
        if (PengramConfig.isBubbleGlassEnabled()) {
            items.add(UItem.asHeader(getString(R.string.PengramBubbleGlassOpacity)));
            items.add(UItem.asIntSlideView(1, 35, PengramConfig.getBubbleGlassOpacity(), 95,
                    value -> value + "%",
                    value -> {
                        PengramConfig.setBubbleGlassOpacity(value);
                        refreshBubbleStudioPreview();
                    }));
            items.add(UItem.asHeader(getString(R.string.PengramBubbleWallpaperTint)));
            items.add(UItem.asIntSlideView(1, 0, PengramConfig.getBubbleWallpaperTint(), 80,
                    value -> value + "%",
                    value -> {
                        PengramConfig.setBubbleWallpaperTint(value);
                        refreshBubbleStudioPreview();
                    }));
        }
        items.add(checkInfo(PengramConfig.KEY_BUBBLE_RIM, false,
                getString(R.string.PengramBubbleRim), getString(R.string.PengramBubbleRimInfo)));
        if (PengramConfig.isBubbleRimEnabled()) {
            items.add(UItem.asHeader(getString(R.string.PengramBubbleRimStrength)));
            items.add(UItem.asIntSlideView(1, 15, PengramConfig.getBubbleRimStrength(), 100,
                    value -> value + "%",
                    value -> {
                        PengramConfig.setBubbleRimStrength(value);
                        refreshBubbleStudioPreview();
                    }));
        }
        items.add(UItem.asSettingsCell(BTN_BUBBLE_SHADOW_MODE, R.drawable.msg_customize,
                getString(R.string.PengramBubbleShadowMode),
                getString(PengramConfig.getBubbleShadowModeName(PengramConfig.getBubbleShadowMode()))));
        if (PengramConfig.getBubbleShadowMode() != PengramConfig.BUBBLE_SHADOW_NONE) {
            items.add(UItem.asHeader(getString(R.string.PengramBubbleShadowStrength)));
            items.add(UItem.asIntSlideView(1, 20, PengramConfig.getBubbleShadowStrength(), 150,
                    value -> value + "%",
                    value -> {
                        PengramConfig.setBubbleShadowStrength(value);
                        refreshBubbleStudioPreview();
                    }));
        }
        items.add(UItem.asHeader(getString(R.string.PengramBubbleOuterRadius)));
        items.add(UItem.asIntSlideView(1, 0, SharedConfig.bubbleRadius, 17,
                value -> value + " dp",
                value -> {
                    SharedConfig.bubbleRadius = value;
                    try {
                        MessagesController.getGlobalMainSettings().edit().putInt("bubbleRadius", value).apply();
                    } catch (Throwable e) {
                        FileLog.e(e);
                    }
                    refreshBubbleStudioPreview();
                }));
        items.add(UItem.asHeader(getString(R.string.PengramBubbleInnerRadius)));
        items.add(UItem.asIntSlideView(1, -1, PengramConfig.getBubbleInnerRadius(), 17,
                value -> value < 0
                        ? getString(R.string.PengramBubbleInnerRadiusAuto) + " (" + Math.min(6, SharedConfig.bubbleRadius) + " dp)"
                        : value + " dp",
                value -> {
                    PengramConfig.setBubbleInnerRadius(value);
                    refreshBubbleStudioPreview();
                }));
        items.add(checkInfo(PengramConfig.KEY_HIDE_TAIL, false, getString(R.string.PengramHideTail), getString(R.string.PengramHideTailInfo)));
        items.add(UItem.asShadow(getString(R.string.PengramBubbleStudioInfo)));

        // --- время, которое лежит поверх стикера/медиа ---
        fillMediaTime(items);
        items.add(UItem.asHeader(getString(R.string.PengramSelectionLimit)));
        items.add(UItem.asSlideView(selectionLimitNames(), selectionLimitIndex(), value -> PengramConfig.setSelectionLimit(PengramConfig.SELECTION_LIMITS[Math.max(0, Math.min(PengramConfig.SELECTION_LIMITS.length - 1, value))])));
        items.add(UItem.asShadow(getString(R.string.PengramSelectionLimitInfo)));
        items.add(checkInfo(PengramConfig.KEY_FORCE_DELETE_FOR_ALL, true, getString(R.string.PengramForceDeleteForAll), getString(R.string.PengramForceDeleteForAllInfo)));
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.PengramMessageMenuHeader)));
        items.add(check(PengramConfig.KEY_MENU_COPY_MESSAGE_ID, true, getString(R.string.PengramMenuCopyMessageId)));
        items.add(check(PengramConfig.KEY_MENU_SAVE_TO_SAVED, true, getString(R.string.PengramMenuSaveToSaved)));
        items.add(check("messageMenuAskAI", false, getString(R.string.PengramAIMenu)));
        items.add(UItem.asShadow(getString(R.string.PengramMessageMenuInfo)));

        // --- островок действий: короткая полоса быстрых кнопок внутри того же меню ---
        items.add(UItem.asHeader(getString(R.string.PengramMessageIsland)));
        items.add(check(PengramConfig.KEY_MESSAGE_ISLAND, false,
                getString(R.string.PengramMessageIslandEnable)));
        if (PengramConfig.isMessageIslandEnabled()) {
            // Живой предпросмотр: подсветка/размер/подписи меняются на месте,
            // не нужно открывать меню в чате, чтобы понять результат.
            items.add(UItem.asCustom(islandPreviewRow()));
            items.add(UItem.asSettingsCell(BTN_MESSAGE_ISLAND_ITEMS, R.drawable.msg_edit,
                    getString(R.string.PengramMessageIslandButtons),
                    PengramConfig.getMessageIslandItemsCount() + " / " + PengramConfig.MESSAGE_ISLAND_LIMIT));
            items.add(check(PengramConfig.KEY_MESSAGE_ISLAND_LABELS, true,
                    getString(R.string.PengramMessageIslandLabels)));
            items.add(check(PengramConfig.KEY_MESSAGE_ISLAND_COMPACT, false,
                    getString(R.string.PengramMessageIslandCompact)));
            items.add(check(PengramConfig.KEY_MESSAGE_ISLAND_LINK_TRASH, true,
                    getString(R.string.PengramMessageIslandLinkTrash)));
            items.add(check(PengramConfig.KEY_MESSAGE_ISLAND_HAPTIC, true,
                    getString(R.string.PengramMessageIslandHaptic)));
            items.add(UItem.asSettingsCell(BTN_MESSAGE_ISLAND_POSITION, R.drawable.msg_photo_settings,
                    getString(R.string.PengramMessageIslandPosition), messageIslandPositionValue()));
            items.add(UItem.asSettingsCell(BTN_MESSAGE_ISLAND_TINT, R.drawable.msg_theme,
                    getString(R.string.PengramMessageIslandTint), messageIslandTintValue()));
        }
        items.add(UItem.asShadow(getString(R.string.PengramMessageIslandInfo)));

        // --- упоминания -------------------------------------------------------
        // Долгое нажатие в списке «@…» вставляет имя из контакта: ник человека
        // не раскрывается, а люди без юзернейма упоминаются полным именем.
        items.add(UItem.asHeader(getString(R.string.PengramMentionsHeader)));
        items.add(checkInfo(org.telegram.messenger.PengramMentionName.KEY_ENABLED, true,
                getString(R.string.PengramMentionName), getString(R.string.PengramMentionNameInfo)));

        // --- массовое упоминание в группах -----------------------------------
        // По умолчанию выключено и живёт только в группах: это самый быстрый
        // способ получить спам-блокировку, поэтому лимит жёсткий, а пауза
        // между использованиями настраивается.
        items.add(UItem.asHeader(getString(R.string.PengramMentionAllHeader)));
        items.add(checkInfo(org.telegram.messenger.PengramMentionAll.KEY_ENABLED, false,
                getString(R.string.PengramMentionAll), getString(R.string.PengramMentionAllInfo)));
        if (org.telegram.messenger.PengramMentionAll.isEnabled()) {
            items.add(UItem.asSettingsCell(BTN_MENTION_ALL_MODE, R.drawable.settings_group,
                    getString(R.string.PengramMentionAllMode), mentionAllModeValue()));
            items.add(UItem.asSettingsCell(BTN_MENTION_ALL_LIMIT, R.drawable.msg_mention,
                    getString(R.string.PengramMentionAllLimit),
                    LocaleController.formatString(R.string.PengramMentionAllPeople,
                            org.telegram.messenger.PengramMentionAll.limit())));
            items.add(UItem.asSettingsCell(BTN_MENTION_ALL_COOLDOWN, R.drawable.msg_info,
                    getString(R.string.PengramMentionAllCooldown),
                    LocaleController.formatString(R.string.PengramMentionAllMinutes,
                            org.telegram.messenger.PengramMentionAll.cooldownMinutes())));
            items.add(UItem.asSettingsCell(BTN_MENTION_ALL_STYLE, R.drawable.msg_mention,
                    getString(R.string.PengramMentionAllStyle), mentionAllStyleValue()));
        }
        items.add(UItem.asShadow(getString(R.string.PengramMentionAllShadow)));
    }

    /** «как выглядит упоминание» одной строкой */
    private CharSequence mentionAllStyleValue() {
        switch (org.telegram.messenger.PengramMentionAll.style()) {
            case org.telegram.messenger.PengramMentionAll.STYLE_USERNAMES:
                return getString(R.string.PengramMentionAllStyleUsernames);
            case org.telegram.messenger.PengramMentionAll.STYLE_HIDDEN:
                return getString(R.string.PengramMentionAllStyleHidden);
            default:
                return getString(R.string.PengramMentionAllStyleFull);
        }
    }

    /** «кого упоминать» одной строкой */
    private CharSequence mentionAllModeValue() {
        return getString(org.telegram.messenger.PengramMentionAll.mode()
                == org.telegram.messenger.PengramMentionAll.MODE_ADMINS
                ? R.string.PengramMentionAllAdmins : R.string.PengramMentionAllEveryone);
    }

    private CharSequence messageIslandPositionValue() {
        return getString(PengramConfig.getMessageIslandPosition()
                == PengramConfig.MESSAGE_ISLAND_POSITION_BOTTOM
                ? R.string.PengramMessageIslandPositionBottom
                : R.string.PengramMessageIslandPositionTop);
    }

    private CharSequence messageIslandTintValue() {
        switch (PengramConfig.getMessageIslandTint()) {
            case PengramConfig.MESSAGE_ISLAND_TINT_PLAIN:
                return getString(R.string.PengramMessageIslandTintPlain);
            case PengramConfig.MESSAGE_ISLAND_TINT_ACCENT:
                return getString(R.string.PengramMessageIslandTintAccent);
            case PengramConfig.MESSAGE_ISLAND_TINT_SOFT:
            default:
                return getString(R.string.PengramMessageIslandTintSoft);
        }
    }

    /**
     * Полоса островка в списке настроек. Сам островок пересоздаётся только при
     * смене размеров/подписей — они читаются в конструкторе, — а набор кнопок и
     * цвета обновляются каждый раз.
     */
    private View islandPreviewRow() {
        if (islandPreviewRow == null) {
            islandPreviewRow = new FrameLayout(getContext());
            islandPreviewRow.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            islandPreviewRow.setOnClickListener(v ->
                    presentFragment(new PengramMenuItemsActivity(PengramMenuItemsActivity.MODE_MESSAGE)));
        }
        final boolean compact = PengramConfig.isMessageIslandCompact();
        final boolean labels = PengramConfig.isMessageIslandLabels();
        final boolean md3 = PengramConfig.isMessageIslandMd3();
        if (islandPreview == null || compact != islandPreviewCompact || labels != islandPreviewLabels
                || md3 != islandPreviewMd3) {
            if (islandPreview != null) {
                islandPreviewRow.removeView(islandPreview);
            }
            islandPreview = new PengramMessageIslandView(getContext(), getResourceProvider());
            islandPreview.setPreview(true);
            islandPreviewCompact = compact;
            islandPreviewLabels = labels;
            islandPreviewMd3 = md3;
            islandPreviewRow.addView(islandPreview, LayoutHelper.createFrame(
                    LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 0, 12, 0, 12));
        }
        islandPreview.setActions(PengramConfig.getMessageIslandItems());
        return islandPreviewRow;
    }

    /**
     * Плашка времени поверх стикеров, кружков и медиа.
     * Три понятных режима + уточнения, которые появляются, только когда время вообще прячется.
     */
    private void fillMediaTime(ArrayList<UItem> items) {
        final int mode = PengramConfig.getMediaTimeMode();
        items.add(UItem.asHeader(getString(R.string.PengramMediaTimeHeader)));
        items.add(UItem.asRadio2(BTN_MEDIA_TIME_DEFAULT, getString(R.string.PengramMediaTimeDefault), getString(R.string.PengramMediaTimeDefaultInfo))
                .setChecked(mode == PengramConfig.MEDIA_TIME_DEFAULT));
        items.add(UItem.asRadio2(BTN_MEDIA_TIME_STICKERS, getString(R.string.PengramMediaTimeStickers), getString(R.string.PengramMediaTimeStickersInfo))
                .setChecked(mode == PengramConfig.MEDIA_TIME_HIDE_STICKERS));
        items.add(UItem.asRadio2(BTN_MEDIA_TIME_MEDIA, getString(R.string.PengramMediaTimeMedia), getString(R.string.PengramMediaTimeMediaInfo))
                .setChecked(mode == PengramConfig.MEDIA_TIME_HIDE_MEDIA));
        if (mode == PengramConfig.MEDIA_TIME_DEFAULT) {
            items.add(UItem.asShadow(getString(R.string.PengramMediaTimeInfo)));
            return;
        }
        items.add(UItem.asShadow(null));
        items.add(subCheck(PengramConfig.KEY_MEDIA_TIME_ROUND, false, getString(R.string.PengramMediaTimeRound)));
        items.add(subCheck(PengramConfig.KEY_MEDIA_TIME_SENDING, true, getString(R.string.PengramMediaTimeSending)));
        items.add(UItem.asShadow(getString(R.string.PengramMediaTimeHiddenInfo)));
    }

    private void fillChatInterface(ArrayList<UItem> items) {
        items.add(UItem.asHeader(getString(R.string.PengramTabsHeader)));
        if (tabsMockView == null && getContext() != null) { tabsMockView = new org.telegram.ui.Components.PengramTabsMockView(getContext()); tabsMockView.setOnChanged(this::applyTabsNow); }
        if (tabsMockView != null) { tabsMockView.sync(); items.add(UItem.asCustom(tabsMockView, 140)); }
        items.add(UItem.asShadow(getString(R.string.PengramTabsInfo2)));
        items.add(UItem.asHeader(getString(R.string.PengramDialogsHeader)));
        // переехало из «Оформления»: это настройки именно списка чатов
        items.add(UItem.asSettingsCell(BTN_AVATAR_SHAPE, R.drawable.msg_openprofile,
                getString(R.string.PengramAvatarShape),
                getString(PengramConfig.getDialogAvatarShapeName(PengramConfig.getAvatarShape()))));
        if (chatInterfaceDialogPreview == null && getContext() != null) {
            chatInterfaceDialogPreview = new org.telegram.ui.Components.PengramDialogPreviewView(getContext());
        }
        if (chatInterfaceDialogPreview != null) {
            chatInterfaceDialogPreview.invalidate();
            items.add(UItem.asCustom(chatInterfaceDialogPreview));
        }
        items.add(check(PengramConfig.KEY_HIDE_WRITE_BUTTON, false, getString(R.string.PengramHideWriteButton)));
        items.add(tgCheck(BTN_EXTRA_BASE + 20, getString(R.string.PengramThreeLines), () -> SharedConfig.useThreeLinesLayout, () -> SharedConfig.setUseThreeLinesLayout(!SharedConfig.useThreeLinesLayout)));
        items.add(tgCheck(BTN_EXTRA_BASE + 21, getString(R.string.PengramHideArchive), () -> SharedConfig.archiveHidden, SharedConfig::toggleArchiveHidden));
        items.add(checkInfo(PengramConfig.KEY_HIDE_STORIES, false, getString(R.string.PengramHideStories), getString(R.string.PengramHideStoriesInfo)));
        items.add(checkInfo(PengramConfig.KEY_DIALOG_SENDER_AVATARS, false, getString(R.string.PengramSenderAvatars), getString(R.string.PengramSenderAvatarsInfo)));
        if (PengramConfig.isDialogSenderAvatars()) {
            // Длинное выбранное значение выводим отдельной строкой: на узких экранах
            // title/value в TextSettingsCell визуально склеивались и перекрывались.
            items.add(UItem.asSettingsCell(BTN_SENDER_AVATAR_POSITION, R.drawable.msg_customize,
                    getString(R.string.PengramSenderAvatarPosition)));
            items.add(UItem.asShadow(senderAvatarPositionName()));
        } else {
            items.add(UItem.asShadow(null));
        }
        items.add(UItem.asHeader(getString(R.string.PengramGesturesHeader)));
        items.add(UItem.asSettingsCell(BTN_SWIPE_ACTION, R.drawable.msg_archive, getString(R.string.PengramSwipeAction), swipeActionName(SharedConfig.getChatSwipeAction(currentAccount))));
        items.add(UItem.asShadow(null));
    }

    private void fillChatMenus(ArrayList<UItem> items) {
        items.add(UItem.asHeader(getString(R.string.PengramChatMenu)));
        items.add(UItem.asCheck(BTN_CHAT_MENU, getString(R.string.PengramChatMenu)).setChecked(PengramConfig.chatMenuEnabled));
        if (PengramConfig.chatMenuEnabled) {
            items.add(UItem.asRadio(BTN_CHAT_MENU_TOP, getString(R.string.PengramChatMenuTop)).setChecked(PengramConfig.chatMenuPosition == PengramConfig.MENU_POS_TOP));
            items.add(UItem.asRadio(BTN_CHAT_MENU_BOTTOM, getString(R.string.PengramChatMenuBottom)).setChecked(PengramConfig.chatMenuPosition == PengramConfig.MENU_POS_BOTTOM));
        }
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.PengramHideMenuHeader)));
        items.add(UItem.asSettingsCell(BTN_MENU_ITEMS, R.drawable.msg_viewchats, getString(R.string.PengramMenuItemsTitle), hiddenMenuValue()));
        items.add(UItem.asCheck(BTN_MENU_READ_ALL, getString(R.string.PengramMenuReadAll)).setChecked(PengramConfig.isReadAllMenuShown()));
        items.add(UItem.asSettingsCell(BTN_SETTINGS_ITEMS, R.drawable.msg_settings_old, getString(R.string.PengramSettingsItemsTitle), hiddenSettingsValue()));
        items.add(UItem.asSettingsCell(BTN_CHAT_ITEMS, R.drawable.msg_message, getString(R.string.PengramChatItemsTitle), hiddenChatItemsValue()));
        items.add(checkInfo(PengramConfig.KEY_PENGRAM_CARD, true, getString(R.string.PengramCardOnTop), getString(R.string.PengramCardOnTopInfo)));
        items.add(UItem.asShadow(getString(R.string.PengramHideMenuInfo)));
        items.add(UItem.asHeader(getString(R.string.PengramHideChatHeader)));
        items.add(UItem.asCheck(BTN_HIDE_CHAT_SEARCH, getString(R.string.PengramHideChatSearch)).setChecked(PengramConfig.hideChatSearch));
        items.add(UItem.asCheck(BTN_HIDE_CHAT_TRANSLATE, getString(R.string.PengramHideChatTranslate)).setChecked(PengramConfig.hideChatTranslate));
        items.add(UItem.asCheck(BTN_HIDE_CHAT_CLEAR, getString(R.string.PengramHideChatClear)).setChecked(PengramConfig.hideChatClearHistory));
        if (expanded(GROUP_MENU_CHAT)) {
            items.add(UItem.asCheck(BTN_HIDE_CHAT_WALLPAPER, getString(R.string.PengramHideChatWallpaper)).setChecked(PengramConfig.hideChatWallpaper));
            items.add(UItem.asCheck(BTN_HIDE_CHAT_SHORTCUT, getString(R.string.PengramHideChatShortcut)).setChecked(PengramConfig.hideChatShortcut));
            items.add(UItem.asCheck(BTN_HIDE_CHAT_REPORT, getString(R.string.PengramHideChatReport)).setChecked(PengramConfig.hideChatReport));
            items.add(UItem.asCheck(BTN_HIDE_CHAT_CALL, getString(R.string.PengramHideChatCall)).setChecked(PengramConfig.hideChatCall));
            items.add(UItem.asCheck(BTN_HIDE_CHAT_AUTODELETE, getString(R.string.PengramHideChatAutoDelete)).setChecked(PengramConfig.hideChatAutoDelete));
            items.add(UItem.asCheck(BTN_HIDE_CHAT_SHARE_NUMBER, getString(R.string.PengramHideChatShareNumber)).setChecked(PengramConfig.hideChatShareMyNumber));
        }
        items.add(moreButton(GROUP_MENU_CHAT));
        items.add(UItem.asShadow(getString(R.string.PengramHideChatInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramExternalTranslatorHeader)));
        items.add(UItem.asSettingsCell(BTN_EXTERNAL_TRANSLATOR, R.drawable.msg_translate,
                getString(R.string.PengramExternalTranslator), getString(externalTranslatorNameRes(PengramConfig.getExternalTranslator()))));
        items.add(UItem.asShadow(getString(R.string.PengramExternalTranslatorInfo)));
    }

    private void editQuickAction(final int index, final boolean isNew) {
        final CharSequence[] options = new CharSequence[]{
                getString(R.string.PengramQuickTypeText),
                getString(R.string.PengramQuickTypeForward),
                getString(R.string.Delete)
        };
        final int selected = PengramConfig.getQuickActionType(index) == PengramConfig.QUICK_ACTION_FORWARD ? 1 : 0;
        showChoicePicker(getString(R.string.PengramQuickActionType), options, selected, choice -> {
            if (choice == 2) {
                if (!isNew) {
                    PengramConfig.removeQuickAction(index);
                    if (listView != null && listView.adapter != null) listView.adapter.update(true);
                }
                return;
            }
            final int type = choice == 1 ? PengramConfig.QUICK_ACTION_FORWARD : PengramConfig.QUICK_ACTION_TEXT;
            showTextDialog(getString(R.string.PengramQuickActionName), PengramConfig.getQuickActionName(index),
                    getString(R.string.PengramQuickDefaultName), name -> showTextDialog(
                            getString(type == PengramConfig.QUICK_ACTION_FORWARD ? R.string.PengramQuickActionLink : R.string.PengramQuickActionText),
                            PengramConfig.getQuickActionValue(index), "", value -> {
                                if (type == PengramConfig.QUICK_ACTION_FORWARD && !PengramConfig.isValidQuickUrl(value)) {
                                    new AlertDialog.Builder(getContext()).setTitle(getString(R.string.AppName))
                                            .setMessage(getString(R.string.PengramQuickInvalidUrl)).setPositiveButton(getString(R.string.OK), null).show();
                                    return;
                                }
                                if (type == PengramConfig.QUICK_ACTION_TEXT && (value == null || value.isEmpty())) {
                                    new AlertDialog.Builder(getContext()).setTitle(getString(R.string.AppName))
                                            .setMessage(getString(R.string.PengramQuickEmptyText)).setPositiveButton(getString(R.string.OK), null).show();
                                    return;
                                }
                                PengramConfig.setQuickAction(index, name, value, type);
                                if (isNew) {
                                    PengramConfig.setQuickActionCount(index + 1);
                                }
                                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                            }));
        });
    }

    private CharSequence senderAvatarPositionName() {
        switch (PengramConfig.getDialogSenderAvatarPosition()) {
            case PengramConfig.SENDER_AVATAR_BOTTOM: return getString(R.string.PengramSenderAvatarBottom);
            case PengramConfig.SENDER_AVATAR_TOP: return getString(R.string.PengramSenderAvatarTop);
            case PengramConfig.SENDER_AVATAR_BEFORE_NAME: return getString(R.string.PengramSenderAvatarBeforeName);
            case PengramConfig.SENDER_AVATAR_AFTER_NAME: return getString(R.string.PengramSenderAvatarAfterName);
            default: return getString(R.string.PengramSenderAvatarInline);
        }
    }

    private String[] selectionLimitNames() {
        final String[] result = new String[PengramConfig.SELECTION_LIMITS.length];
        for (int a = 0; a < result.length; ++a) {
            result[a] = String.valueOf(PengramConfig.SELECTION_LIMITS[a]);
        }
        return result;
    }

    private int selectionLimitIndex() {
        final int current = PengramConfig.getSelectionLimit();
        for (int a = 0; a < PengramConfig.SELECTION_LIMITS.length; ++a) {
            if (PengramConfig.SELECTION_LIMITS[a] == current) {
                return a;
            }
        }
        return 0;
    }

    private void toggleHideFlag(int id, View view) {
        boolean value;
        switch (id) {
            case BTN_HIDE_MENU_NEW_GROUP: value = PengramConfig.toggleBoolean("hideMenuNewGroup"); break;
            case BTN_HIDE_MENU_SAVED: value = PengramConfig.toggleBoolean("hideMenuSavedMessages"); break;
            case BTN_HIDE_MENU_SETTINGS: value = PengramConfig.toggleBoolean("hideMenuSettings"); break;
            case BTN_HIDE_MENU_THEME: value = PengramConfig.toggleBoolean("hideMenuTheme"); break;
            case BTN_HIDE_CHAT_SEARCH: value = PengramConfig.toggleBoolean("hideChatSearch"); break;
            case BTN_HIDE_CHAT_TRANSLATE: value = PengramConfig.toggleBoolean("hideChatTranslate"); break;
            case BTN_HIDE_CHAT_CLEAR: value = PengramConfig.toggleBoolean("hideChatClearHistory"); break;
            case BTN_HIDE_CHAT_WALLPAPER: value = PengramConfig.toggleBoolean("hideChatWallpaper"); break;
            case BTN_HIDE_CHAT_SHORTCUT: value = PengramConfig.toggleBoolean("hideChatShortcut"); break;
            case BTN_HIDE_CHAT_REPORT: value = PengramConfig.toggleBoolean("hideChatReport"); break;
            case BTN_HIDE_CHAT_CALL: value = PengramConfig.toggleBoolean("hideChatCall"); break;
            case BTN_HIDE_CHAT_AUTODELETE: value = PengramConfig.toggleBoolean("hideChatAutoDelete"); break;
            case BTN_HIDE_CHAT_SHARE_NUMBER: value = PengramConfig.toggleBoolean("hideChatShareMyNumber"); break;
            default: return;
        }
        if (view instanceof TextCheckCell) {
            ((TextCheckCell) view).setChecked(value);
        }
    }

}