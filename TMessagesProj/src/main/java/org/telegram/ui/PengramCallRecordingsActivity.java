// [Pengram] Library of silent group-call recordings for one account: every
// session expands into the participants who were in the call, each playable
// on their own inside the fork; the common mix can be downloaded.
package org.telegram.ui;
import org.telegram.tlgen.*;

import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;

import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;
import org.telegram.ui.Dictation.PengramCallRecorder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PengramCallRecordingsActivity extends UniversalFragment {

    private static final int ROW_SESSION = 1;
    private static final int ROW_VOICE = 2;
    private static final int ROW_PLAY_MIX = 3;
    private static final int ROW_DOWNLOAD_MIX = 4;
    private static final int ROW_DELETE = 5;
    private static final int ROW_SHARE_MIX = 6;
    private static final int ROW_SHARE_TRACKS = 7;
    private static final int ROW_DELETE_SELECTED = 8;
    private static final int ROW_CANCEL_SELECT = 9;
    private static final int ROW_DELETE_ALL = 10;
    private static final int ROW_SHARE_BUNDLE = 11;
    private static final int ROW_IMPORT_BUNDLE = 12;
    private static final int REQUEST_IMPORT_BUNDLE = 4717;
    private static final int ID_BASE = 700000;

    private final ArrayList<PengramCallRecorder.SessionInfo> sessions = new ArrayList<>();
    private final HashSet<String> expanded = new HashSet<>();
    private final HashSet<String> selectedIds = new HashSet<>();
    private boolean selecting;
    private int shareRequest;
    private boolean liveTicking;
    // While a recording is running, its row shows a live clock: refresh the
    // list once a second (only when a loaded session is actually recording).
    private final Runnable liveTickRunnable = this::onLiveTick;

    private void onLiveTick() {
        if (destroyed || !liveTicking) {
            return;
        }
        boolean anyRunning = false;
        for (PengramCallRecorder.SessionInfo s : sessions) {
            if (PengramCallRecorder.isSessionRunning(s)) {
                anyRunning = true;
                break;
            }
        }
        if (anyRunning) {
            updateList();
        }
        AndroidUtilities.runOnUIThread(liveTickRunnable, 1000);
    }
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "pengram-call-recordings");
        thread.setDaemon(true);
        return thread;
    });

    private boolean loading = true;
    private boolean loadFailed;
    private boolean destroyed;
    private int generation;
    private int playbackRequest;

    private MediaPlayer player;
    private String playingKey;
    private File playingFile;

    @Override
    public View createView(Context context) {
        final View view = super.createView(context);
        reload();
        return view;
    }

    @Override
    public void onFragmentDestroy() {
        destroyed = true;
        generation++;
        playbackRequest++;
        stopPlayback();
        executor.shutdownNow();
        super.onFragmentDestroy();
    }

    @Override
    protected CharSequence getTitle() {
        return getString(R.string.PengramCallRecordings);
    }

    private void reload() {
        final int request = ++generation;
        final int account = currentAccount;
        loading = true;
        loadFailed = false;
        executor.execute(() -> {
            ArrayList<PengramCallRecorder.SessionInfo> loaded = null;
            try {
                loaded = PengramCallRecorder.listSessions(account);
            } catch (Exception e) {
                FileLog.e("PengramCallRecordings list", e);
            }
            final ArrayList<PengramCallRecorder.SessionInfo> result = loaded;
            AndroidUtilities.runOnUIThread(() -> {
                if (destroyed || request != generation) {
                    return;
                }
                loading = false;
                loadFailed = result == null;
                sessions.clear();
                if (result != null) {
                    sessions.addAll(result);
                }
                updateList();
            });
        });
    }

    private void updateList() {
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!liveTicking) {
            liveTicking = true;
            AndroidUtilities.runOnUIThread(liveTickRunnable, 1000);
        }
    }

    @Override
    public void onPause() {
        liveTicking = false;
        AndroidUtilities.cancelRunOnUIThread(liveTickRunnable);
        super.onPause();
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        int id = ID_BASE;
        if (loading) {
            items.add(UItem.asShadow(getString(R.string.Loading)));
            return;
        }
        if (loadFailed) {
            items.add(UItem.asShadow(getString(R.string.PengramCallRecordingsReadFailed)));
            return;
        }
        if (sessions.isEmpty()) {
            items.add(UItem.asShadow(getString(R.string.PengramCallRecordingsEmpty)));
            return;
        }
        if (selecting) {
            items.add(UItem.asHeader(LocaleController.formatString(R.string.PengramCallRecordingSelected, selectedIds.size())));
            final UItem deleteSelected = UItem.asButton(id++, R.drawable.msg_delete, getString(R.string.PengramCallRecordingDeleteSelected));
            deleteSelected.intValue = ROW_DELETE_SELECTED;
            deleteSelected.enabled = !selectedIds.isEmpty();
            items.add(deleteSelected);
            final UItem cancelSelect = UItem.asButton(id++, R.drawable.msg_cancel, getString(R.string.Cancel));
            cancelSelect.intValue = ROW_CANCEL_SELECT;
            items.add(cancelSelect);
            items.add(UItem.asShadow(null));
        }
        for (PengramCallRecorder.SessionInfo session : sessions) {
            final boolean selected = selectedIds.contains(session.id);
            final boolean running = PengramCallRecorder.isSessionRunning(session);
            final UItem head = UItem.asSettingsCell(id++, R.drawable.msg_videocall,
                    (selected ? "✓ " : "") + sessionTitle(session),
                    running ? liveSubtitle(session) : sessionSubtitle(session));
            head.object = session;
            head.intValue = ROW_SESSION;
            items.add(head);
            if (!expanded.contains(session.id)) {
                continue;
            }
            items.add(UItem.asHeader(getString(R.string.PengramCallRecordingParticipants)));
            final ArrayList<PengramCallRecorder.VoiceInfo> voices = session.voices();
            if (voices.isEmpty()) {
                items.add(UItem.asShadow(getString(R.string.PengramCallRecordingNoParticipants)));
            }
            for (PengramCallRecorder.VoiceInfo voice : voices) {
                final boolean playing = voiceKey(session, voice).equals(playingKey);
                final CharSequence subtext = voice.hasAudio()
                        ? AndroidUtilities.formatDuration((int) (voice.durationMs() / 1000), false)
                        : getString(R.string.PengramCallRecordingSilent);
                final UItem row = UItem.asSettingsCell(id++,
                        voice.hasAudio() ? (playing ? R.drawable.msg_block : R.drawable.msg_played) : R.drawable.msg_voice_muted,
                        peerName(voice.peerId, session), subtext);
                row.object = voice;
                row.object2 = session;
                row.intValue = ROW_VOICE;
                row.enabled = voice.hasAudio() && !running;
                items.add(row);
            }
            if (!running) {
            final boolean playingMix = mixKey(session).equals(playingKey);
            final UItem playMix = UItem.asSettingsCell(id++,
                    playingMix ? R.drawable.msg_block : R.drawable.msg_played,
                    getString(R.string.PengramCallRecordingPlayMix),
                    AndroidUtilities.formatDuration((int) (session.durationMs() / 1000), false));
            playMix.object = session;
            playMix.intValue = ROW_PLAY_MIX;
            items.add(playMix);

            final UItem download = UItem.asSettingsCell(id++, R.drawable.msg_download,
                    getString(R.string.PengramCallRecordingDownloadMix), null);
            download.object = session;
            download.intValue = ROW_DOWNLOAD_MIX;
            items.add(download);

            final UItem shareMix = UItem.asSettingsCell(id++, R.drawable.msg_share,
                    getString(R.string.PengramCallRecordingShareMix), getString(R.string.PengramCallRecordingShareMixSub));
            shareMix.object = session;
            shareMix.intValue = ROW_SHARE_MIX;
            items.add(shareMix);

            final UItem shareTracks = UItem.asSettingsCell(id++, R.drawable.msg_share,
                    getString(R.string.PengramCallRecordingShareTracks), getString(R.string.PengramCallRecordingShareTracksSub));
            shareTracks.object = session;
            shareTracks.intValue = ROW_SHARE_TRACKS;
            items.add(shareTracks);

            final UItem shareBundle = UItem.asSettingsCell(id++, R.drawable.msg_share,
                    getString(R.string.PengramCallRecordingShareBundle), getString(R.string.PengramCallRecordingShareBundleSub));
            shareBundle.object = session;
            shareBundle.intValue = ROW_SHARE_BUNDLE;
            items.add(shareBundle);

            final UItem delete = UItem.asSettingsCell(id++, R.drawable.msg_delete,
                    getString(R.string.PengramCallRecordingDelete), null);
            delete.object = session;
            delete.intValue = ROW_DELETE;
            items.add(delete);
            } else {
                items.add(UItem.asShadow(getString(R.string.PengramCallRecordingLive)));
            }

            items.add(UItem.asShadow(getString(R.string.PengramCallRecordingLibraryInfo)));
        }
        if (!selecting) {
            items.add(UItem.asShadow(null));
            final UItem importBundle = UItem.asSettingsCell(id++, R.drawable.msg_download,
                    getString(R.string.PengramCallRecordingImportBundle), getString(R.string.PengramCallRecordingImportBundleSub));
            importBundle.intValue = ROW_IMPORT_BUNDLE;
            items.add(importBundle);
            final UItem deleteAll = UItem.asButton(id++, R.drawable.msg_delete, getString(R.string.PengramCallRecordingDeleteAll));
            deleteAll.intValue = ROW_DELETE_ALL;
            items.add(deleteAll);
        }
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        switch (item.intValue) {
            case ROW_SESSION: {
                final PengramCallRecorder.SessionInfo session = (PengramCallRecorder.SessionInfo) item.object;
                if (session != null) {
                    if (selecting) {
                        toggleSelected(session);
                    } else if (!expanded.remove(session.id)) {
                        expanded.add(session.id);
                    }
                    updateList();
                }
                break;
            }
            case ROW_VOICE: {
                final PengramCallRecorder.VoiceInfo voice = (PengramCallRecorder.VoiceInfo) item.object;
                final PengramCallRecorder.SessionInfo session = (PengramCallRecorder.SessionInfo) item.object2;
                if (voice != null && session != null && voice.hasAudio()) {
                    toggleVoice(session, voice);
                }
                break;
            }
            case ROW_PLAY_MIX: {
                final PengramCallRecorder.SessionInfo session = (PengramCallRecorder.SessionInfo) item.object;
                if (session != null) {
                    toggleMix(session);
                }
                break;
            }
            case ROW_DOWNLOAD_MIX: {
                final PengramCallRecorder.SessionInfo session = (PengramCallRecorder.SessionInfo) item.object;
                if (session != null) {
                    downloadMix(session);
                }
                break;
            }
            case ROW_DELETE: {
                final PengramCallRecorder.SessionInfo session = (PengramCallRecorder.SessionInfo) item.object;
                if (session != null) {
                    confirmDelete(session);
                }
                break;
            }
            case ROW_SHARE_MIX: {
                final PengramCallRecorder.SessionInfo session = (PengramCallRecorder.SessionInfo) item.object;
                if (session != null) {
                    shareRecording(session, false);
                }
                break;
            }
            case ROW_SHARE_TRACKS: {
                final PengramCallRecorder.SessionInfo session = (PengramCallRecorder.SessionInfo) item.object;
                if (session != null) {
                    shareRecording(session, true);
                }
                break;
            }
            case ROW_SHARE_BUNDLE: {
                final PengramCallRecorder.SessionInfo session = (PengramCallRecorder.SessionInfo) item.object;
                if (session != null) {
                    sendBundle(session);
                }
                break;
            }
            case ROW_IMPORT_BUNDLE: {
                pickBundleFile();
                break;
            }
            case ROW_DELETE_SELECTED: {
                confirmDeleteMany(selectedSessions(), R.string.PengramCallRecordingDeleteSelected, R.string.PengramCallRecordingDeleteManyInfo);
                break;
            }
            case ROW_CANCEL_SELECT: {
                selecting = false;
                selectedIds.clear();
                updateList();
                break;
            }
            case ROW_DELETE_ALL: {
                confirmDeleteMany(new ArrayList<>(sessions), R.string.PengramCallRecordingDeleteAll, R.string.PengramCallRecordingDeleteAllInfo);
                break;
            }
            default:
                break;
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        if (item.intValue == ROW_SESSION) {
            final PengramCallRecorder.SessionInfo session = (PengramCallRecorder.SessionInfo) item.object;
            if (session != null) {
                selecting = true;
                toggleSelected(session);
                updateList();
                animateSelectionChrome();
                return true;
            }
        }
        return false;
    }

    /** Панель выбора появляется мягко: строки заголовка/кнопок въезжают и проявляются. */
    private void animateSelectionChrome() {
        if (listView == null) {
            return;
        }
        AndroidUtilities.runOnUIThread(() -> {
            if (destroyed || listView == null) {
                return;
            }
            try {
                final int shift = AndroidUtilities.dp(8);
                for (int i = 0; i < listView.getChildCount(); i++) {
                    final View child = listView.getChildAt(i);
                    final int pos = listView.getChildAdapterPosition(child);
                    if (pos < 0 || pos > 2) {
                        continue;
                    }
                    child.setAlpha(0f);
                    child.setTranslationY(shift);
                    child.animate().alpha(1f).translationY(0f).setDuration(200).start();
                }
            } catch (Throwable ignore) {
            }
        }, 80);
    }

    private CharSequence liveSubtitle(PengramCallRecorder.SessionInfo session) {
        final long elapsed = Math.max(0, System.currentTimeMillis() - session.startMs);
        return "● " + AndroidUtilities.formatDuration((int) (elapsed / 1000), false)
                + " • " + getString(R.string.PengramCallRecordingLive);
    }

    private void toggleSelected(PengramCallRecorder.SessionInfo session) {
        if (!selectedIds.remove(session.id)) {
            selectedIds.add(session.id);
        }
        if (selectedIds.isEmpty()) {
            selecting = false;
        }
    }

    private ArrayList<PengramCallRecorder.SessionInfo> selectedSessions() {
        final ArrayList<PengramCallRecorder.SessionInfo> out = new ArrayList<>();
        for (PengramCallRecorder.SessionInfo session : sessions) {
            if (selectedIds.contains(session.id)) {
                out.add(session);
            }
        }
        return out;
    }

    // -------------------------------------------------------------- playback

    private static String voiceKey(PengramCallRecorder.SessionInfo session, PengramCallRecorder.VoiceInfo voice) {
        final String first = voice.tracks.isEmpty() ? "" : voice.tracks.get(0).fileName;
        return session.id + ":v:" + voice.peerId + ":" + first;
    }

    private static String mixKey(PengramCallRecorder.SessionInfo session) {
        return session.id + ":mix";
    }

    private void toggleVoice(PengramCallRecorder.SessionInfo session, PengramCallRecorder.VoiceInfo voice) {
        final String key = voiceKey(session, voice);
        if (key.equals(playingKey)) {
            stopPlayback();
            updateList();
            return;
        }
        stopPlayback();
        final int request = ++playbackRequest;
        playingKey = key;
        updateList();
        final File tmp = new File(ApplicationLoader.applicationContext.getCacheDir(), "pengram_call_voice_" + request + ".wav");
        executor.execute(() -> {
            boolean ok = false;
            try {
                PengramCallRecorder.renderVoice(session, voice, tmp);
                ok = tmp.isFile() && tmp.length() > 44;
            } catch (Exception e) {
                FileLog.e("PengramCallRecordings render voice", e);
            }
            final boolean ready = ok;
            AndroidUtilities.runOnUIThread(() -> {
                if (destroyed || request != playbackRequest) {
                    deleteQuietly(tmp);
                    return;
                }
                if (!ready) {
                    playingKey = null;
                    showBulletin(R.string.PengramCallRecordingPlayFailed);
                    updateList();
                    return;
                }
                startPlayer(tmp);
                updateList();
            });
        });
    }

    private void toggleMix(PengramCallRecorder.SessionInfo session) {
        final String key = mixKey(session);
        if (key.equals(playingKey)) {
            stopPlayback();
            updateList();
            return;
        }
        stopPlayback();
        final int request = ++playbackRequest;
        playingKey = key;
        updateList();
        final File tmp = new File(ApplicationLoader.applicationContext.getCacheDir(), "pengram_call_mixplay_" + request + ".wav");
        executor.execute(() -> {
            boolean ok = false;
            try {
                PengramCallRecorder.renderMix(session, tmp);
                ok = tmp.isFile() && tmp.length() > 44;
            } catch (Exception e) {
                FileLog.e("PengramCallRecordings render mix", e);
            }
            final boolean ready = ok;
            AndroidUtilities.runOnUIThread(() -> {
                if (destroyed || request != playbackRequest) {
                    deleteQuietly(tmp);
                    return;
                }
                if (!ready) {
                    playingKey = null;
                    showBulletin(R.string.PengramCallRecordingPlayFailed);
                    updateList();
                    return;
                }
                startPlayer(tmp);
                updateList();
            });
        });
    }

    private void startPlayer(File file) {
        try {
            player = new MediaPlayer();
            player.setDataSource(file.getAbsolutePath());
            player.setOnCompletionListener(mp -> {
                stopPlayback();
                updateList();
            });
            player.prepare();
            player.start();
            playingFile = file;
        } catch (Exception e) {
            FileLog.e("PengramCallRecordings play", e);
            if (player != null) {
                try {
                    player.release();
                } catch (Exception ignore) {
                }
                player = null;
            }
            playingKey = null;
            deleteQuietly(file);
            showBulletin(R.string.PengramCallRecordingPlayFailed);
        }
    }

    private void stopPlayback() {
        playbackRequest++;
        if (player != null) {
            try {
                player.stop();
            } catch (Exception ignore) {
            }
            try {
                player.release();
            } catch (Exception ignore) {
            }
            player = null;
        }
        playingKey = null;
        if (playingFile != null) {
            deleteQuietly(playingFile);
            playingFile = null;
        }
    }

    private static void deleteQuietly(File file) {
        if (file != null) {
            try {
                file.delete();
            } catch (Exception ignore) {
            }
        }
    }

    // -------------------------------------------------------------- download

    private void downloadMix(PengramCallRecorder.SessionInfo session) {
        final Context context = getContext();
        if (context == null || destroyed) {
            return;
        }
        showBulletin(R.string.PengramCallRecordingPreparing);
        executor.execute(() -> {
            boolean ok = false;
            try {
                PengramCallRecorder.exportMix(context, session);
                ok = true;
            } catch (Exception e) {
                FileLog.e("PengramCallRecordings export", e);
            }
            final boolean success = ok;
            AndroidUtilities.runOnUIThread(() -> {
                if (destroyed) {
                    return;
                }
                showBulletin(success ? R.string.PengramCallRecordingDownloaded : R.string.PengramCallRecordingDownloadFailed);
            });
        });
    }

    private void confirmDeleteMany(ArrayList<PengramCallRecorder.SessionInfo> targets, int titleRes, int infoRes) {
        if (targets == null || targets.isEmpty() || getParentActivity() == null) {
            return;
        }
        final AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(getString(titleRes));
        builder.setMessage(getString(infoRes));
        builder.setPositiveButton(getString(R.string.Delete), (d, w) -> {
            selecting = false;
            selectedIds.clear();
            executor.execute(() -> {
                for (PengramCallRecorder.SessionInfo target : targets) {
                    try {
                        PengramCallRecorder.deleteSession(target);
                    } catch (Exception e) {
                        FileLog.e("PengramCallRecordings delete many", e);
                    }
                }
                AndroidUtilities.runOnUIThread(() -> {
                    if (destroyed) {
                        return;
                    }
                    sessions.removeAll(targets);
                    for (PengramCallRecorder.SessionInfo target : targets) {
                        expanded.remove(target.id);
                    }
                    if (playingKey != null) {
                        for (PengramCallRecorder.SessionInfo target : targets) {
                            if (playingKey.startsWith(target.id + ":")) {
                                stopPlayback();
                                break;
                            }
                        }
                    }
                    updateList();
                });
            });
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        final AlertDialog dialog = builder.create();
        showDialog(dialog);
        if (dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null) {
            ((TextView) dialog.getButton(AlertDialog.BUTTON_POSITIVE)).setTextColor(Theme.getColor(Theme.key_text_RedBold));
        }
    }

    private void confirmDelete(PengramCallRecorder.SessionInfo session) {
        if (getParentActivity() == null) {
            return;
        }
        final AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(getString(R.string.PengramCallRecordingDelete));
        builder.setMessage(getString(R.string.PengramCallRecordingDeleteInfo));
        builder.setPositiveButton(getString(R.string.Delete), (d, w) -> {
            if (playingKey != null && playingKey.startsWith(session.id + ":")) {
                stopPlayback();
            }
            executor.execute(() -> {
                PengramCallRecorder.deleteSession(session);
                AndroidUtilities.runOnUIThread(() -> {
                    if (destroyed) {
                        return;
                    }
                    sessions.remove(session);
                    expanded.remove(session.id);
                    updateList();
                });
            });
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        final AlertDialog dialog = builder.create();
        showDialog(dialog);
        if (dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null) {
            ((TextView) dialog.getButton(AlertDialog.BUTTON_POSITIVE)).setTextColor(Theme.getColor(Theme.key_text_RedBold));
        }
    }

    private void shareRecording(PengramCallRecorder.SessionInfo session, boolean tracks) {
        if (session == null || destroyed || getParentActivity() == null) {
            return;
        }
        if (!tracks) {
            sendRecording(session, null, null);
            return;
        }
        // "Send tracks" lets the user pick the mix or ONE participant's track:
        // the file then goes to a chat as a normal audio document (Telegram
        // plays it in-app), never as a pile of WAVs through an external sheet.
        final ArrayList<PengramCallRecorder.VoiceInfo> voices = new ArrayList<>();
        for (PengramCallRecorder.VoiceInfo voice : session.voices()) {
            if (voice.hasAudio()) {
                voices.add(voice);
            }
        }
        final CharSequence[] titles = new CharSequence[voices.size() + 1];
        titles[0] = getString(R.string.PengramCallRecordingShareMix);
        for (int i = 0; i < voices.size(); i++) {
            titles[i + 1] = peerName(voices.get(i).peerId, session);
        }
        final AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(getString(R.string.PengramCallRecordingSendAs));
        builder.setItems(titles, (dialog, which) -> {
            if (which <= 0) {
                sendRecording(session, null, null);
            } else {
                final PengramCallRecorder.VoiceInfo voice = voices.get(which - 1);
                sendRecording(session, voice, peerName(voice.peerId, session));
            }
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        builder.show();
    }

    private void sendRecording(PengramCallRecorder.SessionInfo session, PengramCallRecorder.VoiceInfo voice, String label) {
        final Context context = getContext();
        if (context == null || session == null || destroyed) {
            return;
        }
        final int request = ++shareRequest;
        showBulletin(R.string.PengramCallRecordingPreparing);
        executor.execute(() -> {
            File file = null;
            try {
                file = PengramCallRecorder.renderSendFile(context, session, voice, label);
            } catch (Exception e) {
                FileLog.e("PengramCallRecordings send render", e);
            }
            final File ready = file;
            AndroidUtilities.runOnUIThread(() -> {
                if (destroyed || request != shareRequest) {
                    return;
                }
                if (ready == null) {
                    showBulletin(R.string.PengramCallRecordingSendFailed);
                    return;
                }
                openSendPicker(session, ready);
            });
        });
    }

    private void sendBundle(PengramCallRecorder.SessionInfo session) {
        final Context context = getContext();
        if (context == null || session == null || destroyed) {
            return;
        }
        final int request = ++shareRequest;
        showBulletin(R.string.PengramCallRecordingPreparing);
        executor.execute(() -> {
            File file = null;
            try {
                file = PengramCallRecorder.renderBundleFile(context, session);
            } catch (Exception e) {
                FileLog.e("PengramCallRecordings bundle render", e);
            }
            final File ready = file;
            AndroidUtilities.runOnUIThread(() -> {
                if (destroyed || request != shareRequest) {
                    return;
                }
                if (ready == null) {
                    showBulletin(R.string.PengramCallRecordingSendFailed);
                    return;
                }
                openSendPicker(session, ready);
            });
        });
    }

    private void pickBundleFile() {
        try {
            final Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.setType("*/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(intent, REQUEST_IMPORT_BUNDLE);
        } catch (Throwable e) {
            FileLog.e("PengramCallRecordings pick bundle", e);
            showBulletin(R.string.PengramCallRecordingBundleImportFailed);
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (requestCode != REQUEST_IMPORT_BUNDLE || resultCode != Activity.RESULT_OK
                || data == null || data.getData() == null || destroyed) {
            return;
        }
        final Context context = getContext();
        if (context == null) {
            return;
        }
        final Uri uri = data.getData();
        showBulletin(R.string.PengramCallRecordingPreparing);
        executor.execute(() -> {
            boolean ok = false;
            File tmp = null;
            try {
                tmp = new File(context.getCacheDir(), "pengram_import_" + System.currentTimeMillis() + ".pgramcall");
                try (InputStream in = context.getContentResolver().openInputStream(uri);
                     OutputStream out = new FileOutputStream(tmp)) {
                    final byte[] buf = new byte[32768];
                    int n;
                    while (in != null && (n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                    }
                }
                ok = PengramCallRecorder.importBundle(tmp, currentAccount) != null;
            } catch (Exception e) {
                FileLog.e("PengramCallRecordings import bundle", e);
            } finally {
                if (tmp != null) {
                    try {
                        tmp.delete();
                    } catch (Exception ignore) {
                    }
                }
            }
            final boolean success = ok;
            AndroidUtilities.runOnUIThread(() -> {
                if (destroyed) {
                    return;
                }
                showBulletin(success ? R.string.PengramCallRecordingBundleImported : R.string.PengramCallRecordingBundleImportFailed);
                if (success) {
                    reload();
                }
            });
        });
    }

    private void openSendPicker(PengramCallRecorder.SessionInfo session, File file) {
        final Bundle args = new Bundle();
        args.putBoolean("onlySelect", true);
        args.putInt("dialogsType", DialogsActivity.DIALOGS_TYPE_FORWARD);
        final DialogsActivity fragment = new DialogsActivity(args);
        fragment.setCurrentAccount(currentAccount);
        fragment.setDelegate((dialogsFragment, dids, message, param, notify, scheduleDate, scheduleRepeatPeriod, topicsFragment) -> {
            try {
                final String name = file.getName();
                final String ext = name.substring(name.lastIndexOf('.') + 1);
                final ArrayList<String> files = new ArrayList<>();
                files.add(file.getAbsolutePath());
                for (int a = 0; a < dids.size(); a++) {
                    SendMessagesHelper.prepareSendingDocuments(
                            AccountInstance.getInstance(currentAccount), files, files, null,
                            sessionTitle(session),
                            PengramCallRecorder.exportMimeForExtension(ext),
                            dids.get(a).dialogId,
                            null, null, null, null, null,
                            notify, scheduleDate, null, null, 0, false, 0);
                }
                showBulletin(R.string.PengramCallRecordingSent);
                return true;
            } catch (Throwable e) {
                FileLog.e("PengramCallRecordings send", e);
                showBulletin(R.string.PengramCallRecordingSendFailed);
                return false;
            }
        });
        presentFragment(fragment);
    }

    private void showBulletin(int stringResId) {
        if (destroyed || getContext() == null) {
            return;
        }
        BulletinFactory.of(this).createSimpleBulletin(R.raw.info, getString(stringResId)).show();
    }

    // ---------------------------------------------------------------- names

    private String sessionTitle(PengramCallRecorder.SessionInfo session) {
        final String chatName = chatName(session.chatId);
        if (!TextUtils.isEmpty(chatName)) {
            return chatName;
        }
        return formatDate(session.startMs);
    }

    private CharSequence sessionSubtitle(PengramCallRecorder.SessionInfo session) {
        final StringBuilder sb = new StringBuilder();
        final String chatName = chatName(session.chatId);
        if (!TextUtils.isEmpty(chatName)) {
            sb.append(formatDate(session.startMs));
        }
        if (sb.length() > 0) {
            sb.append(" • ");
        }
        sb.append(AndroidUtilities.formatDuration((int) (session.durationMs() / 1000), false));
        sb.append(" • ").append(AndroidUtilities.formatFileSize(session.totalBytes));
        return sb;
    }

    private String chatName(long chatId) {
        if (chatId == 0) {
            return null;
        }
        final long chatPk = chatId < 0 ? -chatId : chatId;
        final TLGen_Chat chat = MessagesController.getInstance(currentAccount).getChat(chatPk);
        return chat != null ? chat.title : null;
    }

    private String peerName(long peerId, PengramCallRecorder.SessionInfo session) {
        if (peerId == 0) {
            return getString(R.string.PengramCallRecordingUnknown);
        }
        if (session != null && peerId == session.selfPeerId) {
            return getString(R.string.PengramCallRecordingYou);
        }
        // Snapshot taken during the call (or shipped inside a bundle) wins:
        // live resolution glitches after participants leave or caches evict.
        if (session != null) {
            final String snapshot = session.peerNames.get(peerId);
            if (!TextUtils.isEmpty(snapshot)) {
                return snapshot;
            }
        }
        final MessagesController messagesController = MessagesController.getInstance(currentAccount);
        if (peerId > 0) {
            final TLGen_User user = messagesController.getUser(peerId);
            if (user != null) {
                final String name = UserObject.getUserName(user);
                if (!TextUtils.isEmpty(name)) {
                    return name;
                }
            }
        } else {
            final TLGen_Chat chat = messagesController.getChat(-peerId);
            if (chat != null && !TextUtils.isEmpty(chat.title)) {
                return chat.title;
            }
        }
        return getString(R.string.PengramCallRecordingUnknown);
    }

    private static String formatDate(long timeMs) {
        if (timeMs <= 0) {
            return "";
        }
        return new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(new Date(timeMs));
    }
}
