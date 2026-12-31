package org.telegram.ui.Components;
import org.telegram.tlgen.*;

import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.text.TextUtils;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationsController;
import org.telegram.messenger.PengramConfig;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;

/**
 * Runs a PengramChatExport in the foreground so it survives the chat being
 * closed, the app being backgrounded or the screen being locked. Progress
 * and cancel live in the notification; the finished export replaces it with
 * a tappable completion notification. START_NOT_STICKY: a killed export is
 * never resumed, and its partial destination file is deleted by the core.
 */
public class PengramChatExportService extends Service implements PengramChatExport.ProgressListener {
    private static final int NOTIFICATION_ID = 6503;
    private static final String ACTION_CANCEL = "org.telegram.ui.Components.PengramChatExportService.CANCEL";
    private static final String EXTRA_ACCOUNT = "account";
    private static final String EXTRA_DIALOG_ID = "dialogId";
    private static final String EXTRA_TOPIC_ID = "topicId";
    private static final String EXTRA_MERGE_DIALOG_ID = "mergeDialogId";
    private static final String EXTRA_TITLE = "title";
    private static final String EXTRA_MEDIA = "media";
    private static final String EXTRA_FORMAT = "format";
    private static final String EXTRA_DESTINATION = "destination";

    private static PengramChatExport activeExport;

    private NotificationCompat.Builder builder;
    private long lastProgressNotifyMs;
    private Uri destination;

    public static boolean isBusy() {
        return activeExport != null;
    }

    public static Intent createIntent(Context context, int account, long dialogId, long topicId,
                                      long mergeDialogId, String title, boolean media, int format, Uri destination) {
        Intent intent = new Intent(context, PengramChatExportService.class);
        intent.putExtra(EXTRA_ACCOUNT, account);
        intent.putExtra(EXTRA_DIALOG_ID, dialogId);
        intent.putExtra(EXTRA_TOPIC_ID, topicId);
        intent.putExtra(EXTRA_MERGE_DIALOG_ID, mergeDialogId);
        intent.putExtra(EXTRA_TITLE, title);
        intent.putExtra(EXTRA_MEDIA, media);
        intent.putExtra(EXTRA_FORMAT, format);
        intent.putExtra(EXTRA_DESTINATION, destination.toString());
        return intent;
    }

