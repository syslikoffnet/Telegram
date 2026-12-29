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
 * Экран Pengram «Внешний вид»: пузыри, шрифты, вкладки, монетизация, вид удалённого.
 */
public class PengramAppearanceActivity extends PengramSectionActivity {

    public PengramAppearanceActivity(int section) {
        super(section);
    }

    public PengramAppearanceActivity(int section, int highlightRes) {
        super(section, highlightRes);
    }

    public PengramAppearanceActivity(int section, int highlightRes, int groupRes) {
        super(section, highlightRes, groupRes);
    }

    private org.telegram.ui.Cells.AppIconsSelectorCell appIconsCell;

    private org.telegram.ui.Components.PengramFontPreviewView fontPreview;

    @Override
    protected void fillSection(ArrayList<UItem> items) {
        switch (section) {
            case PengramSettingsActivity.SECTION_APPEARANCE: fillAppearance(items); break;
            default: break;
        }
    }

    @Override
    protected int onSectionSwitch(UItem item, View view) {
        boolean updateAll = false;
        switch (item.id) {
            case BTN_CYLINDER_JUICY_PRESET: {
                PengramConfig.applyJuicyCylinderPreset();
                updateList();
                BulletinFactory.of(this).createSimpleBulletin(R.raw.done, getString(R.string.PengramPresetAppliedToast)).show();
                return -1;
            }
            case BTN_GLASS_JUICY_PRESET: {
                PengramConfig.applyJuicyGlassPreset();
                // Включаем системную часть эффекта только там, где Android умеет
                // настоящую линзу; остальные настройки Pengram всё равно применяются.
                LiteMode.toggleFlag(LiteMode.FLAG_LIQUID_GLASS, android.os.Build.VERSION.SDK_INT >= 33);
                PengramConfig.setBool(expandedKey(GROUP_GLASS), true);
                org.telegram.ui.Components.PengramGlassSkin.notifyChanged();
                org.telegram.ui.MainTabsActivity.refreshPengramGlass();
                updateList();
                BulletinFactory.of(this).createSimpleBulletin(R.raw.done,
                        getString(R.string.PengramPresetAppliedToast)).show();
                return -1;
            }
            case BTN_DELETED_MARK:
                showMarkPicker(false);
                return -1;
            case BTN_EDITED_MARK:
                showMarkPicker(true);
                return -1;
            case BTN_QUICK_TILES:
                showQuickTilesPicker();
                return -1;
            case BTN_MONET_STRENGTH:
                showMonetStrengthPicker();
                return -1;
            case BTN_CHAT_ENTER_STYLE: {
                final CharSequence[] options = new CharSequence[]{
                        getString(R.string.PengramChatEnterStyleDepth),
                        getString(R.string.PengramChatEnterStyleZoom),
                        getString(R.string.PengramChatEnterStyleVertical),
                        getString(R.string.PengramChatEnterStyleWave)
                };
                showChoicePicker(getString(R.string.PengramChatEnterStyle), options,
                        PengramConfig.getChatEnterStyle(), value -> {
                            PengramConfig.setChatEnterStyle(value);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            }
            case BTN_CHECKMARK_STYLE: {
                final CharSequence[] options = new CharSequence[PengramConfig.CHECKMARK_STYLE_COUNT];
                for (int i = 0; i < options.length; i++) {
                    options[i] = getString(PengramConfig.getCheckmarkStyleName(i));
                }
                showChoicePicker(getString(R.string.PengramCheckmarkStyle), options,
                        PengramConfig.getCheckmarkStyle(), value -> {
                            PengramConfig.setCheckmarkStyle(value);
                            if (appearanceDialogPreview != null) appearanceDialogPreview.invalidate();
                            if (bubbleStudioPreview != null) bubbleStudioPreview.update();
                            if (previewMessages != null) previewMessages.update();
                            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
                            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload, true);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            }
            case BTN_ONLINE_BADGE_STYLE: {
                final CharSequence[] options = new CharSequence[PengramConfig.ONLINE_STYLE_COUNT];
                for (int i = 0; i < options.length; i++) {
                    options[i] = getString(PengramConfig.getOnlineBadgeStyleName(i));
                }
                showChoicePicker(getString(R.string.PengramOnlineBadgeStyle), options,
                        PengramConfig.getOnlineBadgeStyle(), value -> {
                            PengramConfig.setOnlineBadgeStyle(value);
                            if (appearanceDialogPreview != null) appearanceDialogPreview.invalidate();
                            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
                            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload, true);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            }
            case BTN_PARTICLE_MODE: {
                showChoicePicker(getString(R.string.PengramParticleType), particleNames(),
                        PengramConfig.getParticleMode(), value -> {
                            PengramConfig.setIntValue(PengramConfig.KEY_PARTICLE_MODE, value);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            }
            case BTN_TITLE_MODE: {
                final CharSequence[] options = new CharSequence[]{
                        getString(R.string.PengramTitleModeDefault),
                        "Pengram",
                        getString(R.string.PengramTitleChats),
                        getString(R.string.PengramTitleModeName),
                        getString(R.string.PengramTitleModeUsername),
                        getString(R.string.PengramTitleModeCustom)
                };
                showChoicePicker(getString(R.string.PengramTitleText), options, PengramConfig.getTitleMode(), value -> {
                    PengramConfig.setTitleMode(value);
                    if (value == PengramConfig.TITLE_MODE_CUSTOM && PengramConfig.getTitleCustom().isEmpty()) {
                        AndroidUtilities.runOnUIThread(this::showTitleCustomDialog, 220);
                    }
                });
                return -1;
            }
            case BTN_TITLE_CUSTOM:
                showTitleCustomDialog();
                return -1;
            case BTN_TABBAR_SIZE: {
                final int[] sizes = new int[]{80, 90, 100, 110, 120, 130};
                final CharSequence[] options = new CharSequence[sizes.length];
                int selected = 2;
                for (int a = 0; a < sizes.length; ++a) {
                    options[a] = sizes[a] + "%" + (sizes[a] == 100 ? " \u2014 " + getString(R.string.PengramTabBarDefault) : "");
                    if (sizes[a] == PengramConfig.getTabBarSize()) {
                        selected = a;
                    }
                }
                showChoicePicker(getString(R.string.PengramTabBarSize), options, selected, value -> {
                    PengramConfig.setTabBarSize(sizes[value]);
                    applyTabsSizeNow();
                });
                return -1;
            }
            case BTN_FONT_SIZE: {
                final int[] sizes = new int[]{12, 13, 14, 15, 16, 17, 18, 20, 22, 24, 26, 28, 30};
                final CharSequence[] options = new CharSequence[sizes.length];
                int selected = 4;
                for (int a = 0; a < sizes.length; ++a) {
                    options[a] = String.valueOf(sizes[a]);
                    if (sizes[a] == SharedConfig.fontSize) {
                        selected = a;
                    }
                }
                showChoicePicker(getString(R.string.TextSizeHeader), options, selected, value -> applyFontSize(sizes[value]));
                return -1;
            }
            case BTN_BUBBLE_RADIUS: {
                final int[] radii = new int[]{0, 2, 4, 6, 8, 10, 12, 14, 15, 16, 17};
                final CharSequence[] options = new CharSequence[radii.length];
                int selected = radii.length - 1;
                for (int a = 0; a < radii.length; ++a) {
                    options[a] = String.valueOf(radii[a]);
                    if (radii[a] == SharedConfig.bubbleRadius) {
                        selected = a;
                    }
                }
                showChoicePicker(getString(R.string.BubbleRadius), options, selected, value -> applyBubbleRadius(radii[value]));
                return -1;
            }
            case BTN_CONSTRUCTOR:
                presentFragment(new PengramConstructorActivity());
                return -1;
            case BTN_DELETE_EFFECT:
                presentFragment(new PengramDeleteEffectActivity());
                return -1;
            case BTN_TABLET_MODE: {
                showChoicePicker(getString(R.string.PengramTabletMode), new CharSequence[]{
                        getString(R.string.PengramTabletAuto), getString(R.string.PengramTabletOff),
                        getString(R.string.PengramTabletOn)
                }, SharedConfig.getTabletMode(), SharedConfig::setTabletMode);
                return -1;
            }
            case BTN_FONT_PICK:
                showFontPicker();
                break;
        }
        return updateAll ? 1 : 0;
    }

    @Override
    protected void onGenericToggled(UItem item, View view) {
            if (item.id == boolId(PengramConfig.KEY_TAB_CONTACTS) || item.id == boolId(PengramConfig.KEY_TAB_CALLS)
                    || item.id == boolId(PengramConfig.KEY_TAB_SETTINGS) || item.id == boolId(PengramConfig.KEY_TAB_PROFILE)) {
                applyTabsNow();
            }
    }

    private CharSequence quickTileName(int tile) {
        switch (tile) {
            case PengramConfig.QUICK_TILE_DELETED: return getString(R.string.PengramQuickSpy);
            case PengramConfig.QUICK_TILE_ADS: return getString(R.string.PengramQuickAds);
            case PengramConfig.QUICK_TILE_PREMIUM: return getString(R.string.PengramQuickPremium);
            case PengramConfig.QUICK_TILE_GHOST:
            default: return getString(R.string.PengramQuickGhost);
        }
    }

    /** подпись строки «Плитки на главном»: сколько выбрано */
    private CharSequence quickTilesValue() {
        final int count = PengramConfig.getQuickTilesCount();
        return count == 0 ? getString(R.string.PengramQuickTilesNone)
                : LocaleController.formatString(R.string.PengramQuickTilesCount, count, PengramConfig.QUICK_TILE_COUNT);
    }

    /** выбор плиток: несколько галочек в одном листе, применяем по кнопке */
    private void showQuickTilesPicker() {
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

    /** применить размер шрифта сообщений */
    private void applyFontSize(int size) {
        SharedConfig.fontSize = size;
        SharedConfig.fontSizeIsDefault = false;
        try {
            ApplicationLoader.applicationContext
                    .getSharedPreferences("mainconfig", Context.MODE_PRIVATE)
                    .edit().putInt("fons_size", size).commit();
            Theme.createCommonMessageResources();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload, true);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /** применить радиус углов пузырей */
    private void applyBubbleRadius(int radius) {
        SharedConfig.bubbleRadius = radius;
        try {
            MessagesController.getGlobalMainSettings().edit().putInt("bubbleRadius", radius).apply();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload, true);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private CharSequence monetStrengthName() {
        switch (org.telegram.messenger.PengramMonet.strength()) {
            case 0: return getString(R.string.PengramMonetStrengthCalm);
            case 2: return getString(R.string.PengramMonetStrengthVivid);
            default: return getString(R.string.PengramMonetStrengthNormal);
        }
    }

    /** выбор насыщенности системной палитры */
    private void showMonetStrengthPicker() {
        final CharSequence[] options = new CharSequence[]{
                getString(R.string.PengramMonetStrengthCalm),
                getString(R.string.PengramMonetStrengthNormal),
                getString(R.string.PengramMonetStrengthVivid)
        };
        showChoicePicker(getString(R.string.PengramMonetStrength), options,
                org.telegram.messenger.PengramMonet.strength(), value -> {
                    PengramConfig.setIntValue(org.telegram.messenger.PengramMonet.KEY_STRENGTH, value);
                    org.telegram.messenger.PengramMonet.update(getContext());
                    if (listView != null && listView.adapter != null) {
                        listView.adapter.update(true);
                    }
                    org.telegram.messenger.NotificationCenter.getGlobalInstance()
                            .postNotificationName(org.telegram.messenger.NotificationCenter.reloadInterface);
                });
    }

    /**
     * Выбор шрифта списком.
     *
     * Показываем только те семейства, которые на этом телефоне действительно
     * отличаются: системы без «casual» или «condensed» молча подменяют их
     * обычным sans-serif, и пункт-обманка раздражал бы больше, чем его
     * отсутствие.
     */
    private void showFontPicker() {
        final int[] fonts = org.telegram.messenger.PengramFonts.available();
        final CharSequence[] names = new CharSequence[fonts.length];
        int selected = 0;
        for (int a = 0; a < fonts.length; a++) {
            final android.text.SpannableString name =
                    new android.text.SpannableString(org.telegram.messenger.PengramFonts.name(fonts[a]));
            final android.graphics.Typeface typeface = org.telegram.messenger.PengramFonts.typeface(fonts[a]);
            if (typeface != null) {
                name.setSpan(new org.telegram.ui.Components.TypefaceSpan(typeface), 0, name.length(),
                        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            names[a] = name;
            if (fonts[a] == PengramConfig.appFont) {
                selected = a;
            }
        }
        showChoicePicker(getString(R.string.PengramFont), names, selected, value -> {
            PengramConfig.setAppFont(fonts[value]);
            if (fontPreview != null) {
                fontPreview.update();
            }
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
        });
    }

    private CharSequence markName(int mark) {
        final String text;
        switch (mark) {
            case PengramConfig.MARK_TRASH: text = getString(R.string.PengramMarkTrash); break;
            case PengramConfig.MARK_CROSS: text = getString(R.string.PengramMarkCross); break;
            case PengramConfig.MARK_EYE: text = getString(R.string.PengramMarkEye); break;
            case PengramConfig.MARK_FIRE: text = getString(R.string.PengramMarkFire); break;
            default: return getString(R.string.PengramMarkNone);
        }
        return withMarkIcon(text, PengramConfig.getMarkIcon(mark));
    }

    private CharSequence editedMarkName(int mark) {
        final String text;
        switch (mark) {
            case PengramConfig.MARK_EDIT_PENCIL: text = getString(R.string.PengramMarkPencil); break;
            case PengramConfig.MARK_EDIT_CLOCK: text = getString(R.string.PengramMarkClock); break;
            case PengramConfig.MARK_EDIT_DOT: text = getString(R.string.PengramMarkDot); break;
            case PengramConfig.MARK_EDIT_HIDDEN: return getString(R.string.PengramMarkEditHidden);
            default: return getString(R.string.PengramMarkEditStandard);
        }
        return withMarkIcon(text, PengramConfig.getEditedMarkIcon(mark));
    }

    /** дорисовываем к названию сам значок — чтобы выбор был наглядным */
    private CharSequence withMarkIcon(CharSequence text, int icon) {
        final Context context = getContext();
        if (icon == 0 || context == null) {
            return text;
        }
        final android.text.SpannableStringBuilder builder = new android.text.SpannableStringBuilder(text);
        builder.append("  \u200B");
        builder.setSpan(
                new org.telegram.ui.Components.PengramMarkSpan(context, icon, 1.05f, 0f),
                builder.length() - 1, builder.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        );
        return builder;
    }

    /** красивое меню выбора значка — как родное телеграмовское */
    private void showMarkPicker(boolean edited) {
        final Context context = getContext();
        if (context == null) {
            return;
        }
        final org.telegram.ui.ActionBar.BottomSheet.Builder builder =
                new org.telegram.ui.ActionBar.BottomSheet.Builder(context, false, getResourceProvider());
        builder.setTitle(getString(edited ? R.string.PengramEditedMarkTitle : R.string.PengramDeletedMarkTitle), true);

        final LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(LinearLayout.VERTICAL);
        final int count = 5;
        final org.telegram.ui.Cells.RadioColorCell[] cells = new org.telegram.ui.Cells.RadioColorCell[count];
        for (int a = 0; a < cells.length; ++a) {
            final int mark = a;
            cells[a] = new org.telegram.ui.Cells.RadioColorCell(context, getResourceProvider());
            cells[a].setPadding(dp(4), 0, dp(4), 0);
            cells[a].setCheckColor(Theme.getColor(Theme.key_radioBackground, getResourceProvider()), Theme.getColor(Theme.key_dialogRadioBackgroundChecked, getResourceProvider()));
            cells[a].setTextAndValue(edited ? editedMarkName(mark) : markName(mark),
                    (edited ? PengramConfig.getEditedMark() : PengramConfig.getDeletedMark()) == mark);
            cells[a].setBackground(Theme.getSelectorDrawable(false));
            cells[a].setOnClickListener(v -> {
                if (edited) {
                    PengramConfig.setEditedMark(mark);
                } else {
                    PengramConfig.setDeletedMark(mark);
                }
                for (int b = 0; b < cells.length; ++b) {
                    cells[b].setChecked(b == mark, true);
                }
                if (previewMessages != null) {
                    previewMessages.update();
                }
                if (listView != null && listView.adapter != null) {
                    listView.adapter.update(true);
                }
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        if (visibleDialog != null) {
                            visibleDialog.dismiss();
                        }
                    } catch (Throwable ignore) {}
                }, 180);
            });
            linearLayout.addView(cells[a], LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 50));
        }
        builder.setCustomView(linearLayout);
        showDialog(builder.create());
    }

    /** название режима заголовка */
    private CharSequence titleModeName(int mode) {
        switch (mode) {
            case PengramConfig.TITLE_MODE_PENGRAM: return "Pengram";
            case PengramConfig.TITLE_MODE_CHATS: return getString(R.string.PengramTitleChats);
            case PengramConfig.TITLE_MODE_NAME: return getString(R.string.PengramTitleModeName);
            case PengramConfig.TITLE_MODE_USERNAME: return getString(R.string.PengramTitleModeUsername);
            case PengramConfig.TITLE_MODE_CUSTOM: return getString(R.string.PengramTitleModeCustom);
            default: return getString(R.string.PengramTitleModeDefault);
        }
    }

    /** свой текст заголовка */
    private void showTitleCustomDialog() {
        showTextDialog(getString(R.string.PengramTitleCustom), PengramConfig.getTitleCustom(), "Pengram", value -> {
            PengramConfig.setTitleCustom(value == null ? "" : value.trim());
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
        });
    }


    /** Pengram: размер панели поменялся — пересобираем экран целиком */
    private void applyTabsSizeNow() {
        try {
            DialogsActivity.pengramApplyTabsSize();
            if (getParentLayout() == null) {
                return;
            }
            final java.util.List<org.telegram.ui.ActionBar.BaseFragment> stack = getParentLayout().getFragmentStack();
            for (int a = 0; a < stack.size(); ++a) {
                final org.telegram.ui.ActionBar.BaseFragment fragment = stack.get(a);
                if (fragment instanceof MainTabsActivity) {
                    ((MainTabsActivity) fragment).pengramRebuildTabs();
                }
            }
        } catch (Throwable ignore) {}
    }

    /** блоки бывшей секции «Кастомизация», переехавшие в «Оформление» */
    private void fillAppearanceDeletedLook(ArrayList<UItem> items) {
        items.add(UItem.asHeader(getString(R.string.PengramDeletedLookHeader)));
        items.add(UItem.asSettingsCell(BTN_DELETED_MARK, R.drawable.msg_delete, getString(R.string.PengramDeletedMark), markName(PengramConfig.getDeletedMark())));
        items.add(UItem.asSettingsCell(BTN_EDITED_MARK, R.drawable.msg_edit, getString(R.string.PengramEditedMark), editedMarkName(PengramConfig.getEditedMark())));
        items.add(check(PengramConfig.KEY_FADE_DELETED, true, getString(R.string.PengramFadeDeleted)));
        items.add(UItem.asShadow(getString(R.string.PengramDeletedLookInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramDeleteEffectHeader)));
        items.add(UItem.asSettingsCell(BTN_DELETE_EFFECT, R.drawable.msg_delete,
                getString(R.string.PengramDeleteEffect),
                getString(PengramConfig.getDeleteEffectName(PengramConfig.getDeleteEffect()))));
        if (PengramConfig.getDeleteEffect() != PengramConfig.DELETE_EFFECT_NONE) {
            items.add(check(PengramConfig.KEY_DELETE_EFFECT_INCOMING, true, getString(R.string.PengramDeleteEffectIncoming)));
        }
        items.add(UItem.asShadow(getString(R.string.PengramDeleteEffectIncomingInfo)));
    }

    private void fillAppearance(ArrayList<UItem> items) {
        if (appIconsCell == null && getContext() != null) {
            appIconsCell = new org.telegram.ui.Cells.AppIconsSelectorCell(getContext(), this, currentAccount);
        }
        if (appIconsCell != null) {
            items.add(UItem.asHeader(getString(R.string.AppIcon)));
            items.add(UItem.asCustom(appIconsCell, 104));
            items.add(UItem.asShadow(getString(R.string.PengramAppIconInfo)));
        }

        items.add(UItem.asHeader(getString(R.string.PengramMD3Header)));
        if (md3Preview == null && getContext() != null) {
            md3Preview = new org.telegram.ui.Components.PengramMD3PreviewView(getContext(), getResourceProvider());
        }
        if (md3Preview != null) {
            md3Preview.update();
            items.add(UItem.asCustom(md3Preview));
        }
        items.add(checkInfo(org.telegram.messenger.PengramMD3.KEY_ENABLED, false,
                getString(R.string.PengramMD3), getString(R.string.PengramMD3Subtitle)));
        // подробности прячем за «Настроить» — включённый режим не должен вываливать десяток строк
        if (org.telegram.messenger.PengramMD3.isEnabled()) {
            if (expanded(GROUP_MD3)) {
                items.add(subCheck(org.telegram.messenger.PengramMD3.KEY_DIALOGS, true, getString(R.string.PengramMD3Dialogs)));
                if (PengramConfig.getBool(org.telegram.messenger.PengramMD3.KEY_DIALOGS, true)) {
                    items.add(subCheck(org.telegram.messenger.PengramMD3.KEY_TONAL_UNREAD, true, getString(R.string.PengramMD3Tonal)));
                    items.add(subCheck(org.telegram.messenger.PengramMD3.KEY_NO_DIVIDERS, true, getString(R.string.PengramMD3NoDividers)));
                }
                items.add(subCheck(org.telegram.messenger.PengramMD3.KEY_SEARCH_BAR, true, getString(R.string.PengramMD3SearchBar)));
                if (PengramConfig.getBool(org.telegram.messenger.PengramMD3.KEY_SEARCH_BAR, true)) {
                    items.add(subCheck(org.telegram.messenger.PengramMD3.KEY_SEARCH_SHADOW, false, getString(R.string.PengramMD3SearchShadow)));
                }
                items.add(subCheck(org.telegram.messenger.PengramMD3.KEY_SHEETS, true, getString(R.string.PengramMD3Sheets)));
                items.add(subCheck(org.telegram.messenger.PengramMD3.KEY_ALERTS, true, getString(R.string.PengramMD3Alerts)));
                items.add(subCheck(org.telegram.messenger.PengramMD3.KEY_MENUS, true, getString(R.string.PengramMD3Menus)));
                items.add(subCheck(org.telegram.messenger.PengramMD3.KEY_SETTINGS, true, getString(R.string.PengramMD3Settings)));
                items.add(subCheck(org.telegram.messenger.PengramMD3.KEY_SCREENS, true, getString(R.string.PengramMD3Screens)));
                items.add(subCheck(org.telegram.messenger.PengramMD3.KEY_FAB, true, getString(R.string.PengramMD3Fab)));
            }
            items.add(moreButton(GROUP_MD3, getString(R.string.PengramMD3Tune)));
        }
        items.add(UItem.asShadow(getString(R.string.PengramMD3Info)));

        items.add(UItem.asHeader(getString(R.string.PengramMonetHeader)));
        if (org.telegram.messenger.PengramMonet.isSupported()) {
            items.add(checkInfo(org.telegram.messenger.PengramMonet.KEY_ENABLED, false,
                    getString(R.string.PengramMonet), getString(R.string.PengramMonetSubtitle)));
            if (org.telegram.messenger.PengramMonet.isEnabled()) {
                if (expanded(GROUP_MONET)) {
                    items.add(subCheck(org.telegram.messenger.PengramMonet.KEY_MESSAGES, true,
                            getString(R.string.PengramMonetMessages)));
                    items.add(UItem.asSettingsCell(BTN_MONET_STRENGTH, R.drawable.msg_colors,
                            getString(R.string.PengramMonetStrength), monetStrengthName()));
                }
                items.add(moreButton(GROUP_MONET, getString(R.string.PengramShowMore)));
            }
            items.add(UItem.asShadow(getString(R.string.PengramMonetInfo)));
        } else {
            items.add(UItem.asShadow(getString(R.string.PengramMonetUnsupported)));
        }

        items.add(UItem.asHeader(getString(R.string.PengramQuickTilesHeader)));
        items.add(UItem.asSettingsCell(BTN_QUICK_TILES, R.drawable.msg_customize,
                getString(R.string.PengramQuickTiles), quickTilesValue()));
        items.add(UItem.asShadow(getString(R.string.PengramQuickTilesInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramAppearanceHeader)));
        if (fontPreview == null && getContext() != null) {
            fontPreview = new org.telegram.ui.Components.PengramFontPreviewView(getContext());
            fontPreview.setOnChanged(() -> {
                if (listView != null && listView.adapter != null) {
                    listView.adapter.update(true);
                }
            });
        }
        if (fontPreview != null) {
            fontPreview.update();
            items.add(UItem.asCustom(fontPreview));
        }
        // Одна строка вместо столбика радиокнопок: шрифтов стало больше, а
        // места они занимать стали меньше — выбор живёт в списке, превью выше
        // показывает результат сразу.
        items.add(UItem.asSettingsCell(BTN_FONT_PICK, R.drawable.msg_customize,
                getString(R.string.PengramFont), fontName(PengramConfig.appFont)));
        // Preserve the older specialized constructor, but the root screen has
        // only one prominent editor entry: the unified interactive preview.
        items.add(sectionRow(BTN_CONSTRUCTOR, IconBackgroundColors.BLUE_DEEP, R.drawable.msg_photo_settings,
                getString(R.string.PengramConstructor), getString(R.string.PengramConstructorValue)));
        items.add(UItem.asShadow(getString(R.string.PengramAvatarShapeInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramStatusStylesHeader)));
        if (appearanceDialogPreview == null && getContext() != null) {
            appearanceDialogPreview = new org.telegram.ui.Components.PengramDialogPreviewView(getContext());
        }
        if (appearanceDialogPreview != null) {
            appearanceDialogPreview.invalidate();
            items.add(UItem.asCustom(appearanceDialogPreview));
        }
        items.add(UItem.asSettingsCell(BTN_CHECKMARK_STYLE, R.drawable.msg_seen,
                getString(R.string.PengramCheckmarkStyle),
                getString(PengramConfig.getCheckmarkStyleName(PengramConfig.getCheckmarkStyle()))));
        items.add(UItem.asSettingsCell(BTN_ONLINE_BADGE_STYLE, R.drawable.msg_contacts,
                getString(R.string.PengramOnlineBadgeStyle),
                getString(PengramConfig.getOnlineBadgeStyleName(PengramConfig.getOnlineBadgeStyle()))));
        items.add(UItem.asShadow(getString(R.string.PengramStatusStylesInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramTitleHeader)));
        items.add(UItem.asSettingsCell(BTN_TITLE_MODE, R.drawable.msg_edit, getString(R.string.PengramTitleText), titleModeName(PengramConfig.getTitleMode())));
        if (PengramConfig.getTitleMode() == PengramConfig.TITLE_MODE_CUSTOM) {
            items.add(UItem.asSettingsCell(BTN_TITLE_CUSTOM, R.drawable.msg_customize, getString(R.string.PengramTitleCustom),
                    PengramConfig.getTitleCustom().isEmpty() ? "Pengram" : PengramConfig.getTitleCustom()));
        }
        items.add(check(PengramConfig.KEY_TITLE_CENTER, false, getString(R.string.PengramTitleCenter)));
        items.add(checkInfo(PengramConfig.KEY_FORCE_SNOW, false, getString(R.string.PengramSnow), getString(R.string.PengramSnowInfo)));
        if (PengramConfig.isForcedSnow()) {
            items.add(moreButton(GROUP_SNOW, getString(R.string.PengramShowMore)));
            if (expanded(GROUP_SNOW)) {
                items.add(UItem.asSettingsCell(BTN_PARTICLE_MODE, R.drawable.msg_theme,
                        getString(R.string.PengramParticleType), particleNames()[PengramConfig.getParticleMode()]));
                if (PengramConfig.getParticleMode() == PengramConfig.PARTICLE_SUNWHEEL) {
                    items.add(UItem.asShadow(getString(R.string.PengramParticleSunwheelInfo)));
                } else if (PengramConfig.getParticleMode() == PengramConfig.PARTICLE_SOLAR_CROSS) {
                    items.add(UItem.asShadow(getString(R.string.PengramParticleSolarCrossInfo)));
                }
                items.add(UItem.asHeader(getString(R.string.PengramParticleCount)));
                items.add(UItem.asIntSlideView(1, 20, PengramConfig.getParticleCount(), 300,
                        value -> "" + value, value -> PengramConfig.setIntValue(PengramConfig.KEY_PARTICLE_COUNT, value)));
                items.add(UItem.asHeader(getString(R.string.PengramParticleOpacity)));
                items.add(UItem.asIntSlideView(1, 10, PengramConfig.getParticleAlpha(), 100,
                        value -> value + "%", value -> PengramConfig.setIntValue(PengramConfig.KEY_PARTICLE_ALPHA, value)));
                items.add(UItem.asHeader(getString(R.string.PengramParticleSpeed)));
                items.add(UItem.asIntSlideView(1, 2, Math.round(PengramConfig.getParticleSpeed() * 10), 30,
                        value -> String.format(java.util.Locale.ROOT, "%.1f×", value / 10f),
                        value -> PengramConfig.setIntValue(PengramConfig.KEY_PARTICLE_SPEED, value)));
                items.add(UItem.asHeader(getString(R.string.PengramParticleRotation)));
                items.add(UItem.asIntSlideView(1, 2, Math.round(PengramConfig.getParticleRotation() * 10), 30,
                        value -> String.format(java.util.Locale.ROOT, "%.1f×", value / 10f),
                        value -> PengramConfig.setIntValue(PengramConfig.KEY_PARTICLE_ROTATION, value)));
            }
        }

        items.add(UItem.asHeader(getString(R.string.PengramTabBarHeader)));
        items.add(UItem.asButton(BTN_GLASS_JUICY_PRESET, R.drawable.msg_customize,
                getString(R.string.PengramGlassJuicyPreset)));
        items.add(UItem.asSettingsCell(BTN_TABBAR_SIZE, R.drawable.msg_customize, getString(R.string.PengramTabBarSize), PengramConfig.getTabBarSize() + "%"));
        items.add(check(PengramConfig.KEY_TAB_GLASS, false, getString(R.string.PengramTabBarGlass)));
        items.add(check(PengramConfig.KEY_INPUT_GLASS, false, getString(R.string.PengramInputGlass)));
        items.add(check(PengramConfig.KEY_HEADER_GLASS, false, getString(R.string.PengramHeaderGlass)));
        items.add(check(PengramConfig.KEY_CHAT_HEADER_GLASS, true, getString(R.string.PengramChatHeaderGlass)));
        items.add(check(PengramConfig.KEY_MATERIAL_MOTION, true, getString(R.string.PengramMaterialMotion)));
        items.add(check(PengramConfig.KEY_CHAT_PINNED_GLASS, false, getString(R.string.PengramChatPinnedGlass)));
        if (PengramConfig.isSettingsSurfaceGlass() || PengramConfig.isTabBarLiquidGlass() || PengramConfig.isInputGlass()
                || PengramConfig.isChatListHeaderGlass() || PengramConfig.isChatHeaderGlass()
                || PengramConfig.isChatPinnedGlass()) {
            // Ползунки стекла раскрываются по требованию: включил эффект —
            // рядом появилась его тонкая настройка, выключил — не мешает.
            items.add(moreButton(GROUP_GLASS, getString(R.string.PengramGlassMore)));
            if (expanded(GROUP_GLASS)) {
                items.add(UItem.asHeader(getString(R.string.PengramGlassOpacity)));
                items.add(UItem.asIntSlideView(1, 20, PengramConfig.getGlassOpacity(), 90,
                        value -> value + "%",
                        value -> {
                            PengramConfig.setGlassOpacity(value);
                            org.telegram.ui.Components.PengramGlassSkin.notifyChanged();
                            org.telegram.ui.MainTabsActivity.refreshPengramGlass();
                        }));
                items.add(UItem.asHeader(getString(R.string.PengramGlassThickness)));
                items.add(UItem.asIntSlideView(1, 4, PengramConfig.getGlassThicknessDp(), 30,
                        value -> value + " dp",
                        value -> {
                            PengramConfig.setGlassThicknessDp(value);
                            org.telegram.ui.Components.PengramGlassSkin.notifyChanged();
                            org.telegram.ui.MainTabsActivity.refreshPengramGlass();
                        }));
                items.add(UItem.asHeader(getString(R.string.PengramGlassIntensity)));
                items.add(UItem.asIntSlideView(1, 0, PengramConfig.getGlassIntensity(), 150,
                        value -> value + "%",
                        value -> {
                            PengramConfig.setGlassIntensity(value);
                            org.telegram.ui.Components.PengramGlassSkin.notifyChanged();
                            org.telegram.ui.MainTabsActivity.refreshPengramGlass();
                        }));
                items.add(UItem.asHeader(getString(R.string.PengramGlassGlow)));
                items.add(UItem.asIntSlideView(1, 0, PengramConfig.getGlassGlow(), 150,
                        value -> value + "%",
                        value -> {
                            PengramConfig.setGlassGlow(value);
                            org.telegram.ui.Components.PengramGlassSkin.notifyChanged();
                            org.telegram.ui.MainTabsActivity.refreshPengramGlass();
                        }));
                items.add(checkInfo(PengramConfig.KEY_GLASS_SHEEN, true,
                        getString(R.string.PengramGlassSheen), getString(R.string.PengramGlassSheenInfo)));
                items.add(checkInfo(PengramConfig.KEY_GLASS_DRAG, true,
                        getString(R.string.PengramGlassDrag), getString(R.string.PengramGlassDragInfo)));
                items.add(checkInfo(PengramConfig.KEY_GLASS_RIM, true,
                        getString(R.string.PengramGlassRim), getString(R.string.PengramGlassRimInfo)));
            }
        }
        items.add(UItem.asShadow(getString(R.string.PengramTabBarInfo) + "\n\n"
                + getString(R.string.PengramTabBarGlassInfo) + "\n\n"
                + getString(R.string.PengramGlassSharedInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramTextHeader)));
        items.add(moreButton(GROUP_TEXT, getString(R.string.PengramShowMore)));
        if (expanded(GROUP_TEXT)) {
            items.add(UItem.asSettingsCell(BTN_FONT_SIZE, R.drawable.msg_customize, getString(R.string.TextSizeHeader), String.valueOf(SharedConfig.fontSize)));
            items.add(UItem.asSettingsCell(BTN_BUBBLE_RADIUS, R.drawable.msg_message, getString(R.string.BubbleRadius), String.valueOf(SharedConfig.bubbleRadius)));
            items.add(tgCheck(BTN_EXTRA_BASE + 1, getString(R.string.LargeEmoji), () -> SharedConfig.allowBigEmoji, SharedConfig::toggleBigEmoji));
            items.add(tgCheck(BTN_EXTRA_BASE + 2, getString(R.string.PengramSystemEmoji), () -> SharedConfig.useSystemEmoji, this::toggleSystemEmoji));
            items.add(tgCheck(BTN_EXTRA_BASE + 3, getString(R.string.LoopAnimatedStickers), SharedConfig::loopStickers, SharedConfig::toggleLoopStickers));
        }
        items.add(UItem.asShadow(null));

        // Secondary visual effects stay available without taking up the default screen.
        items.add(UItem.asHeader(getString(R.string.PengramEffectsHeader)));
        items.add(moreButton(GROUP_EFFECTS, getString(R.string.PengramShowMore)));
        if (expanded(GROUP_EFFECTS)) {
            items.add(liteCheck(BTN_EXTRA_BASE + 10, LiteMode.FLAG_ANIMATED_STICKERS_CHAT, getString(R.string.LiteOptionsStickers)));
            items.add(liteCheck(BTN_EXTRA_BASE + 11, LiteMode.FLAG_ANIMATED_EMOJI_CHAT, getString(R.string.LiteOptionsEmoji)));
            items.add(tgCheck(BTN_EXTRA_BASE + 18, getString(R.string.EnableAnimations), SharedConfig::animationsEnabled, this::toggleInterfaceAnimations));
            items.add(tgCheckInfo(BTN_EXTRA_BASE + 19, getString(R.string.PengramChatEnterAnim), getString(R.string.PengramChatEnterAnimInfo),
                    PengramConfig::isChatEnterAnim, () -> PengramConfig.setChatEnterAnim(!PengramConfig.isChatEnterAnim())));
            if (PengramConfig.isChatEnterAnim()) {
                items.add(UItem.asSettingsCell(BTN_CHAT_ENTER_STYLE, R.drawable.msg_customize,
                        getString(R.string.PengramChatEnterStyle), chatEnterStyleName()));
            }
            items.add(tgCheckInfo(BTN_EXTRA_BASE + 65, getString(R.string.PengramCylinderScroll), getString(R.string.PengramCylinderScrollInfo),
                    PengramConfig::isCylinderScroll, () -> {
                        PengramConfig.setCylinderScroll(!PengramConfig.isCylinderScroll());
                        if (listView != null && listView.adapter != null) {
                            listView.adapter.update(true);
                        }
                    }));
            if (PengramConfig.isCylinderScroll() || searchRevealGroups) {
                items.add(tgCheckInfo(BTN_EXTRA_BASE + 66, getString(R.string.PengramCylinderToBars), getString(R.string.PengramCylinderToBarsInfo),
                        PengramConfig::isCylinderScrollToBars, () -> PengramConfig.setCylinderScrollToBars(!PengramConfig.isCylinderScrollToBars())));
                items.add(UItem.asHeader(getString(R.string.PengramCylinderStrength)));
                items.add(UItem.asIntSlideView(1, 0, PengramConfig.getCylinderScrollStrength(), 100,
                        value -> value + "%",
                        value -> PengramConfig.setCylinderScrollStrength(value)));
                items.add(UItem.asButton(BTN_CYLINDER_JUICY_PRESET, R.drawable.msg_customize,
                        getString(R.string.PengramCylinderJuicyPreset)));
            }
            items.add(liteCheck(BTN_EXTRA_BASE + 12, LiteMode.FLAG_CHAT_BLUR, getString(R.string.PengramChatBlur)));
            items.add(liteCheck(BTN_EXTRA_BASE + 13, LiteMode.FLAG_CHAT_SPOILER, getString(R.string.PengramSpoilerEffect)));
            items.add(liteCheck(BTN_EXTRA_BASE + 14, LiteMode.FLAG_CHAT_THANOS, getString(R.string.PengramThanosEffect)));
            items.add(liteCheck(BTN_EXTRA_BASE + 15, LiteMode.FLAG_PARTICLES, getString(R.string.LiteOptionsParticles)));
            items.add(liteCheck(BTN_EXTRA_BASE + 16, LiteMode.FLAG_CALLS_ANIMATIONS, getString(R.string.LiteOptionsCalls)));
            items.add(liteCheck(BTN_EXTRA_BASE + 17, LiteMode.FLAG_CHAT_BACKGROUND, getString(R.string.PengramChatBackgroundAnim)));
        }
        items.add(UItem.asShadow(getString(R.string.PengramEffectsInfo)));

        // Всё, что про список чатов, собрано в «Чаты и кнопки → Интерфейс».
        // Здесь остаётся только то, что меняет приложение целиком.
        items.add(UItem.asHeader(getString(R.string.PengramInterfaceHeader)));
        items.add(UItem.asSettingsCell(BTN_TABLET_MODE, R.drawable.msg_customize,
                getString(R.string.PengramTabletMode), getString(new int[]{
                        R.string.PengramTabletAuto, R.string.PengramTabletOff, R.string.PengramTabletOn
                }[SharedConfig.getTabletMode()])));
        items.add(UItem.asShadow(getString(R.string.PengramInterfaceInfo)));
            fillAppearanceDeletedLook(items);
}

    private CharSequence chatEnterStyleName() {
        switch (PengramConfig.getChatEnterStyle()) {
            case PengramConfig.CHAT_ENTER_SPRING_ZOOM:
                return getString(R.string.PengramChatEnterStyleZoom);
            case PengramConfig.CHAT_ENTER_VERTICAL_FLOW:
                return getString(R.string.PengramChatEnterStyleVertical);
            case PengramConfig.CHAT_ENTER_BUBBLE_WAVE:
                return getString(R.string.PengramChatEnterStyleWave);
            case PengramConfig.CHAT_ENTER_DEPTH_CASCADE:
            default:
                return getString(R.string.PengramChatEnterStyleDepth);
        }
    }

    private CharSequence[] particleNames() {
        return new CharSequence[]{getString(R.string.PengramParticleSnow), getString(R.string.PengramParticleSakura),
                getString(R.string.PengramParticleMatrix), getString(R.string.PengramParticleRain),
                getString(R.string.PengramParticleLeaves), getString(R.string.PengramParticleSunwheel),
                getString(R.string.PengramParticleSolarCross)};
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
}
