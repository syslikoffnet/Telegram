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
 * Экраны Pengram про приватность: профиль, призрак (нечитаемость) и история.
 */
public class PengramPrivacyActivity extends PengramSectionActivity {

    public PengramPrivacyActivity(int section) {
        super(section);
    }

    public PengramPrivacyActivity(int section, int highlightRes) {
        super(section, highlightRes);
    }

    public PengramPrivacyActivity(int section, int highlightRes, int groupRes) {
        super(section, highlightRes, groupRes);
    }

    private static final int[] MEDIA_LIMITS = new int[]{0, 1024, 2048, 4096, 8192, 16384, 32768, 65536};

    /** UI-only disclosure state. Reopening the section always starts compact. */
    private boolean ghostExpanded;

    /** -1 edits the shared defaults, otherwise edits an account override. */
    private int spySelectedAccount = -1;

    private int ghostScopeAccount = -1;

    private static final int[] KEEP_DAYS = new int[]{0, 7, 30, 90, 365};

    @Override
    protected void fillSection(ArrayList<UItem> items) {
        switch (section) {
            case PengramSettingsActivity.SECTION_PROFILE: fillProfile(items); break;
            case PengramSettingsActivity.SECTION_GHOST: fillGhost(items); break;
            case PengramSettingsActivity.SECTION_HISTORY: fillHistory(items); break;
            default: break;
        }
    }

