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
 * Экраны Pengram про текст и ссылки: платформы ссылок, помощник ссылок,
 * инструменты ввода, цитаты-картинки и эффекты печати.
 */
public class PengramTextActivity extends PengramSectionActivity {

    public PengramTextActivity(int section) {
        super(section);
    }

    public PengramTextActivity(int section, int highlightRes) {
        super(section, highlightRes);
    }

    public PengramTextActivity(int section, int highlightRes, int groupRes) {
        super(section, highlightRes, groupRes);
    }

    private org.telegram.ui.Components.PengramTypingPreviewView typingPreview;

    @Override
    protected void fillSection(ArrayList<UItem> items) {
        switch (section) {
            case PengramSettingsActivity.SECTION_LINK_PLATFORMS: fillLinkPlatforms(items); break;
            case PengramSettingsActivity.SECTION_LINK_ASSISTANT: fillLinkAssistant(items); break;
            case PengramSettingsActivity.SECTION_INPUT_TOOLS: fillInputTools(items); break;
            case PengramSettingsActivity.SECTION_QUOTES: fillQuotes(items); break;
            case PengramSettingsActivity.SECTION_TYPING: fillTyping(items); break;
            default: break;
        }
    }

    @Override
    protected int onSectionSwitch(UItem item, View view) {
        boolean updateAll = false;
        switch (item.id) {
            case BTN_TYPING_JUICY_PRESET: {
                PengramConfig.applyJuicyTypingPreset();
                if (typingPreview != null) typingPreview.update();
                updateList();
                BulletinFactory.of(this).createSimpleBulletin(R.raw.done, getString(R.string.PengramPresetAppliedToast)).show();
                return -1;
            }
            case BTN_INPUT_ANIMATION: {
                final CharSequence[] options = new CharSequence[PengramConfig.INPUT_ANIM_COUNT];
                final int[] names = {R.string.PengramInputAnimNone, R.string.PengramInputAnimFade, R.string.PengramInputAnimPop,
                        R.string.PengramInputAnimSlide, R.string.PengramInputAnimRise, R.string.PengramInputAnimBounce, R.string.PengramInputAnimShake};
                for (int i = 0; i < options.length; i++) options[i] = getString(names[i]);
                showChoicePicker(getString(R.string.PengramInputAnimation), options, PengramConfig.getInputAnimation(), value -> {
                    PengramConfig.setInputAnimation(value);
                    if (typingPreview != null) typingPreview.update();
                    updateList();
                });
                return -1;
            }
            case BTN_INPUT_ANIMATION_SPEED: {
                final CharSequence[] options = {getString(R.string.PengramInputSpeedFast), getString(R.string.PengramInputSpeedNormal), getString(R.string.PengramInputSpeedSmooth)};
                showChoicePicker(getString(R.string.PengramInputAnimationSpeed), options, PengramConfig.getInputAnimationSpeed(), value -> {
                    PengramConfig.setInputAnimationSpeed(value);
                    if (typingPreview != null) typingPreview.update();
                });
                return -1;
            }
            case BTN_INPUT_ANIMATION_INTENSITY: {
                final CharSequence[] options = {getString(R.string.PengramInputIntensitySoft), getString(R.string.PengramInputIntensityMedium), getString(R.string.PengramInputIntensityStrong)};
                showChoicePicker(getString(R.string.PengramInputAnimationIntensity), options, PengramConfig.getInputAnimationIntensity() - 1, value -> {
                    PengramConfig.setInputAnimationIntensity(value + 1);
                    if (typingPreview != null) typingPreview.update();
                });
                return -1;
            }
            case BTN_TYPING_DELETE_STYLE: {
                final CharSequence[] options = {getString(R.string.PengramTypingParticleDust), getString(R.string.PengramTypingParticleSparks),
                        getString(R.string.PengramTypingParticleSnow), getString(R.string.PengramTypingParticlePetals), getString(R.string.PengramTypingParticleLetters)};
                showChoicePicker(getString(R.string.PengramTypingDeleteStyle), options, PengramConfig.getTypingDeleteStyle(), value -> {
                    PengramConfig.setIntValue(PengramConfig.KEY_TYPING_DELETE_STYLE, value);
                    if (typingPreview != null) typingPreview.update();
                });
                return -1;
            }
            case BTN_SEND_STYLE:
                showSendStylePicker();
                return -1;
            case BTN_CALC_CURRENCY: {
                final String[] codes = PengramConfig.CALC_CURRENCY_CODES;
                final CharSequence[] options = new CharSequence[codes.length];
                final String current = PengramConfig.getCalcDefaultCurrencyPref();
                int selected = 0;
                for (int i = 0; i < codes.length; i++) {
                    options[i] = org.telegram.messenger.PengramCurrencyRates.displayLabelForPref(codes[i]);
                    if (codes[i].equalsIgnoreCase(current)) {
                        selected = i;
                    }
                }
                showChoicePicker(getString(R.string.PengramCalcDefaultCurrency), options,
                        selected, value -> {
                            if (value >= 0 && value < codes.length) {
                                PengramConfig.setCalcDefaultCurrencyPref(codes[value]);
                                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                            }
                        });
                return -1;
            }
            case BTN_CALC_ANGLE: {
                final CharSequence[] options = new CharSequence[]{
                        getString(R.string.PengramCalcAngleDegrees),
                        getString(R.string.PengramCalcAngleRadians)};
                showChoicePicker(getString(R.string.PengramCalcAngleUnit), options,
                        PengramConfig.isInlineAngleDegrees() ? 0 : 1, value -> {
                            PengramConfig.setInlineAngleDegrees(value == 0);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            }
            case BTN_CALC_REFRESH_RATES: {
                org.telegram.messenger.PengramCurrencyRates.refreshNow(currentAccount, ok -> {
                    if (listView != null && listView.adapter != null) {
                        listView.adapter.update(true);
                    }
                    BulletinFactory.of(PengramTextActivity.this)
                            .createSimpleBulletin(
                                    ok ? R.raw.ic_download : R.raw.error,
                                    getString(ok ? R.string.PengramCalcRatesUpdatedToast : R.string.PengramCalcRatesFailedToast))
                            .show();
                });
                if (listView != null && listView.adapter != null) {
                    listView.adapter.update(true);
                }
                return -1;
            }
            case BTN_WEB_SEARCH_PREFIX: {
                final String[] presets = PengramConfig.WEB_SEARCH_PRESET_PREFIXES;
                final CharSequence[] options = new CharSequence[]{
                        getString(R.string.PengramWebSearchPrefixDot),
                        getString(R.string.PengramWebSearchPrefixQuestion),
                        getString(R.string.PengramWebSearchPrefixDoubleQuestion),
                        getString(R.string.PengramWebSearchPrefixBang),
                        getString(R.string.PengramWebSearchPrefixSemicolon),
                        getString(R.string.PengramWebSearchPrefixCustom)
                };
                final String current = PengramConfig.getInlineWebSearchPrefix();
                int selected = presets.length;
                for (int i = 0; i < presets.length; i++) {
                    if (presets[i].equals(current)) {
                        selected = i;
                        break;
                    }
                }
                showChoicePicker(getString(R.string.PengramWebSearchPrefix), options, selected, value -> {
                    if (value >= 0 && value < presets.length) {
                        PengramConfig.setInlineWebSearchPrefix(presets[value]);
                        if (listView != null && listView.adapter != null) listView.adapter.update(true);
                    } else {
                        showCustomWebPrefixDialog();
                    }
                });
                return -1;
            }
            case BTN_WEB_SEARCH_ENGINE: {
                final CharSequence[] engines = new CharSequence[PengramConfig.WEB_ENGINE_COUNT];
                for (int i = 0; i < engines.length; i++) {
                    engines[i] = PengramConfig.getInlineWebSearchEngineName(i);
                }
                showChoicePicker(getString(R.string.PengramWebSearchEngine), engines,
                        PengramConfig.getInlineWebSearchEngine(), value -> {
                            PengramConfig.setInlineWebSearchEngine(value);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            }
            case BTN_LINK_PREVIEW_MODE:
                showChoicePicker(getString(R.string.PengramLinkPreviewMode), new CharSequence[]{
                        getString(R.string.PengramLinkPreviewOff),
                        getString(R.string.PengramLinkPreviewPhotos),
                        getString(R.string.PengramLinkPreviewVideos),
                        getString(R.string.PengramLinkPreviewAll)
                }, PengramConfig.getLinkPreviewMode(), value -> {
                    PengramConfig.setLinkPreviewMode(value);
                    updateList();
                });
                return -1;
            case BTN_LINK_PHOTO_STITCH:
                showChoicePicker(getString(R.string.PengramLinkPhotoStitchMode), new CharSequence[]{
                        getString(R.string.PengramLinkStitchNever),
                        getString(R.string.PengramLinkStitchAlways),
                        getString(R.string.PengramLinkStitchAsk)
                }, PengramConfig.getLinkPhotoStitchMode(), value -> {
                    PengramConfig.setLinkPhotoStitchMode(value);
                    updateList();
                });
                return -1;
            case BTN_LINK_FALLBACK_MODE:
                showChoicePicker(getString(R.string.PengramLinkFallbackMode), new CharSequence[]{
                        getString(R.string.PengramLinkFallbackNone),
                        getString(R.string.PengramLinkFallbackSend),
                        getString(R.string.PengramLinkFallbackAsk)
                }, PengramConfig.getLinkFallbackMode(), value -> {
                    PengramConfig.setLinkFallbackMode(value);
                    updateList();
                });
                return -1;
            case BTN_LINK_CAPTION_MODE:
                showChoicePicker(getString(R.string.PengramLinkCaptionMode), new CharSequence[]{
                        getString(R.string.PengramLinkCaptionFull),
                        getString(R.string.PengramLinkCaptionAuthor),
                        getString(R.string.PengramLinkCaptionNone)
                }, PengramConfig.getLinkCaptionMode(), value -> {
                    PengramConfig.setLinkCaptionMode(value);
                    updateList();
                });
                return -1;
            case BTN_LINK_QUALITY_MODE:
                showChoicePicker(getString(R.string.PengramLinkQualityMode), new CharSequence[]{
                        getString(R.string.PengramLinkQualityAuto1080),
                        getString(R.string.PengramLinkQualitySaver720),
                        getString(R.string.PengramLinkQualityMax)
                }, PengramConfig.getLinkQualityMode(), value -> {
                    PengramConfig.setLinkQualityMode(value);
                    updateList();
                });
                return -1;
            case BTN_LINK_DEFAULT_FORMAT:
                showChoicePicker(getString(R.string.PengramLinkDefaultFormat), new CharSequence[]{
                        getString(R.string.PengramLinkFormatVideo),
                        getString(R.string.PengramLinkFormatAudio)
                }, PengramConfig.getLinkDefaultFormat(), value -> {
                    PengramConfig.setLinkDefaultFormat(value);
                    updateList();
                });
                return -1;
            case BTN_QUOTE_RESET_APPEARANCE:
                PengramConfig.setIntValue(org.telegram.ui.Components.PengramQuoteMaker.KEY_BACKGROUND, 0);
                PengramConfig.setBool(org.telegram.ui.Components.PengramQuoteMaker.KEY_THEME_STYLE, true);
                PengramConfig.setBool(org.telegram.ui.Components.PengramQuoteMaker.KEY_DARK, false);
                PengramConfig.setIntValue(org.telegram.ui.Components.PengramQuoteMaker.KEY_PADDING, 24);
                PengramConfig.setIntValue(org.telegram.ui.Components.PengramQuoteMaker.KEY_RADIUS, 28);
                PengramConfig.setIntValue(org.telegram.ui.Components.PengramQuoteMaker.KEY_AVATAR_LAYOUT, 0);
                PengramConfig.setIntValue(org.telegram.ui.Components.PengramQuoteMaker.KEY_AVATAR_SIZE, 28);
                PengramConfig.setIntValue(org.telegram.ui.Components.PengramQuoteMaker.KEY_AVATAR_GAP, 9);
                PengramConfig.setBool(org.telegram.ui.Components.PengramQuoteMaker.KEY_AVATAR_ROUNDED, false);
                PengramConfig.setBool(org.telegram.ui.Components.PengramQuoteMaker.KEY_BUBBLE_TAIL, true);
                PengramConfig.setBool(org.telegram.ui.Components.PengramQuoteMaker.KEY_PEER_NAME_COLOR, true);
                PengramConfig.setBool(org.telegram.ui.Components.PengramQuoteMaker.KEY_ALIGN_OUTGOING, false);
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                return -1;
            case BTN_QUOTE_AVATAR_LAYOUT:
                showChoicePicker(getString(R.string.PengramQuoteAvatarLayout),
                        getContext().getResources().getStringArray(R.array.pengram_quote_avatar_layouts),
                        PengramConfig.getIntCached(org.telegram.ui.Components.PengramQuoteMaker.KEY_AVATAR_LAYOUT, 0), value -> {
                            PengramConfig.setIntValue(org.telegram.ui.Components.PengramQuoteMaker.KEY_AVATAR_LAYOUT, value);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            case BTN_QUOTE_ACTION_MODE:
                showChoicePicker(getString(R.string.PengramQuoteTapAction), new CharSequence[]{
                        getString(R.string.PengramQuoteTapPreview),
                        getString(R.string.PengramQuoteTapSend),
                        getString(R.string.PengramQuoteTapSticker)
                }, PengramConfig.getIntCached(org.telegram.ui.Components.PengramQuoteMaker.KEY_ACTION_MODE, 0),
                        value -> {
                            PengramConfig.setIntValue(org.telegram.ui.Components.PengramQuoteMaker.KEY_ACTION_MODE, value);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            case BTN_QUOTE_STYLE:
                final String[] quoteStyles = getContext().getResources().getStringArray(R.array.pengram_quote_styles);
                new AlertDialog.Builder(getContext(), getResourceProvider())
                        .setTitle(getString(R.string.PengramQuoteAccent))
                        .setItems(quoteStyles, (dialog, which) -> {
                            PengramConfig.setBool(org.telegram.ui.Components.PengramQuoteMaker.KEY_THEME_STYLE, which == 0);
                            if (which > 0) PengramConfig.setIntValue(
                                    org.telegram.ui.Components.PengramQuoteMaker.KEY_STYLE, which - 1);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        }).show();
                return -1;
            case BTN_QUOTE_BACKGROUND:
                showChoicePicker(getString(R.string.PengramQuoteBackground),
                        getContext().getResources().getStringArray(R.array.pengram_quote_backgrounds),
                        PengramConfig.getIntCached(org.telegram.ui.Components.PengramQuoteMaker.KEY_BACKGROUND, 0), value -> {
                            PengramConfig.setIntValue(org.telegram.ui.Components.PengramQuoteMaker.KEY_BACKGROUND, value);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            case BTN_QUOTE_COLOR:
                showQuoteTextDialog(getString(R.string.PengramQuoteBackgroundColor),
                        String.format(java.util.Locale.US, "#%06X", PengramConfig.getIntCached(
                                org.telegram.ui.Components.PengramQuoteMaker.KEY_BACKGROUND_COLOR, 0xffeef3ff) & 0xffffff),
                        true, value -> {
                            try {
                                int color = android.graphics.Color.parseColor(value);
                                PengramConfig.setIntValue(org.telegram.ui.Components.PengramQuoteMaker.KEY_BACKGROUND_COLOR, color);
                            } catch (IllegalArgumentException e) {
                                BulletinFactory.of(this).createErrorBulletin(getString(R.string.PengramQuoteInvalidColor)).show();
                            }
                        });
                return -1;
            case BTN_QUOTE_SCALE:
                showChoicePicker(getString(R.string.PengramQuoteScale), new CharSequence[]{"1×", "1.5×", "2×"},
                        PengramConfig.getIntCached(org.telegram.ui.Components.PengramQuoteMaker.KEY_SCALE, 0), value -> {
                            PengramConfig.setIntValue(org.telegram.ui.Components.PengramQuoteMaker.KEY_SCALE, value);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            case BTN_QUOTE_FAKE_NAME:
                showQuoteTextDialog(getString(R.string.PengramQuoteFakeName), PengramConfig.getQuoteFakeName(),
                        false, PengramConfig::setQuoteFakeName);
                return -1;
            case BTN_QUOTE_WATERMARK_TEXT:
                showQuoteTextDialog(getString(R.string.PengramQuoteWatermarkText), PengramConfig.getQuoteWatermarkText(),
                        false, PengramConfig::setQuoteWatermarkText);
                return -1;
            case BTN_QUOTE_LOGO:
                try {
                    android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
                    intent.setType("image/*");
                    intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                    intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivityForResult(intent, REQUEST_PICK_QUOTE_LOGO);
                } catch (Throwable e) {
                    BulletinFactory.of(this).createErrorBulletin(getString(R.string.PengramQuoteLogoError)).show();
                }
                return -1;
            case BTN_QUOTE_LOGO_CLEAR:
                org.telegram.ui.Components.PengramQuoteMaker.logoFile(getContext()).delete();
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                return -1;
            case BTN_QUOTE_WATERMARK_POS:
                showChoicePicker(getString(R.string.PengramQuoteWatermarkPosition),
                        getContext().getResources().getStringArray(R.array.pengram_quote_positions),
                        PengramConfig.getIntCached(org.telegram.ui.Components.PengramQuoteMaker.KEY_WATERMARK_POSITION, 0), value -> {
                            PengramConfig.setIntValue(org.telegram.ui.Components.PengramQuoteMaker.KEY_WATERMARK_POSITION, value);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            case BTN_TYPING_STATS_CLEAR: {
                if (getParentActivity() == null) return -1;
                AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
                b.setTitle(getString(R.string.PengramTypingStatsClear));
                b.setMessage(getString(R.string.PengramTypingStatsClearAsk));
                b.setPositiveButton(getString(R.string.Delete), (d, w) -> {
                    org.telegram.messenger.PengramTypingStats.clear(currentAccount);
                    updateList();
                });
                b.setNegativeButton(getString(R.string.Cancel), null);
                showDialog(b.create());
                return -1;
            }
        }
        return updateAll ? 1 : 0;
    }

    @Override
    protected void onGenericToggled(UItem item, View view) {
            if (item.id == boolId(org.telegram.ui.Components.PengramQuoteMaker.KEY_NAME)
                    || item.id == boolId(org.telegram.ui.Components.PengramQuoteMaker.KEY_JPEG)
                    || item.id == boolId(org.telegram.ui.Components.PengramQuoteMaker.KEY_WATERMARK)) {
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
            }
    }

    @Override
    protected void onSectionActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        if (requestCode == REQUEST_PICK_QUOTE_LOGO) {
            if (resultCode == android.app.Activity.RESULT_OK && data != null && data.getData() != null) {
                final android.net.Uri uri = data.getData();
                Utilities.globalQueue.postRunnable(() -> {
                    boolean saved = false;
                    final java.io.File temp = new java.io.File(ApplicationLoader.applicationContext.getCacheDir(),
                            "pengram-quote-logo-in-" + System.nanoTime());
                    try (java.io.InputStream input = ApplicationLoader.applicationContext.getContentResolver().openInputStream(uri);
                         java.io.FileOutputStream out = new java.io.FileOutputStream(temp)) {
                        if (input == null) throw new java.io.IOException("Image unavailable");
                        byte[] buffer = new byte[16384];
                        long total = 0;
                        int n;
                        while ((n = input.read(buffer)) != -1) {
                            total += n;
                            if (total > 4 * 1024 * 1024) throw new java.io.IOException("Image too large");
                            out.write(buffer, 0, n);
                        }
                        android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
                        options.inJustDecodeBounds = true;
                        android.graphics.BitmapFactory.decodeFile(temp.getAbsolutePath(), options);
                        if (options.outWidth < 1 || options.outHeight < 1 || options.outWidth > 8192 || options.outHeight > 8192)
                            throw new java.io.IOException("Unsupported image");
                        options.inJustDecodeBounds = false;
                        options.inSampleSize = 1;
                        while (options.outWidth / options.inSampleSize > 512 || options.outHeight / options.inSampleSize > 512)
                            options.inSampleSize *= 2;
                        android.graphics.Bitmap bitmap = android.graphics.BitmapFactory.decodeFile(temp.getAbsolutePath(), options);
                        if (bitmap == null) throw new java.io.IOException("Image decode failed");
                        final java.io.File logo = org.telegram.ui.Components.PengramQuoteMaker.logoFile(ApplicationLoader.applicationContext);
                        final java.io.File replacement = new java.io.File(logo.getParentFile(),
                                logo.getName() + "." + System.nanoTime() + ".tmp");
                        try {
                            try (java.io.FileOutputStream logoOut = new java.io.FileOutputStream(replacement)) {
                                if (!bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, logoOut))
                                    throw new java.io.IOException("Image save failed");
                            }
                            // Rename on the same filesystem replaces the old logo atomically.
                            if (!replacement.renameTo(logo)) throw new java.io.IOException("Image replace failed");
                            saved = true;
                        } finally {
                            bitmap.recycle();
                            replacement.delete();
                        }
                    } catch (Throwable e) {
                        FileLog.e(e);
                    } finally {
                        temp.delete();
                    }
                    final boolean success = saved;
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!success) BulletinFactory.of(this).createErrorBulletin(getString(R.string.PengramQuoteLogoError)).show();
                        if (listView != null && listView.adapter != null) listView.adapter.update(true);
                    });
                });
            }
            return;
        }
    }

    private void fillLinkPlatforms(ArrayList<UItem> items) {
        items.add(UItem.asHeader(getString(R.string.PengramLinkHeaderPlatforms)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_YOUTUBE, true,
                getString(R.string.PengramLinkPlatformYoutubeRow)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_TIKTOK, true,
                getString(R.string.PengramLinkPlatformTiktokRow)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_INSTAGRAM, true,
                getString(R.string.PengramLinkPlatformInstagramRow)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_TWITTER, true,
                getString(R.string.PengramLinkPlatformTwitterRow)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_PINTEREST, true,
                getString(R.string.PengramLinkPlatformPinterestRow)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_VK, true,
                getString(R.string.PengramLinkPlatformVkRow)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_RUTUBE, true,
                getString(R.string.PengramLinkPlatformRutubeRow)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_REDDIT, true,
                getString(R.string.PengramLinkPlatformRedditRow)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_SOUNDCLOUD, true,
                getString(R.string.PengramLinkPlatformSoundcloudRow)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_YANDEX, true,
                getString(R.string.PengramLinkPlatformYandexRow)));
        items.add(UItem.asShadow(getString(R.string.PengramLinkPlatformsInfo)));
    }

    /** живой пример выбранного стиля отправки */
    private CharSequence sendStyleInfo() {
        final int style = PengramConfig.getSendTextStyle();
        if (style == PengramConfig.SEND_STYLE_OFF) {
            return getString(R.string.PengramSendStyleInfo);
        }
        final android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(getString(R.string.PengramSendStyleExample));
        sb.append(" ");
        sb.append(styledSample(style));
        return sb;
    }

    /** образец текста, оформленный выбранным стилем */
    private CharSequence styledSample(int style) {
        final String sample = getString(R.string.PengramSendStyleSample);
        if (style == PengramConfig.SEND_STYLE_WIDE) {
            return org.telegram.messenger.PengramTextStyle.toWide(sample);
        }
        final android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(sample);
        final int len = sb.length();
        switch (style) {
            case PengramConfig.SEND_STYLE_BOLD:
                sb.setSpan(new org.telegram.ui.Components.TypefaceSpan(AndroidUtilities.bold()), 0, len, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                break;
            case PengramConfig.SEND_STYLE_ITALIC:
                sb.setSpan(new android.text.style.StyleSpan(Typeface.ITALIC), 0, len, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                break;
            case PengramConfig.SEND_STYLE_MONO:
                sb.setSpan(new org.telegram.ui.Components.TypefaceSpan(Typeface.MONOSPACE), 0, len, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                break;
            case PengramConfig.SEND_STYLE_STRIKE:
                sb.setSpan(new android.text.style.StrikethroughSpan(), 0, len, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                break;
            case PengramConfig.SEND_STYLE_UNDERLINE:
                sb.setSpan(new android.text.style.UnderlineSpan(), 0, len, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                break;
            case PengramConfig.SEND_STYLE_SPOILER:
                sb.setSpan(new android.text.style.BackgroundColorSpan(Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, getResourceProvider()), .35f)),
                        0, len, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                break;
            case PengramConfig.SEND_STYLE_QUOTE:
                sb.insert(0, "\u258E ");
                break;
        }
        return sb;
    }

    /** выбор автостиля отправляемого текста — с наглядными образцами */
    private void showSendStylePicker() {
        final int[] styles = org.telegram.messenger.PengramTextStyle.ALL_STYLES;
        final CharSequence[] options = new CharSequence[styles.length];
        int selected = 0;
        for (int a = 0; a < styles.length; ++a) {
            final int style = styles[a];
            if (style == PengramConfig.getSendTextStyle()) {
                selected = a;
            }
            final CharSequence name = getString(org.telegram.messenger.PengramTextStyle.getNameRes(style));
            if (style == PengramConfig.SEND_STYLE_OFF) {
                options[a] = name;
            } else {
                final android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(name);
                sb.append("   ");
                sb.append(styledSample(style));
                options[a] = sb;
            }
        }
        showChoicePicker(getString(R.string.PengramSendStyle), options, selected, index -> {
            PengramConfig.setSendTextStyle(styles[index]);
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
        });
    }

    private CharSequence linkPreviewModeValue() {
        switch (PengramConfig.getLinkPreviewMode()) {
            case PengramConfig.LINK_PREVIEW_OFF: return getString(R.string.PengramLinkPreviewOff);
            case PengramConfig.LINK_PREVIEW_VIDEOS: return getString(R.string.PengramLinkPreviewVideos);
            case PengramConfig.LINK_PREVIEW_ALL: return getString(R.string.PengramLinkPreviewAll);
            case PengramConfig.LINK_PREVIEW_PHOTOS:
            default: return getString(R.string.PengramLinkPreviewPhotos);
        }
    }

    private CharSequence linkPhotoStitchValue() {
        switch (PengramConfig.getLinkPhotoStitchMode()) {
            case PengramConfig.LINK_STITCH_NEVER: return getString(R.string.PengramLinkStitchNever);
            case PengramConfig.LINK_STITCH_ALWAYS: return getString(R.string.PengramLinkStitchAlways);
            case PengramConfig.LINK_STITCH_ASK:
            default: return getString(R.string.PengramLinkStitchAsk);
        }
    }

    private CharSequence linkFallbackModeValue() {
        switch (PengramConfig.getLinkFallbackMode()) {
            case PengramConfig.LINK_FALLBACK_NONE: return getString(R.string.PengramLinkFallbackNone);
            case PengramConfig.LINK_FALLBACK_SEND: return getString(R.string.PengramLinkFallbackSend);
            case PengramConfig.LINK_FALLBACK_ASK:
            default: return getString(R.string.PengramLinkFallbackAsk);
        }
    }

    private CharSequence linkCaptionModeValue() {
        switch (PengramConfig.getLinkCaptionMode()) {
            case PengramConfig.LINK_CAPTION_AUTHOR: return getString(R.string.PengramLinkCaptionAuthor);
            case PengramConfig.LINK_CAPTION_NONE: return getString(R.string.PengramLinkCaptionNone);
            case PengramConfig.LINK_CAPTION_FULL:
            default: return getString(R.string.PengramLinkCaptionFull);
        }
    }

    private CharSequence linkQualityModeValue() {
        switch (PengramConfig.getLinkQualityMode()) {
            case PengramConfig.LINK_QUALITY_SAVER_720: return getString(R.string.PengramLinkQualitySaver720);
            case PengramConfig.LINK_QUALITY_MAX: return getString(R.string.PengramLinkQualityMax);
            case PengramConfig.LINK_QUALITY_AUTO_1080:
            default: return getString(R.string.PengramLinkQualityAuto1080);
        }
    }

    private CharSequence linkDefaultFormatValue() {
        return getString(PengramConfig.getLinkDefaultFormat() == PengramConfig.LINK_FORMAT_AUDIO
                ? R.string.PengramLinkFormatAudio
                : R.string.PengramLinkFormatVideo);
    }

    private CharSequence linkPlatformsValue() {
        int on = 0;
        if (PengramConfig.isLinkPlatformYoutubeEnabled()) on++;
        if (PengramConfig.isLinkPlatformTiktokEnabled()) on++;
        if (PengramConfig.isLinkPlatformInstagramEnabled()) on++;
        if (PengramConfig.isLinkPlatformTwitterEnabled()) on++;
        if (PengramConfig.isLinkPlatformPinterestEnabled()) on++;
        if (PengramConfig.isLinkPlatformVkEnabled()) on++;
        if (PengramConfig.isLinkPlatformRutubeEnabled()) on++;
        if (PengramConfig.isLinkPlatformRedditEnabled()) on++;
        if (PengramConfig.isLinkPlatformSoundcloudEnabled()) on++;
        if (PengramConfig.isLinkPlatformYandexEnabled()) on++;
        return on + " / 10";
    }

    private void fillLinkAssistant(ArrayList<UItem> items) {
        items.add(UItem.asHeader(getString(R.string.PengramLinkHeaderGeneral)));
        items.add(check(PengramConfig.KEY_LINK_ASSISTANT, true, getString(R.string.PengramLinkAssistant)));
        items.add(UItem.asShadow(getString(R.string.PengramLinkAssistantInfo)));

        if (PengramConfig.isLinkAssistantEnabled()) {
            items.add(UItem.asHeader(getString(R.string.PengramLinkHeaderQuality)));
            items.add(UItem.asSettingsCell(BTN_LINK_QUALITY_MODE, R.drawable.msg_media,
                    getString(R.string.PengramLinkQualityMode), linkQualityModeValue()));
            items.add(UItem.asSettingsCell(BTN_LINK_DEFAULT_FORMAT, R.drawable.msg_tone_on,
                    getString(R.string.PengramLinkDefaultFormat), linkDefaultFormatValue()));
            items.add(checkInfo(PengramConfig.KEY_LINK_AUDIO_CHIP, true,
                    getString(R.string.PengramLinkAudioChip),
                    getString(R.string.PengramLinkAudioChipInfo)));
            items.add(UItem.asShadow(getString(R.string.PengramLinkQualityInfo)));

            items.add(UItem.asHeader(getString(R.string.PengramLinkHeaderIncoming)));
            items.add(checkInfo(PengramConfig.KEY_LINK_INCOMING_WATCH, true,
                    getString(R.string.PengramLinkIncomingWatch),
                    getString(R.string.PengramLinkIncomingWatchInfo)));
            if (PengramConfig.isLinkIncomingWatchEnabled()) {
                items.add(check(PengramConfig.KEY_LINK_INCOMING_OUTGOING, false,
                        getString(R.string.PengramLinkIncomingOutgoing)));
            }
            items.add(UItem.asShadow(getString(R.string.PengramLinkIncomingInfo)));

            // Площадки — одним подэкраном: длинный список галочек в главном
            // разделе ссылок не нужен, здесь только счётчик включённых.
            items.add(UItem.asSettingsCell(BTN_LINK_PLATFORMS, R.drawable.msg_link2,
                    getString(R.string.PengramLinkHeaderPlatforms), linkPlatformsValue()));

            items.add(UItem.asHeader(getString(R.string.PengramLinkHeaderPreview)));
            items.add(UItem.asSettingsCell(BTN_LINK_PREVIEW_MODE, R.drawable.msg_view_file,
                    getString(R.string.PengramLinkPreviewMode), linkPreviewModeValue()));
            items.add(checkInfo(PengramConfig.KEY_LINK_ISLAND_PREVIEW_BTN, true,
                    getString(R.string.PengramLinkIslandPreviewBtn),
                    getString(R.string.PengramLinkIslandPreviewBtnInfo)));
            items.add(UItem.asShadow(getString(R.string.PengramLinkPreviewInfo)));

            items.add(UItem.asHeader(getString(R.string.PengramLinkHeaderPhotos)));
            items.add(checkInfo(PengramConfig.KEY_LINK_LIVE_PHOTOS, true,
                    getString(R.string.PengramLinkLivePhotos),
                    getString(R.string.PengramLinkLivePhotosInfo)));
            items.add(UItem.asSettingsCell(BTN_LINK_PHOTO_STITCH, R.drawable.msg_photos,
                    getString(R.string.PengramLinkPhotoStitchMode), linkPhotoStitchValue()));
            if (PengramConfig.getLinkPhotoStitchMode() != PengramConfig.LINK_STITCH_NEVER) {
                items.add(check(PengramConfig.KEY_LINK_SLIDE_AUDIO, true, getString(R.string.PengramLinkSlideAudio)));
                items.add(UItem.asHeader(getString(R.string.PengramLinkSlideDuration)));
                items.add(UItem.asIntSlideView(1, 1, PengramConfig.getLinkSlideSeconds(), 6,
                        value -> value + " s",
                        value -> PengramConfig.setLinkSlideSeconds(value)));
            }
            items.add(UItem.asShadow(getString(R.string.PengramLinkPhotosInfo)));

            items.add(UItem.asHeader(getString(R.string.PengramLinkHeaderFallback)));
            items.add(UItem.asSettingsCell(BTN_LINK_FALLBACK_MODE, R.drawable.msg_retry,
                    getString(R.string.PengramLinkFallbackMode), linkFallbackModeValue()));
            items.add(UItem.asSettingsCell(BTN_LINK_CAPTION_MODE, R.drawable.msg_edit,
                    getString(R.string.PengramLinkCaptionMode), linkCaptionModeValue()));
            items.add(UItem.asShadow(getString(R.string.PengramLinkFallbackInfo)));
        }
    }

    private void fillQuotes(ArrayList<UItem> items) {
        items.add(UItem.asHeader(getString(R.string.PengramQuoteBehavior)));
        final int actionMode = Math.max(0, Math.min(2,
                PengramConfig.getIntCached(org.telegram.ui.Components.PengramQuoteMaker.KEY_ACTION_MODE, 0)));
        final int actionTitleRes = actionMode == 2 ? R.string.PengramQuoteTapSticker
                : actionMode == 1 ? R.string.PengramQuoteTapSend : R.string.PengramQuoteTapPreview;
        items.add(UItem.asSettingsCell(BTN_QUOTE_ACTION_MODE, R.drawable.msg_send,
                getString(R.string.PengramQuoteTapAction), getString(actionTitleRes)));
        items.add(checkInfo(org.telegram.ui.Components.PengramQuoteMaker.KEY_CHAT_MODE, false,
                getString(R.string.PengramQuoteChatMode), getString(R.string.PengramQuoteChatModeInfo)));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.PengramQuotePrivacyHeader)));
        items.add(checkInfo(org.telegram.ui.Components.PengramQuoteMaker.KEY_NAME, true,
                getString(R.string.PengramQuoteNames), getString(R.string.PengramQuoteNamesInfo)));
        if (PengramConfig.getBool(org.telegram.ui.Components.PengramQuoteMaker.KEY_NAME, true)) {
            items.add(checkInfo(org.telegram.ui.Components.PengramQuoteMaker.KEY_PEER_NAME_COLOR, true,
                    getString(R.string.PengramQuotePeerNameColor), getString(R.string.PengramQuotePeerNameColorInfo)));
            items.add(check(org.telegram.ui.Components.PengramQuoteMaker.KEY_SHOW_BADGES, true,
                    getString(R.string.PengramQuoteShowBadges)));
            items.add(UItem.asSettingsCell(BTN_QUOTE_FAKE_NAME, R.drawable.msg_edit,
                    getString(R.string.PengramQuoteFakeName),
                    TextUtils.isEmpty(PengramConfig.getQuoteFakeName()) ? getString(R.string.PengramQuoteOriginalName)
                            : PengramConfig.getQuoteFakeName()));
        }
        items.add(checkInfo(org.telegram.ui.Components.PengramQuoteMaker.KEY_AVATAR, true,
                getString(R.string.PengramQuoteAvatar), getString(R.string.PengramQuoteAvatarInfo)));
        if (PengramConfig.getBool(org.telegram.ui.Components.PengramQuoteMaker.KEY_AVATAR, true)) {
            final String[] avLayouts = getContext().getResources().getStringArray(R.array.pengram_quote_avatar_layouts);
            final int avLayout = Math.max(0, Math.min(avLayouts.length - 1,
                    PengramConfig.getIntCached(org.telegram.ui.Components.PengramQuoteMaker.KEY_AVATAR_LAYOUT, 0)));
            items.add(UItem.asSettingsCell(BTN_QUOTE_AVATAR_LAYOUT, R.drawable.msg_contacts,
                    getString(R.string.PengramQuoteAvatarLayout), avLayouts[avLayout]));
            items.add(check(org.telegram.ui.Components.PengramQuoteMaker.KEY_AVATAR_ROUNDED, false,
                    getString(R.string.PengramQuoteAvatarRounded)));
            items.add(UItem.asHeader(getString(R.string.PengramQuoteAvatarSize)));
            items.add(UItem.asIntSlideView(1, 22, Math.max(22, Math.min(42,
                            PengramConfig.getIntCached(org.telegram.ui.Components.PengramQuoteMaker.KEY_AVATAR_SIZE, 28))), 42,
                    value -> value + " px", value -> PengramConfig.setIntValue(org.telegram.ui.Components.PengramQuoteMaker.KEY_AVATAR_SIZE, value)));
            items.add(UItem.asHeader(getString(R.string.PengramQuoteAvatarGap)));
            items.add(UItem.asIntSlideView(1, 4, Math.max(4, Math.min(20,
                            PengramConfig.getIntCached(org.telegram.ui.Components.PengramQuoteMaker.KEY_AVATAR_GAP, 9))), 20,
                    value -> value + " px", value -> PengramConfig.setIntValue(org.telegram.ui.Components.PengramQuoteMaker.KEY_AVATAR_GAP, value)));
        }
        items.add(check(org.telegram.ui.Components.PengramQuoteMaker.KEY_SHOW_REPLY, true,
                getString(R.string.PengramQuoteShowReply)));
        items.add(check(org.telegram.ui.Components.PengramQuoteMaker.KEY_SHOW_FORWARD, true,
                getString(R.string.PengramQuoteShowForward)));
        items.add(check(org.telegram.ui.Components.PengramQuoteMaker.KEY_REACTIONS, true,
                getString(R.string.PengramQuoteShowReactions)));
        items.add(checkInfo(org.telegram.ui.Components.PengramQuoteMaker.KEY_ANON_MENTIONS, false,
                getString(R.string.PengramQuoteAnonMentions), getString(R.string.PengramQuoteAnonMentionsInfo)));
        items.add(check(org.telegram.ui.Components.PengramQuoteMaker.KEY_TIME, true,
                getString(R.string.PengramQuoteTimes)));
        if (PengramConfig.getBool(org.telegram.ui.Components.PengramQuoteMaker.KEY_TIME, true)) {
            items.add(check(org.telegram.ui.Components.PengramQuoteMaker.KEY_DATE_IN_TIME, false,
                    getString(R.string.PengramQuoteDateInTime)));
        }
        items.add(checkInfo(org.telegram.ui.Components.PengramQuoteMaker.KEY_MEDIA, true,
                getString(R.string.PengramQuoteMedia), getString(R.string.PengramQuoteMediaInfo)));
        items.add(UItem.asShadow(getString(R.string.PengramQuotePrivacyInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramQuoteBackgroundHeader)));
        items.add(UItem.asButton(BTN_QUOTE_RESET_APPEARANCE, R.drawable.msg_theme,
                getString(R.string.PengramQuoteResetAppearance)));
        final String[] bgNames = getContext().getResources().getStringArray(R.array.pengram_quote_backgrounds);
        final int bg = Math.max(0, Math.min(bgNames.length - 1, PengramConfig.getIntCached(
                org.telegram.ui.Components.PengramQuoteMaker.KEY_BACKGROUND, 0)));
        items.add(UItem.asSettingsCell(BTN_QUOTE_BACKGROUND, R.drawable.msg_theme,
                getString(R.string.PengramQuoteBackground), bgNames[bg]));
        if (bg == 2) {
            int color = PengramConfig.getIntCached(org.telegram.ui.Components.PengramQuoteMaker.KEY_BACKGROUND_COLOR, 0xffeef3ff);
            items.add(UItem.asSettingsCell(BTN_QUOTE_COLOR, R.drawable.msg_palette,
                    getString(R.string.PengramQuoteBackgroundColor), String.format(java.util.Locale.US, "#%06X", color & 0xffffff)));
        }
        items.add(check(org.telegram.ui.Components.PengramQuoteMaker.KEY_STICKER_TRANSPARENT, true,
                getString(R.string.PengramQuoteStickerTransparent)));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.PengramQuoteStyleHeader)));
        final boolean quoteThemeStyle = PengramConfig.getBool(
                org.telegram.ui.Components.PengramQuoteMaker.KEY_THEME_STYLE, true);
        final String[] styles = getContext().getResources().getStringArray(R.array.pengram_quote_styles);
        final int style = Math.max(0, Math.min(Math.max(0, styles.length - 2), PengramConfig.getIntCached(
                org.telegram.ui.Components.PengramQuoteMaker.KEY_STYLE, 0)));
        items.add(UItem.asSettingsCell(BTN_QUOTE_STYLE, R.drawable.msg_palette,
                getString(R.string.PengramQuoteAccent), styles[quoteThemeStyle ? 0 : Math.min(styles.length - 1, style + 1)]));
        if (!quoteThemeStyle) {
            items.add(check(org.telegram.ui.Components.PengramQuoteMaker.KEY_DARK, false,
                    getString(R.string.PengramQuoteDark)));
        }
        items.add(checkInfo(org.telegram.ui.Components.PengramQuoteMaker.KEY_BUBBLE_TAIL, true,
                getString(R.string.PengramQuoteBubbleTail), getString(R.string.PengramQuoteBubbleTailInfo)));
        items.add(checkInfo(org.telegram.ui.Components.PengramQuoteMaker.KEY_ALIGN_OUTGOING, false,
                getString(R.string.PengramQuoteAlignOutgoing), getString(R.string.PengramQuoteAlignOutgoingInfo)));
        final int scale = Math.max(0, Math.min(2, PengramConfig.getIntCached(
                org.telegram.ui.Components.PengramQuoteMaker.KEY_SCALE, 0)));
        items.add(UItem.asSettingsCell(BTN_QUOTE_SCALE, R.drawable.msg_photo_settings,
                getString(R.string.PengramQuoteScale), new String[]{"1×", "1.5×", "2×"}[scale]));
        items.add(UItem.asHeader(getString(R.string.PengramQuotePadding)));
        items.add(UItem.asIntSlideView(1, 0, Math.max(0, Math.min(72,
                        PengramConfig.getIntCached(org.telegram.ui.Components.PengramQuoteMaker.KEY_PADDING, 24))), 72,
                value -> value + " px", value -> PengramConfig.setIntValue(org.telegram.ui.Components.PengramQuoteMaker.KEY_PADDING, value)));
        items.add(UItem.asHeader(getString(R.string.PengramQuoteRadius)));
        items.add(UItem.asIntSlideView(1, 0, Math.max(0, Math.min(64,
                        PengramConfig.getIntCached(org.telegram.ui.Components.PengramQuoteMaker.KEY_RADIUS, 28))), 64,
                value -> value + " px", value -> PengramConfig.setIntValue(org.telegram.ui.Components.PengramQuoteMaker.KEY_RADIUS, value)));
        items.add(checkInfo(org.telegram.ui.Components.PengramQuoteMaker.KEY_JPEG, false,
                getString(R.string.PengramQuoteJpeg), getString(R.string.PengramQuoteJpegInfo)));
        if (PengramConfig.getBool(org.telegram.ui.Components.PengramQuoteMaker.KEY_JPEG, false)) {
            items.add(UItem.asHeader(getString(R.string.PengramQuoteQuality)));
            items.add(UItem.asIntSlideView(1, 40, Math.max(40, Math.min(100,
                            PengramConfig.getIntCached(org.telegram.ui.Components.PengramQuoteMaker.KEY_JPEG_QUALITY, 92))), 100,
                    value -> value + "%", value -> PengramConfig.setIntValue(org.telegram.ui.Components.PengramQuoteMaker.KEY_JPEG_QUALITY, value)));
        }
        items.add(UItem.asShadow(getString(R.string.PengramQuoteSizeInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramQuoteWatermarkHeader)));
        items.add(check(org.telegram.ui.Components.PengramQuoteMaker.KEY_WATERMARK, false,
                getString(R.string.PengramQuoteWatermark)));
        if (PengramConfig.getBool(org.telegram.ui.Components.PengramQuoteMaker.KEY_WATERMARK, false)) {
            items.add(UItem.asSettingsCell(BTN_QUOTE_WATERMARK_TEXT, R.drawable.msg_edit,
                    getString(R.string.PengramQuoteWatermarkText), PengramConfig.getQuoteWatermarkText()));
            int position = Math.max(0, Math.min(5, PengramConfig.getIntCached(
                    org.telegram.ui.Components.PengramQuoteMaker.KEY_WATERMARK_POSITION, 0)));
            items.add(UItem.asSettingsCell(BTN_QUOTE_WATERMARK_POS, R.drawable.msg_openprofile,
                    getString(R.string.PengramQuoteWatermarkPosition),
                    getContext().getResources().getStringArray(R.array.pengram_quote_positions)[position]));
            final java.io.File logo = org.telegram.ui.Components.PengramQuoteMaker.logoFile(getContext());
            items.add(UItem.asSettingsCell(BTN_QUOTE_LOGO, R.drawable.msg_photo_settings,
                    getString(R.string.PengramQuoteLogo), logo.isFile() ? getString(R.string.PengramQuoteLogoChosen)
                            : getString(R.string.PengramQuoteLogoNotChosen)));
            if (logo.isFile()) {
                items.add(UItem.asButton(BTN_QUOTE_LOGO_CLEAR, R.drawable.msg_delete,
                        getString(R.string.PengramQuoteLogoClear)).red());
                items.add(UItem.asHeader(getString(R.string.PengramQuoteLogoSize)));
                items.add(UItem.asIntSlideView(1, 16, Math.max(16, Math.min(128,
                                PengramConfig.getIntCached(org.telegram.ui.Components.PengramQuoteMaker.KEY_LOGO_SIZE, 48))), 128,
                        value -> value + " px", value -> PengramConfig.setIntValue(org.telegram.ui.Components.PengramQuoteMaker.KEY_LOGO_SIZE, value)));
            }
            items.add(UItem.asHeader(getString(R.string.PengramQuoteWatermarkOpacity)));
            items.add(UItem.asIntSlideView(1, 10, Math.max(10, Math.min(100,
                            PengramConfig.getIntCached(org.telegram.ui.Components.PengramQuoteMaker.KEY_WATERMARK_OPACITY, 72))), 100,
                    value -> value + "%", value -> PengramConfig.setIntValue(org.telegram.ui.Components.PengramQuoteMaker.KEY_WATERMARK_OPACITY, value)));
        }
        items.add(UItem.asShadow(getString(R.string.PengramQuoteWatermarkInfo)));
    }

    private void showCustomWebPrefixDialog() {
        if (getContext() == null) return;
        EditTextBoldCursor input = new EditTextBoldCursor(getContext());
        input.setText(PengramConfig.getInlineWebSearchPrefix());
        input.setHint(getString(R.string.PengramWebSearchPrefixCustomHint));
        input.setHintTextColor(getThemedColor(Theme.key_dialogTextGray3));
        input.setTextColor(getThemedColor(Theme.key_dialogTextBlack));
        input.setCursorColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueText));
        input.setCursorSize(dp(20));
        input.setCursorWidth(1.6f);
        input.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 16);
        input.setSingleLine(true);
        input.setSelectAllOnFocus(true);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)});
        android.widget.FrameLayout container = new android.widget.FrameLayout(getContext());
        container.setPadding(dp(20), dp(8), dp(20), dp(8));
        container.addView(input, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48));
        showDialog(new AlertDialog.Builder(getContext(), getResourceProvider())
                .setTitle(getString(R.string.PengramWebSearchPrefix))
                .setView(container)
                .setPositiveButton(getString(R.string.Save), (dialog, which) -> {
                    final String val = input.getText() != null ? input.getText().toString() : "";
                    if (!PengramConfig.setInlineWebSearchPrefix(val)) {
                        BulletinFactory.of(this).createErrorBulletin(getString(R.string.PengramWebSearchPrefixInvalid)).show();
                    }
                    if (listView != null && listView.adapter != null) listView.adapter.update(true);
                })
                .setNegativeButton(getString(R.string.Cancel), null)
                .create());
    }

