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
 * Экраны Pengram про медиа: голос и звонки, плеер и тексты песен.
 */
public class PengramMediaActivity extends PengramSectionActivity {

    public PengramMediaActivity(int section) {
        super(section);
    }

    public PengramMediaActivity(int section, int highlightRes) {
        super(section, highlightRes);
    }

    public PengramMediaActivity(int section, int highlightRes, int groupRes) {
        super(section, highlightRes, groupRes);
    }

    private VoicePreviewView voicePreview;

    private org.telegram.ui.Components.PengramVoicePickerView voicePicker;

    private org.telegram.ui.Components.PengramIslandPreviewView headerIslandPreview;

    private org.telegram.ui.Components.PengramTrackListPreviewView trackListMiniPreview;

    private org.telegram.ui.Components.PengramTrackListPreviewView trackListPlayerPreview;

    /** палитра «своего» цвета: без пипеток и HEX — двенадцать приятных оттенков */
    private static final int[] PLAYER_PALETTE = {
            0xFF5FD0A0, 0xFF4FC3F7, 0xFF7E8CF7, 0xFFB388FF,
            0xFFFF8AB4, 0xFFFF6E6E, 0xFFFF9F43, 0xFFFFD166,
            0xFF9CCC65, 0xFF26C6DA, 0xFFBCAAA4, 0xFFE0E0E0
    };

    private org.telegram.ui.Components.PengramPlayerMockView playerMock;

    private org.telegram.ui.Components.PengramSwipePreview swipePreview;

    @Override
    protected void fillSection(ArrayList<UItem> items) {
        switch (section) {
            case PengramSettingsActivity.SECTION_MEDIA: fillMedia(items); break;
            case PengramSettingsActivity.SECTION_PLAYER: fillPlayer(items); break;
            case PengramSettingsActivity.SECTION_LYRICS: fillLyrics(items); break;
            default: break;
        }
    }

    @Override
    protected boolean onSectionRange(UItem item, View view) {
        if (item.id >= BTN_VOICE_BASE && item.id <= BTN_VOICE_BASE + PengramVoiceChanger.MODE_MAX) {
            PengramConfig.setVoiceChangerMode(item.id - BTN_VOICE_BASE);
            PengramVoiceChanger.reset();
            if (voicePreview != null) {
                voicePreview.update();
            }
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
            return true;
        }
        return false;
    }