    public static void start(Context context, Intent intent) {
        Context appContext = context.getApplicationContext();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.startForegroundService(intent);
        } else {
            appContext.startService(intent);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationsController.checkOtherNotificationsChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_CANCEL.equals(intent.getAction())) {
            PengramChatExport active = activeExport;
            if (active != null) active.cancel();
            return START_NOT_STICKY;
        }
        // A service started with startForegroundService must call
        // startForeground promptly even if the request is then rejected.
        builder = progressBuilder();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, builder.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(NOTIFICATION_ID, builder.build());
            }
        } catch (Throwable e) {
            // e.g. dataSync daily quota exhausted (Android 15+)
            FileLog.e(e);
            deleteDestinationQuietly(destinationFrom(intent));
            stopSelf();
            return START_NOT_STICKY;
        }
        if (activeExport != null || intent == null) {
            // One export at a time; the chat UI refuses to even offer a second
            // one while busy, this guards the race between two quick taps.
            deleteDestinationQuietly(destinationFrom(intent));
            return START_NOT_STICKY;
        }
        int account = intent.getIntExtra(EXTRA_ACCOUNT, 0);
        long dialogId = intent.getLongExtra(EXTRA_DIALOG_ID, 0);
        long topicId = intent.getLongExtra(EXTRA_TOPIC_ID, 0);
        long mergeDialogId = intent.getLongExtra(EXTRA_MERGE_DIALOG_ID, 0);
        String title = intent.getStringExtra(EXTRA_TITLE);
        boolean media = intent.getBooleanExtra(EXTRA_MEDIA, false);
        int format = intent.getIntExtra(EXTRA_FORMAT, 0);
        destination = destinationFrom(intent);
        if (destination == null || !PengramConfig.getBool(PengramConfig.KEY_EXPORT_CHAT, false)
                || !canExport(account, dialogId, mergeDialogId)) {
            deleteDestinationQuietly(destination);
            try { stopForeground(STOP_FOREGROUND_REMOVE); } catch (Throwable ignore) {
            }
            stopSelf();
            return START_NOT_STICKY;
        }
        activeExport = new PengramChatExport(this, account, dialogId, topicId, mergeDialogId, title);
        activeExport.start(destination, media, format, this);
        return START_NOT_STICKY;
    }

    /** Foreground-service gate re-checked without a chat fragment. */
    private static boolean canExport(int account, long dialogId, long mergeDialogId) {
        if (dialogId == 0) return false;
        MessagesController messagesController = MessagesController.getInstance(account);
        if (messagesController.getEncryptedChat(DialogObject.getEncryptedChatId(dialogId)) != null) return false;
        TLGen_Chat chat = dialogId < 0 ? messagesController.getChat(-dialogId) : null;
        if (chat != null && chat.migrated_to != null) {
            TLGen_Chat migrated = messagesController.getChat(chat.migrated_to.channel_id);
            if (migrated != null) chat = migrated;
        }
        if (chat != null && chat.noforwards) return false;
        if (mergeDialogId < 0 && mergeDialogId != dialogId) {
            TLGen_Chat migratedHistory = messagesController.getChat(-mergeDialogId);
            if (migratedHistory != null && migratedHistory.noforwards) return false;
        }
        if (dialogId > 0) {
            TLGen_UserFull full = messagesController.getUserFull(dialogId);
            if (full != null && (full.noforwards_peer_enabled || full.noforwards_my_enabled)) return false;
        }
        return true;
    }

    private Uri destinationFrom(Intent intent) {
        if (intent == null) return null;
        String value = intent.getStringExtra(EXTRA_DESTINATION);
        return TextUtils.isEmpty(value) ? null : Uri.parse(value);
    }

    private NotificationCompat.Builder progressBuilder() {
        NotificationCompat.Builder current = new NotificationCompat.Builder(this, NotificationsController.OTHER_NOTIFICATIONS_CHANNEL);
        current.setSmallIcon(android.R.drawable.stat_sys_download);
        current.setWhen(System.currentTimeMillis());
        current.setChannelId(NotificationsController.OTHER_NOTIFICATIONS_CHANNEL);
        current.setContentTitle(LocaleController.getString(R.string.PengramExportChat));
        current.setContentText(LocaleController.getString(R.string.PengramExportLoading));
        current.setProgress(0, 0, true);
        current.setOngoing(true);
        current.setOnlyAlertOnce(true);
        Intent cancelIntent = new Intent(this, PengramChatExportService.class);
        cancelIntent.setAction(ACTION_CANCEL);
        PendingIntent cancelPending = PendingIntent.getService(this, NOTIFICATION_ID, cancelIntent,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                        : PendingIntent.FLAG_UPDATE_CURRENT);
        current.addAction(0, LocaleController.getString(R.string.Cancel), cancelPending);
        return current;
    }

    @Override
    public void onProgress(String message) {
        long now = System.currentTimeMillis();
        if (builder == null || now - lastProgressNotifyMs < 700) return;
        lastProgressNotifyMs = now;
        builder.setContentText(message);
        NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, builder.build());
    }

    @Override
    public void onFinished(PengramChatExport exporter, boolean success) {
        activeExport = null;
        String text;
        if (success) {
            text = LocaleController.getString(R.string.PengramExportDone) + " \u00B7 "
                    + exporter.getCount() + " / " + exporter.getLegacyCount() + " / "
                    + exporter.getDeletedCount() + " / " + exporter.getExportedFiles() + " / "
                    + exporter.getMissing();
        } else if (exporter.isCancelled()) {
            text = LocaleController.getString(R.string.PengramExportCancelled);
        } else {
            text = LocaleController.getString(R.string.PengramExportFailed);
        }
        NotificationCompat.Builder finished = new NotificationCompat.Builder(this, NotificationsController.OTHER_NOTIFICATIONS_CHANNEL);
        finished.setSmallIcon(success ? android.R.drawable.stat_sys_download_done : android.R.drawable.stat_sys_download);
        finished.setWhen(System.currentTimeMillis());
        finished.setChannelId(NotificationsController.OTHER_NOTIFICATIONS_CHANNEL);
        finished.setContentTitle(LocaleController.getString(R.string.PengramExportChat));
        finished.setContentText(text);
        finished.setStyle(new NotificationCompat.BigTextStyle().bigText(text));
        finished.setAutoCancel(true);
        finished.setOnlyAlertOnce(true);
        if (success && destination != null) {
            Intent view = new Intent(Intent.ACTION_VIEW);
            view.setDataAndType(destination, exporter.selectedFormat() == 1 ? "application/json" : "text/html");
            view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            PendingIntent viewPending = PendingIntent.getActivity(this, NOTIFICATION_ID + 1, view,
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                            ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                            : PendingIntent.FLAG_UPDATE_CURRENT);
            finished.setContentIntent(viewPending);
        }
        NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, finished.build());
        try { stopForeground(false); } catch (Throwable ignore) {
        }
        stopSelf();
    }

    @Override
    public void onTimeout(int startId, int fgsType) {
        // dataSync time limit exhausted (6 hours a day in background since Android 15)
        FileLog.d("PengramChatExportService timeout, type = " + fgsType);
        PengramChatExport active = activeExport;
        if (active != null) active.cancel();
        try { stopForeground(STOP_FOREGROUND_REMOVE); } catch (Throwable ignore) {
        }
        stopSelf();
    }

    @Override
    public void onDestroy() {
        PengramChatExport active = activeExport;
        activeExport = null;
        if (active != null) active.cancel();
        super.onDestroy();
    }

    private void deleteDestinationQuietly(Uri uri) {
        if (uri == null) return;
        try {
            getContentResolver().delete(uri, null, null);
        } catch (Exception e) {
            FileLog.e(e);
        }
    }
}
