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
 * Экраны Pengram про общее: общие настройки, свобода, пингвин и о программе.
 */
public class PengramGeneralActivity extends PengramSectionActivity {

    public PengramGeneralActivity(int section) {
        super(section);
    }

    public PengramGeneralActivity(int section, int highlightRes) {
        super(section, highlightRes);
    }

    public PengramGeneralActivity(int section, int highlightRes, int groupRes) {
        super(section, highlightRes, groupRes);
    }

    private static final int[] notificationIconNames = {
            R.string.PengramNotifyPlane, R.string.PengramNotifyPenguin,
            R.string.PengramNotifyBubble, R.string.PengramNotifyBell, R.string.PengramNotifyStar
    };

    /** строки «О программе»: id раздаём по порядку, значение помним для копирования */
    private int aboutRowIndex;

    @Override
    protected void fillSection(ArrayList<UItem> items) {
        switch (section) {
            case PengramSettingsActivity.SECTION_GENERAL: fillGeneral(items); break;
            case PengramSettingsActivity.SECTION_FREEDOM: fillFreedom(items); break;
            case PengramSettingsActivity.SECTION_PENGUIN: fillPenguin(items); break;
            case PengramSettingsActivity.SECTION_ABOUT: fillAbout(items); break;
            default: break;
        }
    }

    @Override
    protected boolean onSectionRange(UItem item, View view) {
        if (item.id >= BTN_SKIN_BASE && item.id < BTN_SKIN_BASE + PengramConfig.SKIN_COUNT) {
            PengramConfig.setPenguinSkin(item.id - BTN_SKIN_BASE);
            applyPenguinSkinToHeaders();
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
            return true;
        }
        return false;
    }

    @Override
    protected int onSectionSwitch(UItem item) {
        boolean updateAll = false;
        switch (item.id) {
            case BTN_DEVICE_MODEL:
                showDeviceModelPicker();
                return -1;
            case BTN_DEVICE_VERSION:
                showDeviceVersionPicker();
                return -1;
            case BTN_DEVICE_RANDOM:
                org.telegram.messenger.PengramDeviceName.setValue(org.telegram.messenger.PengramDeviceName.randomPreset());
                org.telegram.messenger.PengramDeviceName.setEnabled(true);
                refreshRows();
                requestDeviceRestart();
                return -1;
            case BTN_DEVICE_APPLY:
                requestDeviceRestart();
                return -1;
            case BTN_PENGUIN_SKIN: {
                final CharSequence[] options = new CharSequence[PengramConfig.SKIN_COUNT];
                for (int a = 0; a < options.length; ++a) {
                    options[a] = getString(PengramConfig.getPenguinSkinName(a));
                }
                showChoicePicker(getString(R.string.PengramPenguinSkin), options, PengramConfig.getPenguinSkin(), value -> {
                    PengramConfig.setPenguinSkin(value);
                    applyPenguinSkinToHeaders();
                });
                return -1;
            }
            case BTN_OPEN_BY_ID:
                showOpenByIdDialog();
                return -1;
            case BTN_EXTRA_BASE + 52:
                // экран кружков раньше жил только в отладочном меню — теперь рядом с камерой
                presentFragment(new RoundVideoSettingsActivity());
                return -1;
            case BTN_CFG_EXPORT:
                exportSettings();
                return -1;
            case BTN_CFG_IMPORT:
                importSettings();
                return -1;
            case BTN_CFG_RESET:
                resetSettings();
                return -1;
            case BTN_OPEN_DELETED_CHAT:
                openHistoryChat(PengramHistoryChatActivity.MODE_DELETED);
                return -1;
            case BTN_OPEN_EDITED_CHAT:
                openHistoryChat(PengramHistoryChatActivity.MODE_EDITED);
                return -1;
            case BTN_ABOUT_COPY:
                AndroidUtilities.addToClipboard(org.telegram.messenger.PengramVersion.report());
                BulletinFactory.of(this).createCopyBulletin(getString(R.string.PengramAboutCopied)).show();
                return -1;
            case BTN_NOTIFICATION_ICON: {
                CharSequence[] names = new CharSequence[notificationIconNames.length];
                for (int i = 0; i < names.length; i++) names[i] = getString(notificationIconNames[i]);
                showChoicePicker(getString(R.string.PengramNotificationIcon), names,
                        Math.max(0, Math.min(4, PengramConfig.getIntCached(
                                org.telegram.messenger.PengramNotificationIcon.KEY, 0))), value -> {
                            org.telegram.messenger.PengramNotificationIcon.setStyle(value);
                            updateList();
                        });
                return -1;
            }
            case BTN_AVATAR_POS:
                presentFragment(new PengramChatLookActivity());
                return -1;
            case BTN_BYPASS:
                presentFragment(new PengramBypassActivity());
                return -1;
            case BTN_ANTICRASH_STATS:
                PengramAntiCrash.resetStats();
                listView.adapter.update(true);
                BulletinFactory.of(this).createSimpleBulletin(R.raw.info,
                        getString(R.string.PengramAntiCrashStatsReset)).show();
                return -1;
            case BTN_CRASH_AUTOCOPY:
                org.telegram.messenger.PengramCrashReport.setCopyEnabled(
                        !org.telegram.messenger.PengramCrashReport.isCopyEnabled());
                listView.adapter.update(true);
                return -1;
            case BTN_CRASH_REPORTS:
                org.telegram.ui.Components.PengramCrashDialogs.showJournal(this);
                return -1;
            case BTN_ANTICRASH_LOG:
                showAntiCrashLog();
                return -1;
            case BTN_LINK_CHANNEL:
                openLink(LINK_CHANNEL);
                return -1;
            case BTN_LINK_AUTHOR:
                openLink(LINK_AUTHOR);
                return -1;
            case BTN_HIDE_MENU_NEW_GROUP:
            case BTN_HIDE_MENU_SAVED:
            case BTN_HIDE_MENU_SETTINGS:
            case BTN_HIDE_MENU_THEME:
            case BTN_REG_OFF:
                PengramConfig.setRegDateStyle(PengramConfig.REG_STYLE_OFF);
                updateAll = true;
                break;
            case BTN_REG_DATE:
                PengramConfig.setRegDateStyle(PengramConfig.REG_STYLE_DATE);
                updateAll = true;
                break;
            case BTN_REG_DATE_AGE:
                PengramConfig.setRegDateStyle(PengramConfig.REG_STYLE_DATE_AGE);
                updateAll = true;
                break;
            case BTN_HIST_OPEN:
                openHistoryChat(PengramHistoryChatActivity.MODE_ALL);
                break;
            case BTN_SCREENSHOTS:
                PengramConfig.toggleAllowScreenshots();
                updateAll = true;
                break;
            case BTN_NO_SS_NOTIFY:
                PengramConfig.toggleNoScreenshotNotify();
                if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(PengramConfig.noScreenshotNotify);
                break;
            case BTN_FORWARDS:
                PengramConfig.toggleAllowForwards();
                if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(PengramConfig.allowForwards);
                break;
            case BTN_KEEP_ONCE:
                PengramConfig.toggleKeepOnceMedia();
                if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(PengramConfig.keepOnceMedia);
                break;
            case BTN_ADS:
                PengramConfig.toggleHideAds();
                if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(PengramConfig.hideAds);
                break;
            case BTN_LOCAL_PREMIUM:
                PengramConfig.toggleLocalPremium();
                getUserConfig().pengramApplyLocalPremiumStatus();
                updateAll = true;
                break;
        }
        return updateAll ? 1 : 0;
    }