    @Override
    protected int onSectionSwitch(UItem item, View view) {
        boolean updateAll = false;
        switch (item.id) {
            case BTN_VOICE_GAIN_MAXIMUM: {
                PengramConfig.setVoiceGainPreset(PengramConfig.VOICE_GAIN_OVERLOAD);
                PengramConfig.setVoiceGainDb(PengramConfig.VOICE_GAIN_MAX_DB);
                PengramConfig.setVoiceGainDrive(100);
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                return -1;
            }
            case BTN_VOICE_GAIN_PRESET: {
                final CharSequence[] presets = new CharSequence[PengramConfig.VOICE_GAIN_OVERLOAD + 1];
                for (int i = 0; i < presets.length; ++i) presets[i] = voiceGainPresetName(i);
                showChoicePicker(getString(R.string.PengramVoiceGainPreset), presets,
                        PengramConfig.getVoiceGainPreset(), PengramConfig::setVoiceGainPreset);
                return -1;
            }
            case BTN_VOICE_PROFILE_COPY: {
                try {
                    AndroidUtilities.addToClipboard(org.telegram.messenger.PengramVoiceProfile.current().toJson());
                    BulletinFactory.of(this).createCopyBulletin(getString(R.string.PengramVoiceProfileCopied)).show();
                } catch (Throwable e) {
                    FileLog.e(e);
                    BulletinFactory.of(this).createErrorBulletin(getString(R.string.PengramVoiceProfileInvalid)).show();
                }
                return -1;
            }
            case BTN_VOICE_PROFILE_IMPORT: {
                try {
                    android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
                    intent.setType("*/*");
                    intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                    intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivityForResult(intent, REQUEST_PICK_VOICE_PROFILE);
                } catch (Throwable e) {
                    FileLog.e(e);
                    BulletinFactory.of(this).createErrorBulletin(getString(R.string.PengramVoiceProfileInvalid)).show();
                }
                return -1;
            }
            case BTN_VOICE_AMBIENCE:
                showChoicePicker(getString(R.string.PengramVoiceAmbience), new CharSequence[]{
                        getString(R.string.PengramVoiceAmbienceOff),
                        getString(R.string.PengramVoiceAmbienceSubway),
                        getString(R.string.PengramVoiceAmbienceStreet),
                        getString(R.string.PengramVoiceAmbienceRain),
                        getString(R.string.PengramVoiceAmbienceOffice),
                        getString(R.string.PengramVoiceAmbienceRadio),
                        getString(R.string.PengramVoiceAmbienceClub)
                }, PengramConfig.getVoiceAmbience(), value -> {
                    org.telegram.ui.Components.PengramVoiceAmbiencePlayer.stop();
                    PengramConfig.setVoiceAmbience(value);
                    updateList();
                });
                return -1;
            case BTN_VOICE_AMBIENCE_PREVIEW:
                org.telegram.ui.Components.PengramVoiceAmbiencePlayer.toggle(this::updateList);
                return -1;
            case BTN_VOICE_SELF_RECORD:
                PengramVoiceSelfPreview.toggleRecording();
                updateList();
                return -1;
            case BTN_VOICE_SELF_PLAY:
                PengramVoiceSelfPreview.playProcessed();
                return -1;
            case BTN_PLAYER_FAV_TARGET:
                showChoicePicker(getString(R.string.PengramPlayerFavTarget), new CharSequence[]{
                        getString(R.string.PengramPlayerFavTargetAutoChannel),
                        getString(R.string.PengramPlayerFavTargetAutoGroup),
                        getString(R.string.PengramPlayerFavTargetSaved),
                        getString(R.string.PengramPlayerFavTargetPickCustom)
                }, PengramConfig.getPlayerFavTargetMode(), value -> {
                    if (value == PengramConfig.FAV_TARGET_CUSTOM) {
                        org.telegram.messenger.PengramMusicFavorites.pickCustomVaultChat(this, this::updateList);
                    } else {
                        PengramConfig.setPlayerFavTargetMode(value);
                        updateList();
                    }
                });
                return -1;
            case BTN_PLAYER_FAV_OPEN:
                org.telegram.messenger.PengramMusicFavorites.openVaultChat(this);
                return -1;
            case BTN_PLAYER_STYLE:
                presentFragment(new PengramPlayerStyleActivity());
                return -1;
            case BTN_EXTRA_BASE + 52:
                presentFragment(new RoundVideoSettingsActivity());
                return -1;
            case BTN_PLAYER_SEEK_STYLE: {
                final CharSequence[] options = new CharSequence[PengramConfig.PLAYER_SEEK_STYLE_COUNT];
                for (int i = 0; i < options.length; i++) {
                    options[i] = getString(PengramConfig.getPlayerSeekStyleName(i));
                }
                showChoicePicker(getString(R.string.PengramPlayerSeekStyle), options,
                        PengramConfig.getPlayerSeekStyle(), value -> {
                            PengramConfig.setPlayerSeekStyle(value);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            }
            case BTN_PLAYER_HEART_SIDE: {
                final CharSequence[] options = new CharSequence[]{
                        getString(R.string.PengramPlayerHeartRight),
                        getString(R.string.PengramPlayerHeartLeft)};
                showChoicePicker(getString(R.string.PengramPlayerHeartSide), options,
                        PengramConfig.getPlayerHeartSide(), value -> {
                            PengramConfig.setPlayerHeartSide(value);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            }
            case BTN_CALL_RECORDING_LIMIT: {
                final CharSequence[] options = new CharSequence[PengramConfig.CALL_RECORDING_LIMITS_MB.length];
                int current = 0;
                for (int a = 0; a < options.length; a++) {
                    options[a] = LocaleController.formatString(R.string.PengramCallRecordingLimitValue, String.valueOf(PengramConfig.CALL_RECORDING_LIMITS_MB[a]));
                    if (PengramConfig.CALL_RECORDING_LIMITS_MB[a] == PengramConfig.getCallRecordingLimitMb()) {
                        current = a;
                    }
                }
                final int selected = current;
                showChoicePicker(getString(R.string.PengramCallRecordingLimit), options, selected, value -> {
                    PengramConfig.setCallRecordingLimitMb(PengramConfig.CALL_RECORDING_LIMITS_MB[value]);
                    if (listView != null && listView.adapter != null) listView.adapter.update(true);
                });
                return -1;
            }
            case BTN_CALL_RECORDING_FORMAT: {
                final CharSequence[] options = {
                        getString(R.string.PengramCallRecordingFormatOpus),
                        getString(R.string.PengramCallRecordingFormatAac)};
                showChoicePicker(getString(R.string.PengramCallRecordingFormat), options,
                        PengramConfig.getCallRecordingFormat(), value -> {
                            PengramConfig.setCallRecordingFormat(value);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            }
            case BTN_CALL_RECORDINGS: {
                PengramCallRecordingsActivity recordings = new PengramCallRecordingsActivity();
                recordings.setCurrentAccount(currentAccount);
                presentFragment(recordings);
                return -1;
            }
            case BTN_LYRICS_SOURCE: {
                final CharSequence[] options = new CharSequence[PengramConfig.LYRICS_SOURCE_COUNT];
                for (int a = 0; a < options.length; ++a) {
                    options[a] = getString(PengramConfig.getLyricsSourceName(a));
                }
                showChoicePicker(getString(R.string.PengramLyricsSourceHeader), options,
                        PengramConfig.getLyricsSourceRaw(), value -> {
                            PengramConfig.setLyricsSource(value);
                            PengramLyrics.clearAll();
                            listView.adapter.update(true);
                        });
                return -1;
            }
            case BTN_TRACKLIST_VARIANT_MINI:
            case BTN_TRACKLIST_VARIANT_PLAYER: {
                final int surface = item.id == BTN_TRACKLIST_VARIANT_MINI ? PengramConfig.TRACK_LIST_MINI : PengramConfig.TRACK_LIST_PLAYER;
                final CharSequence[] options = new CharSequence[PengramConfig.TRACK_LIST_VARIANT_COUNT];
                for (int a = 0; a < options.length; ++a) {
                    options[a] = getString(PengramConfig.getTrackListVariantName(a));
                }
                showChoicePicker(getString(R.string.PengramTrackListVariant), options, PengramConfig.trackListStyle(surface).variant,
                        value -> {
                            PengramConfig.setTrackListVariant(surface, value);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            }
            case BTN_HEADER_ISLAND_STYLE: {
                final CharSequence[] options = new CharSequence[PengramConfig.HEADER_ISLAND_COUNT];
                for (int a = 0; a < options.length; ++a) {
                    options[a] = getString(PengramConfig.getHeaderIslandStyleName(a));
                }
                showChoicePicker(getString(R.string.PengramHeaderIslandStyle), options, PengramConfig.getHeaderIslandStyle(),
                        value -> {
                            PengramConfig.setHeaderIslandStyle(value);
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                return -1;
            }
            case BTN_HEADER_LYRICS_ANIM: {
                final CharSequence[] options = new CharSequence[PengramConfig.LYRICS_ANIM_COUNT + 1];
                options[0] = getString(R.string.PengramHeaderLyricsAnimSame);
                for (int a = 0; a < PengramConfig.LYRICS_ANIM_COUNT; ++a) {
                    options[a + 1] = getString(PengramConfig.getLyricsAnimName(a));
                }
                showChoicePicker(getString(R.string.PengramHeaderLyricsAnim), options, PengramConfig.getHeaderLyricsAnim() + 1,
                        value -> PengramConfig.setHeaderLyricsAnim(value - 1));
                return -1;
            }
            case BTN_PLAYER_BG: {
                final CharSequence[] options = new CharSequence[4];
                for (int a = 0; a < options.length; ++a) {
                    options[a] = getString(PengramConfig.getPlayerBgName(a));
                }
                showChoicePicker(getString(R.string.PengramPlayerBg), options, PengramConfig.getPlayerBg(),
                        value -> PengramConfig.setPlayerBg(value));
                return -1;
            }
            case BTN_COVER_SHAPE: {
                final CharSequence[] options = new CharSequence[3];
                for (int a = 0; a < options.length; ++a) {
                    options[a] = getString(PengramConfig.getCoverShapeName(a));
                }
                showChoicePicker(getString(R.string.PengramCoverShape), options, PengramConfig.getCoverShape(),
                        value -> PengramConfig.setCoverShape(value));
                return -1;
            }
            case BTN_LYRICS_ANIM: {
                final CharSequence[] options = new CharSequence[PengramConfig.LYRICS_ANIM_COUNT];
                for (int a = 0; a < options.length; ++a) {
                    options[a] = getString(PengramConfig.getLyricsAnimName(a));
                }
                showChoicePicker(getString(R.string.PengramLyricsAnim), options, PengramConfig.getLyricsAnim(),
                        value -> PengramConfig.setLyricsAnim(value));
                return -1;
            }
            case BTN_LYRICS_ALIGN: {
                final CharSequence[] options = new CharSequence[3];
                for (int a = 0; a < options.length; ++a) {
                    options[a] = getString(PengramConfig.getLyricsAlignName(a));
                }
                showChoicePicker(getString(R.string.PengramLyricsAlign), options, PengramConfig.getLyricsAlign(),
                        value -> PengramConfig.setLyricsAlign(value));
                return -1;
            }
            case BTN_TRACK_CARD_FORMAT: {
                showChoicePicker(getString(R.string.PengramTrackCardFormat), new CharSequence[]{
                        getString(R.string.PengramTrackCardImage), getString(R.string.PengramTrackCardText)
                }, PengramConfig.getTrackCardFormat(), PengramConfig::setTrackCardFormat);
                return -1;
            }
            case BTN_TRACK_FORWARD_MODE: {
                final CharSequence[] options = new CharSequence[]{
                        org.telegram.ui.Components.PengramTrackForward.modeName(PengramConfig.TRACK_FORWARD_ASK),
                        org.telegram.ui.Components.PengramTrackForward.modeName(PengramConfig.TRACK_FORWARD_AS_ME),
                        org.telegram.ui.Components.PengramTrackForward.modeName(PengramConfig.TRACK_FORWARD_WITH_AUTHOR)
                };
                showChoicePicker(getString(R.string.PengramTrackForwardMode), options, PengramConfig.getTrackForwardMode(),
                        value -> PengramConfig.setTrackForwardMode(value));
                return -1;
            }
            case BTN_LYRICS_CLEAR: {
                org.telegram.messenger.PengramLyrics.clearAll();
                if (listView != null && listView.adapter != null) {
                    listView.adapter.update(true);
                }
                return -1;
            }
            case BTN_BOOST_OFF:
                PengramConfig.setSpeedBoost(PengramConfig.BOOST_OFF);
                updateAll = true;
                break;
            case BTN_BOOST_FAST:
                PengramConfig.setSpeedBoost(PengramConfig.BOOST_FAST);
                updateAll = true;
                break;
            case BTN_BOOST_EXTREME:
                PengramConfig.setSpeedBoost(PengramConfig.BOOST_EXTREME);
                updateAll = true;
                break;
            case BTN_PLAYER_ACCENT:
                showPlayerAccentPicker();
                break;
            case BTN_PLAYER_BEAT: {
                final CharSequence[] options = new CharSequence[]{
                        getString(R.string.PengramPlayerBeatOff),
                        getString(R.string.PengramPlayerBeatSoft),
                        getString(R.string.PengramPlayerBeatNormal),
                        getString(R.string.PengramPlayerBeatJuicy)
                };
                showChoicePicker(getString(R.string.PengramPlayerBeat), options,
                        PengramConfig.getPlayerBeatMode(), value -> {
                            PengramConfig.setPlayerBeatMode(value);
                            if (listView != null && listView.adapter != null) {
                                listView.adapter.update(true);
                            }
                        });
                break;
            }
            case BTN_EMPTY_COVER: {
                final CharSequence[] options = new CharSequence[]{
                        getString(R.string.PengramEmptyCoverPenguin),
                        getString(R.string.PengramEmptyCoverHide),
                        getString(R.string.PengramEmptyCoverPlain)
                };
                showChoicePicker(getString(R.string.PengramEmptyCover), options,
                        PengramConfig.getEmptyCoverMode(), value -> {
                            PengramConfig.setEmptyCoverMode(value);
                            if (listView != null && listView.adapter != null) {
                                listView.adapter.update(true);
                            }
                        });
                break;
            }
        }
        return updateAll ? 1 : 0;
    }

    @Override
    protected void onGenericToggled(UItem item, View view) {
            if (item.id == boolId(PengramConfig.KEY_DISABLE_VOICE_PROXIMITY)) {
                org.telegram.messenger.MediaController.getInstance().onPengramProximitySettingChanged();
            }
            if (item.id == boolId(PengramConfig.KEY_CALL_RECORDING)) {
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
            }
            if (item.id == boolId(PengramConfig.KEY_PLAYER_FAVORITES)) {
                org.telegram.messenger.PengramMusicFavorites.notifyServiceChanged();
                final org.telegram.messenger.MessageObject playing = org.telegram.messenger.MediaController.getInstance().getPlayingMessageObject();
                NotificationCenter.getInstance(currentAccount).postNotificationName(
                        NotificationCenter.messagePlayingPlayStateChanged, playing != null ? playing.getId() : 0);
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
            }
            if (item.id == boolId(PengramConfig.KEY_PLAYER_FAV_SHOW_FULL_PLAYER)
                    || item.id == boolId(PengramConfig.KEY_PLAYER_FAV_SHOW_MINI_PLAYER)
                    || item.id == boolId(PengramConfig.KEY_PLAYER_FAV_SHOW_CHAT_LIST)
                    || item.id == boolId(PengramConfig.KEY_PLAYER_FAV_SHOW_NOTIFICATION)) {
                org.telegram.messenger.PengramMusicFavorites.notifyServiceChanged();
                final org.telegram.messenger.MessageObject playing = org.telegram.messenger.MediaController.getInstance().getPlayingMessageObject();
                NotificationCenter.getInstance(currentAccount).postNotificationName(
                        NotificationCenter.messagePlayingPlayStateChanged, playing != null ? playing.getId() : 0);
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
            }
    }

    @Override
    protected void onSectionActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        if (requestCode == REQUEST_PICK_VOICE_PROFILE) {
            if (resultCode == android.app.Activity.RESULT_OK && data != null && data.getData() != null) {
                final android.net.Uri uri = data.getData();
                Utilities.globalQueue.postRunnable(() -> {
                    org.telegram.messenger.PengramVoiceProfile profile = null;
                    try (java.io.InputStream input = ApplicationLoader.applicationContext
                            .getContentResolver().openInputStream(uri)) {
                        if (input == null) throw new java.io.IOException("Profile unavailable");
                        byte[] chunk = new byte[1024];
                        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                        int n;
                        while ((n = input.read(chunk)) != -1) {
                            if (bytes.size() + n > 8192) throw new java.io.IOException("Profile too large");
                            bytes.write(chunk, 0, n);
                        }
                        String json = new String(bytes.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
                        profile = org.telegram.messenger.PengramVoiceProfile.parse(json.replace("\uFEFF", "").trim());
                    } catch (Throwable error) {
                        FileLog.e(error);
                    }
                    final org.telegram.messenger.PengramVoiceProfile ready = profile;
                    AndroidUtilities.runOnUIThread(() -> {
                        if (getContext() == null) return;
                        if (ready == null) {
                            BulletinFactory.of(this).createErrorBulletin(getString(R.string.PengramVoiceProfileInvalid)).show();
                            return;
                        }
                        ready.apply();
                        if (voicePreview != null) voicePreview.update();
                        if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                                getString(R.string.PengramVoiceProfileImported)).show();
                    });
                });
            }
            return;
        }
    }

    /** значение строки «Цвет плеера»: название режима и сам цвет кружком */
    private CharSequence playerAccentValue() {
        final int mode = PengramConfig.getPlayerAccentMode();
        final String name = getString(PengramConfig.getPlayerAccentName(mode));
        if (mode != PengramConfig.PLAYER_ACCENT_CUSTOM) {
            return name;
        }
        final android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder("\u25CF  ");
        sb.setSpan(new android.text.style.ForegroundColorSpan(PengramConfig.getPlayerAccentColor()),
                0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append(name);
        return sb;
    }

    private void showPlayerAccentPicker() {
        final boolean monetSupported = android.os.Build.VERSION.SDK_INT >= 31;
        final CharSequence[] options = new CharSequence[]{
                getString(R.string.PengramPlayerAccentCover),
                getString(R.string.PengramPlayerAccentTheme),
                monetSupported
                        ? getString(R.string.PengramPlayerAccentMonet)
                        : getString(R.string.PengramPlayerAccentMonet) + " \u00b7 " + getString(R.string.PengramMonetUnsupportedShort),
                getString(R.string.PengramPlayerAccentCustom)
        };
        showChoicePicker(getString(R.string.PengramPlayerAccent), options,
                PengramConfig.getPlayerAccentMode(), value -> {
                    if (value == PengramConfig.PLAYER_ACCENT_MONET && !monetSupported) {
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.info,
                                getString(R.string.PengramMonetUnsupported)).show();
                        return;
                    }
                    PengramConfig.setPlayerAccentMode(value);
                    if (value == PengramConfig.PLAYER_ACCENT_CUSTOM) {
                        showPlayerColorPicker();
                        return;
                    }
                    if (listView != null && listView.adapter != null) {
                        listView.adapter.update(true);
                    }
                });
    }

    /** выбор оттенка: каждый пункт нарисован своим цветом, чтобы выбирать глазами */
    private void showPlayerColorPicker() {
        final CharSequence[] names = new CharSequence[PLAYER_PALETTE.length];
        int selected = 0;
        for (int a = 0; a < PLAYER_PALETTE.length; a++) {
            final android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder("\u25CF   ");
            sb.setSpan(new android.text.style.ForegroundColorSpan(PLAYER_PALETTE[a]),
                    0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.append(String.format(java.util.Locale.US, "#%06X", PLAYER_PALETTE[a] & 0xFFFFFF));
            names[a] = sb;
            if (PLAYER_PALETTE[a] == PengramConfig.getPlayerAccentColor()) {
                selected = a;
            }
        }
        showChoicePicker(getString(R.string.PengramPlayerAccentCustom), names, selected, value -> {
            PengramConfig.setPlayerAccentColor(PLAYER_PALETTE[value]);
            PengramConfig.setPlayerAccentMode(PengramConfig.PLAYER_ACCENT_CUSTOM);
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
        });
    }

    private String voiceGainPresetName(int preset) {
        final int[] names = {R.string.PengramVoiceGainOff, R.string.PengramVoiceGainClear,
                R.string.PengramVoiceGainLoud, R.string.PengramVoiceGainBattle,
                R.string.PengramVoiceGainCustom, R.string.PengramVoiceGainOverload};
        return preset == PengramConfig.VOICE_GAIN_OFF ? getString(names[preset])
                : LocaleController.formatString(names[preset], PengramConfig.getVoiceGainDbForPreset(preset));
    }

    private void fillMedia(ArrayList<UItem> items) {
        items.add(UItem.asHeader(getString(R.string.PengramBoostHeader)));
        items.add(UItem.asRadio(BTN_BOOST_OFF, getString(R.string.PengramBoostOff)).setChecked(PengramConfig.getSpeedBoost() == PengramConfig.BOOST_OFF));
        items.add(UItem.asRadio(BTN_BOOST_FAST, getString(R.string.PengramBoostFast)).setChecked(PengramConfig.getSpeedBoost() == PengramConfig.BOOST_FAST));
        items.add(UItem.asRadio(BTN_BOOST_EXTREME, getString(R.string.PengramBoostExtreme)).setChecked(PengramConfig.getSpeedBoost() == PengramConfig.BOOST_EXTREME));
        items.add(UItem.asShadow(getString(R.string.PengramBoostInfo)));

        final int mode = PengramConfig.getVoiceChangerMode();

        if (voicePreview == null) {
            voicePreview = new VoicePreviewView(getContext());
        }
        voicePreview.update();
        items.add(UItem.asCustom(voicePreview));
        items.add(UItem.asShadow(getString(PengramVoiceChanger.isBypassedForPerformance()
                ? mode == PengramVoiceChanger.MODE_ANONYMOUS
                    ? R.string.PengramVoiceAnonymousMuted : R.string.PengramVoicePerformancePaused
                : R.string.PengramVoicePreviewVisualOnly)));

        items.add(UItem.asHeader(getString(R.string.PengramVoiceHeader)));
        // Вместо простыни радио-кнопок — сетка карточек: все режимы видно сразу.
        if (voicePicker == null) {
            voicePicker = new org.telegram.ui.Components.PengramVoicePickerView(getContext(), getResourceProvider());
            voicePicker.setOnModeSelected(selectedMode -> {
                if (voicePreview != null) {
                    voicePreview.update();
                }
                if (listView != null && listView.adapter != null) {
                    listView.adapter.update(true);
                }
            });
        }
        voicePicker.update();
        items.add(UItem.asCustom(voicePicker));
        final CharSequence currentVoiceDescription = mode == PengramVoiceChanger.MODE_CUSTOM ? null : voiceModeDescription(mode);
        if (!TextUtils.isEmpty(currentVoiceDescription)) {
            items.add(UItem.asShadow(currentVoiceDescription));
        }
        if (mode == PengramVoiceChanger.MODE_CUSTOM) {
            items.add(UItem.asHeader(getString(R.string.PengramVoicePitch)));
            items.add(UItem.asIntSlideView(
                    1,
                    -12, PengramConfig.getVoiceChangerPitch(), 12,
                    value -> value > 0 ? "+" + value + " st" : value + " st",
                    value -> {
                        PengramConfig.setVoiceChangerPitch(value);
                        PengramVoiceChanger.reset();
                        if (voicePreview != null) {
                            voicePreview.update();
                        }
                    }
            ));
        }
        if (mode == PengramVoiceChanger.MODE_CUSTOM) {
            items.add(UItem.asHeader(getString(R.string.PengramVoiceFormant)));
            items.add(UItem.asIntSlideView(1, -6, PengramConfig.getVoiceFormant(), 6,
                    value -> "" + value, value -> {
                        PengramConfig.setIntValue(PengramConfig.KEY_VOICE_FORMANT, value);
                        PengramVoiceChanger.reset();
                    }));
            items.add(UItem.asHeader(getString(R.string.PengramVoiceEcho)));
            items.add(UItem.asIntSlideView(1, 0, PengramConfig.getVoiceEcho(), 5,
                    value -> "" + value, value -> PengramConfig.setIntValue(PengramConfig.KEY_VOICE_ECHO, value)));
        }
        if (mode == PengramVoiceChanger.MODE_CUSTOM) {
            items.add(UItem.asHeader(getString(R.string.PengramVoiceStudioDrive)));
            items.add(UItem.asIntSlideView(1, 0, PengramConfig.getVoiceStudioDrive(), 6,
                    value -> String.valueOf(value), value ->
                            PengramConfig.setIntValue(PengramConfig.KEY_VOICE_STUDIO_DRIVE, value)));
            items.add(UItem.asHeader(getString(R.string.PengramVoiceStudioRobot)));
            items.add(UItem.asIntSlideView(1, 0, PengramConfig.getVoiceStudioRobot(), 6,
                    value -> String.valueOf(value), value ->
                            PengramConfig.setIntValue(PengramConfig.KEY_VOICE_STUDIO_ROBOT, value)));
        }
        if (mode == PengramVoiceChanger.MODE_CUSTOM || mode == PengramVoiceChanger.MODE_ASSISTANT
                || mode == PengramVoiceChanger.MODE_ARMOR) {
            items.add(UItem.asHeader(getString(R.string.PengramVoiceStudioMix)));
            items.add(UItem.asIntSlideView(1, 0, PengramConfig.getVoiceStudioMix(), 100,
                    value -> value + "%", value -> PengramConfig.setIntValue(PengramConfig.KEY_VOICE_STUDIO_MIX, value)));
        }
        items.add(UItem.asHeader(getString(R.string.PengramVoiceStudioHeader)));
        PengramVoiceSelfPreview.setOnStateChanged(() -> AndroidUtilities.runOnUIThread(this::updateList));
        final boolean selfRecording = PengramVoiceSelfPreview.isRecording();
        items.add(UItem.asButton(BTN_VOICE_SELF_RECORD, selfRecording ? R.drawable.msg_block : R.drawable.msg_tone_on,
                getString(selfRecording ? R.string.PengramVoiceRecordStop : R.string.PengramVoiceRecordStart)));
        if (!selfRecording && PengramVoiceSelfPreview.hasRecording()) {
            items.add(UItem.asButton(BTN_VOICE_SELF_PLAY, R.drawable.msg_played,
                    getString(R.string.PengramVoicePlayPreview)));
        }
        items.add(UItem.asShadow(getString(R.string.PengramVoiceStudioInfo)));
        items.add(UItem.asButton(BTN_VOICE_PROFILE_COPY, R.drawable.msg_copy,
                getString(R.string.PengramVoiceProfileCopy)));
        items.add(UItem.asButton(BTN_VOICE_PROFILE_IMPORT, R.drawable.msg_download,
                getString(R.string.PengramVoiceProfileImport)));
        items.add(UItem.asShadow(getString(R.string.PengramVoiceProfileInfo)));
        if (mode == PengramVoiceChanger.MODE_ANONYMOUS) {
            items.add(UItem.asShadow(getString(R.string.PengramVoiceAnonymousInfo)));
        } else {
            items.add(UItem.asShadow(getString(R.string.PengramVoiceInfo)));
        }

        if (mode == PengramVoiceChanger.MODE_TROLLING || mode == PengramVoiceChanger.MODE_BARRIER) {
            items.add(UItem.asShadow(getString(mode == PengramVoiceChanger.MODE_BARRIER
                    ? R.string.PengramVoiceBarrierInfo : R.string.PengramVoiceTrollingGainBypass)));
        } else {
            // Independent manual gain and intentional distortion. The dedicated
            // speech-leveling mode does not stack these controls on top of itself.
            items.add(UItem.asHeader(getString(R.string.PengramVoiceGainHeader)));
            final int gainPreset = PengramConfig.getVoiceGainPreset();
            items.add(UItem.asSettingsCell(BTN_VOICE_GAIN_PRESET, R.drawable.msg_customize,
                    getString(R.string.PengramVoiceGainPreset), voiceGainPresetName(gainPreset)));
            items.add(UItem.asIntSlideView(1, 0, PengramConfig.getVoiceGainDb(), PengramConfig.VOICE_GAIN_MAX_DB,
                    value -> value > 0 ? "+" + value + " dB" : "0 dB",
                    PengramConfig::setVoiceGainDb));
            items.add(UItem.asHeader(getString(R.string.PengramVoiceOverdrive)));
            items.add(UItem.asIntSlideView(1, 0, PengramConfig.getVoiceGainDrive(), 100,
                    value -> value + "%", PengramConfig::setVoiceGainDrive));
            items.add(UItem.asButton(BTN_VOICE_GAIN_MAXIMUM, R.drawable.msg_customize,
                    getString(R.string.PengramVoiceGainMaximum)));
            items.add(UItem.asShadow(getString(R.string.PengramVoiceGainInfo)));
        }

        items.add(UItem.asHeader(getString(R.string.PengramVoiceAmbienceHeader)));
        final int ambience = PengramConfig.getVoiceAmbience();
        items.add(UItem.asSettingsCell(BTN_VOICE_AMBIENCE, R.drawable.msg_tone_on,
                getString(R.string.PengramVoiceAmbience), voiceAmbienceName(ambience)));
        if (ambience != PengramVoiceChanger.AMBIENCE_OFF) {
            items.add(UItem.asHeader(getString(R.string.PengramVoiceAmbienceLevel)));
            items.add(UItem.asIntSlideView(1, 5, PengramConfig.getVoiceAmbienceLevel(), 100,
                    value -> value + "%", PengramConfig::setVoiceAmbienceLevel));
            items.add(checkInfo(PengramConfig.KEY_VOICE_AMBIENCE_DUCK, true,
                    getString(R.string.PengramVoiceAmbienceDuck),
                    getString(R.string.PengramVoiceAmbienceDuckInfo)));
            final boolean playing = org.telegram.ui.Components.PengramVoiceAmbiencePlayer.isPlaying();
            items.add(UItem.asButton(BTN_VOICE_AMBIENCE_PREVIEW,
                    playing ? R.drawable.msg_block : R.drawable.msg_played,
                    getString(playing
                            ? R.string.PengramVoiceAmbienceStopPreview
                            : R.string.PengramVoiceAmbiencePlayPreview)));
        }
        items.add(UItem.asShadow(getString(R.string.PengramVoiceAmbienceInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramVoiceSources)));
        items.add(check(PengramConfig.KEY_VOICE_MESSAGES, true, getString(R.string.PengramVoiceMessages)));
        items.add(check(PengramConfig.KEY_VOICE_ROUND, true, getString(R.string.PengramVoiceRound)));
        items.add(check(PengramConfig.KEY_VOICE_CALLS, true, getString(R.string.PengramVoiceCalls)));
        items.add(UItem.asShadow(getString(R.string.PengramVoiceSourcesInfo)));
        items.add(UItem.asHeader(getString(R.string.PengramVoiceGate)));
        items.add(UItem.asIntSlideView(1, 0, PengramConfig.getVoiceGate(), 3,
                value -> "" + value, value -> PengramConfig.setIntValue(PengramConfig.KEY_VOICE_GATE, value)));

        items.add(UItem.asHeader(getString(R.string.PengramStreamHeader)));
        items.add(tgCheck(BTN_EXTRA_BASE + 40, getString(R.string.EnableStreaming), () -> SharedConfig.streamMedia, SharedConfig::toggleStreamMedia));
        items.add(tgCheck(BTN_EXTRA_BASE + 41, getString(R.string.PengramStreamAllVideo), () -> SharedConfig.streamAllVideo, SharedConfig::toggleStreamAllVideo));
        items.add(tgCheck(BTN_EXTRA_BASE + 42, getString(R.string.PengramStreamMkv), () -> SharedConfig.streamMkv, SharedConfig::toggleStreamMkv));
        items.add(tgCheck(BTN_EXTRA_BASE + 43, getString(R.string.PengramSaveStream), () -> SharedConfig.saveStreamMedia, SharedConfig::toggleSaveStreamMedia));
        items.add(UItem.asShadow(getString(R.string.PengramStreamInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramAutoplayHeader)));
        items.add(liteCheck(BTN_EXTRA_BASE + 44, LiteMode.FLAG_AUTOPLAY_GIFS, getString(R.string.LiteOptionsAutoplayGifs)));
        items.add(liteCheck(BTN_EXTRA_BASE + 45, LiteMode.FLAG_AUTOPLAY_VIDEOS, getString(R.string.LiteOptionsAutoplayVideo)));
        items.add(tgCheck(BTN_EXTRA_BASE + 46, getString(R.string.NextMediaTap), () -> SharedConfig.nextMediaTap, SharedConfig::toggleNextMediaTap));
        items.add(tgCheck(BTN_EXTRA_BASE + 47, getString(R.string.PengramSortFilesByName), () -> SharedConfig.sortFilesByName, SharedConfig::toggleSortFilesByName));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.PengramCameraHeader)));
        items.add(tgCheck(BTN_EXTRA_BASE + 50, getString(R.string.PengramInAppCamera), () -> SharedConfig.inappCamera, SharedConfig::toggleInappCamera));
        items.add(tgCheck(BTN_EXTRA_BASE + 51, getString(R.string.PengramBigCameraRound), () -> SharedConfig.bigCameraForRound, SharedConfig::toggleRoundCamera));
        items.add(UItem.asSettingsCell(BTN_EXTRA_BASE + 52, R.drawable.msg_videocall, getString(R.string.RoundVideoSettings), null));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.PengramAudioHeader)));
        items.add(checkInfo(PengramConfig.KEY_DISABLE_VOICE_PROXIMITY, true,
                getString(R.string.PengramDisableVoiceProximity),
                getString(R.string.PengramDisableVoiceProximityInfo)));
        // Своя расшифровка голосовых живёт с аудио-настройками, а не в призраке.
        items.add(checkInfo(PengramConfig.KEY_LOCAL_VOICE_TRANSCRIPTION, true,
                getString(R.string.PengramLocalTranscribe),
                getString(R.string.PengramLocalTranscribeInfo)));
        items.add(tgCheck(BTN_EXTRA_BASE + 60, getString(R.string.RaiseToSpeak), () -> SharedConfig.raiseToSpeak, SharedConfig::toggleRaiseToSpeak));
        items.add(tgCheck(BTN_EXTRA_BASE + 61, getString(R.string.RaiseToListen), () -> SharedConfig.raiseToListen, SharedConfig::toggleRaiseToListen));
        items.add(tgCheck(BTN_EXTRA_BASE + 62, getString(R.string.PengramPauseOnRecord), () -> SharedConfig.pauseMusicOnRecord, SharedConfig::togglePauseMusicOnRecord));
        items.add(tgCheck(BTN_EXTRA_BASE + 63, getString(R.string.PengramNoiseSuppression), () -> SharedConfig.noiseSupression, SharedConfig::toggleNoiseSupression));
        items.add(tgCheck(BTN_EXTRA_BASE + 64, getString(R.string.PengramVoiceEffectsOff), () -> SharedConfig.disableVoiceAudioEffects, SharedConfig::toggleDisableVoiceAudioEffects));
        items.add(tgCheck(BTN_EXTRA_BASE + 67, getString(R.string.PauseMusicOnMedia), () -> SharedConfig.pauseMusicOnMedia, SharedConfig::togglePauseMusicOnMedia));
        items.add(UItem.asShadow(getString(R.string.PengramAudioInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramCallRecordings)));
        items.add(checkInfo(PengramConfig.KEY_CALL_RECORDING, false,
                getString(R.string.PengramCallRecording),
                getString(R.string.PengramCallRecordingInfo)));
        if (PengramConfig.isCallRecordingEnabled()) {
            items.add(checkInfo(PengramConfig.KEY_CALL_RECORDING_AUTO, true,
                    getString(R.string.PengramCallRecordingAuto),
                    getString(R.string.PengramCallRecordingAutoInfo)));
            items.add(checkInfo(PengramConfig.KEY_CALL_RECORDING_BUTTON, true,
                    getString(R.string.PengramCallRecordingButton),
                    getString(R.string.PengramCallRecordingButtonInfo)));
            items.add(check(PengramConfig.KEY_CALL_RECORDING_OWN, true, getString(R.string.PengramCallRecordingOwn)));
            items.add(UItem.asSettingsCell(BTN_CALL_RECORDING_LIMIT, R.drawable.msg_download,
                    getString(R.string.PengramCallRecordingLimit),
                    LocaleController.formatString(R.string.PengramCallRecordingLimitValue, String.valueOf(PengramConfig.getCallRecordingLimitMb()))));
            items.add(UItem.asSettingsCell(BTN_CALL_RECORDING_FORMAT, R.drawable.msg_share,
                    getString(R.string.PengramCallRecordingFormat),
                    getString(PengramConfig.getCallRecordingFormat() == PengramConfig.CALL_RECORDING_FORMAT_AAC
                            ? R.string.PengramCallRecordingFormatAac
                            : R.string.PengramCallRecordingFormatOpus)));
        }
        items.add(UItem.asSettingsCell(BTN_CALL_RECORDINGS, R.drawable.msg_videocall,
                getString(R.string.PengramCallRecordings), callRecordingsSummary()));
        items.add(UItem.asShadow(getString(R.string.PengramCallRecordingLibraryInfo)));

    }

    private CharSequence callRecordingsSummary() {
        final long used = org.telegram.ui.Dictation.PengramCallRecorder.librarySizeBytes(currentAccount);
        final long limit = (long) PengramConfig.getCallRecordingLimitMb() * 1024L * 1024L;
        return AndroidUtilities.formatFileSize(used) + " / " + AndroidUtilities.formatFileSize(limit);
    }

    private CharSequence voiceModeDescription(int mode) {
        switch (mode) {
            case PengramVoiceChanger.MODE_OFF: return getString(R.string.PengramVoiceOffValue);
            case PengramVoiceChanger.MODE_ROBOT: return getString(R.string.PengramVoiceRobotValue);
            case PengramVoiceChanger.MODE_ANONYMOUS: return getString(R.string.PengramVoiceAnonymousValue);
            case PengramVoiceChanger.MODE_ALIEN: return getString(R.string.PengramVoiceAlienValue);
            case PengramVoiceChanger.MODE_RADIO: return getString(R.string.PengramVoiceRadioValue);
            case PengramVoiceChanger.MODE_PHONE: return getString(R.string.PengramVoicePhoneValue);
            case PengramVoiceChanger.MODE_ASSISTANT: return getString(R.string.PengramVoiceAssistantInfo);
            case PengramVoiceChanger.MODE_ARMOR: return getString(R.string.PengramVoiceArmorInfo);
            case PengramVoiceChanger.MODE_TROLLING: return getString(R.string.PengramVoiceTrollingInfo);
            case PengramVoiceChanger.MODE_BARRIER: return getString(R.string.PengramVoiceBarrierInfo);
            case PengramVoiceChanger.MODE_CAVE: return getString(R.string.PengramVoiceCaveValue);
            case PengramVoiceChanger.MODE_UNDERWATER: return getString(R.string.PengramVoiceUnderwaterValue);
            case PengramVoiceChanger.MODE_WHISPER: return getString(R.string.PengramVoiceWhisperValue);
            case PengramVoiceChanger.MODE_DEMON: return getString(R.string.PengramVoiceDemonValue);
        }
        if (mode == PengramVoiceChanger.MODE_CUSTOM) {
            final int st = PengramConfig.getVoiceChangerPitch();
            return (st > 0 ? "+" + st : String.valueOf(st)) + " st";
        }
        final float factor = PengramVoiceChanger.getPitchFactor(mode);
        final int semitones = Math.round((float) (12.0 * Math.log(factor) / Math.log(2.0)));
        return String.format(java.util.Locale.US, "%s%d st  \u00b7  \u00d7%.2f", semitones > 0 ? "+" : "", semitones, factor);
    }

    /** Плеер — Spotify-режим и текст песни */
    private void fillPlayer(ArrayList<UItem> items) {
        // живая миниатюра плеера: по нажатию перебирает оформления прямо на месте
        if (playerMock == null && getContext() != null) {
            playerMock = new org.telegram.ui.Components.PengramPlayerMockView(getContext(), PengramConfig.getPlayerStyle());
            playerMock.setAccent(Theme.getColor(Theme.key_featuredStickers_addButton));
            playerMock.setOnClickListener(v -> {
                final int next = (PengramConfig.getPlayerStyle() + 1) % PengramConfig.PLAYER_STYLE_COUNT;
                PengramConfig.setPlayerStyle(next);
                playerMock.setStyle(next);
                AndroidUtilities.vibrateCursor(v);
                if (listView != null && listView.adapter != null) {
                    listView.adapter.update(true);
                }
            });
        }
        if (playerMock != null) {
            playerMock.setStyle(PengramConfig.getPlayerStyle());
            items.add(UItem.asCustom(playerMock, 150));
            items.add(UItem.asShadow(getString(R.string.PengramPlayerPreviewInfo)));
        }

        items.add(UItem.asHeader(getString(R.string.PengramPlayerHeader)));
        items.add(UItem.asSettingsCell(BTN_PLAYER_STYLE, R.drawable.msg_played, getString(R.string.PengramPlayerLook), getString(PengramConfig.getPlayerStyleName(PengramConfig.getPlayerStyle()))));
        items.add(UItem.asSettingsCell(BTN_PLAYER_SEEK_STYLE, R.drawable.msg_played,
                getString(R.string.PengramPlayerSeekStyle),
                getString(PengramConfig.getPlayerSeekStyleName(PengramConfig.getPlayerSeekStyle()))));
        items.add(check(PengramConfig.KEY_PLAYER_SCRUB_PREVIEW, false, getString(R.string.PengramPlayerScrubPreview)));
        if (PengramConfig.isNewPlayer()) {
            items.add(UItem.asSettingsCell(BTN_PLAYER_BG, R.drawable.msg_theme, getString(R.string.PengramPlayerBg), getString(PengramConfig.getPlayerBgName(PengramConfig.getPlayerBg()))));
            items.add(UItem.asSettingsCell(BTN_PLAYER_ACCENT, R.drawable.msg_palette,
                    getString(R.string.PengramPlayerAccent), playerAccentValue()));
            items.add(UItem.asSettingsCell(BTN_COVER_SHAPE, R.drawable.msg_photos, getString(R.string.PengramCoverShape), getString(PengramConfig.getCoverShapeName(PengramConfig.getCoverShape()))));
            items.add(check(PengramConfig.KEY_PLAYER_BLUR, true, getString(R.string.PengramPlayerBlur)));
            // что показывать, когда у трека нет картинки
            items.add(UItem.asSettingsCell(BTN_EMPTY_COVER, R.drawable.pengram_penguin_glyph,
                    getString(R.string.PengramEmptyCover),
                    getString(PengramConfig.getEmptyCoverName(PengramConfig.getEmptyCoverMode()))));
            if (PengramConfig.isEmptyCoverPenguin()) {
                items.add(checkInfo(PengramConfig.KEY_PENGUIN_DANCE, true,
                        getString(R.string.PengramPlayerPenguinDance), getString(R.string.PengramPlayerPenguinDanceInfo)));
            }
        }
        if (PengramConfig.isNewPlayer()) {
            items.add(UItem.asShadow(PengramConfig.isEmptyCoverPenguin()
                    ? getString(R.string.PengramEmptyCoverInfo)
                    : getString(R.string.PengramPlayerAccentInfo)));
            // как сильно плеер отзывается на музыку
            items.add(UItem.asSettingsCell(BTN_PLAYER_BEAT, R.drawable.msg_tone_on,
                    getString(R.string.PengramPlayerBeat),
                    getString(PengramConfig.getPlayerBeatName(PengramConfig.getPlayerBeatMode()))));
            items.add(UItem.asShadow(getString(R.string.PengramPlayerBeatInfo)));
        } else {
            items.add(UItem.asShadow(null));
        }

        // Свайп по свёрнутому плееру: листать треки прямо из шапки
        items.add(UItem.asHeader(getString(R.string.PengramPlayerSwipeHeader)));
        items.add(check(PengramConfig.KEY_PLAYER_SWIPE, true, getString(R.string.PengramPlayerSwipe)));
        if (swipePreview == null) {
            swipePreview = new org.telegram.ui.Components.PengramSwipePreview(getContext());
        }
        swipePreview.setEnabledPreview(PengramConfig.isPlayerSwipe());
        items.add(UItem.asCustom(swipePreview, 104));
        items.add(UItem.asShadow(getString(R.string.PengramPlayerSwipeInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramMiniPlayerQueueHeader)));
        items.add(checkInfo(PengramConfig.KEY_MINI_PLAYER_QUEUE_BTN, true,
                getString(R.string.PengramMiniPlayerQueueBtn),
                getString(R.string.PengramMiniPlayerQueueBtnInfo)));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.PengramPlayerFavoritesHeader)));
        items.add(checkInfo(PengramConfig.KEY_PLAYER_FAVORITES, false,
                getString(R.string.PengramPlayerFavorites),
                getString(R.string.PengramPlayerFavoritesInfo)));
        if (PengramConfig.isPlayerFavoritesEnabled()) {
            items.add(checkInfo(PengramConfig.KEY_PLAYER_FAV_SHOW_FULL_PLAYER, true,
                    getString(R.string.PengramPlayerFavShowFullPlayer),
                    getString(R.string.PengramPlayerFavShowFullPlayerInfo)));
            items.add(UItem.asSettingsCell(BTN_PLAYER_HEART_SIDE, R.drawable.ic_pengram_heart_outline,
                    getString(R.string.PengramPlayerHeartSide),
                    getString(PengramConfig.getPlayerHeartSideName(PengramConfig.getPlayerHeartSide()))));
            items.add(checkInfo(PengramConfig.KEY_PLAYER_FAV_SHOW_MINI_PLAYER, true,
                    getString(R.string.PengramPlayerFavShowMiniPlayer),
                    getString(R.string.PengramPlayerFavShowMiniPlayerInfo)));
            items.add(checkInfo(PengramConfig.KEY_PLAYER_FAV_SHOW_CHAT_LIST, true,
                    getString(R.string.PengramPlayerFavShowChatList),
                    getString(R.string.PengramPlayerFavShowChatListInfo)));
            items.add(checkInfo(PengramConfig.KEY_PLAYER_FAV_SHOW_NOTIFICATION, true,
                    getString(R.string.PengramPlayerFavShowNotification),
                    getString(R.string.PengramPlayerFavShowNotificationInfo)));
            items.add(UItem.asSettingsCell(BTN_PLAYER_FAV_TARGET, R.drawable.ic_pengram_heart_outline,
                    getString(R.string.PengramPlayerFavTarget),
                    org.telegram.messenger.PengramMusicFavorites.getTargetSummary(currentAccount)));
            items.add(checkInfo(PengramConfig.KEY_PLAYER_FAV_CAPTION, true,
                    getString(R.string.PengramPlayerFavCaption),
                    getString(R.string.PengramPlayerFavCaptionInfo)));
            items.add(UItem.asButton(BTN_PLAYER_FAV_OPEN, R.drawable.msg_openin,
                    getString(R.string.PengramPlayerFavOpenVault)));
        }
        items.add(UItem.asShadow(null));

        // Пересылка трека: манера выбирается заранее, кнопка потом не задаёт лишних вопросов
        items.add(UItem.asHeader(getString(R.string.PengramTrackForwardHeader)));
        items.add(checkInfo(PengramConfig.KEY_TRACK_FORWARD_BUTTON, true,
                getString(R.string.PengramTrackForwardButton), getString(R.string.PengramTrackForwardButtonInfo)));
        items.add(checkInfo(PengramConfig.KEY_MUSIC_FORWARD_CLEAN, true,
                getString(R.string.PengramMusicForwardClean), getString(R.string.PengramMusicForwardCleanInfo)));
        if (!PengramConfig.isMusicForwardClean()) {
            // манера и подпись имеют смысл только когда трек пересылается «как есть»
            items.add(UItem.asSettingsCell(BTN_TRACK_FORWARD_MODE, R.drawable.msg_forward,
                    getString(R.string.PengramTrackForwardMode),
                    org.telegram.ui.Components.PengramTrackForward.modeName(PengramConfig.getTrackForwardMode())));
            items.add(checkInfo(PengramConfig.KEY_TRACK_FORWARD_CAPTION, false,
                    getString(R.string.PengramTrackForwardCaption), getString(R.string.PengramTrackForwardCaptionInfo)));
        }
        items.add(UItem.asShadow(org.telegram.ui.Components.PengramTrackForward.buttonHint()));
        items.add(UItem.asHeader(getString(R.string.PengramTrackCardSettings)));
        items.add(UItem.asSettingsCell(BTN_TRACK_CARD_FORMAT, R.drawable.msg_share,
                getString(R.string.PengramTrackCardFormat),
                getString(PengramConfig.getTrackCardFormat() == PengramConfig.TRACK_CARD_IMAGE
                        ? R.string.PengramTrackCardImage : R.string.PengramTrackCardText)));
        items.add(checkInfo(PengramConfig.KEY_TRACK_CARD_LINK, true,
                getString(R.string.PengramTrackCardLink), getString(R.string.PengramTrackCardLinkInfo)));
        if (PengramConfig.getTrackCardFormat() == PengramConfig.TRACK_CARD_IMAGE) {
            items.add(check(PengramConfig.KEY_TRACK_CARD_BRAND, true, getString(R.string.PengramTrackCardBrand)));
        }
        items.add(UItem.asShadow(getString(R.string.PengramTrackCardInfo)));
        items.add(UItem.asHeader(getString(R.string.PengramMusicMetaHeader)));
        items.add(checkInfo(PengramConfig.KEY_SMART_TRACK_RECOGNITION, true,
                getString(R.string.PengramSmartTrackRecognition),
                getString(R.string.PengramSmartTrackRecognitionInfo)));
        items.add(checkInfo(PengramConfig.KEY_MUSIC_SMART_ARTIST, true,
                getString(R.string.PengramMusicSmartArtist), getString(R.string.PengramMusicSmartArtistInfo)));
        items.add(UItem.asShadow(null));

        if (trackListMiniPreview == null) {
            trackListMiniPreview = new org.telegram.ui.Components.PengramTrackListPreviewView(getContext(), PengramConfig.TRACK_LIST_MINI);
        }
        if (trackListPlayerPreview == null) {
            trackListPlayerPreview = new org.telegram.ui.Components.PengramTrackListPreviewView(getContext(), PengramConfig.TRACK_LIST_PLAYER);
        }
        items.add(UItem.asHeader(getString(R.string.PengramTrackListMiniTitle)));
        items.add(UItem.asSettingsCell(BTN_TRACKLIST_VARIANT_MINI, R.drawable.msg_customize, getString(R.string.PengramTrackListVariant),
                getString(PengramConfig.getTrackListVariantName(PengramConfig.trackListStyle(PengramConfig.TRACK_LIST_MINI).variant))));
        items.add(UItem.asCustom(trackListMiniPreview));
        items.add(UItem.asHeader(getString(R.string.PengramTrackListRowHeight)));
        items.add(UItem.asIntSlideView(1, 52, PengramConfig.trackListStyle(PengramConfig.TRACK_LIST_MINI).rowHeightDp, 92,
                value -> value + " dp",
                value -> PengramConfig.setTrackListRowHeight(PengramConfig.TRACK_LIST_MINI, value)));
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.PengramTrackListCover)));
        items.add(UItem.asIntSlideView(1, 32, PengramConfig.trackListStyle(PengramConfig.TRACK_LIST_MINI).coverDp, 64,
                value -> value + " dp",
                value -> PengramConfig.setTrackListCover(PengramConfig.TRACK_LIST_MINI, value)));
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.PengramTrackListCoverRadius)));
        items.add(UItem.asIntSlideView(1, 0, PengramConfig.trackListStyle(PengramConfig.TRACK_LIST_MINI).coverRadiusDp, 20,
                value -> value + " dp",
                value -> PengramConfig.setTrackListCoverRadius(PengramConfig.TRACK_LIST_MINI, value)));
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.PengramTrackListTitleSize)));
        items.add(UItem.asIntSlideView(1, 12, PengramConfig.trackListStyle(PengramConfig.TRACK_LIST_MINI).titleSizeSp, 19,
                value -> value + " sp",
                value -> PengramConfig.setTrackListTitleSize(PengramConfig.TRACK_LIST_MINI, value)));
        items.add(UItem.asShadow(null));
        items.add(check(PengramConfig.trackListKey(PengramConfig.TRACK_LIST_MINI, "Sub"), true, getString(R.string.PengramTrackListSubtitle)));
        items.add(check(PengramConfig.trackListKey(PengramConfig.TRACK_LIST_MINI, "Dur"), true, getString(R.string.PengramTrackListDuration)));
        items.add(check(PengramConfig.trackListKey(PengramConfig.TRACK_LIST_MINI, "Fav"), true, getString(R.string.PengramTrackListFavorite)));
        items.add(UItem.asShadow(getString(R.string.PengramTrackListInfo)));

        items.add(UItem.asHeader(getString(R.string.PengramTrackListPlayerTitle)));
        items.add(UItem.asSettingsCell(BTN_TRACKLIST_VARIANT_PLAYER, R.drawable.msg_customize, getString(R.string.PengramTrackListVariant),
                getString(PengramConfig.getTrackListVariantName(PengramConfig.trackListStyle(PengramConfig.TRACK_LIST_PLAYER).variant))));
        items.add(UItem.asCustom(trackListPlayerPreview));
        items.add(UItem.asHeader(getString(R.string.PengramTrackListRowHeight)));
        items.add(UItem.asIntSlideView(1, 52, PengramConfig.trackListStyle(PengramConfig.TRACK_LIST_PLAYER).rowHeightDp, 92,
                value -> value + " dp",
                value -> PengramConfig.setTrackListRowHeight(PengramConfig.TRACK_LIST_PLAYER, value)));
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.PengramTrackListCover)));
        items.add(UItem.asIntSlideView(1, 32, PengramConfig.trackListStyle(PengramConfig.TRACK_LIST_PLAYER).coverDp, 64,
                value -> value + " dp",
                value -> PengramConfig.setTrackListCover(PengramConfig.TRACK_LIST_PLAYER, value)));
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.PengramTrackListCoverRadius)));
        items.add(UItem.asIntSlideView(1, 0, PengramConfig.trackListStyle(PengramConfig.TRACK_LIST_PLAYER).coverRadiusDp, 20,
                value -> value + " dp",
                value -> PengramConfig.setTrackListCoverRadius(PengramConfig.TRACK_LIST_PLAYER, value)));
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.PengramTrackListTitleSize)));
        items.add(UItem.asIntSlideView(1, 12, PengramConfig.trackListStyle(PengramConfig.TRACK_LIST_PLAYER).titleSizeSp, 19,
                value -> value + " sp",
                value -> PengramConfig.setTrackListTitleSize(PengramConfig.TRACK_LIST_PLAYER, value)));
        items.add(UItem.asShadow(null));
        items.add(check(PengramConfig.trackListKey(PengramConfig.TRACK_LIST_PLAYER, "Sub"), true, getString(R.string.PengramTrackListSubtitle)));
        items.add(check(PengramConfig.trackListKey(PengramConfig.TRACK_LIST_PLAYER, "Dur"), true, getString(R.string.PengramTrackListDuration)));
        items.add(check(PengramConfig.trackListKey(PengramConfig.TRACK_LIST_PLAYER, "Fav"), true, getString(R.string.PengramTrackListFavorite)));
        items.add(UItem.asShadow(getString(R.string.PengramTrackListInfo)));


    }

    /** Текст песни: отдельный экран — в плеере этих строк было больше, чем всего остального */
    private void fillLyrics(ArrayList<UItem> items) {
        if (!PengramConfig.isNewPlayer()) {
            items.add(UItem.asShadow(getString(R.string.PengramLyricsNeedsNewPlayer)));
            return;
        }
            // сначала образец — все слайдеры ниже видно в действии сразу
            if (lyricsPreview == null && getContext() != null) {
                lyricsPreview = new org.telegram.ui.Components.PengramLyricsPreviewView(getContext());
            }
            if (lyricsPreview != null) {
                lyricsPreview.update();
                items.add(UItem.asCustom(lyricsPreview));
                items.add(UItem.asShadow(getString(R.string.PengramLyricsPreviewInfo)));
            }
            items.add(UItem.asHeader(getString(R.string.PengramLyricsSyncHeader)));
            items.add(checkInfo(PengramConfig.KEY_LYRICS_AUTO, true,
                    getString(R.string.PengramLyricsAuto), getString(R.string.PengramLyricsAutoInfo)));
            if (!PengramConfig.isLyricsAuto()) {
                // ручной режим: тут всё то же самое, но руками
                items.add(UItem.asSettingsCell(BTN_LYRICS_SOURCE, R.drawable.msg_download,
                        getString(R.string.PengramLyricsSourceHeader),
                        getString(PengramConfig.getLyricsSourceName(PengramConfig.getLyricsSourceRaw()))));
                items.add(UItem.asShadow(getString(PengramConfig.getLyricsSourceInfo(PengramConfig.getLyricsSourceRaw()))));
                items.add(UItem.asHeader(getString(R.string.PengramLyricsOffset)));
                items.add(UItem.asIntSlideView(1, 0,
                        Math.max(0, Math.min(40, Math.round(PengramConfig.getLyricsOffset() / 100f) + 20)), 40,
                        value -> String.format(java.util.Locale.US, "%+.1f c", (value - 20) * 0.1f),
                        value -> PengramConfig.setLyricsOffset((value - 20) * 100)));
                items.add(UItem.asShadow(getString(R.string.PengramLyricsOffsetInfo)));
            } else {
                items.add(UItem.asShadow(getString(R.string.PengramLyricsAutoDetails)));
            }
            // Source selection can be automatic without overriding either of
            // these independent, default-on playback/visual choices.
            items.add(checkInfo(PengramConfig.KEY_LYRICS_STRETCH, true,
                    getString(R.string.PengramLyricsStretch), getString(R.string.PengramLyricsStretchInfo)));
            items.add(checkInfo(PengramConfig.KEY_LYRICS_SMOOTH, true,
                    getString(R.string.PengramLyricsSmooth), getString(R.string.PengramLyricsSmoothInfo)));
            items.add(UItem.asShadow(null));

            items.add(UItem.asHeader(getString(R.string.PengramLyricsHeader)));
            items.add(UItem.asSettingsCell(BTN_LYRICS_ANIM, R.drawable.msg_customize, getString(R.string.PengramLyricsAnim), getString(PengramConfig.getLyricsAnimName(PengramConfig.getLyricsAnim()))));
            items.add(UItem.asSettingsCell(BTN_LYRICS_ALIGN, R.drawable.msg_message, getString(R.string.PengramLyricsAlign), getString(PengramConfig.getLyricsAlignName(PengramConfig.getLyricsAlign()))));
            items.add(check(PengramConfig.KEY_LYRICS_BOLD, true, getString(R.string.PengramLyricsBold)));
            items.add(check(PengramConfig.KEY_LYRICS_SHADOW, true, getString(R.string.PengramLyricsShadow)));
            items.add(check(PengramConfig.KEY_LYRICS_AUTOSCROLL, true, getString(R.string.PengramLyricsAutoScroll)));
            items.add(UItem.asShadow(getString(R.string.PengramLyricsAnimInfo)));

            items.add(UItem.asHeader(getString(R.string.PengramLyricsSize)));
            items.add(UItem.asIntSlideView(1, 14, PengramConfig.getLyricsSize(), 40,
                    value -> value + " dp",
                    value -> {
                        PengramConfig.setLyricsSize(value);
                        if (lyricsPreview != null) {
                            lyricsPreview.update();
                        }
                    }));
            items.add(UItem.asShadow(null));

            items.add(UItem.asHeader(getString(R.string.PengramLyricsDim)));
            items.add(UItem.asIntSlideView(1, 5, PengramConfig.getLyricsDim(), 100,
                    value -> value + "%",
                    value -> {
                        PengramConfig.setLyricsDim(value);
                        if (lyricsPreview != null) {
                            lyricsPreview.update();
                        }
                    }));
            items.add(UItem.asShadow(getString(R.string.PengramLyricsDimInfo)));

            items.add(UItem.asHeader(getString(R.string.PengramLyricsSpeed)));
            items.add(UItem.asIntSlideView(1, 25, PengramConfig.getLyricsSpeed(), 300,
                    value -> value + "%",
                    value -> PengramConfig.setLyricsSpeed(value)));
            items.add(UItem.asShadow(null));

            items.add(UItem.asHeader(getString(R.string.PengramHeaderLyrics)));
            items.add(checkInfo(PengramConfig.KEY_HEADER_LYRICS, true, getString(R.string.PengramHeaderLyricsOn), getString(R.string.PengramHeaderLyricsInfo)));
            if (PengramConfig.isHeaderLyrics()) {
                items.add(UItem.asSettingsCell(BTN_HEADER_LYRICS_ANIM, R.drawable.msg_customize, getString(R.string.PengramHeaderLyricsAnim),
                        PengramConfig.getHeaderLyricsAnim() < 0
                                ? getString(R.string.PengramHeaderLyricsAnimSame)
                                : getString(PengramConfig.getLyricsAnimName(PengramConfig.getHeaderLyricsAnim()))));
                items.add(UItem.asSettingsCell(BTN_HEADER_ISLAND_STYLE, R.drawable.msg_customize, getString(R.string.PengramHeaderIslandStyle),
                        getString(PengramConfig.getHeaderIslandStyleName(PengramConfig.getHeaderIslandStyle()))));
                if (headerIslandPreview == null) {
                    headerIslandPreview = new org.telegram.ui.Components.PengramIslandPreviewView(getContext(), getResourceProvider());
                }
                items.add(UItem.asCustom(headerIslandPreview, 84));
                items.add(checkInfo(PengramConfig.KEY_HEADER_LYRICS_MARQUEE, true, getString(R.string.PengramHeaderLyricsMarquee), getString(R.string.PengramHeaderLyricsMarqueeInfo)));
                items.add(check(PengramConfig.KEY_HEADER_LYRICS_WORDS, true, getString(R.string.PengramHeaderLyricsWords)));
                items.add(check(PengramConfig.KEY_HEADER_LYRICS_BOLD, false, getString(R.string.PengramHeaderLyricsBold)));
                items.add(check(PengramConfig.KEY_HEADER_LYRICS_SHADOW, true, getString(R.string.PengramHeaderLyricsShadow)));
                items.add(UItem.asShadow(null));

                items.add(UItem.asHeader(getString(R.string.PengramHeaderIslandAlpha)));
                items.add(UItem.asIntSlideView(1, 20, PengramConfig.getHeaderIslandAlpha(), 100,
                        value -> value + "%",
                        value -> PengramConfig.setHeaderIslandAlpha(value)));
                items.add(UItem.asShadow(null));

                items.add(UItem.asHeader(getString(R.string.PengramHeaderIslandHeight)));
                items.add(UItem.asIntSlideView(1, 32, PengramConfig.getHeaderIslandHeight(), 52,
                        value -> value + " dp",
                        value -> PengramConfig.setHeaderIslandHeight(value)));
                items.add(UItem.asShadow(null));

                items.add(UItem.asHeader(getString(R.string.PengramHeaderLyricsSize)));
                items.add(UItem.asIntSlideView(1, 11, PengramConfig.getHeaderLyricsSize(), 20,
                        value -> value + " dp",
                        value -> PengramConfig.setHeaderLyricsSize(value)));
                items.add(UItem.asShadow(null));

                items.add(UItem.asHeader(getString(R.string.PengramHeaderLyricsSpeedTitle)));
                items.add(UItem.asIntSlideView(1, 40, PengramConfig.getHeaderLyricsSpeed(), 250,
                        value -> value + "%",
                        value -> PengramConfig.setHeaderLyricsSpeed(value)));
                items.add(UItem.asShadow(getString(R.string.PengramHeaderLyricsSpeedInfo)));
            }
            items.add(UItem.asShadow(null));

            items.add(UItem.asButton(BTN_LYRICS_CLEAR, R.drawable.msg_delete, LocaleController.formatString(R.string.PengramLyricsClear, org.telegram.messenger.PengramLyrics.savedCount())).red());
            items.add(UItem.asShadow(getString(R.string.PengramLyricsClearInfo)));
    }

    private CharSequence voiceAmbienceName(int ambience) {
        switch (ambience) {
            case PengramVoiceChanger.AMBIENCE_SUBWAY: return getString(R.string.PengramVoiceAmbienceSubway);
            case PengramVoiceChanger.AMBIENCE_STREET: return getString(R.string.PengramVoiceAmbienceStreet);
            case PengramVoiceChanger.AMBIENCE_RAIN: return getString(R.string.PengramVoiceAmbienceRain);
            case PengramVoiceChanger.AMBIENCE_OFFICE: return getString(R.string.PengramVoiceAmbienceOffice);
            case PengramVoiceChanger.AMBIENCE_RADIO: return getString(R.string.PengramVoiceAmbienceRadio);
            case PengramVoiceChanger.AMBIENCE_CLUB: return getString(R.string.PengramVoiceAmbienceClub);
            case PengramVoiceChanger.AMBIENCE_OFF:
            default: return getString(R.string.PengramVoiceAmbienceOff);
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
}