    @Override
    protected int onSectionSwitch(UItem item, View view) {
        boolean updateAll = false;
        switch (item.id) {
            case BTN_KEEP_DAYS:
                showKeepDaysPicker();
                return -1;
            case BTN_REG_STYLE_PICK: {
                final CharSequence[] options = new CharSequence[]{
                        getString(R.string.PengramRegStyleOff),
                        getString(R.string.PengramRegStyleDate),
                        getString(R.string.PengramRegStyleDateAge),
                        getString(R.string.PengramRegStyleAge),
                        getString(R.string.PengramRegStyleExact)
                };
                showChoicePicker(getString(R.string.PengramRegStyle), options, PengramConfig.getRegDateStyle(), value -> {
                    PengramConfig.setRegDateStyle(value);
                });
                return -1;
            }
            case BTN_REG_PLACE: {
                final int[] placeValues = new int[]{
                        PengramConfig.REG_PLACE_ROW,
                        PengramConfig.REG_PLACE_ICON,
                        PengramConfig.REG_PLACE_SUBTITLE
                };
                final CharSequence[] options = new CharSequence[]{
                        getString(R.string.PengramRegPlaceRow),
                        getString(R.string.PengramRegPlaceIcon),
                        getString(R.string.PengramRegPlaceSubtitle)
                };
                final int curPlace = PengramConfig.getRegDatePlace();
                int selectedIdx = 0;
                for (int i = 0; i < placeValues.length; i++) {
                    if (placeValues[i] == curPlace) {
                        selectedIdx = i;
                        break;
                    }
                }
                showChoicePicker(getString(R.string.PengramRegPlace), options, selectedIdx, idx -> {
                    if (idx >= 0 && idx < placeValues.length) {
                        PengramConfig.setRegDatePlace(placeValues[idx]);
                    }
                });
                return -1;
            }
            case BTN_REG_ICON: {
                final CharSequence[] options = new CharSequence[]{
                        getString(R.string.PengramRegIconCalendar),
                        getString(R.string.PengramRegIconClock),
                        getString(R.string.PengramRegIconCake),
                        getString(R.string.PengramRegIconStar),
                        getString(R.string.PengramRegIconInfo),
                        getString(R.string.PengramRegIconPenguin),
                        getString(R.string.PengramRegIconNone)
                };
                showChoicePicker(getString(R.string.PengramRegIcon), options, PengramConfig.getRegDateIcon(), value -> {
                    PengramConfig.setRegDateIcon(value);
                });
                return -1;
            }
            case BTN_MEDIA_LIMIT: {
                int selected = 0;
                final CharSequence[] options = new CharSequence[MEDIA_LIMITS.length];
                for (int a = 0; a < MEDIA_LIMITS.length; ++a) {
                    options[a] = mediaLimitName(MEDIA_LIMITS[a]);
                    if (MEDIA_LIMITS[a] == PengramConfig.getMediaMaxSizeMb()) {
                        selected = a;
                    }
                }
                showChoicePicker(getString(R.string.PengramMediaLimitHeader), options, selected, value -> {
                    PengramConfig.setMediaMaxSizeMb(MEDIA_LIMITS[value]);
                });
                return -1;
            }
            case BTN_PROFILE_HISTORY:
                presentFragment(new PengramProfileHistorySettingsActivity());
                return -1;
            case BTN_HIST_MAX: {
                final int[] limits = new int[]{2000, 10000, 20000, 50000, 0};
                final CharSequence[] options = new CharSequence[limits.length];
                int selected = 0;
                for (int a = 0; a < limits.length; ++a) {
                    options[a] = historyMaxName(limits[a]);
                    if (limits[a] == PengramConfig.getHistoryMaxEntries()) {
                        selected = a;
                    }
                }
                showChoicePicker(getString(R.string.PengramHistoryMax), options, selected, value -> {
                    PengramConfig.setHistoryMaxEntries(limits[value]);
                    PengramHistory.enforceEntryLimit();
                    if (listView != null && listView.adapter != null) listView.adapter.update(true);
                });
                return -1;
            }
            case BTN_GHOST_ACCOUNT:
                showAccountScopeSheet(ghostScopeAccount, account -> {
                    ghostScopeAccount = account;
                    updateList();
                });
                break;
            case BTN_GHOST_PROFILE:
                if (ghostScopeAccount >= 0) {
                    PengramConfig.setGhostProfile(ghostScopeAccount,
                            !PengramConfig.hasGhostProfile(ghostScopeAccount));
                    updateAll = true;
                }
                break;
            case BTN_GHOST_AUTO_OFFLINE:
            case BTN_GHOST_VOICE_READ:
            case BTN_GHOST_REACTIONS:
            case BTN_GHOST_READ_ON_REPLY:
            case BTN_GHOST_STORIES_WARN:
            case BTN_GHOST_SEND_DELAY: {
                final String ghostKey = ghostKeyForButton(item.id);
                if (ghostKey != null && ghostScopeAccount >= 0) {
                    final boolean nowValue = !ghostValue(ghostKey);
                    setGhostValue(ghostKey, nowValue);
                    if (view instanceof org.telegram.ui.Cells.CheckBoxCell) {
                        ((org.telegram.ui.Cells.CheckBoxCell) view).setChecked(nowValue, true);
                    } else if (view instanceof TextCheckCell) {
                        ((TextCheckCell) view).setChecked(nowValue);
                    }
                    updateAll = true;
                }
                break;
            }
            case BTN_SPY_ACCOUNT:
                showAccountScopeSheet(spySelectedAccount, account -> {
                    spySelectedAccount = account;
                    updateList();
                });
                break;
            case BTN_SPY_PROFILE:
                if (spySelectedAccount >= 0) {
                    PengramConfig.setSpyProfile(spySelectedAccount,
                            !PengramConfig.hasSpyProfile(spySelectedAccount));
                    updateAll = true;
                }
                break;
            case BTN_ID_FORMAT_PICK:
                showChoicePicker(getString(R.string.PengramIdFormatPicker), new CharSequence[]{
                        getString(R.string.PengramIdFormatHide),
                        getString(R.string.PengramIdFormatTelegram),
                        getString(R.string.PengramIdFormatBot)
                }, PengramConfig.getIdFormat(), PengramConfig::setIdFormat);
                return -1;
            case BTN_ID_PLACEMENT_PICK:
                showChoicePicker(getString(R.string.PengramIdPlacementPicker), new CharSequence[]{
                        getString(R.string.PengramIdStyleOff), getString(R.string.PengramIdStyleRow),
                        getString(R.string.PengramIdStyleRowDc), getString(R.string.PengramIdStyleInline)
                }, PengramConfig.getIdStyle(), PengramConfig::setIdStyle);
                return -1;
            case BTN_HIDE_PHONE:
                PengramConfig.toggleHidePhoneNumber();
                if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(PengramConfig.hidePhoneNumber);
                break;
            case BTN_SAVE_IN_BOTS:
                if (spySelectedAccount >= 0) {
                    PengramConfig.setSpyOption(spySelectedAccount, "saveInBots", !PengramConfig.isSavingInBots(spySelectedAccount));
                } else PengramConfig.toggleSaveInBots();
                updateAll = true;
                break;
            case BTN_SAVE_READ_DATE:
                if (spySelectedAccount >= 0) {
                    PengramConfig.setSpyOption(spySelectedAccount, "saveReadDate", !PengramConfig.isSavingReadDate(spySelectedAccount));
                } else PengramConfig.toggleSaveReadDate();
                updateAll = true;
                break;
            case BTN_SAVE_LAST_ONLINE:
                if (spySelectedAccount >= 0) {
                    PengramConfig.setSpyOption(spySelectedAccount, "saveLastOnline", !PengramConfig.isSavingLastOnline(spySelectedAccount));
                } else PengramConfig.toggleSaveLastOnline();
                updateAll = true;
                break;
            case BTN_MEDIA_CLEAR:
                PengramHistory.clearSavedMedia();
                updateAll = true;
                break;
            case BTN_GHOST:
                ghostExpanded = !ghostExpanded;
                if (view instanceof TextCheckCell2) {
                    ((TextCheckCell2) view).setChecked(PengramConfig.ghostMode);
                }
                updateAll = true;
                break;
            case BTN_HIDE_ONLINE: {
                final boolean nowOnline = !ghostValue("hideOnline");
                setGhostValue("hideOnline", nowOnline);
                if (view instanceof org.telegram.ui.Cells.CheckBoxCell) {
                    ((org.telegram.ui.Cells.CheckBoxCell) view).setChecked(nowOnline, true);
                } else if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(nowOnline);
                }
                updateAll = true;
                break;
            }
            case BTN_DONT_READ: {
                final boolean nowRead = !ghostValue("dontSendRead");
                setGhostValue("dontSendRead", nowRead);
                if (view instanceof org.telegram.ui.Cells.CheckBoxCell) {
                    ((org.telegram.ui.Cells.CheckBoxCell) view).setChecked(nowRead, true);
                } else if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(nowRead);
                }
                updateAll = true;
                break;
            }
            case BTN_DONT_TYPE: {
                final boolean nowType = !ghostValue("dontSendTyping");
                setGhostValue("dontSendTyping", nowType);
                if (view instanceof org.telegram.ui.Cells.CheckBoxCell) {
                    ((org.telegram.ui.Cells.CheckBoxCell) view).setChecked(nowType, true);
                } else if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(nowType);
                }
                updateAll = true;
                break;
            }
            case BTN_DONT_STORY: {
                final boolean nowStory = !ghostValue("dontSendStoryViews");
                setGhostValue("dontSendStoryViews", nowStory);
                if (view instanceof org.telegram.ui.Cells.CheckBoxCell) {
                    ((org.telegram.ui.Cells.CheckBoxCell) view).setChecked(nowStory, true);
                } else if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(nowStory);
                }
                updateAll = true;
                break;
            }
            case BTN_ID_COPY:
                PengramConfig.toggleCopyIdOnTap();
                if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(PengramConfig.copyIdOnTap);
                break;
            case BTN_HIST_MESSAGES:
                if (spySelectedAccount >= 0) {
                    PengramConfig.setSpyOption(spySelectedAccount, "saveMessages", !PengramConfig.isSavingMessages(spySelectedAccount));
                } else PengramConfig.toggleSaveMessages();
                updateAll = true;
                break;
            case BTN_HIST_DELETED:
                if (spySelectedAccount >= 0) {
                    PengramConfig.setSpyOption(spySelectedAccount, "saveDeleted", !PengramConfig.isSavingDeleted(spySelectedAccount));
                } else PengramConfig.toggleSaveDeleted();
                // метки и прозрачность читаются открытыми чатами — обновляем их сразу
                org.telegram.messenger.PengramHistory.notifyMarksChanged();
                updateAll = true;
                break;
            case BTN_HIST_EDITED:
                if (spySelectedAccount >= 0) {
                    PengramConfig.setSpyOption(spySelectedAccount, "saveEdited", !PengramConfig.isSavingEdited(spySelectedAccount));
                } else PengramConfig.toggleSaveEdited();
                updateAll = true;
                break;
            case BTN_HIST_EDITED_MEDIA:
                if (spySelectedAccount >= 0) {
                    PengramConfig.setSpyOption(spySelectedAccount, "saveEditedMedia",
                            !PengramConfig.getSpyOption(spySelectedAccount, "saveEditedMedia"));
                } else PengramConfig.toggleSaveEditedMedia();
                updateAll = true;
                break;
            case BTN_HIST_OUTGOING:
                if (spySelectedAccount >= 0) {
                    PengramConfig.setSpyOption(spySelectedAccount, "saveOutgoing2", !PengramConfig.isSavingOutgoing(spySelectedAccount));
                } else PengramConfig.toggleSaveOutgoing();
                updateAll = true;
                break;
            case BTN_MEDIA_SAVE:
                PengramConfig.toggleSaveDeletedMedia();
                updateAll = true;
                break;
            case BTN_MEDIA_FOLDER:
                showTextDialog(getString(R.string.PengramMediaFolder), PengramConfig.getMediaFolder(), PengramConfig.DEFAULT_MEDIA_FOLDER, value -> {
                    PengramConfig.setMediaFolder(value);
                    if (listView != null && listView.adapter != null) listView.adapter.update(true);
                });
                break;
            case BTN_MEDIA_PATTERN:
                showTextDialog(getString(R.string.PengramMediaPattern), PengramConfig.getMediaPattern(), getString(R.string.PengramMediaPatternHint), value -> {
                    PengramConfig.setMediaPattern(value);
                    if (listView != null && listView.adapter != null) listView.adapter.update(true);
                });
                break;
            case BTN_SHARE_PHONE_MODE:
                showSharePhonePicker();
                break;
            case BTN_HIST_CLEAR:
                if (getParentActivity() != null) {
                    AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
                    b.setTitle(getString(R.string.PengramHistoryClearTitle));
                    b.setMessage(getString(R.string.PengramHistoryClearAll));
                    b.setPositiveButton(getString(R.string.Delete), (d, w) -> {
                        PengramHistory.clear(currentAccount, 0);
                        if (listView != null && listView.adapter != null) listView.adapter.update(true);
                    });
                    b.setNegativeButton(getString(R.string.Cancel), null);
                    showDialog(b.create());
                }
                break;
            case PengramSettingsActivity.BTN_ORIGINAL_NAME:
                showOriginalNamePicker();
                return -1;
        }
        return updateAll ? 1 : 0;
    }

    @Override
    protected void onGenericToggled(UItem item, View view) {
        if (item.id == boolId(PengramConfig.KEY_HIDE_SHARE_PHONE_OPTION)) {
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
        }
            if (item.id == boolId(PengramConfig.KEY_LOCAL_VOICE_TRANSCRIPTION)
                    && PengramConfig.isLocalVoiceTranscription()) {
                pengramEnsureSpeechModels();
            }
        if (item.id == boolId(org.telegram.messenger.PengramLocalKeep.KEY_ENABLED)
                    || item.id == boolId(PengramConfig.KEY_DELETED_REPLY_QUOTE)
                    || item.id == boolId(PengramConfig.KEY_FADE_DELETED)) {
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
        }
    }

    private CharSequence sharePhoneModeName(int mode) {
        switch (mode) {
            case PengramConfig.SHARE_PHONE_ASK: return getString(R.string.PengramSharePhoneAsk);
            case PengramConfig.SHARE_PHONE_ALWAYS: return getString(R.string.PengramSharePhoneAlways);
            default: return getString(R.string.PengramSharePhoneNever);
        }
    }

    private void showSharePhonePicker() {
        final CharSequence[] options = new CharSequence[]{
                getString(R.string.PengramSharePhoneNever),
                getString(R.string.PengramSharePhoneAsk),
                getString(R.string.PengramSharePhoneAlways)
        };
        showChoicePicker(getString(R.string.PengramSharePhoneMode), options,
                PengramConfig.getSharePhoneMode(), value -> {
                    PengramConfig.setSharePhoneMode(value);
                    if (listView != null && listView.adapter != null) {
                        listView.adapter.update(true);
                    }
                });
    }

    /** «Кнопка скрыта» / «Кнопка видна» — чтобы было сразу понятно, что делает галочка */
    /** название формата даты регистрации */
    private CharSequence regStyleName(int style) {
        switch (style) {
            case PengramConfig.REG_STYLE_DATE: return getString(R.string.PengramRegStyleDate);
            case PengramConfig.REG_STYLE_DATE_AGE: return getString(R.string.PengramRegStyleDateAge);
            case PengramConfig.REG_STYLE_AGE: return getString(R.string.PengramRegStyleAge);
            case PengramConfig.REG_STYLE_EXACT: return getString(R.string.PengramRegStyleExact);
            default: return getString(R.string.PengramRegStyleOff);
        }
    }

    /** где показывать дату регистрации */
    private CharSequence regPlaceName(int place) {
        switch (place) {
            case PengramConfig.REG_PLACE_ICON: return getString(R.string.PengramRegPlaceIcon);
            case PengramConfig.REG_PLACE_SUBTITLE: return getString(R.string.PengramRegPlaceSubtitle);
            case PengramConfig.REG_PLACE_ROW:
            default: return getString(R.string.PengramRegPlaceRow);
        }
    }

    /** какой значок у даты регистрации */
    private CharSequence regIconName(int icon) {
        switch (icon) {
            case PengramConfig.REG_ICON_CLOCK: return getString(R.string.PengramRegIconClock);
            case PengramConfig.REG_ICON_CAKE: return getString(R.string.PengramRegIconCake);
            case PengramConfig.REG_ICON_STAR: return getString(R.string.PengramRegIconStar);
            case PengramConfig.REG_ICON_INFO: return getString(R.string.PengramRegIconInfo);
            case PengramConfig.REG_ICON_PENGUIN: return getString(R.string.PengramRegIconPenguin);
            case PengramConfig.REG_ICON_NONE: return getString(R.string.PengramRegIconNone);
            default: return getString(R.string.PengramRegIconCalendar);
        }
    }

    /** название лимита размера папки */
    private CharSequence mediaLimitName(int limitMb) {
        if (limitMb <= 0) {
            return getString(R.string.PengramMediaLimitOff);
        }
        return (limitMb / 1024) + " GB";
    }

    /** подпись к лимиту записей журнала */
    private CharSequence historyMaxName(int limit) {
        return limit <= 0 ? getString(R.string.PengramHistoryMaxUnlimited)
                : LocaleController.formatString(R.string.PengramHistoryMaxValue, limit);
    }

    /** короткая статистика под блоком хранилища */
    private CharSequence historyStatsText() {
        // размеры считаются в фоне, экран рисуется сразу и обновится сам
        final PengramHistory.Stats stats = PengramHistory.getStatsCached(this::refreshList);
        final StringBuilder sb = new StringBuilder();
        sb.append(LocaleController.formatString(R.string.PengramHistorySize, AndroidUtilities.formatFileSize(stats.databaseSize)));
        if (stats.mediaCount > 0) {
            sb.append('\n');
            sb.append(LocaleController.formatString(R.string.PengramHistoryMediaStats, stats.mediaCount,
                    AndroidUtilities.formatFileSize(stats.mediaSize)));
        }
        return sb.toString();
    }

    /** срок хранения сохранённых сообщений */
    private CharSequence keepDaysName(int days) {
        switch (days) {
            case 7: return getString(R.string.PengramKeepDays7);
            case 30: return getString(R.string.PengramKeepDays30);
            case 90: return getString(R.string.PengramKeepDays90);
            case 365: return getString(R.string.PengramKeepDays365);
            default: return getString(R.string.PengramKeepDaysForever);
        }
    }

    private void showKeepDaysPicker() {
        final CharSequence[] options = new CharSequence[KEEP_DAYS.length];
        int selected = 0;
        for (int a = 0; a < KEEP_DAYS.length; ++a) {
            options[a] = keepDaysName(KEEP_DAYS[a]);
            if (KEEP_DAYS[a] == PengramConfig.getHistoryKeepDays()) {
                selected = a;
            }
        }
        showChoicePicker(getString(R.string.PengramKeepDaysTitle), options, selected, index -> {
            PengramConfig.setHistoryKeepDays(KEEP_DAYS[index]);
            PengramHistory.autoCleanup();
        });
    }

    private void fillProfile(ArrayList<UItem> items) {
        if (previewView == null) {
            previewView = new ProfilePreviewView(getContext());
        }
        previewView.update();
        items.add(UItem.asCustom(previewView));
        items.add(UItem.asShadow(getString(R.string.PengramIdPreviewInfo)));

        // Единственное место выбора формата и размещения ID: две компактные
        // строки-пикера. Раньше те же выборы дублировались свёрнутым блоком
        // радиокнопок «показать ещё» — два источника правды на одном экране.
        items.add(UItem.asHeader(getString(R.string.PengramIdHeader)));
        final int format = PengramConfig.getIdFormat();
        items.add(UItem.asSettingsCell(BTN_ID_FORMAT_PICK, R.drawable.msg_info,
                getString(R.string.PengramIdFormatPicker), getString(format == PengramConfig.ID_FORMAT_HIDE
                        ? R.string.PengramIdFormatHide : format == PengramConfig.ID_FORMAT_BOT
                        ? R.string.PengramIdFormatBot : R.string.PengramIdFormatTelegram)));
        if (format != PengramConfig.ID_FORMAT_HIDE) {
            final int style = PengramConfig.getIdStyle();
            final int styleName = style == PengramConfig.ID_STYLE_ROW ? R.string.PengramIdStyleRow
                    : style == PengramConfig.ID_STYLE_ROW_DC ? R.string.PengramIdStyleRowDc
                    : style == PengramConfig.ID_STYLE_INLINE ? R.string.PengramIdStyleInline
                    : R.string.PengramIdStyleOff;
            items.add(UItem.asSettingsCell(BTN_ID_PLACEMENT_PICK, R.drawable.msg_openprofile,
                    getString(R.string.PengramIdPlacementPicker), getString(styleName)));
            if (style != PengramConfig.ID_STYLE_OFF) {
                items.add(UItem.asCheck(BTN_ID_COPY, getString(R.string.PengramIdCopyOnTap)).setChecked(PengramConfig.copyIdOnTap));
            }
        }
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.PengramOriginalNameHeader)));
        items.add(UItem.asSettingsCell(BTN_ORIGINAL_NAME, R.drawable.msg_contacts,
                getString(R.string.PengramOriginalName), originalNameModeName()));
        items.add(UItem.asShadow(getString(R.string.PengramOriginalNameInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramRegHeader)));
        items.add(UItem.asSettingsCell(BTN_REG_STYLE_PICK, R.drawable.msg_calendar2, getString(R.string.PengramRegStyle), regStyleName(PengramConfig.getRegDateStyle())));
        if (PengramConfig.isRegDateVisible()) {
            items.add(UItem.asSettingsCell(BTN_REG_PLACE, R.drawable.msg_customize, getString(R.string.PengramRegPlace), regPlaceName(PengramConfig.getRegDatePlace())));
            if (PengramConfig.getRegDatePlace() != PengramConfig.REG_PLACE_SUBTITLE) {
                items.add(UItem.asSettingsCell(BTN_REG_ICON, PengramConfig.getRegDateIconRes() == 0 ? R.drawable.msg_info : PengramConfig.getRegDateIconRes(),
                        getString(R.string.PengramRegIcon), regIconName(PengramConfig.getRegDateIcon())));
                items.add(checkInfo(PengramConfig.KEY_REG_TAP_TEXT, true, getString(R.string.PengramRegTapText), getString(R.string.PengramRegTapTextInfo)));
            }
        }
        items.add(UItem.asShadow(getString(R.string.PengramRegInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramPrivacyHeader)));
        items.add(UItem.asCheck(BTN_HIDE_PHONE, getString(R.string.PengramHidePhone)).setChecked(PengramConfig.hidePhoneNumber));
        // Две галочки про один и тот же номер («прятать опцию» и «включать заранее»)
        // заменены одним выбором из трёх состояний: так понятнее, что произойдёт.
        items.add(UItem.asSettingsCell(BTN_SHARE_PHONE_MODE, R.drawable.msg_secret,
                getString(R.string.PengramSharePhoneMode), sharePhoneModeName(PengramConfig.getSharePhoneMode())));
        items.add(UItem.asShadow(getString(R.string.PengramSharePhoneModeInfo)));
        items.add(UItem.asShadow(getString(R.string.PengramHidePhoneInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramProfileMusicHeader)));
        items.add(checkInfo(PengramConfig.KEY_CLASSIC_PROFILE_MUSIC, false,
                getString(R.string.PengramClassicProfileMusic),
                getString(R.string.PengramClassicProfileMusicInfo)));
        items.add(UItem.asShadow(null));
    }

    private void fillHistory(ArrayList<UItem> items) {
        if (spySelectedAccount >= 0 && !org.telegram.messenger.UserConfig.getInstance(spySelectedAccount).isClientActivated()) {
            spySelectedAccount = -1;
        }
        // то же превью, что в «Кастомизации», отдельным экземпляром: здесь оно
        // отвечает на вопрос «как будет выглядеть сохранённое»
        if (historyPreview == null && getContext() != null) {
            historyPreview = new org.telegram.ui.Components.PengramMessagePreviewView(getContext(), getResourceProvider());
        }
        if (historyPreview != null) {
            historyPreview.update();
            items.add(UItem.asCustom(historyPreview));
            items.add(UItem.asShadow(getString(R.string.PengramHistoryPreviewInfo)));
        }
        // Аккаунт сбора: компактная строка, тап открывает список аккаунтов.
        // «Все аккаунты» показывает общие настройки ниже, конкретный аккаунт —
        // свои собственные, если они включены (см. галочки под строкой).
        items.add(UItem.asHeader(getString(R.string.PengramSpyHeader)));
        items.add(UItem.asSettingsCell(BTN_SPY_ACCOUNT, R.drawable.msg_contacts,
                getString(R.string.PengramSpyAccount), accountScopeName(spySelectedAccount)));
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.PengramDeleteHeader)));
        items.add(check(PengramConfig.KEY_DELETE_FOR_PEER_DEFAULT, false,
                getString(R.string.PengramDeleteForPeerDefault)));
        items.add(UItem.asShadow(getString(R.string.PengramDeleteForPeerDefaultInfo)));
        if (spySelectedAccount >= 0) {
            final int account = spySelectedAccount;
            final boolean own = PengramConfig.hasSpyProfile(account);
            items.add(UItem.asCheck(BTN_SPY_PROFILE, getString(R.string.PengramSpyOwnSettings)).setChecked(own));
            if (!own) {
                // Не «свои»: только подсказка — общие настройки ниже остаются доступны.
                items.add(UItem.asShadow(getString(R.string.PengramSpyInherits)));
            } else {
            items.add(UItem.asHeader(getString(R.string.PengramHistoryHeader)));
            items.add(UItem.asCheck(BTN_HIST_MESSAGES, getString(R.string.PengramHistorySaveMessages))
                    .setChecked(PengramConfig.isSavingMessages(account)));
            items.add(UItem.asCheck(BTN_HIST_DELETED, getString(R.string.PengramHistorySaveDeleted))
                    .setChecked(PengramConfig.isSavingDeleted(account)));
            items.add(UItem.asCheck(BTN_HIST_EDITED, getString(R.string.PengramHistorySaveEdited))
                    .setChecked(PengramConfig.isSavingEdited(account)));
            if (PengramConfig.isSavingEdited(account)) {
                items.add(UItem.asCheck(BTN_HIST_EDITED_MEDIA, getString(R.string.PengramHistorySaveEditedMedia))
                        .setChecked(PengramConfig.getSpyOption(account, "saveEditedMedia")));
                items.add(UItem.asShadow(getString(R.string.PengramHistoryEditedMediaInfo)));
            }
            // «свои»/«боты» относятся только к журналу удалённых/изменённых:
            // полная история пишется целиком, включая свои сообщения.
            if (PengramConfig.isSavingDeleted(account) || PengramConfig.isSavingEdited(account)) {
                items.add(UItem.asCheck(BTN_HIST_OUTGOING, getString(R.string.PengramHistorySaveOutgoing))
                        .setChecked(PengramConfig.isSavingOutgoing(account)));
                items.add(UItem.asCheck(BTN_SAVE_IN_BOTS, getString(R.string.PengramSaveInBots))
                        .setChecked(PengramConfig.isSavingInBots(account)));
            }
            items.add(UItem.asHeader(getString(R.string.PengramTrackHeader)));
            items.add(UItem.asCheck(BTN_SAVE_READ_DATE, getString(R.string.PengramSaveReadDate))
                    .setChecked(PengramConfig.isSavingReadDate(account)));
            items.add(UItem.asCheck(BTN_SAVE_LAST_ONLINE, getString(R.string.PengramSaveLastOnline))
                    .setChecked(PengramConfig.isSavingLastOnline(account)));
            items.add(UItem.asShadow(getString(R.string.PengramSpyScopeInfo)));
            return;
            }
        }

        items.add(UItem.asHeader(getString(R.string.PengramHistoryHeader)));
        items.add(UItem.asCheck(BTN_HIST_MESSAGES, getString(R.string.PengramHistorySaveMessages)).setChecked(PengramConfig.saveMessages));
        items.add(UItem.asCheck(BTN_HIST_DELETED, getString(R.string.PengramHistorySaveDeleted)).setChecked(PengramConfig.saveDeleted));
        items.add(UItem.asCheck(BTN_HIST_EDITED, getString(R.string.PengramHistorySaveEdited)).setChecked(PengramConfig.saveEdited));
        if (PengramConfig.saveEdited) {
            items.add(UItem.asCheck(BTN_HIST_EDITED_MEDIA, getString(R.string.PengramHistorySaveEditedMedia))
                    .setChecked(PengramConfig.saveEditedMedia));
            items.add(UItem.asShadow(getString(R.string.PengramHistoryEditedMediaInfo)));
        }
        final boolean saving = PengramConfig.saveDeleted || PengramConfig.saveEdited;
        if (saving) {
            items.add(UItem.asCheck(BTN_HIST_OUTGOING, getString(R.string.PengramHistorySaveOutgoing))
                    .setChecked(PengramConfig.isSavingOutgoing()));
            items.add(check(PengramConfig.KEY_SAVE_FOR_MYSELF_SHOW, true, getString(R.string.PengramSaveForMyselfOption)));
            items.add(check(PengramConfig.KEY_SAVE_FOR_MYSELF_DEFAULT, false, getString(R.string.PengramSaveForMyselfDefault)));
            items.add(UItem.asCheck(BTN_SAVE_IN_BOTS, getString(R.string.PengramSaveInBots)).setChecked(PengramConfig.saveInBots));
        }
        items.add(UItem.asShadow(getString(R.string.PengramHistoryInfo2)));
        items.add(UItem.asHeader(getString(R.string.PengramTrackHeader)));
        items.add(UItem.asCheck(BTN_SAVE_READ_DATE, getString(R.string.PengramSaveReadDate)).setChecked(PengramConfig.saveReadDate));
        items.add(UItem.asCheck(BTN_SAVE_LAST_ONLINE, getString(R.string.PengramSaveLastOnline)).setChecked(PengramConfig.saveLastOnline));
        items.add(UItem.asShadow(getString(R.string.PengramTrackInfo)));

        // --- локальная копия --------------------------------------------------
        // Telegram стирает данные, как только сервер сказал «удалено» или
        // «сессия отозвана». Здесь это можно выключить.
        items.add(UItem.asHeader(getString(R.string.PengramLocalKeepHeader)));
        items.add(checkInfo(org.telegram.messenger.PengramLocalKeep.KEY_ENABLED, true,
                getString(R.string.PengramLocalKeep), getString(R.string.PengramLocalKeepInfo)));
        items.add(checkInfo(org.telegram.messenger.PengramLocalKeep.KEY_LEFT_CHATS, true,
                getString(R.string.PengramLocalKeepLeftChats), getString(R.string.PengramLocalKeepLeftChatsInfo)));
        items.add(checkInfo(org.telegram.messenger.PengramLocalKeep.KEY_UNAVAILABLE_CHATS, true,
                getString(R.string.PengramLocalKeepUnavailableChats), getString(R.string.PengramLocalKeepUnavailableChatsInfo)));


        items.add(moreButton(GROUP_SPY_ADVANCED, getString(R.string.PengramSpyMore)));
        if (expanded(GROUP_SPY_ADVANCED)) fillHistoryAdvanced(items);
    }

    private void fillHistoryAdvanced(ArrayList<UItem> items) {
        items.add(UItem.asHeader(getString(R.string.PengramProfileHistory)));
        items.add(UItem.asSettingsCell(BTN_PROFILE_HISTORY, R.drawable.msg_contacts,
                getString(R.string.PengramProfileHistory),
                onOff(org.telegram.messenger.PengramProfileHistory.enabled())));
        items.add(UItem.asShadow(getString(R.string.PengramProfileHistoryDisabledInfo)));

        if (PengramConfig.isKeepingDeletedInChat()) {
            items.add(UItem.asHeader(getString(R.string.PengramInChatHeader)));
            items.add(check(PengramConfig.KEY_DELETED_REPLY_QUOTE, true, getString(R.string.PengramDeletedReplyQuote)));
            if (PengramConfig.isDeletedReplyQuote()) {
                items.add(check(PengramConfig.KEY_DELETED_REPLY_SIGN, true, getString(R.string.PengramDeletedReplySign)));
            }
            items.add(UItem.asShadow(getString(PengramConfig.isDeletedReplyQuote()
                    ? R.string.PengramDeletedReplyInfo
                    : R.string.PengramKeepDeletedInfo)));
        }

        items.add(UItem.asHeader(getString(R.string.PengramHistoryStorage)));
        items.add(UItem.asSettingsCell(BTN_KEEP_DAYS, R.drawable.msg_autodelete, getString(R.string.PengramKeepDays), keepDaysName(PengramConfig.getHistoryKeepDays())));
        items.add(UItem.asSettingsCell(BTN_HIST_MAX, R.drawable.msg_limit_links, getString(R.string.PengramHistoryMax),
                historyMaxName(PengramConfig.getHistoryMaxEntries())));
        items.add(UItem.asButton(BTN_HIST_CLEAR, R.drawable.msg_delete, getString(R.string.PengramHistoryClearButton)).red());
        items.add(UItem.asShadow(historyStatsText()));

        if (PengramConfig.saveDeleted) {
            items.add(UItem.asHeader(getString(R.string.PengramMediaHeader)));
            items.add(UItem.asCheck(BTN_MEDIA_SAVE, getString(R.string.PengramMediaSave)).setChecked(PengramConfig.saveDeletedMedia));
            if (PengramConfig.saveDeletedMedia) {
                items.add(UItem.asButton(BTN_MEDIA_FOLDER, getString(R.string.PengramMediaFolder), PengramConfig.getMediaFolder()));
                items.add(UItem.asButton(BTN_MEDIA_PATTERN, getString(R.string.PengramMediaPattern), PengramConfig.getMediaPattern()));
                items.add(check(PengramConfig.KEY_MEDIA_GALLERY, false, getString(R.string.PengramMediaGallery)));
                if (expanded(GROUP_HISTORY_MEDIA)) {
                    items.add(UItem.asShadow(getString(PengramConfig.isMediaToGallery()
                            ? R.string.PengramMediaInfo : R.string.PengramMediaGalleryInfo)));

                    items.add(UItem.asHeader(getString(R.string.PengramMediaLimitHeader)));
                    items.add(UItem.asSettingsCell(BTN_MEDIA_LIMIT, R.drawable.msg_download, getString(R.string.PengramMediaLimitValue), mediaLimitName(PengramConfig.getMediaMaxSizeMb())));
                    items.add(UItem.asButton(BTN_MEDIA_CLEAR, R.drawable.msg_delete, getString(R.string.PengramMediaClear)).red());
                }
                items.add(moreButton(GROUP_HISTORY_MEDIA));
                items.add(UItem.asShadow(LocaleController.formatString(R.string.PengramMediaLimitInfo,
                            AndroidUtilities.formatFileSize(PengramHistory.getStatsCached(this::refreshList).mediaSize))));
            } else {
                items.add(UItem.asShadow(getString(R.string.PengramMediaInfo)));
            }
        }
    }

    /** Живая сводка призрака: что именно сейчас не видно другим. Пересобирается
     *  при каждом заходе в раздел и после любого переключателя. */
    private CharSequence ghostStatusText(boolean autoOffline, boolean voiceRead, boolean reactions) {
        if (!PengramConfig.ghostMode) {
            return getString(R.string.PengramGhostStatusOff);
        }
        final ArrayList<String> active = new ArrayList<>();
        if (PengramConfig.dontSendRead) {
            active.add(getString(R.string.PengramGhostHiddenRead));
        }
        if (PengramConfig.dontSendStoryViews) {
            active.add(getString(R.string.PengramGhostHiddenStories));
        }
        if (PengramConfig.hideOnline || autoOffline) {
            active.add(getString(R.string.PengramGhostHiddenOnline));
        }
        if (PengramConfig.dontSendTyping) {
            active.add(getString(R.string.PengramGhostHiddenTyping));
        }
        if (voiceRead) {
            active.add(getString(R.string.PengramGhostHiddenVoiceRead));
        }
        if (reactions) {
            active.add(getString(R.string.PengramGhostHiddenReactions));
        }
        if (active.isEmpty()) {
            return getString(R.string.PengramGhostStatusEmpty);
        }
        return LocaleController.formatString(R.string.PengramGhostStatusHidden, TextUtils.join(", ", active));
    }

    /** Значение тумблера призрака в текущем объёме: выбранный аккаунт или общий. */
    private boolean ghostValue(String key) {
        return ghostScopeAccount < 0
                ? PengramConfig.getGhostGlobalValue(key)
                : PengramConfig.getGhostOption(ghostScopeAccount, key);
    }

    private void setGhostValue(String key, boolean value) {
        if (ghostScopeAccount < 0) {
            PengramConfig.setGhostGlobalValue(key, value);
        } else {
            PengramConfig.setGhostOption(ghostScopeAccount, key, value);
        }
    }

    private static String ghostKeyForButton(int id) {
        switch (id) {
            case BTN_GHOST_AUTO_OFFLINE: return "autoOffline";
            case BTN_GHOST_VOICE_READ: return "dontSendVoiceRead";
            case BTN_GHOST_REACTIONS: return "dontSendReactions";
            case BTN_GHOST_READ_ON_REPLY: return "readOnReply";
            case BTN_GHOST_STORIES_WARN: return "storiesWarn";
            case BTN_GHOST_SEND_DELAY: return "sendDelay";
            default: return null;
        }
    }

    /** Подпись объёма настроек: имя аккаунта или «все аккаунты · общие». */
    private String accountScopeName(int account) {
        if (account < 0) {
            return getString(R.string.PengramSpyAllAccounts);
        }
        final TLRPC.User user = UserConfig.getInstance(account).getCurrentUser();
        if (user == null) {
            return getString(R.string.PengramSpyAllAccounts);
        }
        final String name = UserObject.getUserName(user);
        return TextUtils.isEmpty(name) ? getString(R.string.PengramSpyAllAccounts) : name;
    }

    /**
     * Список аккаунтов для выбора объёма настроек: сверху «все аккаунты»
     * (отдельная иконка и подпись — видно, что настройка общая), ниже каждый
     * аккаунт с аватаром; галочка отмечает текущий выбор.
     */
    private void showAccountScopeSheet(int selected, AccountScopeCallback callback) {
        final android.content.Context context = getContext();
        if (context == null) {
            return;
        }
        final android.widget.LinearLayout layout = new android.widget.LinearLayout(context);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        layout.setPadding(dp(8), dp(4), dp(8), dp(8));

        final AlertDialog[] holder = new AlertDialog[1];
        final Runnable dismiss = () -> {
            if (holder[0] != null) {
                holder[0].dismiss();
            }
        };

        layout.addView(accountScopeRow(context, null, getString(R.string.PengramSpyAllAccounts),
                getString(R.string.PengramGhostAllAccountsInfo), true,
                selected < 0, () -> {
                    dismiss.run();
                    callback.onAccountSelected(-1);
                }));

        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            if (!UserConfig.getInstance(account).isClientActivated()) {
                continue;
            }
            final int acc = account;
            final TLRPC.User user = UserConfig.getInstance(acc).getCurrentUser();
            if (user == null) {
                continue;
            }
            String subtitle = "";
            if (!TextUtils.isEmpty(user.username)) {
                subtitle = "@" + user.username;
            } else if (!TextUtils.isEmpty(user.phone)) {
                subtitle = "+" + user.phone;
            }
            layout.addView(accountScopeRow(context, acc, UserObject.getUserName(user), subtitle,
                    false, selected == acc, () -> {
                        dismiss.run();
                        callback.onAccountSelected(acc);
                    }));
        }

        final AlertDialog.Builder builder = new AlertDialog.Builder(context, getResourceProvider());
        builder.setTitle(getString(R.string.PengramGhostAccountTitle));
        builder.setView(layout);
        builder.setNegativeButton(getString(R.string.Cancel), null);
        holder[0] = builder.show();
    }

    private void fillGhost(ArrayList<UItem> items) {
        // Объём настроек: строка сверху сбоку — тап открывает список аккаунтов;
        // тумблеры ниже применяются к выбранному аккаунту или ко всем сразу.
        items.add(UItem.asSettingsCell(BTN_GHOST_ACCOUNT, R.drawable.msg_contacts,
                getString(R.string.PengramGhostAccountTitle), accountScopeName(ghostScopeAccount)));
        final boolean scoped = ghostScopeAccount >= 0;
        final boolean own = !scoped || PengramConfig.hasGhostProfile(ghostScopeAccount);
        final boolean autoOffline = ghostValue("autoOffline");
        final boolean voiceRead = ghostValue("dontSendVoiceRead");
        final boolean reactions = ghostValue("dontSendReactions");
        final int enabled = (ghostValue("dontSendRead") ? 1 : 0)
                + (ghostValue("dontSendStoryViews") ? 1 : 0)
                + (ghostValue("hideOnline") ? 1 : 0)
                + (ghostValue("dontSendTyping") ? 1 : 0)
                + (autoOffline ? 1 : 0)
                + (voiceRead ? 1 : 0)
                + (reactions ? 1 : 0);

        items.add(UItem.asHeader(getString(R.string.PengramGhostHeader)));
        if (scoped) {
            items.add(UItem.asCheck(BTN_GHOST_PROFILE, getString(R.string.PengramGhostOwnProfile)).setChecked(own));
            if (!own) {
                items.add(UItem.asShadow(getString(R.string.PengramGhostInherits)));
            }
        }
        items.add(
            UItem.asExpandableSwitch(BTN_GHOST, getString(R.string.PengramGhostMode), enabled + "/7")
                .setChecked(ghostValue("ghostMode"))
                .setEnabled(own)
                .setCollapsed(!ghostExpanded)
                .setClickCallback(v -> {
                    setGhostValue("ghostMode", !ghostValue("ghostMode"));
                    AndroidUtilities.vibrateCursor(v);
                    if (v instanceof TextCheckCell2) {
                        ((TextCheckCell2) v).setChecked(ghostValue("ghostMode"));
                    }
                    if (listView != null && listView.adapter != null) {
                        listView.adapter.update(true);
                    }
                })
        );
        items.add(UItem.asShadow(ghostStatusText(autoOffline, voiceRead, reactions)));
        if (ghostExpanded) {
            items.add(UItem.asRoundCheckbox(BTN_DONT_READ, getString(R.string.PengramGhostDontRead)).setChecked(ghostValue("dontSendRead")).setPad(1).setEnabled(own));
            items.add(UItem.asRoundCheckbox(BTN_DONT_STORY, getString(R.string.PengramGhostDontStory)).setChecked(ghostValue("dontSendStoryViews")).setPad(1).setEnabled(own));
            items.add(UItem.asRoundCheckbox(BTN_HIDE_ONLINE, getString(R.string.PengramGhostHideOnline)).setChecked(ghostValue("hideOnline")).setPad(1).setEnabled(own));
            items.add(UItem.asRoundCheckbox(BTN_DONT_TYPE, getString(R.string.PengramGhostDontType)).setChecked(ghostValue("dontSendTyping")).setPad(1).setEnabled(own));
            if (!scoped) {
                items.add(subCheck(PengramConfig.KEY_GHOST_AUTO_OFFLINE, true, getString(R.string.PengramGhostAutoOffline)));
                items.add(subCheck(PengramConfig.KEY_GHOST_DONT_SEND_VOICE_READ, true, getString(R.string.PengramGhostDontSendVoiceRead)));
                items.add(subCheck(PengramConfig.KEY_GHOST_DONT_SEND_REACTIONS, false, getString(R.string.PengramGhostDontSendReactions)));
            } else {
                items.add(UItem.asRoundCheckbox(BTN_GHOST_AUTO_OFFLINE, getString(R.string.PengramGhostAutoOffline)).setChecked(autoOffline).setPad(1).setEnabled(own));
                items.add(UItem.asRoundCheckbox(BTN_GHOST_VOICE_READ, getString(R.string.PengramGhostDontSendVoiceRead)).setChecked(voiceRead).setPad(1).setEnabled(own));
                items.add(UItem.asRoundCheckbox(BTN_GHOST_REACTIONS, getString(R.string.PengramGhostDontSendReactions)).setChecked(reactions).setPad(1).setEnabled(own));
            }
        }
        items.add(UItem.asShadow(getString(R.string.PengramGhostInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramGhostExtraHeader)));
        if (!scoped) {
            items.add(checkInfo(PengramConfig.KEY_GHOST_READ_ON_REPLY, true,
                    getString(R.string.PengramGhostReadOnReply),
                    getString(R.string.PengramGhostReadOnReplyInfo)));
            items.add(check(PengramConfig.KEY_GHOST_STORIES_WARN, false, getString(R.string.PengramGhostStoriesWarn)));
        } else {
            items.add(UItem.asCheck(BTN_GHOST_READ_ON_REPLY, getString(R.string.PengramGhostReadOnReply)).setChecked(ghostValue("readOnReply")).setEnabled(own));
            items.add(UItem.asShadow(getString(R.string.PengramGhostReadOnReplyInfo)));
            items.add(UItem.asCheck(BTN_GHOST_STORIES_WARN, getString(R.string.PengramGhostStoriesWarn)).setChecked(ghostValue("storiesWarn")).setEnabled(own));
        }
        if (!scoped) {
            items.add(checkInfo(PengramConfig.KEY_GHOST_SEND_DELAY, false, getString(R.string.PengramGhostSendDelay), getString(R.string.PengramGhostSendDelayInfo)));
        } else {
            items.add(UItem.asCheck(BTN_GHOST_SEND_DELAY, getString(R.string.PengramGhostSendDelay)).setChecked(ghostValue("sendDelay")).setEnabled(own));
            items.add(UItem.asShadow(getString(R.string.PengramGhostSendDelayInfo)));
        }
        items.add(UItem.asShadow(null));

    }

    /** Pengram: своя расшифровка включена — сразу качаем языковую модель и tinylid,
     *  чтобы первая же расшифровка не упиралась в «модели нет». */
    private void pengramEnsureSpeechModels() {
        final android.content.Context ctx = getContext();
        if (ctx == null) return;
        final android.content.Context app = ctx.getApplicationContext();
        new Thread(() -> {
            try {
                org.telegram.ui.Dictation.DictationLid.ensureForFile(app);
                final org.telegram.ui.Dictation.DictationAsr.Route route = org.telegram.ui.Dictation.DictationAsr.route(
                    org.telegram.ui.Dictation.DictationLanguages.collect(app, currentAccount, 0));
                if (route != null) {
                    org.telegram.ui.Dictation.DictationAsr.whenReady(route.model, true, ok -> {});
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }, "PengramSpeechPrefetch").start();
    }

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
}