    @Override
    protected boolean onDeviceModelRow(UItem item) {
        if (item.id == BTN_DEVICE_MODEL) {
            showDeviceCustomDialog();
            return true;
        }
        return false;
    }

    @Override
    protected void onGenericToggled(UItem item, View view) {
            if (item.id == boolId(PengramConfig.KEY_PREMIUM_STATUS)) {
                getUserConfig().pengramApplyLocalPremiumStatus();
            }
            if (item.id == boolId(PengramConfig.KEY_ZALGO)) {
                // чистим уже загруженные имена и названия, иначе эффект был бы виден только после перезапуска
                getMessagesController().pengramApplyZalgoFilter();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload, true);
                getNotificationCenter().postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_NAME);
                // описание самой настройки тоже подчиняется фильтру: включено — ровный текст,
                // выключено — слово «Zalgo» снова написано зальго-символами
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
            }
            if (item.id == boolId(PengramConfig.KEY_ANTICRASH_JOURNAL)) {
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
            }
            if (item.id == boolId(PengramConfig.KEY_BACKGROUND_MODE)) {
                org.telegram.messenger.PengramBackgroundService.update(getContext());
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
            }
            return;
    }

    @Override
    protected void onSectionActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        if (requestCode != REQUEST_PICK_BACKUP || data == null || data.getData() == null) {
            return;
        }
        byte[] bytes = null;
        try {
            final java.io.InputStream stream = ApplicationLoader.applicationContext.getContentResolver().openInputStream(data.getData());
            if (stream != null) {
                final java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                final byte[] buffer = new byte[8192];
                int read;
                while ((read = stream.read(buffer)) > 0 && out.size() < 8 * 1024 * 1024) {
                    out.write(buffer, 0, read);
                }
                stream.close();
                bytes = out.toByteArray();
            }
        } catch (Throwable ignore) {
        }
        applyPickedBackup(bytes);
    }

    /** экран «О программе»: всё, что нужно приложить к баг-репорту */
    private void fillAbout(ArrayList<UItem> items) {
        aboutRowIndex = 0;
        aboutValues.clear();
        items.add(UItem.asHeader(getString(R.string.PengramAboutBuildHeader)));
        items.add(aboutRow(R.string.PengramAboutVersion, org.telegram.messenger.PengramVersion.shortLine()));
        items.add(aboutRow(R.string.PengramAboutBase, org.telegram.messenger.PengramVersion.telegramVersion()));
        items.add(aboutRow(R.string.PengramAboutPackage, org.telegram.messenger.PengramVersion.packageName()));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.PengramAboutDeviceHeader)));
        items.add(aboutRow(R.string.PengramAboutDevice, org.telegram.messenger.PengramVersion.device()));
        items.add(aboutRow(R.string.PengramAboutSystem, org.telegram.messenger.PengramVersion.androidVersion()));
        items.add(aboutRow(R.string.PengramAboutAbi, org.telegram.messenger.PengramVersion.abi()));
        items.add(UItem.asButton(BTN_ABOUT_COPY, R.drawable.msg_copy, getString(R.string.PengramAboutCopy)));
        items.add(UItem.asShadow(getString(R.string.PengramAboutCopyInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramResetHeader)));
        items.add(UItem.asButton(BTN_RESET_ALL, R.drawable.msg_reset, getString(R.string.PengramResetAll)).red());
        items.add(UItem.asShadow(getString(R.string.PengramResetAllInfo)));
    }

    /** строка «название — значение», по тапу значение уходит в буфер */
    private UItem aboutRow(int titleRes, CharSequence value) {
        final int id = BTN_ABOUT_ROW_BASE + aboutRowIndex++;
        aboutValues.put(id, value);
        return UItem.asButton(id, getString(titleRes), value);
    }

    private int crashKindTitle(int kind) {
        switch (kind) {
            case PengramAntiCrash.KIND_TABLE: return R.string.PengramCrashKindTable;
            case PengramAntiCrash.KIND_LAYOUT: return R.string.PengramCrashKindLayout;
            case PengramAntiCrash.KIND_ENTITIES: return R.string.PengramCrashKindEntities;
            case PengramAntiCrash.KIND_MESSAGE: return R.string.PengramCrashKindMessage;
            case PengramAntiCrash.KIND_DRAW: return R.string.PengramCrashKindDraw;
            default: return R.string.PengramCrashKindOther;
        }
    }

    private int crashKindIcon(int kind) {
        switch (kind) {
            case PengramAntiCrash.KIND_TABLE: return R.drawable.msg_block;
            case PengramAntiCrash.KIND_LAYOUT: return R.drawable.msg_policy;
            case PengramAntiCrash.KIND_ENTITIES: return R.drawable.msg_language;
            case PengramAntiCrash.KIND_MESSAGE: return R.drawable.msg_secret;
            case PengramAntiCrash.KIND_DRAW: return R.drawable.msg_info;
            default: return R.drawable.msg_retry;
        }
    }

    /** журнал атак: кто когда пытался уронить клиент и чем именно */
    private void showAntiCrashLog() {
        final int count = PengramAntiCrash.journalSize();
        if (count == 0) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.info,
                    getString(R.string.PengramAntiCrashLogEmpty)).show();
            return;
        }
        final android.content.Context context = getContext();
        final LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        final int padH = AndroidUtilities.dp(20);
        final int padV = AndroidUtilities.dp(10);
        final int accent = Theme.getColor(Theme.key_featuredStickers_addButton);
        final int textColor = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
        final int subColor = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2);
        final java.text.SimpleDateFormat fmt =
                new java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.getDefault());
        // свежие сверху
        for (int a = count - 1; a >= 0; --a) {
            final String entry = PengramAntiCrash.journalEntry(a);
            if (entry == null) {
                continue;
            }
            final int tab = entry.indexOf('\t');
            final String reason = tab >= 0 ? entry.substring(tab + 1) : entry;
            long when = 0;
            if (tab > 0) {
                try {
                    when = Long.parseLong(entry.substring(0, tab));
                } catch (Throwable ignore) {
                }
            }
            final int kind = PengramAntiCrash.kindOf(reason);

            final LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(padH, padV, padH, padV);
            final ImageView icon = new ImageView(context);
            icon.setImageResource(crashKindIcon(kind));
            icon.setColorFilter(new PorterDuffColorFilter(accent, PorterDuff.Mode.SRC_IN));
            row.addView(icon, LayoutHelper.createLinear(22, 22));
            final LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(LinearLayout.VERTICAL);
            final TextView title = new TextView(context);
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            title.setTypeface(AndroidUtilities.bold());
            title.setTextColor(textColor);
            title.setText(getString(crashKindTitle(kind)));
            texts.addView(title);
            final TextView sub = new TextView(context);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            sub.setTextColor(subColor);
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            sub.setText((when > 0 ? fmt.format(new java.util.Date(when)) + "  ·  " : "") + reason);
            texts.addView(sub);
            row.addView(texts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 14, 0, 0, 0));
            list.addView(row);
        }
        final ScrollView scroll = new ScrollView(context);
        scroll.addView(list, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
        new AlertDialog.Builder(context)
                .setTitle(getString(R.string.PengramAntiCrashLog))
                .setView(scroll)
                .setNegativeButton(getString(R.string.PengramAntiCrashLogClear), (dialog, which) -> {
                    PengramAntiCrash.clearJournal();
                    listView.adapter.update(true);
                })
                .setPositiveButton(getString(R.string.Close), null)
                .show();
    }

    /** чекбокс, завязанный на ключ в PengramConfig — чтобы не плодить константы */
    /** «12» или «12 · Последняя: table measure» — коротко о работе антикраша */
    private String antiCrashStats() {
        final int total = PengramAntiCrash.totalBlocked();
        final String last = PengramAntiCrash.lastReason();
        if (last == null) {
            return String.valueOf(total);
        }
        // В значении строки показываем тип последней атаки, а не её техническое
        // описание: оно бывает длиной в абзац и разъезжалось по экрану.
        // Подробности с текстом причины остались в «Журнале атак».
        final String kind = getString(crashKindTitle(PengramAntiCrash.kindOf(last)));
        return total + " · " + LocaleController.formatString(R.string.PengramAntiCrashLast, kind);
    }

    /** заголовок строки фильтра — ровный, без «поломанного» текста */
    private CharSequence zalgoTitle() {
        return getString(R.string.PengramZalgo);
    }

    /** а вот в подписи слово «Zalgo» показываем именно зальго — чтобы было видно, о чём речь */
    private CharSequence zalgoInfo() {
        return PengramConfig.zalgoWord(getString(R.string.PengramZalgoInfo), "Zalgo");
    }

    /** Основное — мелочи, которые влияют на весь клиент */
    private void fillGeneral(ArrayList<UItem> items) {
        items.add(UItem.asHeader(getString(R.string.PengramGeneralHeader)));
        items.add(checkInfo(PengramConfig.KEY_NO_ROUNDING, false, getString(R.string.PengramNoRounding), getString(R.string.PengramNoRoundingInfo)));
        items.add(checkInfo(PengramConfig.KEY_TIME_SECONDS, false, getString(R.string.PengramTimeSeconds), getString(R.string.PengramTimeSecondsInfo)));
        items.add(checkInfo(PengramConfig.KEY_VIBRATION, true, getString(R.string.PengramVibration), getString(R.string.PengramVibrationInfo)));
        items.add(checkInfo(PengramConfig.KEY_SHOW_ACCOUNTS_SETTINGS, false, getString(R.string.PengramShowAccountsSettings), getString(R.string.PengramShowAccountsSettingsInfo)));
        items.add(checkInfo(PengramConfig.KEY_ZALGO, false, zalgoTitle(), zalgoInfo()));
        items.add(checkInfo(PengramConfig.KEY_HIDE_SPONSORED, false, getString(R.string.PengramHideSponsored), getString(R.string.PengramHideSponsoredInfo)));
        items.add(UItem.asShadow(getString(R.string.PengramGeneralInfo)));

        // Имя устройства: сервер видит его в «Активных сеансах». Строка
        // уходит в initConnection, поэтому после смены нужен перезапуск —
        // для нового входа это происходит само собой.
        items.add(UItem.asHeader(getString(R.string.PengramDeviceHeader)));
        items.add(checkInfo(org.telegram.messenger.PengramDeviceName.KEY_ENABLED, false,
                getString(R.string.PengramDeviceSpoof), getString(R.string.PengramDeviceSpoofInfo)));
        if (org.telegram.messenger.PengramDeviceName.isEnabled()) {
            // Иконка строки — не безликий «девайс», а именно то устройство,
            // которое мы заявляем: Mac, Windows, iPhone, Android.
            items.add(UItem.asSettingsCell(BTN_DEVICE_MODEL,
                    org.telegram.messenger.PengramDeviceName.iconRes(),
                    getString(R.string.PengramDeviceModel),
                    org.telegram.messenger.PengramDeviceName.serverIdentity()));
            items.add(UItem.asSettingsCell(BTN_DEVICE_VERSION, R.drawable.msg_info,
                    getString(R.string.PengramDeviceVersion),
                    org.telegram.messenger.PengramDeviceName.resolveSystemVersion()));
            // бейдж сразу под обеими строками: видно, что именно увидят в сеансах
            items.add(UItem.asShadow(org.telegram.messenger.LocaleController.formatString(
                    R.string.PengramDeviceBadge,
                    org.telegram.messenger.PengramDeviceName.badgeSummary())));
            items.add(checkInfo(org.telegram.messenger.PengramDeviceName.KEY_VERSION_ENABLED, true,
                    getString(R.string.PengramDeviceVersionSpoof), getString(R.string.PengramDeviceVersionInfo)));
            items.add(UItem.asButton(BTN_DEVICE_RANDOM, R.drawable.msg_reset, getString(R.string.PengramDeviceRandom)));
            items.add(UItem.asButton(BTN_DEVICE_APPLY, R.drawable.msg_retry, getString(R.string.PengramDeviceApply)));
        }
        items.add(UItem.asShadow(getString(R.string.PengramDeviceInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramSystemHeader)));
        items.add(tgCheck(BTN_EXTRA_BASE + 30, getString(R.string.DirectShare), () -> SharedConfig.directShare, SharedConfig::toggleDirectShare));
        items.add(tgCheck(BTN_EXTRA_BASE + 31, getString(R.string.PengramSortContacts), () -> SharedConfig.sortContactsByName, SharedConfig::toggleSortContactsByName));
        items.add(tgCheck(BTN_EXTRA_BASE + 32, getString(R.string.PengramStickerOrder), () -> SharedConfig.updateStickersOrderOnSend, SharedConfig::toggleUpdateStickersOrderOnSend));
        items.add(UItem.asShadow(getString(R.string.PengramSystemInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramToolsHeader)));
        items.add(UItem.asButton(BTN_OPEN_BY_ID, R.drawable.msg_search, getString(R.string.PengramOpenById)));
        items.add(UItem.asShadow(getString(R.string.PengramIdSearchInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramBackupHeader)));
        items.add(check(PengramConfig.KEY_EXPORT_CHAT, false, getString(R.string.PengramExportChatSetting)));
        items.add(UItem.asSettingsCell(BTN_CFG_EXPORT, R.drawable.msg_shareout, getString(R.string.PengramBackupExport),
                LocaleController.formatString(R.string.PengramBackupCount, org.telegram.messenger.PengramBackup.countTransferable(false))));
        items.add(UItem.asSettingsCell(BTN_CFG_IMPORT, R.drawable.msg_download, getString(R.string.PengramBackupImport), null));
        items.add(UItem.asButton(BTN_CFG_RESET, R.drawable.msg_delete, getString(R.string.PengramBackupReset)).red());
        items.add(UItem.asShadow(getString(R.string.PengramBackupInfoFile)));

        // Выгрузка сессии — не настройка, а действие с полным доступом к
        // аккаунту, поэтому самой строки здесь нет: переключатель только
        // разрешает её в экране выхода, рядом с «Выйти из аккаунта».
        items.add(UItem.asHeader(getString(R.string.PengramLogoutHeader)));
        items.add(check(PengramConfig.KEY_SESSION_EXPORT, false, getString(R.string.PengramSessionExportSetting)));
        items.add(UItem.asShadow(getString(R.string.PengramSessionExportSettingInfo)));
    }

    /** универсальный выбор одного значения из списка — как родные диалоги Telegram */
    /** список моделей: реальная, популярные и «своё» */
    private void showDeviceModelPicker() {
        final String[] values = org.telegram.messenger.PengramDeviceName.PRESETS;
        final CharSequence[] options = new CharSequence[values.length + 1];
        final CharSequence[] subtitles = new CharSequence[values.length + 1];
        for (int a = 0; a < values.length; ++a) {
            options[a] = getString(org.telegram.messenger.PengramDeviceName.presetNameRes(a));
            // подпись = бейдж: тип устройства и версия, которые уйдут серверу
            final String model = a == org.telegram.messenger.PengramDeviceName.PRESET_REAL
                    ? org.telegram.messenger.PengramDeviceName.realDeviceModel() : values[a];
            final int kind = org.telegram.messenger.PengramDeviceName.kindOf(model);
            final String version = a == org.telegram.messenger.PengramDeviceName.PRESET_REAL
                    ? org.telegram.messenger.PengramDeviceName.realSystemVersion()
                    : org.telegram.messenger.PengramDeviceName.defaultVersionFor(kind);
            subtitles[a] = getString(org.telegram.messenger.PengramDeviceName.labelResForKind(kind))
                    + " \u00b7 " + version;
        }
        options[values.length] = getString(R.string.PengramDeviceCustom);
        subtitles[values.length] = null;
        final int current = org.telegram.messenger.PengramDeviceName.findPresetIndex();
        final int selected = current < 0 ? values.length : current;
        showChoicePicker(getString(R.string.PengramDeviceModel), options, subtitles, selected, value -> {
            if (value < values.length) {
                org.telegram.messenger.PengramDeviceName.setValue(values[value]);
                if (value == org.telegram.messenger.PengramDeviceName.PRESET_REAL) {
                    org.telegram.messenger.PengramDeviceName.setEnabled(false);
                }
                refreshRows();
                requestDeviceRestart();
            } else {
                showDeviceCustomDialog();
            }
        });
    }

    /**
     * Своё имя устройства: любая строка, а не только пресеты. Открывается и
     * последней строкой списка моделей, и долгим нажатием на саму строку.
     */
    private void showDeviceCustomDialog() {
        showTextDialog(getString(R.string.PengramDeviceCustomTitle),
                org.telegram.messenger.PengramDeviceName.getValue(),
                getString(R.string.PengramDeviceCustomHint),
                text -> {
                    final String clean = org.telegram.messenger.PengramDeviceName.sanitize(text);
                    if (clean.length() == 0) {
                        return;
                    }
                    org.telegram.messenger.PengramDeviceName.setValue(clean);
                    org.telegram.messenger.PengramDeviceName.setEnabled(true);
                    refreshRows();
                    requestDeviceRestart();
                });
    }

    /**
     * Версия системы. Список зависит от заявленного устройства: у iPhone не
     * бывает «SDK 34», а у Windows — «iOS 18». Плюс две крайние строки:
     * честная версия и своя.
     */
    private void showDeviceVersionPicker() {
        final int kind = org.telegram.messenger.PengramDeviceName.kind();
        final String[] versions = org.telegram.messenger.PengramDeviceName.versionsFor(kind);
        final CharSequence[] options = new CharSequence[versions.length + 2];
        for (int a = 0; a < versions.length; ++a) {
            options[a] = versions[a];
        }
        options[versions.length] = getString(R.string.PengramDeviceVersionReal);
        options[versions.length + 1] = getString(R.string.PengramDeviceCustom);
        final String current = org.telegram.messenger.PengramDeviceName.getVersionValue();
        int selected = versions.length;
        for (int a = 0; a < versions.length; ++a) {
            if (versions[a].equalsIgnoreCase(current)) {
                selected = a;
                break;
            }
        }
        if (!org.telegram.messenger.PengramDeviceName.isVersionSpoofEnabled()) {
            selected = versions.length;
        }
        showChoicePicker(getString(R.string.PengramDeviceVersion), options, selected, value -> {
            if (value < versions.length) {
                org.telegram.messenger.PengramDeviceName.setVersionValue(versions[value]);
                org.telegram.messenger.PengramDeviceName.setVersionSpoofEnabled(true);
                refreshRows();
                requestDeviceRestart();
            } else if (value == versions.length) {
                org.telegram.messenger.PengramDeviceName.setVersionSpoofEnabled(false);
                refreshRows();
                requestDeviceRestart();
            } else {
                showTextDialog(getString(R.string.PengramDeviceVersionCustomTitle),
                        org.telegram.messenger.PengramDeviceName.getVersionValue(),
                        getString(R.string.PengramDeviceVersionCustomHint),
                        text -> {
                            final String clean = org.telegram.messenger.PengramDeviceName.sanitize(text);
                            if (clean.length() == 0) {
                                return;
                            }
                            org.telegram.messenger.PengramDeviceName.setVersionValue(clean);
                            org.telegram.messenger.PengramDeviceName.setVersionSpoofEnabled(true);
                            refreshRows();
                            requestDeviceRestart();
                        });
            }
        });
    }

    /** Что сделать с настройками: отправить себе, сохранить файлом или скопировать текстом */
    private void exportSettings() {
        final Context context = getContext();
        if (context == null) {
            return;
        }
        final org.telegram.ui.ActionBar.BottomSheet.Builder builder =
                new org.telegram.ui.ActionBar.BottomSheet.Builder(context, false, getResourceProvider());
        builder.setTitle(getString(R.string.PengramBackupExport), true);
        builder.setItems(new CharSequence[]{
                getString(R.string.PengramBackupToSaved),
                getString(R.string.PengramBackupToFile),
                getString(R.string.PengramBackupToClipboard)
        }, new int[]{R.drawable.msg_saved, R.drawable.msg_shareout, R.drawable.msg_copy}, (dialog, which) -> {
            if (which == 2) {
                exportAsText();
            } else {
                askPasswordForExport((password, includeAiKeys) -> packAndDeliver(password, which == 0, includeAiKeys));
            }
        });
        builder.show();
    }

    private void exportAsText() {
        final String json = PengramConfig.exportToJson();
        if (json == null) {
            BulletinFactory.of(this).createErrorBulletin(getString(R.string.PengramBackupFailed)).show();
            return;
        }
        AndroidUtilities.addToClipboard(json);
        BulletinFactory.of(this).createCopyBulletin(getString(R.string.PengramBackupCopied)).show();
    }

    /** собрать .pen и либо отправить в Избранное, либо отдать системе «поделиться» */
    private void packAndDeliver(String password, boolean toSaved, boolean includeAiKeys) {
        // сборка файла (320 000 итераций PBKDF2) идёт в фоне — UI не замирает
        org.telegram.messenger.PengramBackup.packAsync(password, includeAiKeys, data -> {
            final java.io.File file = data == null ? null : org.telegram.messenger.PengramBackup.writeToCache(data);
        if (file == null) {
            BulletinFactory.of(this).createErrorBulletin(getString(R.string.PengramBackupFailed)).show();
            return;
        }
        if (toSaved) {
            final long selfId = getUserConfig().getClientUserId();
            org.telegram.messenger.SendMessagesHelper.prepareSendingDocument(getAccountInstance(),
                    file.getAbsolutePath(), file.getAbsolutePath(), null,
                    getString(R.string.PengramBackupCaption), "application/octet-stream",
                    selfId, null, null, null, null, null, true, 0, null, null, false);
            BulletinFactory.of(this).createSimpleBulletin(R.raw.saved_messages,
                    getString(R.string.PengramBackupSentToSaved)).show();
            return;
        }
        try {
            final android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_SEND);
            intent.setType("application/octet-stream");
            intent.putExtra(android.content.Intent.EXTRA_STREAM,
                    androidx.core.content.FileProvider.getUriForFile(getParentActivity(),
                            ApplicationLoader.getApplicationId() + ".provider", file));
            intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getParentActivity().startActivityForResult(android.content.Intent.createChooser(intent,
                    getString(R.string.PengramBackupToFile)), 500);
        } catch (Throwable e) {
            BulletinFactory.of(this).createErrorBulletin(getString(R.string.PengramBackupFailed)).show();
        }
        });
    }

    /** Импорт: файл .pen или текст из буфера */
    private void importSettings() {
        final Context context = getContext();
        if (context == null) {
            return;
        }
        final org.telegram.ui.ActionBar.BottomSheet.Builder builder =
                new org.telegram.ui.ActionBar.BottomSheet.Builder(context, false, getResourceProvider());
        builder.setTitle(getString(R.string.PengramBackupImport), true);
        builder.setItems(new CharSequence[]{
                getString(R.string.PengramBackupFromFile),
                getString(R.string.PengramBackupFromClipboard)
        }, new int[]{R.drawable.msg_download, R.drawable.msg_copy}, (dialog, which) -> {
            if (which == 0) {
                pickBackupFile();
            } else {
                importFromClipboard();
            }
        });
        builder.show();
    }

    /** системный выбор файла — так .pen открывается откуда угодно, хоть из Избранного */
    private void pickBackupFile() {
        if (getParentActivity() == null) {
            return;
        }
        try {
            final android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_GET_CONTENT);
            intent.setType("*/*");
            intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
            startActivityForResult(android.content.Intent.createChooser(intent,
                    getString(R.string.PengramBackupFromFile)), REQUEST_PICK_BACKUP);
        } catch (Throwable e) {
            BulletinFactory.of(this).createErrorBulletin(getString(R.string.PengramBackupFailed)).show();
        }
    }

    private void applyPickedBackup(byte[] bytes) {
        if (bytes == null || !org.telegram.messenger.PengramBackup.looksLikeBackup(bytes)) {
            BulletinFactory.of(this).createErrorBulletin(getString(R.string.PengramBackupNotPen)).show();
            return;
        }
        if (org.telegram.messenger.PengramBackup.needsPassword(bytes)) {
            askPassword(false, password -> applyBackup(bytes, password));
        } else {
            applyBackup(bytes, null);
        }
    }

    private void applyBackup(byte[] data, String password) {
        if (getParentActivity() == null) {
            return;
        }
        // ключ считается сотнями тысяч итераций — на UI-потоке это заморозка
        final AlertDialog progress = new AlertDialog(getParentActivity(), AlertDialog.ALERT_TYPE_SPINNER);
        progress.setCanCancel(false);
        progress.show();
        org.telegram.messenger.PengramBackup.unpackAsync(data, password, json -> {
            try {
                progress.dismiss();
            } catch (Throwable ignore) {
            }
            applyBackupJson(json);
        });
    }

    private void applyBackupJson(String json) {
        if (json == null) {
            BulletinFactory.of(this).createErrorBulletin(getString(R.string.PengramBackupWrongPassword)).show();
            return;
        }
        confirmBackupApply(json);
    }

    /** подтверждение импорта с предпросмотром: группы изменений, пропуски и
     *  замаскированные секреты; совпадение — без диалога */
    private void confirmBackupApply(String json) {
        if (getParentActivity() == null) {
            return;
        }
        final org.telegram.messenger.PengramConfig.ImportPreview preview =
                org.telegram.messenger.PengramConfig.importPreview(json);
        final int diff = preview.valid ? preview.changed + preview.aiChanged : -1;
        if (diff == 0) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                    getString(R.string.PengramBackupSameSettings)).show();
            return;
        }
        final AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(getString(R.string.PengramBackupImport));
        String message = getString(R.string.PengramBackupImportConfirm);
        if (diff > 0) {
            message = LocaleController.formatString(R.string.PengramBackupImportConfirmCount, diff);
            if (preview.aiChanged > 0) {
                message += "\n" + LocaleController.formatString(
                        R.string.PengramBackupImportAiChanged, preview.aiChanged);
            }
            if (preview.secretChanged) {
                message += "\n" + getString(R.string.PengramBackupImportSecretChanged);
            }
            if (preview.skipped > 0) {
                message += "\n" + LocaleController.formatString(
                        R.string.PengramBackupImportSkipped, preview.skipped);
            }
        }
        builder.setMessage(message);
        builder.setPositiveButton(getString(R.string.PengramBackupApply), (d, w) -> {
            if (org.telegram.messenger.PengramBackup.apply(json)) {
                afterSettingsReplaced(getString(R.string.PengramBackupImported));
            } else {
                BulletinFactory.of(this).createErrorBulletin(getString(R.string.PengramBackupFailed)).show();
            }
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void importFromClipboard() {
        final Context context = getContext();
        if (context == null) {
            return;
        }
        String clip = null;
        try {
            final android.content.ClipboardManager cm = (android.content.ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0) {
                final CharSequence text = cm.getPrimaryClip().getItemAt(0).coerceToText(context);
                clip = text == null ? null : text.toString();
            }
        } catch (Throwable ignore) {}
        if (clip == null || !clip.contains("pengram")) {
            BulletinFactory.of(this).createErrorBulletin(getString(R.string.PengramBackupNothing)).show();
            return;
        }
        confirmBackupApply(clip);
    }

    /** один и тот же диалог пароля на экспорт и импорт */
    private void askPassword(boolean creating, Utilities.Callback<String> whenDone) {
        final Context context = getContext();
        if (context == null || getParentActivity() == null) {
            return;
        }
        final EditTextBoldCursor field = new EditTextBoldCursor(context);
        field.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 16);
        field.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        field.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        field.setHint(getString(creating ? R.string.PengramBackupPasswordHint : R.string.PengramBackupPasswordEnter));
        field.setBackground(null);
        field.setSingleLine(true);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        field.setCursorColor(Theme.getColor(Theme.key_dialogTextBlack));
        field.setCursorWidth(1.5f);

        final android.widget.LinearLayout layout = new android.widget.LinearLayout(context);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        layout.addView(field, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44, 22, 4, 22, 0));

        final TextView hint = new TextView(context);
        hint.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 13);
        hint.setTextColor(Theme.getColor(Theme.key_dialogTextGray2));
        hint.setText(getString(creating ? R.string.PengramBackupPasswordInfo : R.string.PengramBackupPasswordInfoOpen));
        layout.addView(hint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 22, 10, 22, 4));

        final AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(getString(R.string.PengramBackupPasswordTitle));
        builder.setView(layout);
        builder.setPositiveButton(getString(creating ? R.string.PengramBackupSave : R.string.PengramBackupApply), (d, w) ->
                whenDone.run(field.getText() == null ? "" : field.getText().toString()));
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    /**
     * Диалог пароля на экспорт: ключи ИИ пишутся в файл только с паролем и
     * только по отдельной галочке — без пароля файл открывает встроенная фраза.
     */
    private void askPasswordForExport(Utilities.Callback2<String, Boolean> whenDone) {
        final Context context = getContext();
        if (context == null || getParentActivity() == null) {
            return;
        }
        final EditTextBoldCursor field = new EditTextBoldCursor(context);
        field.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 16);
        field.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        field.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        field.setHint(getString(R.string.PengramBackupPasswordHint));
        field.setBackground(null);
        field.setSingleLine(true);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        field.setCursorColor(Theme.getColor(Theme.key_dialogTextBlack));
        field.setCursorWidth(1.5f);

        final android.widget.CheckBox includeAiBox = new android.widget.CheckBox(context);
        includeAiBox.setText(getString(R.string.PengramBackupIncludeAiKeys));
        includeAiBox.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        includeAiBox.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 14);
        includeAiBox.setEnabled(false);
        field.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                final boolean hasPassword = s != null && s.toString().trim().length() > 0;
                includeAiBox.setEnabled(hasPassword);
                if (!hasPassword) {
                    includeAiBox.setChecked(false);
                }
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });

        final android.widget.LinearLayout layout = new android.widget.LinearLayout(context);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        layout.addView(field, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44, 22, 4, 22, 0));
        layout.addView(includeAiBox, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 22, 2, 22, 0));

        final TextView hint = new TextView(context);
        hint.setText(getString(R.string.PengramBackupIncludeAiKeysInfo));
        hint.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 13);
        hint.setTextColor(Theme.getColor(Theme.key_dialogTextGray2));
        layout.addView(hint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 22, 4, 22, 4));

        final AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(getString(R.string.PengramBackupPasswordTitle));
        builder.setView(layout);
        builder.setPositiveButton(getString(R.string.PengramBackupSave), (d, w) -> {
            final String password = field.getText() == null ? "" : field.getText().toString();
            final boolean includeAi = includeAiBox.isChecked() && password.trim().length() > 0;
            whenDone.run(password, includeAi);
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showOpenByIdDialog() {
        showTextDialog(getString(R.string.PengramOpenById), "", getString(R.string.PengramOpenByIdHint), getString(R.string.Open), this::openByQuery);
    }

    private void openByQuery(String query) {
        if (query == null) {
            return;
        }
        String q = query.trim();
        if (q.isEmpty()) {
            return;
        }
        // Старые ссылки t.me и обычные @имена остаются поддержаны; для числовых
        // ссылок/подписей используем общий строгий parser (ID:, tg://user?id=…).
        if (q.startsWith("http://") || q.startsWith("https://")) {
            final int slash = q.lastIndexOf('/');
            if (slash >= 0 && slash + 1 < q.length()) {
                q = q.substring(slash + 1);
            }
        }
        if (q.startsWith("@")) {
            q = q.substring(1);
        }
        final long dialogId = org.telegram.messenger.PengramPeerId.parseDialogId(q);
        if (dialogId == 0) {
            getMessagesController().openByUserName(q, this, 0);
            return;
        }
        resolveOpenById(dialogId, dialogId > 0);
    }

    /** Восстанавливает знакомого peer из памяти/БД прежде чем пытаться обратиться к сети. */
    private void resolveOpenById(long dialogId, boolean tryChatFallback) {
        org.telegram.messenger.PengramPeerId.resolve(currentAccount, dialogId, peer -> {
            if (peer instanceof TLRPC.User) {
                showPeerActions(((TLRPC.User) peer).id);
            } else if (peer instanceof TLRPC.Chat) {
                showPeerActions(-((TLRPC.Chat) peer).id);
            } else if (tryChatFallback) {
                // Положительные ID обычных групп в старых форматах тоже встречаются.
                resolveOpenById(-dialogId, false);
            } else if (getParentActivity() != null) {
                BulletinFactory.of(this).createErrorBulletin(getString(R.string.PengramOpenByIdNotFound)).show();
            }
        });
    }

    /** нашли человека или чат по ID — спрашиваем, куда идти: в переписку или в профиль */
    private void showPeerActions(long dialogId) {
        if (getParentActivity() == null) {
            presentFragment(ChatActivity.of(dialogId));
            return;
        }
        CharSequence name = null;
        if (dialogId > 0) {
            final TLRPC.User user = getMessagesController().getUser(dialogId);
            if (user != null) {
                name = UserObject.getUserName(user);
            }
        } else {
            final TLRPC.Chat chat = getMessagesController().getChat(-dialogId);
            if (chat != null) {
                name = chat.title;
            }
        }
        final AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
        builder.setTitle(TextUtils.isEmpty(name) ? getString(R.string.PengramOpenById) : name);
        builder.setMessage(PengramConfig.formatId(Math.abs(dialogId), dialogId < 0, false));
        builder.setPositiveButton(getString(R.string.PengramOpenChat), (d, w) -> presentFragment(ChatActivity.of(dialogId)));
        builder.setNegativeButton(getString(R.string.PengramOpenProfile), (d, w) -> {
            final Bundle args = new Bundle();
            if (dialogId > 0) {
                args.putLong("user_id", dialogId);
            } else {
                args.putLong("chat_id", -dialogId);
            }
            presentFragment(new ProfileActivity(args));
        });
        showDialog(builder.create());
    }

    /** короткое состояние обхода для строки настроек */
    private CharSequence bypassStateName() {
        switch (org.telegram.messenger.PengramBypass.getStatus()) {
            case org.telegram.messenger.PengramBypass.STATUS_PROXY: return getString(R.string.PengramBypassStateProxy);
            case org.telegram.messenger.PengramBypass.STATUS_SEARCHING: return getString(R.string.PengramBypassStateSearching);
            case org.telegram.messenger.PengramBypass.STATUS_FAILED: return getString(R.string.PengramBypassStateFailed);
            case org.telegram.messenger.PengramBypass.STATUS_DIRECT: return getString(R.string.PengramBypassStateDirect);
            default: return getString(R.string.PengramBypassStateOff);
        }
    }

    private void fillFreedom(ArrayList<UItem> items) {
        items.add(UItem.asHeader(getString(R.string.PengramBypass)));
        items.add(UItem.asSettingsCell(BTN_BYPASS, R.drawable.msg_language,
                getString(R.string.PengramBypass), bypassStateName()));
        items.add(UItem.asShadow(getString(R.string.PengramBypassInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramFreedomHeader)));
        items.add(UItem.asCheck(BTN_SCREENSHOTS, getString(R.string.PengramAllowScreenshots)).setChecked(PengramConfig.allowScreenshots));
        if (PengramConfig.allowScreenshots) {
            items.add(UItem.asCheck(BTN_NO_SS_NOTIFY, getString(R.string.PengramNoScreenshotNotify)).setChecked(PengramConfig.noScreenshotNotify));
        }
        items.add(UItem.asCheck(BTN_FORWARDS, getString(R.string.PengramAllowForwards)).setChecked(PengramConfig.allowForwards));
        items.add(UItem.asCheck(BTN_KEEP_ONCE, getString(R.string.PengramKeepOnce)).setChecked(PengramConfig.keepOnceMedia));
        items.add(UItem.asShadow(getString(R.string.PengramFreedomInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramAntiCrashHeader)));
        items.add(check(PengramConfig.KEY_ANTICRASH, true, getString(R.string.PengramAntiCrash)));
        if (PengramConfig.isAntiCrash()) {
            items.add(check(PengramConfig.KEY_ANTICRASH_MARK, true, getString(R.string.PengramAntiCrashMark)));
            items.add(check(PengramConfig.KEY_ANTICRASH_JOURNAL, false, getString(R.string.PengramAntiCrashJournalEnabled)));
            items.add(UItem.asSettingsCell(BTN_ANTICRASH_STATS, R.drawable.msg_policy,
                    getString(R.string.PengramAntiCrashStats), antiCrashStats()));
            if (PengramConfig.isAntiCrashJournalEnabled()) {
                items.add(UItem.asSettingsCell(BTN_ANTICRASH_LOG, R.drawable.msg_secret,
                        getString(R.string.PengramAntiCrashLog), String.valueOf(PengramAntiCrash.journalSize())));
            }
        }
        items.add(UItem.asShadow(getString(R.string.PengramAntiCrashInfo)));

        // отчёт о вылете: причина уходит в буфер обмена прямо в момент падения
        items.add(UItem.asHeader(getString(R.string.PengramCrashReports)));
        items.add(UItem.asCheck(BTN_CRASH_AUTOCOPY, getString(R.string.PengramCrashAutoCopy))
                .setChecked(org.telegram.messenger.PengramCrashReport.isCopyEnabled()));
        items.add(UItem.asSettingsCell(BTN_CRASH_REPORTS, R.drawable.msg_report,
                getString(R.string.PengramCrashReports),
                org.telegram.ui.Components.PengramCrashDialogs.summary()));
        items.add(UItem.asShadow(LocaleController.formatString(R.string.PengramCrashReportsInfo,
                String.valueOf(org.telegram.messenger.PengramCrashReport.LIMIT))));

        items.add(UItem.asHeader(getString(R.string.PengramAdsHeader)));
        items.add(UItem.asCheck(BTN_ADS, getString(R.string.PengramHideAds)).setChecked(PengramConfig.hideAds));
        items.add(UItem.asShadow(getString(R.string.PengramAdsInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramPremiumHeader)));
        items.add(UItem.asCheck(BTN_LOCAL_PREMIUM, getString(R.string.PengramLocalPremium)).setChecked(PengramConfig.localPremium));
        if (PengramConfig.localPremium) {
            items.add(check(PengramConfig.KEY_PREMIUM_STATUS, true, getString(R.string.PengramLocalPremiumStatus)));
        }
        items.add(UItem.asShadow(getString(R.string.PengramPremiumInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramBackgroundHeader)));
        int iconStyle = Math.max(0, Math.min(4, PengramConfig.getIntCached(
                org.telegram.messenger.PengramNotificationIcon.KEY, 0)));
        items.add(UItem.asSettingsCell(BTN_NOTIFICATION_ICON,
                org.telegram.messenger.PengramNotificationIcon.drawable(),
                getString(R.string.PengramNotificationIcon), getString(notificationIconNames[iconStyle])));
        items.add(check(PengramConfig.KEY_BACKGROUND_MODE, false, getString(R.string.PengramBackgroundMode)));
        if (PengramConfig.isBackgroundMode()) {
            items.add(check(PengramConfig.KEY_BACKGROUND_SILENT, true, getString(R.string.PengramBackgroundSilent)));
        }
        items.add(UItem.asShadow(getString(R.string.PengramBackgroundInfo)));
    }

    /** Пингвин — скины, жесты и всё, что с ним связано */
    private void fillPenguin(ArrayList<UItem> items) {
        if (headerView == null) {
            headerView = new PengramHeaderView(getContext());
        }
        // asFullyCustom, а не asCustom: custom-строка получает MATCH_PARENT по
        // высоте и растягивается на весь список, а шапка должна обнимать себя
        items.add(UItem.asFullyCustom(headerView));
        items.add(UItem.asShadow(getString(R.string.PengramPenguinInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramSkinsHeader)));
        final int skin = PengramConfig.getPenguinSkin();
        for (int a = 0; a < PengramConfig.SKIN_COUNT; ++a) {
            items.add(UItem.asRadio2(BTN_SKIN_BASE + a,
                    getString(PengramConfig.getPenguinSkinName(a)),
                    getString(skinDescription(a))).setChecked(skin == a));
        }
        items.add(UItem.asShadow(getString(R.string.PengramSkinsInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramPenguinHeader)));
        items.add(checkInfo(PengramConfig.KEY_PENGUIN_TIPS, true,
                getString(R.string.PengramPenguinTips), getString(R.string.PengramPenguinTipsInfo)));
        items.add(check(PengramConfig.KEY_PENGUIN_DANCE_MUSIC, true, getString(R.string.PengramPenguinDanceMusic)));
        items.add(check(PengramConfig.KEY_PENGUIN_SLEEP_GHOST, true, getString(R.string.PengramPenguinSleepGhost)));
        items.add(checkInfo(PengramConfig.KEY_PENGUIN_AUTO_SKIN, true,
                getString(R.string.PengramPenguinAutoSkin), getString(R.string.PengramPenguinAutoSkinInfo)));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.PengramPenguinSize)));
        items.add(UItem.asIntSlideView(
                1,
                70, PengramConfig.getPenguinSize(), 120,
                value -> value + "%",
                value -> {
                    PengramConfig.setPenguinSize(value);
                    // шапка масштабируется на лету — видно, что именно меняется
                    if (headerView != null) {
                        headerView.applySize();
                    }
                }
        ));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.PengramPenguinActionsHeader)));
        items.add(UItem.asButton(BTN_PENGUIN_FLIP, R.drawable.msg_reset, getString(R.string.PengramPenguinFlip)));
        items.add(UItem.asButton(BTN_PENGUIN_DANCE, R.drawable.msg_played, getString(R.string.PengramPenguinDance)));
        items.add(UItem.asButton(BTN_PENGUIN_STRAIGHTEN, R.drawable.msg_photo_rotate, getString(R.string.PengramPenguinStraighten)));
        items.add(UItem.asShadow(getString(R.string.PengramPenguinGesturesInfo)));
    }

    private int skinDescription(int skin) {
        switch (skin) {
            case PengramConfig.SKIN_SANTA: return R.string.PengramSkinSantaInfo;
            case PengramConfig.SKIN_SCARF: return R.string.PengramSkinScarfInfo;
            case PengramConfig.SKIN_CAP: return R.string.PengramSkinCapInfo;
            case PengramConfig.SKIN_GLASSES: return R.string.PengramSkinGlassesInfo;
            case PengramConfig.SKIN_CROWN: return R.string.PengramSkinCrownInfo;
            case PengramConfig.SKIN_HEADPHONES: return R.string.PengramSkinHeadphonesInfo;
            case PengramConfig.SKIN_BOWTIE: return R.string.PengramSkinBowtieInfo;
            case PengramConfig.SKIN_WIZARD: return R.string.PengramSkinWizardInfo;
            default: return R.string.PengramSkinNoneInfo;
        }
    }

    /** версия приложения — показывается под пингвином */
    private static String getAppVersion() {
        // В шапке — своя версия форка: именно её называют в баг-репортах.
        return "Pengram " + org.telegram.messenger.PengramVersion.shortLine();
    }

    @SuppressWarnings("unused")
    private static String getTelegramVersion() {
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

}