    private void showQuoteTextDialog(CharSequence title, String current, boolean color,
                                     Utilities.Callback<String> onSave) {
        if (getContext() == null) return;
        EditTextBoldCursor input = new EditTextBoldCursor(getContext());
        input.setText(current);
        input.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 16);
        input.setSingleLine(true);
        input.setSelectAllOnFocus(true);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(color ? 9 : 80)});
        android.widget.FrameLayout container = new android.widget.FrameLayout(getContext());
        container.setPadding(dp(20), dp(8), dp(20), dp(8));
        container.addView(input, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48));
        showDialog(new AlertDialog.Builder(getContext(), getResourceProvider())
                .setTitle(title).setView(container)
                .setPositiveButton(getString(R.string.Save), (dialog, which) -> {
                    onSave.run(input.getText().toString().trim());
                    if (listView != null && listView.adapter != null) listView.adapter.update(true);
                })
                .setNegativeButton(getString(R.string.Cancel), null).create());
    }

    private void fillTyping(ArrayList<UItem> items) {
        items.add(UItem.asHeader(getString(R.string.PengramSendStyleHeader)));
        items.add(UItem.asSettingsCell(BTN_SEND_STYLE, R.drawable.msg_edit, getString(R.string.PengramSendStyle),
                getString(PengramTextStyle.getNameRes(PengramConfig.getSendTextStyle()))));
        if (PengramConfig.getSendTextStyle() != PengramConfig.SEND_STYLE_OFF) {
            items.add(checkInfo(PengramConfig.KEY_SEND_STYLE_LARGE_EMOJI, true,
                    getString(R.string.PengramSendStyleLargeEmoji), getString(R.string.PengramSendStyleLargeEmojiInfo)));
            items.add(check(PengramConfig.KEY_SEND_STYLE_CAPTIONS, true, getString(R.string.PengramSendStyleCaptions)));
        }
        items.add(UItem.asShadow(sendStyleInfo()));

        items.add(UItem.asHeader(getString(R.string.PengramInputAnimationHeader)));
        if (typingPreview == null && getContext() != null) typingPreview = new org.telegram.ui.Components.PengramTypingPreviewView(getContext());
        if (typingPreview != null) { typingPreview.update(); items.add(UItem.asCustom(typingPreview, LayoutHelper.WRAP_CONTENT)); }
        items.add(tgCheckInfo(BTN_TYPING_MASTER, getString(R.string.PengramTypingMaster), getString(R.string.PengramTypingMasterInfo),
                PengramConfig::isTypingEffectsActive, () -> {
                    PengramConfig.setTypingEffectsMaster(!PengramConfig.isTypingEffectsActive());
                    if (typingPreview != null) typingPreview.update();
                    if (listView != null && listView.adapter != null) listView.adapter.update(true);
                }));
        items.add(UItem.asSettingsCell(BTN_INPUT_ANIMATION, R.drawable.msg_customize,
                getString(R.string.PengramInputAnimation), inputAnimationName()));
        items.add(UItem.asButton(BTN_TYPING_JUICY_PRESET, R.drawable.msg_premium_liststar,
                getString(R.string.PengramTypingJuicyPreset)));
        if (PengramConfig.getInputAnimation() != PengramConfig.INPUT_ANIM_NONE) {
            items.add(UItem.asSettingsCell(BTN_INPUT_ANIMATION_SPEED, getString(R.string.PengramInputAnimationSpeed), inputAnimationSpeedName()));
            items.add(UItem.asSettingsCell(BTN_INPUT_ANIMATION_INTENSITY, getString(R.string.PengramInputAnimationIntensity), inputAnimationIntensityName()));
            items.add(check(PengramConfig.KEY_INPUT_ANIMATION_HAPTIC, false, getString(R.string.PengramInputAnimationHaptic)));
            items.add(check(PengramConfig.KEY_TYPING_BLUR, true, getString(R.string.PengramTypingBlur)));
            if (PengramConfig.isTypingBlur()) {
                items.add(UItem.asHeader(getString(R.string.PengramTypingBlurRadius)));
                items.add(UItem.asIntSlideView(1, 0, PengramConfig.getTypingBlurRadius(), 30,
                        value -> value + " px",
                        value -> PengramConfig.setIntValue(PengramConfig.KEY_TYPING_BLUR_RADIUS, value)));
            }
            items.add(UItem.asShadow(null));
            items.add(UItem.asHeader(getString(R.string.PengramTypingBehaviorHeader)));
            items.add(check(PengramConfig.KEY_TYPING_IGNORE_SPACES, true, getString(R.string.PengramTypingIgnoreSpaces)));
            items.add(check(PengramConfig.KEY_TYPING_ALL_LINES, true, getString(R.string.PengramTypingAllLines)));
            items.add(UItem.asShadow(null));
            items.add(UItem.asHeader(getString(R.string.PengramTypingDeleteHeader)));
            items.add(check(PengramConfig.KEY_TYPING_DELETE, true, getString(R.string.PengramTypingDelete)));
            if (PengramConfig.isTypingDeleteAnim()) {
                items.add(UItem.asSettingsCell(BTN_TYPING_DELETE_STYLE, getString(R.string.PengramTypingDeleteStyle), typingDeleteStyleName()));
                items.add(UItem.asHeader(getString(R.string.PengramTypingDeleteCount)));
                items.add(UItem.asIntSlideView(1, 0, PengramConfig.getTypingDeleteCount(), 12,
                        value -> "" + value,
                        value -> PengramConfig.setIntValue(PengramConfig.KEY_TYPING_DELETE_COUNT, value)));
                items.add(UItem.asHeader(getString(R.string.PengramTypingDeleteSpeed)));
                items.add(UItem.asIntSlideView(1, 0, PengramConfig.getTypingDeleteSpeed(), 120,
                        value -> "" + value,
                        value -> PengramConfig.setIntValue(PengramConfig.KEY_TYPING_DELETE_SPEED, value)));
                items.add(UItem.asHeader(getString(R.string.PengramTypingDeleteSpread)));
                items.add(UItem.asIntSlideView(1, 0, PengramConfig.getTypingDeleteSpread(), 120,
                        value -> "" + value,
                        value -> PengramConfig.setIntValue(PengramConfig.KEY_TYPING_DELETE_SPREAD, value)));
                items.add(UItem.asHeader(getString(R.string.PengramTypingDeleteSize)));
                items.add(UItem.asIntSlideView(1, 10, PengramConfig.getTypingDeleteSize(), 120,
                        value -> "" + value,
                        value -> PengramConfig.setIntValue(PengramConfig.KEY_TYPING_DELETE_SIZE, value)));
            }
        }
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.PengramTypingCursorHeader)));
        items.add(check(PengramConfig.KEY_TYPING_CURSOR, false, getString(R.string.PengramTypingCursorSmooth)));
        if (PengramConfig.isTypingCursorSmooth()) {
            items.add(UItem.asHeader(getString(R.string.PengramTypingCursorSpeed)));
            items.add(UItem.asIntSlideView(1, 1, PengramConfig.getTypingCursorSpeed(), 60,
                    value -> "" + value,
                    value -> PengramConfig.setIntValue(PengramConfig.KEY_TYPING_CURSOR_SPEED, value)));
            items.add(UItem.asHeader(getString(R.string.PengramTypingCursorWidth)));
            items.add(UItem.asIntSlideView(1, 1, PengramConfig.getTypingCursorWidth(), 12,
                    value -> value + " dp",
                    value -> PengramConfig.setIntValue(PengramConfig.KEY_TYPING_CURSOR_WIDTH, value)));
            items.add(check(PengramConfig.KEY_TYPING_CURSOR_LIQUID, true, getString(R.string.PengramTypingCursorLiquid)));
            if (PengramConfig.isTypingCursorLiquid()) {
                items.add(UItem.asHeader(getString(R.string.PengramTypingCursorStretch)));
                items.add(UItem.asIntSlideView(1, 0, PengramConfig.getTypingCursorLiquidScale(), 40,
                        value -> "" + value,
                        value -> PengramConfig.setIntValue(PengramConfig.KEY_TYPING_CURSOR_LIQUID_SCALE, value)));
            }
            items.add(check(PengramConfig.KEY_TYPING_SELECTION, true, getString(R.string.PengramTypingSelectionLiquid)));
        }
        items.add(UItem.asShadow(getString(R.string.PengramInputAnimationInfo)));
        items.add(UItem.asHeader(getString(R.string.PengramTypingStatsTitle)));
        items.add(checkInfo(org.telegram.messenger.PengramTypingStats.KEY_ENABLED, false,
                getString(R.string.PengramTypingStatsEnable), getString(R.string.PengramTypingStatsPrivacy)));
        if (org.telegram.messenger.PengramTypingStats.enabled()) {
            items.add(check(org.telegram.messenger.PengramTypingStats.KEY_SHOW_BADGE, true,
                    getString(R.string.PengramTypingStatsBadge)));
            items.add(UItem.asSettingsCell(BTN_TYPING_STATS_CLEAR, getString(R.string.PengramTypingStatsClear),
                    org.telegram.messenger.PengramTypingStats.summary(currentAccount)));
            items.add(UItem.asShadow(getString(R.string.PengramTypingStatsLegend)));
        } else {
            items.add(UItem.asShadow(null));
        }
    }

    private void fillInputTools(ArrayList<UItem> items) {
        items.add(UItem.asHeader(getString(R.string.PengramWebSearchHeader)));
        items.add(checkInfo(PengramConfig.KEY_INLINE_WEB_SEARCH, false,
                getString(R.string.PengramInlineWebSearch),
                getString(R.string.PengramInlineWebSearchInfo)));
        final String curPrefix = PengramConfig.getInlineWebSearchPrefix();
        items.add(UItem.asSettingsCell(BTN_WEB_SEARCH_PREFIX, R.drawable.msg_edit,
                getString(R.string.PengramWebSearchPrefix),
                curPrefix + "  (" + curPrefix + "…)"));
        items.add(UItem.asSettingsCell(BTN_WEB_SEARCH_ENGINE, R.drawable.msg_language,
                getString(R.string.PengramWebSearchEngine),
                PengramConfig.getInlineWebSearchEngineName(PengramConfig.getInlineWebSearchEngine())));
        items.add(checkInfo(PengramConfig.KEY_WEB_SEARCH_HISTORY_ENABLED, true,
                getString(R.string.PengramWebSearchHistory),
                getString(R.string.PengramWebSearchHistoryInfo)));
        items.add(UItem.asShadow(getString(R.string.PengramWebSearchSectionInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramCalcHeader)));
        items.add(checkInfo(PengramConfig.KEY_INLINE_CALC, true,
                getString(R.string.PengramInlineCalc),
                getString(R.string.PengramInlineCalcInfo)));
        items.add(checkInfo(PengramConfig.KEY_INLINE_CURRENCY, true,
                getString(R.string.PengramInlineCurrency),
                getString(R.string.PengramInlineCurrencyInfo)));
        items.add(UItem.asSettingsCell(BTN_CALC_CURRENCY, R.drawable.msg_language,
                getString(R.string.PengramCalcDefaultCurrency),
                org.telegram.messenger.PengramCurrencyRates.displayLabelForPref(PengramConfig.getCalcDefaultCurrencyPref())));
        items.add(UItem.asSettingsCell(BTN_CALC_ANGLE, R.drawable.msg_language,
                getString(R.string.PengramCalcAngleUnit),
                getString(PengramConfig.isInlineAngleDegrees() ? R.string.PengramCalcAngleDegrees : R.string.PengramCalcAngleRadians)));
        final String rateStatus = org.telegram.messenger.PengramCurrencyRates.isUpdating()
                ? getString(R.string.PengramCalcRatesLoading)
                : (org.telegram.messenger.PengramCurrencyRates.hasRates()
                        ? getString(R.string.PengramCalcRatesLive)
                        : "");
        items.add(UItem.asSettingsCell(BTN_CALC_REFRESH_RATES, R.drawable.msg_stats,
                getString(R.string.PengramCalcRefreshRates),
                rateStatus));
        items.add(UItem.asShadow(getString(R.string.PengramCalcSectionInfo)));
    }

    private CharSequence inputAnimationSpeedName() {
        return getString(new int[]{R.string.PengramInputSpeedFast, R.string.PengramInputSpeedNormal, R.string.PengramInputSpeedSmooth}[PengramConfig.getInputAnimationSpeed()]);
    }

    private CharSequence inputAnimationIntensityName() {
        return getString(new int[]{R.string.PengramInputIntensitySoft, R.string.PengramInputIntensityMedium, R.string.PengramInputIntensityStrong}[PengramConfig.getInputAnimationIntensity() - 1]);
    }

    private CharSequence typingDeleteStyleName() {
        final int[] names = {R.string.PengramTypingParticleDust, R.string.PengramTypingParticleSparks,
                R.string.PengramTypingParticleSnow, R.string.PengramTypingParticlePetals, R.string.PengramTypingParticleLetters};
        return getString(names[PengramConfig.getTypingDeleteStyle()]);
    }

}