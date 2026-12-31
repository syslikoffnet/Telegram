// [Pengram] Silent, on-device group-call recording.
//
// One recorder consumes the shared PengramCallAudioTap (the same PCM stream
// live captions read) and writes every participant to a separate track file:
// a tiny timestamped PCM container in the app-private files dir. Tracks are
// never shared or exported — they are played only inside this fork. The one
// downloadable artifact is the common mix, rendered from the tracks on
// demand, like the file an admin recording produces.
package org.telegram.ui.Dictation;
import org.telegram.tlgen.*;

import android.content.ContentValues;
import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.PengramConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.voip.VoIPService;
import org.telegram.tgnet.TLRPC;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.Date;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public final class PengramCallRecorder implements PengramCallAudioTap.Listener {

    public static final int SAMPLE_RATE = 16000;
    private static final int SAMPLES_PER_MS = SAMPLE_RATE / 1000;
    private static final byte[] MAGIC = {'P', 'G', 'R', '1'};
    private static final int MAX_RECORD_BYTES = 1024 * 1024;
    private static final int MIX_BLOCK_SAMPLES = 160; // 10 ms at 16 kHz

    private final Object lock = new Object();
    private final HashMap<Integer, Track> currentBySsrc = new HashMap<>();
    private final ArrayList<Track> tracks = new ArrayList<>();
    private final HashMap<Integer, Long> pendingPeers = new HashMap<>();
    private final LinkedHashSet<Long> seenPeers = new LinkedHashSet<>();
    // Name snapshots taken while the participant is in the call: resolving
    // names at display time glitches once users leave or cache entries are
    // evicted. Written to meta and shipped inside bundles.
    private final HashMap<Long, String> peerNames = new HashMap<>();

    private volatile boolean recording;
    private int account;
    private long chatId;
    private long groupId;
    private long selfPeerId;
    private long startMs;
    private long endMs;
    private File dir;
    private boolean recordOwn = true;
    private long limitBytes;
    private long existingBytesAtStart;
    private volatile long sessionBytes;
    private long lastMetaWrite;
    private long lastBudgetCheck;
    // Chunks are only enqueued on the shared tap thread (a copy + O(1) work) and written by one writer thread: disk IO must never stall audio delivery to captions/recorder.
    private final LinkedBlockingQueue<Chunk> writeQueue = new LinkedBlockingQueue<>(4096);
    private volatile boolean writerStop;
    private Thread writerThread;
    private long missingSinceMs;

    // The one recorder owned by the running call, independent of any
    // GroupCallActivity instance: minimizing the call (PiP bubble,
    // background) must not stop the recording, and reopening the call
    // must adopt the same recorder instead of starting a second one.
    private static PengramCallRecorder activeRecorder;
    private static int activeAccount;
    private static long activeChatAbs;
    private static long activeGroupId;
    private static long lastSelfStopAtMs;
    private static int lastSelfStopAccount;
    private static long lastSelfStopChatAbs;
    private static long lastSelfStopGroupId;
    private ChatObject.Call pollCall;
    private volatile Runnable pollRunnable;

    private static final class Chunk {
        final Track track;
        final int offsetMs;
        final byte[] pcm;

        Chunk(Track track, int offsetMs, byte[] pcm) {
            this.track = track;
            this.offsetMs = offsetMs;
            this.pcm = pcm;
        }
    }

    private static final class Track {
        final int ssrc;
        final int seq;
        long peerId;
        final File file;
        final BufferedOutputStream out;
        long firstMs = -1;
        long lastMs = -1;
        long pcmBytes;
        long samples;
        long nextMs;
        boolean closed;

        Track(int ssrc, int seq, long peerId, File file, BufferedOutputStream out) {
            this.ssrc = ssrc;
            this.seq = seq;
            this.peerId = peerId;
            this.file = file;
            this.out = out;
        }
    }

    public static final class TrackInfo {
        public int ssrc;
        public long peerId;
        public String fileName;
        public File file;
        public long firstMs = -1;
        public long lastMs = -1;
        public long pcmBytes;
        public long samples;
        public long offsetMs;
    }

    public static final class VoiceInfo {
        public long peerId;
        public final ArrayList<TrackInfo> tracks = new ArrayList<>();
        public long firstMs = -1;
        public long lastMs = -1;
        public long pcmBytes;
        public long samples;

        public boolean hasAudio() {
            return !tracks.isEmpty() && samples > 0;
        }

        public long durationMs() {
            if (firstMs < 0 || lastMs < firstMs) {
                return 0;
            }
            return lastMs - firstMs;
        }
    }

    public static final class SessionInfo {
        public String id;
        public File dir;
        public int account;
        public long chatId;
        public long selfPeerId;
        public long startMs;
        public long endMs;
        public long totalBytes;
        public final ArrayList<TrackInfo> tracks = new ArrayList<>();
        public final ArrayList<Long> seenPeers = new ArrayList<>();
        public final HashMap<Long, String> peerNames = new HashMap<>();

        public long durationMs() {
            long end = endMs > startMs ? endMs : startMs;
            for (TrackInfo t : tracks) {
                if (t.lastMs >= 0) {
                    end = Math.max(end, startMs + t.lastMs);
                }
            }
            return Math.max(0, end - startMs);
        }

        /** One playable voice per participant (a rejoined peer may own several tracks). */
        public ArrayList<VoiceInfo> voices() {
            final LinkedHashMap<String, VoiceInfo> byKey = new LinkedHashMap<>();
            for (Long peerId : seenPeers) {
                if (peerId == null || peerId == 0) {
                    continue;
                }
                final VoiceInfo v = new VoiceInfo();
                v.peerId = peerId;
                byKey.put("p" + peerId, v);
            }
            for (TrackInfo t : tracks) {
                final String key = t.peerId != 0 ? "p" + t.peerId : "s" + t.ssrc;
                VoiceInfo v = byKey.get(key);
                if (v == null) {
                    v = new VoiceInfo();
                    v.peerId = t.peerId;
                    byKey.put(key, v);
                }
                v.tracks.add(t);
                v.pcmBytes += t.pcmBytes;
                v.samples += t.samples;
                if (t.firstMs >= 0 && (v.firstMs < 0 || t.firstMs < v.firstMs)) {
                    v.firstMs = t.firstMs;
                }
                if (t.lastMs > v.lastMs) {
                    v.lastMs = t.lastMs;
                }
            }
            final ArrayList<VoiceInfo> out = new ArrayList<>(byKey.values());
            out.sort((a, b) -> {
                final boolean aSelf = a.peerId != 0 && a.peerId == selfPeerId;
                final boolean bSelf = b.peerId != 0 && b.peerId == selfPeerId;
                if (aSelf != bSelf) {
                    return aSelf ? -1 : 1;
                }
                if (a.hasAudio() != b.hasAudio()) {
                    return a.hasAudio() ? -1 : 1;
                }
                final long af = a.firstMs < 0 ? Long.MAX_VALUE : a.firstMs;
                final long bf = b.firstMs < 0 ? Long.MAX_VALUE : b.firstMs;
                return Long.compare(af, bf);
            });
            return out;
        }
    }

    // ------------------------------------------------------------ lifecycle

    public boolean start(int accountNum, long chatIdValue, long selfPeerIdValue) {
        synchronized (lock) {
            if (recording) {
                return false;
            }
            account = accountNum;
            chatId = chatIdValue;
            selfPeerId = selfPeerIdValue;
            recordOwn = PengramConfig.isCallRecordingOwn();
            limitBytes = (long) PengramConfig.getCallRecordingLimitMb() * 1024L * 1024L;
            existingBytesAtStart = librarySizeBytes(accountNum);
            if (existingBytesAtStart >= limitBytes) {
                FileLog.d("PengramCallRecorder: library budget reached, not recording");
                return false;
            }
            startMs = System.currentTimeMillis();
            endMs = 0;
            dir = newSessionDir(accountNum, startMs, chatId);
            if (dir == null) {
                return false;
            }
            currentBySsrc.clear();
            tracks.clear();
            pendingPeers.clear();
            seenPeers.clear();
            peerNames.clear();
            if (selfPeerId != 0) {
                pendingPeers.put(LiveCaptions.SSRC_SELF, selfPeerId);
                if (recordOwn) {
                    seenPeers.add(selfPeerId);
                }
            }
            sessionBytes = 0;
            lastMetaWrite = startMs;
            lastBudgetCheck = startMs;
            missingSinceMs = 0;
            writerStop = false;
            writeQueue.clear();
            recording = true;
        }
        writerThread = new Thread(this::runWriter, "PengramCallWriter");
        writerThread.start();
        writeMeta();
        PengramCallAudioTap.acquire(this);
        return true;
    }

    public void stop() {
        synchronized (lock) {
            if (!recording) {
                return;
            }
            recording = false;
            endMs = System.currentTimeMillis();
        }
        PengramCallAudioTap.release(this);
        writerStop = true;
        final Thread wt = writerThread;
        writerThread = null;
        if (wt != null && wt != Thread.currentThread()) {
            try {
                wt.join(3000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        synchronized (lock) {
            for (Track t : tracks) {
                closeTrackLocked(t);
            }
        }
        writeMeta();
        synchronized (PengramCallRecorder.class) {
            if (activeRecorder == this) {
                activeRecorder = null;
                activeAccount = 0;
                activeChatAbs = 0;
                activeGroupId = 0;
            }
        }
        final Runnable poll = pollRunnable;
        pollRunnable = null;
        if (poll != null) {
            AndroidUtilities.cancelRunOnUIThread(poll);
        }
        synchronized (lock) {
            pollCall = null;
        }
    }

    public boolean isRecording() {
        return recording;
    }

    public long getStartedAt() {
        synchronized (lock) {
            return startMs;
        }
    }

    private static long groupIdOf(ChatObject.Call call) {
        return call != null && call.call != null ? call.call.id : 0;
    }

    private static boolean sameSessionParts(int a1, long c1, long g1, int a2, long c2, long g2) {
        // Ноль в любой части — «неизвестно», а не «другой звонок»: старт записи
        // мог случиться до того, как UI узнал чат (call.chatId у VoIPService
        // равен 0), и тогда жёсткое равенство chatAbs навсегда не сходилось —
        // живой рекордер считался чужим и останавливался с перезапуском с нуля.
        return a1 == a2 && (c1 == 0 || c2 == 0 || c1 == c2) && (g1 == 0 || g2 == 0 || g1 == g2);
    }

    /**
     * The recorder running for this call (matched by account/chat/group id, not by Call object identity), or null.
     * chatAbs must come from the caller's chat (the live Call object's chatId is 0: VoIPService sets it so),
     * falling back to the Call object's own chatId only when the caller does not know it.
     */
    public static PengramCallRecorder getActiveForCall(int accountNum, long chatAbs, ChatObject.Call call) {
        if (call == null) {
            return null;
        }
        final long gid = groupIdOf(call);
        final long chat = chatAbs != 0 ? Math.abs(chatAbs) : Math.abs(call.chatId);
        synchronized (PengramCallRecorder.class) {
            if (activeRecorder != null && activeRecorder.isRecording()
                    && sameSessionParts(activeAccount, activeChatAbs, activeGroupId, accountNum, chat, gid)) {
                if (activeGroupId == 0 && gid != 0) {
                    activeGroupId = gid;
                }
                if (activeChatAbs == 0 && chat != 0) {
                    activeChatAbs = chat;
                }
                return activeRecorder;
            }
            return null;
        }
    }

    private void markSelfStop() {
        synchronized (PengramCallRecorder.class) {
            if (activeRecorder == this) {
                lastSelfStopAccount = activeAccount;
                lastSelfStopChatAbs = activeChatAbs;
                lastSelfStopGroupId = activeGroupId;
            } else {
                lastSelfStopAccount = account;
                lastSelfStopChatAbs = Math.abs(chatId);
                lastSelfStopGroupId = groupId;
            }
            lastSelfStopAtMs = System.currentTimeMillis();
        }
    }

    // Manual on/off latch per call session, kept here (not in the call UI):
    // minimizing/reopening the call creates fresh activity instances, and the
    // user's explicit choice for this call must survive all of that. Entries
    // are cleared when the call itself ends (see stopForCallEnd).
    private static final class ManualMark {
        int account;
        long chatAbs;
        long groupId;
        boolean on;
    }

    private static final ArrayList<ManualMark> manualMarks = new ArrayList<>();

    private static boolean manualMarkMatches(ManualMark m, int account, long chatAbs, long gid) {
        return m.account == account
                && (m.chatAbs == 0 || chatAbs == 0 || m.chatAbs == chatAbs)
                && (m.groupId == 0 || gid == 0 || m.groupId == gid);
    }

    public static boolean isManualOn(int account, long chatAbs, long gid) {
        synchronized (PengramCallRecorder.class) {
            for (ManualMark m : manualMarks) {
                if (m.on && manualMarkMatches(m, account, chatAbs, gid)) {
                    return true;
                }
            }
            return false;
        }
    }

    public static boolean isManualOff(int account, long chatAbs, long gid) {
        synchronized (PengramCallRecorder.class) {
            for (ManualMark m : manualMarks) {
                if (!m.on && manualMarkMatches(m, account, chatAbs, gid)) {
                    return true;
                }
            }
            return false;
        }
    }

    public static void setManualState(int account, long chatAbs, long gid, boolean on) {
        synchronized (PengramCallRecorder.class) {
            manualMarks.removeIf(m -> manualMarkMatches(m, account, chatAbs, gid));
            final ManualMark mark = new ManualMark();
            mark.account = account;
            mark.chatAbs = chatAbs;
            mark.groupId = gid;
            mark.on = on;
            manualMarks.add(mark);
        }
    }

    public static void clearManualState(int account, long chatAbs, long gid) {
        synchronized (PengramCallRecorder.class) {
            manualMarks.removeIf(m -> manualMarkMatches(m, account, chatAbs, gid));
        }
    }

    private void markSelfStopLimit() {
        markSelfStop();
        // Storage cap hit mid-call: auto-start must not respawn sessions here.
        setManualState(account, Math.abs(chatId), groupId, false);
    }

    private void stopForCallEnd() {
        markSelfStop();
        // The call itself is over: the next call in this chat starts fresh.
        clearManualState(account, Math.abs(chatId), groupId);
        stop();
    }

    private File sessionDir() {
        synchronized (lock) {
            return dir;
        }
    }

    public static boolean isSessionRunning(SessionInfo session) {
        if (session == null || session.dir == null) {
            return false;
        }
        synchronized (PengramCallRecorder.class) {
            return activeRecorder != null && activeRecorder.isRecording()
                    && session.dir.equals(activeRecorder.sessionDir());
        }
    }

    /** Starts (or adopts) the recorder for a call and keeps it alive — with participant snapshots — until the call itself ends, even while its UI is minimized away. */
    public static PengramCallRecorder startForCall(int accountNum, long chatIdValue, long selfPeerIdValue, ChatObject.Call call, boolean manual) {
        final long gid = groupIdOf(call);
        long chatAbs = Math.abs(chatIdValue);
        if (chatAbs == 0 && call != null) {
            chatAbs = Math.abs(call.chatId);
        }
        PengramCallRecorder existing;
        boolean sameSession = false;
        synchronized (PengramCallRecorder.class) {
            existing = activeRecorder;
            sameSession = existing != null && sameSessionParts(activeAccount, activeChatAbs, activeGroupId, accountNum, chatAbs, gid);
        }
        if (existing != null && existing.isRecording()) {
            if (sameSession) {
                if (gid != 0 || chatAbs != 0) {
                    synchronized (PengramCallRecorder.class) {
                        if (activeGroupId == 0 && gid != 0) {
                            activeGroupId = gid;
                        }
                        if (activeChatAbs == 0 && chatAbs != 0) {
                            activeChatAbs = chatAbs;
                        }
                    }
                    if (gid != 0) {
                        existing.groupId = gid;
                    }
                }
                existing.snapshotCall(call);
                existing.startPolling(call);
                return existing;
            }
            existing.stop();
        }
        synchronized (PengramCallRecorder.class) {
            // A recorder that stopped itself (call vanished / limit) must not be
            // instantly restarted by the next menu refresh — that loop spammed
            // one session per stop. Cooldown absorbs transient vanishings.
            if (!manual && lastSelfStopAtMs != 0 && System.currentTimeMillis() - lastSelfStopAtMs < 10000
                    && sameSessionParts(lastSelfStopAccount, lastSelfStopChatAbs, lastSelfStopGroupId, accountNum, chatAbs, gid)) {
                return null;
            }
        }
        final PengramCallRecorder recorder = new PengramCallRecorder();
        recorder.groupId = gid;
        if (!recorder.start(accountNum, chatIdValue, selfPeerIdValue)) {
            return null;
        }
        synchronized (PengramCallRecorder.class) {
            activeRecorder = recorder;
            activeAccount = accountNum;
            activeChatAbs = chatAbs;
            activeGroupId = gid;
        }
        recorder.snapshotCall(call);
        recorder.startPolling(call);
        return recorder;
    }

    public void snapshotCall(ChatObject.Call callValue) {
        if (callValue == null || !recording) {
            return;
        }
        final long gid = groupIdOf(callValue);
        if (gid != 0 && groupId == 0) {
            groupId = gid;
            synchronized (PengramCallRecorder.class) {
                if (activeRecorder == this && activeGroupId == 0) {
                    activeGroupId = gid;
                }
            }
        }
        final ArrayList<Long> seen = new ArrayList<>();
        if (selfPeerId != 0) {
            seen.add(selfPeerId);
            bindSsrc(LiveCaptions.SSRC_SELF, selfPeerId);
        }
        for (int i = 0; i < callValue.participants.size(); i++) {
            final long peerId = callValue.participants.keyAt(i);
            if (peerId != 0) {
                seen.add(peerId);
            }
        }
        for (int i = 0; i < callValue.participantsBySources.size(); i++) {
            final int ssrc = callValue.participantsBySources.keyAt(i);
            final TLGen_GroupCallParticipant participant = callValue.participantsBySources.valueAt(i);
            if (participant != null && participant.peer != null) {
                bindSsrc(ssrc, MessageObject.getPeerId(participant.peer));
            }
        }
        noteSeenPeers(seen);
    }

    private void startPolling(ChatObject.Call callValue) {
        synchronized (lock) {
            pollCall = callValue;
        }
        if (pollRunnable != null) {
            return;
        }
        pollRunnable = this::pollCallParticipants;
        AndroidUtilities.runOnUIThread(pollRunnable, 1000);
    }

    private void pollCallParticipants() {
        if (!recording) {
            pollRunnable = null;
            return;
        }
        if (!PengramConfig.isCallRecordingEnabled()) {
            // Мастер-выключатель выключили прямо посреди звонка: завершаем
            // сессию штатно (как конец звонка), а не держим запись живой.
            stopForCallEnd();
            return;
        }
        final VoIPService service = VoIPService.getSharedInstance();
        if (service != null && service.isHangingUp()) {
            stopForCallEnd();
            return;
        }
        final boolean alive = service != null && (service.getGroupCall() != null || service.isConference());
        final long now = System.currentTimeMillis();
        if (alive) {
            missingSinceMs = 0;
        } else {
            // Transient vanishings (service/call object churn mid-call) must not
            // finalize the session: only a sustained absence means the call is over.
            if (missingSinceMs == 0) {
                missingSinceMs = now;
            }
            if (now - missingSinceMs >= 15000) {
                stopForCallEnd();
                return;
            }
        }
        final ChatObject.Call current;
        synchronized (lock) {
            current = pollCall;
        }
        if (current != null) {
            snapshotCall(current);
        }
        final Runnable poll = pollRunnable;
        if (poll != null && recording) {
            AndroidUtilities.runOnUIThread(poll, 1000);
        }
    }

    /** The call UI tells us which peer currently owns an audio source. */
    public void bindSsrc(int ssrc, long peerId) {
        if (peerId == 0) {
            return;
        }
        synchronized (lock) {
            if (!recording) {
                return;
            }
            if (ssrc == LiveCaptions.SSRC_SELF && !recordOwn) {
                return;
            }
            pendingPeers.put(ssrc, peerId);
            seenPeers.add(peerId);
            snapshotPeerNameLocked(peerId);
            Track t = currentBySsrc.get(ssrc);
            if (t != null && !t.closed && t.peerId == 0) {
                t.peerId = peerId;
            } else if (t != null && !t.closed && t.peerId != 0 && t.peerId != peerId) {
                // The source changed owner: the next chunk opens a fresh track.
                currentBySsrc.remove(ssrc);
                closeTrackLocked(t);
            }
        }
    }

    /** Everyone present in the call since recording started, speakers or not. */
    public void noteSeenPeers(Collection<Long> peerIds) {
        if (peerIds == null) {
            return;
        }
        synchronized (lock) {
            if (!recording) {
                return;
            }
            for (Long peerId : peerIds) {
                if (peerId != null && peerId != 0 && (recordOwn || peerId != selfPeerId)) {
                    seenPeers.add(peerId);
                    snapshotPeerNameLocked(peerId);
                }
            }
        }
    }

    /**
     * Resolves and stores a participant's display name while they are in the
     * call. Retried on every sighting until it resolves (user/chat objects
     * may land in cache late); once set it never changes for this session.
     */
    private void snapshotPeerNameLocked(long peerId) {
        if (peerId == 0 || peerId == selfPeerId) {
            return;
        }
        final String existing = peerNames.get(peerId);
        if (existing != null && !existing.isEmpty()) {
            return;
        }
        String name = null;
        try {
            final MessagesController controller = MessagesController.getInstance(account);
            if (peerId > 0) {
                final TLGen_User user = controller.getUser(peerId);
                if (user != null) {
                    name = UserObject.getUserName(user);
                }
            } else {
                final TLGen_Chat chat = controller.getChat(-peerId);
                if (chat != null) {
                    name = chat.title;
                }
            }
        } catch (Throwable e) {
            FileLog.e("PengramCallRecorder peer name", e);
        }
        if (name != null && !name.isEmpty()) {
            peerNames.put(peerId, name);
        }
    }

    // ------------------------------------------------------------ tap side

    @Override
    public void onAudioChunk(int ssrc, byte[] data, int offset, int length) {
        if (!recording || data == null || length <= 0) {
            return;
        }
        if (ssrc == LiveCaptions.SSRC_SELF && !recordOwn) {
            return;
        }
        synchronized (lock) {
            if (!recording) {
                return;
            }
            Track t = currentBySsrc.get(ssrc);
            if (t == null || t.closed) {
                t = createTrackLocked(ssrc);
                if (t == null) {
                    return;
                }
            }
            // Native batches deliver several frames of one participant at once; stamping
            // them all with "now" made the renderer overlap-skip and drop most samples
            // (the chewing/lagging voice). Keep a per-track continuous timeline instead:
            // batched frames advance by their own duration, real gaps resync to now.
            final long nowOffset = Math.max(0, System.currentTimeMillis() - startMs);
            // Poll jitter must not become silence holes: a batch landing within
            // 300 ms after the track's expected next frame is placed contiguously
            // (the frames themselves are gapless); only a real pause longer than
            // that resyncs the track to the wall clock.
            final long offsetMs = (t.nextMs == 0 || nowOffset > t.nextMs + 300) ? nowOffset : t.nextMs;
            t.nextMs = offsetMs + (length / 2) / SAMPLES_PER_MS;
            final byte[] copy = new byte[length];
            System.arraycopy(data, offset, copy, 0, length);
            if (!writeQueue.offer(new Chunk(t, (int) offsetMs, copy))) {
                // Queue full (disk stall): drop rather than block the shared tap thread.
                FileLog.d("PengramCallRecorder: write queue full, chunk dropped");
            }
        }
    }

    private void runWriter() {
        try {
            while (true) {
                Chunk chunk;
                try {
                    chunk = writeQueue.poll(100, TimeUnit.MILLISECONDS);
                } catch (InterruptedException e) {
                    if (writerStop && writeQueue.isEmpty()) {
                        break;
                    }
                    continue;
                }
                if (chunk == null) {
                    if (writerStop && writeQueue.isEmpty()) {
                        break;
                    }
                    continue;
                }
                writeChunk(chunk);
            }
        } catch (Throwable e) {
            FileLog.e("PengramCallRecorder writer", e);
        }
    }

    private void writeChunk(Chunk chunk) {
        synchronized (lock) {
            final Track t = chunk.track;
            if (t.closed) {
                return;
            }
            try {
                final byte[] head = new byte[8];
                putIntLE(head, 0, chunk.offsetMs);
                putIntLE(head, 4, chunk.pcm.length);
                t.out.write(head);
                t.out.write(chunk.pcm, 0, chunk.pcm.length);
                if (t.firstMs < 0) {
                    t.firstMs = chunk.offsetMs;
                }
                t.lastMs = chunk.offsetMs;
                t.pcmBytes += chunk.pcm.length;
                t.samples += chunk.pcm.length / 2;
                sessionBytes += 8L + chunk.pcm.length;
                if (t.peerId != 0) {
                    seenPeers.add(t.peerId);
                }
            } catch (IOException e) {
                FileLog.e("PengramCallRecorder write", e);
                closeTrackLocked(t);
                currentBySsrc.remove(t.ssrc, t);
            }
        }
    }

    @Override
    public void onTick(long nowMs) {
        if (!recording) {
            return;
        }
        boolean overLimit = false;
        synchronized (lock) {
            if (!recording) {
                return;
            }
            if (nowMs - lastBudgetCheck >= 1000) {
                lastBudgetCheck = nowMs;
                overLimit = sessionBytes + existingBytesAtStart > limitBytes;
            }
        }
        if (overLimit) {
            FileLog.d("PengramCallRecorder: storage limit reached, stopping");
            markSelfStopLimit();
            stop();
            return;
        }
        boolean writeMetaNow = false;
        synchronized (lock) {
            if (recording && nowMs - lastMetaWrite >= 1000) {
                lastMetaWrite = nowMs;
                writeMetaNow = true;
            }
        }
        if (writeMetaNow) {
            writeMeta();
        }
    }

    private void closeTrackLocked(Track t) {
        if (t.closed) {
            return;
        }
        t.closed = true;
        try {
            t.out.flush();
            t.out.close();
        } catch (IOException e) {
            FileLog.e("PengramCallRecorder close", e);
        }
    }

    private Track createTrackLocked(int ssrc) {
        int seq = 0;
        for (Track old : tracks) {
            if (old.ssrc == ssrc) {
                seq++;
            }
        }
        long peerId = 0;
        final Long pending = pendingPeers.get(ssrc);
        if (pending != null) {
            peerId = pending;
        } else if (ssrc == LiveCaptions.SSRC_SELF) {
            peerId = selfPeerId;
        }
        final String name = "t_" + String.format(Locale.US, "%08x", ssrc) + "_" + seq + ".pgr";
        final File file = new File(dir, name);
        try {
            final BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(file), 65536);
            out.write(MAGIC);
            final Track t = new Track(ssrc, seq, peerId, file, out);
            tracks.add(t);
            currentBySsrc.put(ssrc, t);
            sessionBytes += MAGIC.length;
            return t;
        } catch (IOException e) {
            FileLog.e("PengramCallRecorder create track", e);
            return null;
        }
    }

    // ---------------------------------------------------------------- meta

    private void writeMeta() {
        final File targetDir;
        final String json;
        synchronized (lock) {
            if (dir == null) {
                return;
            }
            targetDir = dir;
            try {
                json = buildMetaLocked().toString();
            } catch (JSONException e) {
                FileLog.e("PengramCallRecorder meta", e);
                return;
            }
        }
        try {
            final FileOutputStream out = new FileOutputStream(new File(targetDir, "meta.json"));
            out.write(json.getBytes("UTF-8"));
            out.close();
        } catch (IOException e) {
            FileLog.e("PengramCallRecorder meta write", e);
        }
    }

    private JSONObject buildMetaLocked() throws JSONException {
        final JSONObject o = new JSONObject();
        o.put("version", 1);
        o.put("account", account);
        o.put("chatId", chatId);
        o.put("selfPeerId", selfPeerId);
        o.put("startMs", startMs);
        o.put("endMs", endMs);
        final JSONArray seen = new JSONArray();
        for (Long peerId : seenPeers) {
            seen.put(peerId.longValue());
        }
        o.put("seenPeers", seen);
        final JSONObject names = new JSONObject();
        for (Map.Entry<Long, String> e : peerNames.entrySet()) {
            names.put(String.valueOf(e.getKey()), e.getValue());
        }
        o.put("names", names);
        final JSONArray arr = new JSONArray();
        for (Track t : tracks) {
            final JSONObject ti = new JSONObject();
            ti.put("ssrc", t.ssrc);
            ti.put("peerId", t.peerId);
            ti.put("file", t.file.getName());
            ti.put("firstMs", t.firstMs);
            ti.put("lastMs", t.lastMs);
            ti.put("pcmBytes", t.pcmBytes);
            ti.put("samples", t.samples);
            arr.put(ti);
        }
        o.put("tracks", arr);
        return o;
    }

    // ------------------------------------------------------------- library

    public static File rootDir(int account) {
        return new File(new File(ApplicationLoader.getFilesDirFixed(), "pengram_call_recordings"), "u" + account);
    }

    public static long librarySizeBytes(int account) {
        long total = 0;
        final File[] dirs = rootDir(account).listFiles();
        if (dirs != null) {
            for (File d : dirs) {
                if (!d.isDirectory()) {
                    continue;
                }
                final File[] files = d.listFiles();
                if (files != null) {
                    for (File f : files) {
                        if (f.isFile()) {
                            total += f.length();
                        }
                    }
                }
            }
        }
        return total;
    }

    public static ArrayList<SessionInfo> listSessions(int account) {
        final ArrayList<SessionInfo> out = new ArrayList<>();
        final File[] dirs = rootDir(account).listFiles();
        if (dirs == null) {
            return out;
        }
        Arrays.sort(dirs, (a, b) -> b.getName().compareTo(a.getName()));
        for (File d : dirs) {
            if (!d.isDirectory()) {
                continue;
            }
            final SessionInfo s = readSession(d, account);
            if (s != null && !s.tracks.isEmpty()) {
                out.add(s);
            }
        }
        return out;
    }

    public static boolean deleteSession(SessionInfo session) {
        if (session == null || session.dir == null) {
            return false;
        }
        boolean ok = deleteRecursive(session.dir);
        return ok;
    }

    private static boolean deleteRecursive(File f) {
        if (f == null) {
            return false;
        }
        boolean ok = true;
        if (f.isDirectory()) {
            final File[] files = f.listFiles();
            if (files != null) {
                for (File child : files) {
                    ok &= deleteRecursive(child);
                }
            }
        }
        ok &= f.delete();
        return ok;
    }

    private static SessionInfo readSession(File dirFile, int account) {
        final SessionInfo s = new SessionInfo();
        s.dir = dirFile;
        s.id = dirFile.getName();
        s.account = account;
        s.startMs = parseSessionStartMs(s.id);
        final File meta = new File(dirFile, "meta.json");
        if (meta.isFile()) {
            try {
                final JSONObject o = new JSONObject(readTextFile(meta));
                s.chatId = o.optLong("chatId", 0);
                s.selfPeerId = o.optLong("selfPeerId", 0);
                s.startMs = o.optLong("startMs", s.startMs);
                s.endMs = o.optLong("endMs", 0);
                final JSONObject names = o.optJSONObject("names");
                if (names != null) {
                    final Iterator<String> keys = names.keys();
                    while (keys.hasNext()) {
                        final String key = keys.next();
                        try {
                            s.peerNames.put(Long.parseLong(key), names.optString(key, ""));
                        } catch (NumberFormatException ignore) {
                        }
                    }
                }
                final JSONArray seen = o.optJSONArray("seenPeers");
                if (seen != null) {
                    for (int i = 0; i < seen.length(); i++) {
                        final long peerId = seen.optLong(i, 0);
                        if (peerId != 0 && !s.seenPeers.contains(peerId)) {
                            s.seenPeers.add(peerId);
                        }
                    }
                }
                final JSONArray arr = o.optJSONArray("tracks");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        final JSONObject ti = arr.optJSONObject(i);
                        if (ti == null) {
                            continue;
                        }
                        final TrackInfo t = new TrackInfo();
                        t.ssrc = ti.optInt("ssrc", 0);
                        t.peerId = ti.optLong("peerId", 0);
                        t.offsetMs = ti.optLong("offsetMs", 0);
                        t.fileName = ti.optString("file", "");
                        t.firstMs = ti.optLong("firstMs", -1);
                        t.lastMs = ti.optLong("lastMs", -1);
                        t.pcmBytes = ti.optLong("pcmBytes", 0);
                        t.samples = ti.optLong("samples", 0);
                        t.file = new File(dirFile, t.fileName);
                        if (t.file.isFile() && t.file.length() > MAGIC.length) {
                            s.tracks.add(t);
                        }
                    }
                }
            } catch (Exception e) {
                FileLog.e("PengramCallRecorder read meta", e);
            }
        }
        if (s.tracks.isEmpty()) {
            final File[] files = dirFile.listFiles((d, name) -> name.endsWith(".pgr"));
            if (files != null) {
                Arrays.sort(files, (a, b) -> a.getName().compareTo(b.getName()));
                for (File f : files) {
                    if (!f.isFile() || f.length() <= MAGIC.length) {
                        continue;
                    }
                    final TrackInfo t = new TrackInfo();
                    t.file = f;
                    t.fileName = f.getName();
                    t.ssrc = parseTrackSsrc(f.getName());
                    t.peerId = t.ssrc == LiveCaptions.SSRC_SELF ? s.selfPeerId : 0;
                    scanTrackTimes(t);
                    s.tracks.add(t);
                }
            }
        }
        long total = 0;
        final File[] all = dirFile.listFiles();
        if (all != null) {
            for (File f : all) {
                if (f.isFile()) {
                    total += f.length();
                }
            }
        }
        s.totalBytes = total;
        if (s.startMs == 0) {
            s.startMs = dirFile.lastModified();
        }
        if (s.endMs == 0) {
            s.endMs = dirFile.lastModified();
        }
        return s;
    }

    private static void scanTrackTimes(TrackInfo t) {
        TrackReader r = null;
        try {
            r = new TrackReader(t.file, t.offsetMs);
            while (!r.eof) {
                if (t.firstMs < 0) {
                    t.firstMs = r.nextOffsetMs;
                }
                t.lastMs = r.nextOffsetMs;
                t.pcmBytes += r.nextPcm.length;
                t.samples += r.nextPcm.length / 2;
                r.advance();
            }
        } catch (Exception e) {
            FileLog.e("PengramCallRecorder scan track", e);
        } finally {
            if (r != null) {
                try {
                    r.close();
                } catch (IOException ignore) {
                }
            }
        }
    }

    private static File newSessionDir(int account, long startMsValue, long chatIdValue) {
        final File root = rootDir(account);
        final String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date(startMsValue));
        String base = stamp;
        if (chatIdValue != 0) {
            base += "_c" + Math.abs(chatIdValue);
        }
        File dir = new File(root, base);
        int suffix = 1;
        while (dir.exists()) {
            dir = new File(root, base + "_" + suffix++);
        }
        try {
            if (!dir.mkdirs()) {
                return null;
            }
        } catch (Exception e) {
            FileLog.e("PengramCallRecorder mkdir", e);
            return null;
        }
        return dir;
    }

    private static long parseSessionStartMs(String id) {
        if (id == null || id.length() < 15) {
            return 0;
        }
        try {
            return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).parse(id.substring(0, 15)).getTime();
        } catch (Exception e) {
            return 0;
        }
    }

    private static int parseTrackSsrc(String name) {
        try {
            if (name != null && name.length() >= 10 && name.charAt(0) == 't' && name.charAt(1) == '_') {
                return (int) Long.parseLong(name.substring(2, 10), 16);
            }
        } catch (Exception ignore) {
        }
        return 0;
    }

    private static String readTextFile(File f) throws IOException {
        final InputStream in = new FileInputStream(f);
        try {
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toString("UTF-8");
        } finally {
            in.close();
        }
    }

    // ------------------------------------------------------------- rendering

    /** One participant's voice as a plain WAV (gaps kept as silence, lead trimmed). */
    /** PCM consumer for the renderers: WAV writer for in-app preview, codec for export. */
    public interface PcmSink {
        void write(byte[] pcm, int offset, int length) throws IOException;
    }

    private static void writeSilenceTo(PcmSink sink, long samples) throws IOException {
        final byte[] zeros = new byte[3200];
        while (samples > 0) {
            final int bytes = (int) Math.min(samples * 2, zeros.length);
            sink.write(zeros, 0, bytes);
            samples -= bytes / 2;
        }
    }

    private static void renderVoiceTo(SessionInfo session, VoiceInfo voice, PcmSink sink) throws IOException {
        if (voice == null || !voice.hasAudio()) {
            throw new IOException("no audio");
        }
        final long baseMs = voice.firstMs >= 0 ? voice.firstMs : 0;
        final ArrayList<TrackInfo> ts = new ArrayList<>(voice.tracks);
        ts.sort(Comparator.comparingLong((TrackInfo t) -> t.firstMs < 0 ? Long.MAX_VALUE : t.firstMs));
        long cursorSamples = 0;
            for (TrackInfo ti : ts) {
                if (ti.file == null || !ti.file.isFile()) {
                    continue;
                }
                final TrackReader r = new TrackReader(ti.file, ti.offsetMs);
                try {
                    while (!r.eof) {
                        final byte[] pcm = r.nextPcm;
                        final long target = Math.max(0, (r.nextOffsetMs - baseMs) * (long) SAMPLES_PER_MS);
                        r.advance();
                        if (target > cursorSamples) {
                            writeSilenceTo(sink, target - cursorSamples);
                            cursorSamples = target;
                        }
                        final long skipSamples = Math.max(0, cursorSamples - target);
                        final int skipBytes = (int) Math.min(pcm.length, skipSamples * 2);
                        if (skipBytes < pcm.length) {
                            sink.write(pcm, skipBytes, pcm.length - skipBytes);
                            cursorSamples += (pcm.length - skipBytes) / 2;
                        }
                    }
                } finally {
                    r.close();
                }
            }
    }

    public static void renderVoice(SessionInfo session, VoiceInfo voice, File outWav) throws IOException {
        final WavWriter wav = new WavWriter(outWav);
        boolean finished = false;
        try {
            renderVoiceTo(session, voice, wav);
            wav.finish();
            finished = true;
        } finally {
            if (!finished) {
                wav.closeQuietly();
            }
        }
    }

    /** Everybody together, aligned on the session timeline. */
    private static void renderMixTo(SessionInfo session, PcmSink sink) throws IOException {
        if (session == null || session.tracks.isEmpty()) {
            throw new IOException("no tracks");
        }
        long baseMs = Long.MAX_VALUE;
        for (TrackInfo t : session.tracks) {
            if (t.firstMs >= 0) {
                baseMs = Math.min(baseMs, t.firstMs);
            }
        }
        if (baseMs == Long.MAX_VALUE) {
            baseMs = 0;
        }
        final ArrayList<TrackReader> readers = new ArrayList<>();
        try {
            for (TrackInfo t : session.tracks) {
                if (t.file != null && t.file.isFile()) {
                    readers.add(new TrackReader(t.file, t.offsetMs));
                }
            }
            if (readers.isEmpty()) {
                throw new IOException("no readable tracks");
            }
            long cursor = 0;
                while (true) {
                    boolean any = false;
                    long nextBoundary = Long.MAX_VALUE;
                    for (TrackReader r : readers) {
                        if (r.eof) {
                            continue;
                        }
                        any = true;
                        final long start = (r.nextOffsetMs - baseMs) * (long) SAMPLES_PER_MS;
                        final long end = start + r.nextPcm.length / 2;
                        if (start > cursor) {
                            nextBoundary = Math.min(nextBoundary, start);
                        }
                        if (end > cursor) {
                            nextBoundary = Math.min(nextBoundary, end);
                        }
                    }
                    if (!any) {
                        break;
                    }
                    long blockEnd = cursor + MIX_BLOCK_SAMPLES;
                    if (nextBoundary != Long.MAX_VALUE) {
                        blockEnd = Math.min(blockEnd, nextBoundary);
                    }
                    if (blockEnd <= cursor) {
                        blockEnd = cursor + MIX_BLOCK_SAMPLES;
                    }
                    final int blockSamples = (int) (blockEnd - cursor);
                    final int[] mix = new int[blockSamples];
                    for (TrackReader r : readers) {
                        while (!r.eof) {
                            final long start = (r.nextOffsetMs - baseMs) * (long) SAMPLES_PER_MS;
                            final long end = start + r.nextPcm.length / 2;
                            if (end <= cursor) {
                                r.advance();
                                continue;
                            }
                            if (start >= blockEnd) {
                                break;
                            }
                            final long from = Math.max(cursor, start);
                            final long to = Math.min(blockEnd, end);
                            final int srcSample = (int) (from - start);
                            final int dst = (int) (from - cursor);
                            final int count = (int) (to - from);
                            for (int i = 0; i < count; i++) {
                                mix[dst + i] += getSampleLE(r.nextPcm, (srcSample + i) * 2);
                            }
                            if (end <= blockEnd) {
                                r.advance();
                            } else {
                                break;
                            }
                        }
                    }
                    final byte[] out = new byte[blockSamples * 2];
                    for (int i = 0; i < blockSamples; i++) {
                        int v = (mix[i] * 3) / 4;
                        if (v > 32767) {
                            v = 32767;
                        } else if (v < -32768) {
                            v = -32768;
                        }
                        putShortLE(out, i * 2, (short) v);
                    }
                    sink.write(out, 0, out.length);
                    cursor = blockEnd;
                }
        } finally {
            for (TrackReader r : readers) {
                try {
                    r.close();
                } catch (IOException ignore) {
                }
            }
        }
    }

    /**
     * Rendered send files live in the app-private cache, and
     * SendMessagesHelper refuses internal URIs as documents
     * (ERROR_TYPE_UNSUPPORTED — «Вложение не поддерживается»). This mirrors
     * PengramProfileHistory.isCloudAvatarFile: files directly inside the
     * share dir that exist and are non-empty are deliberately sendable.
     */
    public static boolean isShareFile(String path) {
        if (path == null || path.isEmpty()) {
            return false;
        }
        try {
            final File file = new File(path).getCanonicalFile();
            final File parent = file.getParentFile();
            return parent != null && "pengram_call_share".equals(parent.getName())
                    && file.isFile() && file.length() > 0;
        } catch (Throwable ignore) {
            return false;
        }
    }

    private static File shareDir(Context context) {
        try {
            final File cache = new File(context.getCacheDir(), "pengram_call_share");
            if (!cache.exists() && !cache.mkdirs()) {
                return null;
            }
            return cache;
        } catch (Exception e) {
            FileLog.e("PengramCallRecorder share dir", e);
            return null;
        }
    }

    private static String safeShareName(String value) {
        final StringBuilder sb = new StringBuilder();
        final String text = value == null ? "voice" : value;
        for (int i = 0; i < text.length() && sb.length() < 40; i++) {
            final char c = text.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '-' || c == '_') {
                sb.append(c);
            } else if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '_') {
                sb.append('_');
            }
        }
        while (sb.length() > 0 && sb.charAt(sb.length() - 1) == '_') {
            sb.deleteCharAt(sb.length() - 1);
        }
        return sb.length() == 0 ? "voice" : sb.toString();
    }

    public static void renderMix(SessionInfo session, File outWav) throws IOException {
        final WavWriter wav = new WavWriter(outWav);
        boolean finished = false;
        try {
            renderMixTo(session, wav);
            wav.finish();
            finished = true;
        } finally {
            if (!finished) {
                wav.closeQuietly();
            }
        }
    }

    public static String exportExtensionForFormat(int format) {
        return format == PengramConfig.CALL_RECORDING_FORMAT_AAC ? "m4a" : "ogg";
    }

    public static String exportMimeForExtension(String ext) {
        if ("m4a".equals(ext)) {
            return "audio/mp4";
        }
        if ("wav".equals(ext)) {
            return "audio/wav";
        }
        if ("pgramcall".equals(ext)) {
            return "application/octet-stream";
        }
        return "audio/ogg";
    }

    private static String extensionOf(String name) {
        final int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(dot + 1) : "ogg";
    }

    private static void renderToSink(SessionInfo session, VoiceInfo voice, PcmSink sink) throws IOException {
        if (voice == null) {
            renderMixTo(session, sink);
        } else {
            renderVoiceTo(session, voice, sink);
        }
    }

    /**
     * Renders one shareable audio file — the common mix when voice is null,
     * otherwise that participant's single track — in the configured export
     * format (Opus .ogg by default, AAC .m4a on request). Telegram shows
     * both as in-app audio with a player, and any converter recognises
     * them. WAV remains only as the last-resort fallback when the device
     * has neither encoder.
     */
    public static File renderSendFile(Context context, SessionInfo session, VoiceInfo voice, String label) throws IOException {
        if (context == null || session == null) {
            return null;
        }
        final File dir = shareDir(context);
        if (dir == null) {
            return null;
        }
        final String base = safeShareName(session.id) + (voice == null ? "_mix" : "_" + safeShareName(label));
        final int preferred = PengramConfig.getCallRecordingFormat();
        final int[] attempts = {preferred,
                preferred == PengramConfig.CALL_RECORDING_FORMAT_AAC
                        ? PengramConfig.CALL_RECORDING_FORMAT_OPUS
                        : PengramConfig.CALL_RECORDING_FORMAT_AAC};
        for (int attempt : attempts) {
            final File out = new File(dir, base + "." + exportExtensionForFormat(attempt));
            try {
                // Finished sessions are immutable: reuse a previous render
                // instead of re-encoding the whole call on every send.
                if (out.isFile() && out.length() > 64 && isPlayableAudio(out)) {
                    return out;
                }
                final CodecPcmSink sink = new CodecPcmSink(
                        attempt == PengramConfig.CALL_RECORDING_FORMAT_AAC ? "audio/mp4" : "audio/opus", out);
                try {
                    renderToSink(session, voice, sink);
                } finally {
                    sink.close();
                }
                // Never hand out a file the framework itself cannot play:
                // OEM encoders/muxers occasionally produce broken streams
                // (0:00 duration, silent player). Validate, else fall back.
                if (out.isFile() && out.length() > 64 && isPlayableAudio(out)) {
                    return out;
                }
            } catch (Exception e) {
                FileLog.e("PengramCallRecorder encode fmt=" + attempt, e);
            }
            try {
                out.delete();
            } catch (Exception ignore) {
            }
        }
        // Оба кодека не дали валидный файл на этом устройстве — WAV лишь
        // последний резерв; причина видна в логе выше (fmt=...).
        FileLog.e("PengramCallRecorder: WAV fallback for " + base);
        final File wav = new File(dir, base + ".wav");
        if (voice == null) {
            renderMix(session, wav);
        } else {
            renderVoice(session, voice, wav);
        }
        if (!isPlayableAudio(wav)) {
            throw new IOException("rendered wav invalid");
        }
        return wav;
    }

    private static boolean hasKnownAudioHeader(File file) {
        // RIFF/WAVE, OggS или MP4 ftyp в начале файла: свои же кодеры пишут
        // эти сигнатуры — им доверяем даже там, где MediaMetadataRetriever
        // конкретного устройства Ogg/Opus не разбирает (частая причина
        // ложного отбраковывания валидного Opus и ската в WAV-фолбэк).
        try (InputStream in = new FileInputStream(file)) {
            final byte[] h = new byte[12];
            if (in.read(h) < 8) {
                return false;
            }
            if (h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                    && h[8] == 'W' && h[9] == 'A' && h[10] == 'V' && h[11] == 'E') {
                return true;
            }
            if (h[0] == 'O' && h[1] == 'g' && h[2] == 'g' && h[3] == 'S') {
                return true;
            }
            return h[4] == 'f' && h[5] == 't' && h[6] == 'y' && h[7] == 'p';
        } catch (Throwable ignore) {
            return false;
        }
    }

    private static boolean isPlayableAudio(File file) {
        if (file == null || !file.isFile() || file.length() <= 64) {
            return false;
        }
        if (hasKnownAudioHeader(file)) {
            return true;
        }
        MediaMetadataRetriever retriever = null;
        try {
            retriever = new MediaMetadataRetriever();
            retriever.setDataSource(file.getAbsolutePath());
            final String duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return duration != null && Long.parseLong(duration) > 0;
        } catch (Throwable e) {
            return false;
        } finally {
            if (retriever != null) {
                try {
                    retriever.release();
                } catch (Throwable ignore) {
                }
            }
        }
    }

    // ------------------------------------------------------- Pengram bundle
    // One .pgramcall file carries the whole session bit-exact (meta.json with
    // name snapshots + every track file). Tapping it in a chat offers to
    // import it into the receiving account's Recordings library, where all
    // per-voice tracks play back exactly as recorded — no codec, no loss.

    public static final String BUNDLE_EXTENSION = "pgramcall";
    private static final String BUNDLE_MARKER = "pengram-call-bundle";
    private static final long BUNDLE_MAX_BYTES = 1500L * 1024 * 1024;

    public static File renderBundleFile(Context context, SessionInfo session) throws IOException {
        if (context == null || session == null || session.dir == null) {
            return null;
        }
        final File dir = shareDir(context);
        if (dir == null) {
            return null;
        }
        final File out = new File(dir, safeShareName(session.id) + "." + BUNDLE_EXTENSION);
        if (out.isFile() && out.length() > 0) {
            return out;
        }
        final JSONObject marker = new JSONObject();
        try {
            marker.put("format", BUNDLE_MARKER);
            marker.put("version", 1);
            marker.put("sessionId", session.id);
            marker.put("startMs", session.startMs);
            marker.put("chatId", session.chatId);
        } catch (JSONException e) {
            FileLog.e("PengramCallRecorder bundle marker", e);
        }
        try {
            try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(out)))) {
                zip.setLevel(1);
                zip.putNextEntry(new ZipEntry("bundle.json"));
                zip.write(marker.toString().getBytes("UTF-8"));
                zip.closeEntry();
                final File meta = new File(session.dir, "meta.json");
                if (!meta.isFile()) {
                    throw new IOException("meta.json missing");
                }
                zip.putNextEntry(new ZipEntry("meta.json"));
                try (InputStream in = new FileInputStream(meta)) {
                    copyStream(in, zip);
                }
                zip.closeEntry();
                for (TrackInfo t : session.tracks) {
                    if (t.file == null || !t.file.isFile() || t.fileName == null || t.fileName.isEmpty()) {
                        continue;
                    }
                    zip.putNextEntry(new ZipEntry(t.fileName));
                    try (InputStream in = new FileInputStream(t.file)) {
                        copyStream(in, zip);
                    }
                    zip.closeEntry();
                }
            }
        } catch (IOException e) {
            try {
                out.delete();
            } catch (Exception ignore) {
            }
            throw e;
        }
        return out;
    }

    /**
     * Imports a .pgramcall bundle into the account's recordings. Returns the
     * imported session, or null (cleaning up the partial directory) when the
     * file is not a valid Pengram bundle.
     */
    public static SessionInfo importBundle(File bundle, int account) {
        if (bundle == null || !bundle.isFile() || bundle.length() == 0 || bundle.length() > BUNDLE_MAX_BYTES) {
            return null;
        }
        File targetDir = null;
        boolean ok = false;
        try (ZipFile zip = new ZipFile(bundle)) {
            final ZipEntry markerEntry = zip.getEntry("bundle.json");
            final ZipEntry metaEntry = zip.getEntry("meta.json");
            if (markerEntry == null || metaEntry == null) {
                return null;
            }
            final JSONObject marker = new JSONObject(readZipText(zip, markerEntry));
            if (!BUNDLE_MARKER.equals(marker.optString("format", ""))) {
                return null;
            }
            final JSONObject meta = new JSONObject(readZipText(zip, metaEntry));
            final long startMs = meta.optLong("startMs", marker.optLong("startMs", System.currentTimeMillis()));
            final long chatId = meta.optLong("chatId", marker.optLong("chatId", 0));
            long totalBytes = 0;
            final ArrayList<ZipEntry> entries = new ArrayList<>();
            final Enumeration<? extends ZipEntry> enumeration = zip.entries();
            while (enumeration.hasMoreElements()) {
                final ZipEntry entry = enumeration.nextElement();
                if (entry.isDirectory()) {
                    continue;
                }
                final String name = entry.getName();
                // Bundles only ever contain flat file names; anything else
                // (paths, traversal) means this is not one of ours.
                if (name == null || name.isEmpty() || name.contains("/") || name.contains("\\") || name.contains("..")) {
                    return null;
                }
                totalBytes += Math.max(0, entry.getSize());
                if (totalBytes > BUNDLE_MAX_BYTES) {
                    return null;
                }
                entries.add(entry);
            }
            targetDir = newSessionDir(account, startMs, chatId);
            if (targetDir == null) {
                return null;
            }
            for (ZipEntry entry : entries) {
                final File dest = new File(targetDir, entry.getName());
                try (InputStream in = zip.getInputStream(entry);
                     OutputStream out = new FileOutputStream(dest)) {
                    copyStream(in, out);
                }
            }
            try {
                meta.put("account", account);
                try (OutputStream out = new FileOutputStream(new File(targetDir, "meta.json"))) {
                    out.write(meta.toString().getBytes("UTF-8"));
                }
            } catch (Exception ignore) {
            }
            final SessionInfo imported = readSession(targetDir, account);
            if (imported != null && !imported.tracks.isEmpty()) {
                ok = true;
                return imported;
            }
            return null;
        } catch (Exception e) {
            FileLog.e("PengramCallRecorder import bundle", e);
            return null;
        } finally {
            if (!ok && targetDir != null) {
                deleteRecursive(targetDir);
            }
        }
    }

    private static String readZipText(ZipFile zip, ZipEntry entry) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = zip.getInputStream(entry)) {
            copyStream(in, out);
        }
        return out.toString("UTF-8");
    }

    private static long copyStream(InputStream in, OutputStream out) throws IOException {
        final byte[] buf = new byte[32768];
        long total = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            total += n;
        }
        out.flush();
        return total;
    }

    // MediaCodec encoder sink: Opus into a hand-written Ogg stream (MediaMuxer
    // cannot mux Ogg) or AAC into MP4 via MediaMuxer. Input is the recorders'
    // 16 kHz mono PCM16 stream. One packet of delay is kept for Opus so each
    // flushed page gets the NEXT packet's timestamp as its granule position
    // (end-of-packet time), as the Ogg Opus mapping requires.
    private static final class CodecPcmSink implements PcmSink, Closeable {
        private static final int OGG_SERIAL = 0x50475231; // "PGR1"
        private static final int[] OGG_CRC_TABLE = buildOggCrcTable();

        private final MediaCodec codec;
        private final boolean opus;
        private final File file;
        private MediaMuxer muxer;
        private int trackIndex = -1;
        private FileOutputStream oggOut;
        private long oggSeq;
        private long samplesFed;
        private byte[] pendingPacket;
        private long lastGranule;
        private boolean headersWritten;
        private boolean finished;

        CodecPcmSink(String mime, File file) throws IOException {
            this.file = file;
            opus = "audio/opus".equals(mime);
            codec = MediaCodec.createEncoderByType(mime);
            final MediaFormat format = MediaFormat.createAudioFormat(mime, SAMPLE_RATE, 1);
            format.setInteger(MediaFormat.KEY_BIT_RATE, opus ? 48000 : 64000);
            if (!opus) {
                format.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            }
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();
            if (opus) {
                oggOut = new FileOutputStream(file);
            }
        }

        @Override
        public void write(byte[] pcm, int offset, int length) throws IOException {
            int off = offset;
            int remaining = length;
            while (remaining > 0) {
                final int index = codec.dequeueInputBuffer(10000);
                if (index >= 0) {
                    final ByteBuffer in = codec.getInputBuffer(index);
                    in.clear();
                    final int chunk = Math.min(remaining, in.remaining());
                    in.put(pcm, off, chunk);
                    codec.queueInputBuffer(index, 0, chunk, samplesFed * 1000000L / SAMPLE_RATE, 0);
                    samplesFed += chunk / 2;
                    off += chunk;
                    remaining -= chunk;
                }
                drain(false);
            }
        }

        private void drain(boolean endOfStream) throws IOException {
            final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            while (true) {
                final int index = codec.dequeueOutputBuffer(info, endOfStream ? 10000 : 0);
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    onOutputFormat(codec.getOutputFormat());
                    continue;
                }
                if (index < 0) {
                    break;
                }
                final ByteBuffer out = codec.getOutputBuffer(index);
                final boolean isConfig = (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0;
                if (out != null && info.size > 0 && !isConfig) {
                    // Some OEM encoders also emit the codec-config (csd) as a
                    // buffer; writing it as an audio packet corrupts the
                    // stream for strict players — headers come from the
                    // output format instead.
                    out.position(info.offset);
                    out.limit(info.offset + info.size);
                    final byte[] packet = new byte[info.size];
                    out.get(packet);
                    onPacket(packet, info.presentationTimeUs);
                }
                final boolean eos = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                codec.releaseOutputBuffer(index, false);
                if (eos) {
                    break;
                }
            }
        }

        private void onOutputFormat(MediaFormat format) throws IOException {
            if (headersWritten) {
                return;
            }
            headersWritten = true;
            if (opus) {
                byte[] head = null;
                byte[] tags = null;
                final ByteBuffer csd0 = format.getByteBuffer("csd-0");
                if (csd0 != null) {
                    head = new byte[csd0.remaining()];
                    csd0.get(head);
                }
                final ByteBuffer csd1 = format.getByteBuffer("csd-1");
                if (csd1 != null) {
                    tags = new byte[csd1.remaining()];
                    csd1.get(tags);
                }
                // Не все OEM-кодеры кладут в csd-0 честный OpusHead: без
                // валидного заголовка строгие плееры (и сам Telegram)
                // не могут ни определить длительность, ни сыграть файл.
                // Доверяем csd только при совпадении магии, иначе собираем
                // заголовок сами — параметры известны (моно, SAMPLE_RATE).
                if (head == null || !startsWithMagic(head, "OpusHead")) {
                    head = synthesizedOpusHead();
                }
                if (tags == null || !startsWithMagic(tags, "OpusTags")) {
                    tags = minimalOpusTags();
                }
                writeOggPacket(head, 0, 0x02);
                writeOggPacket(tags, 0, 0);
            } else {
                muxer = new MediaMuxer(file.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                trackIndex = muxer.addTrack(format);
                muxer.start();
            }
        }

        private static byte[] minimalOpusTags() {
            final byte[] tags = new byte[16];
            final byte[] magic = {'O', 'p', 'u', 's', 'T', 'a', 'g', 's'};
            System.arraycopy(magic, 0, tags, 0, magic.length);
            return tags;
        }

        private static boolean startsWithMagic(byte[] data, String magic) {
            if (data == null || data.length < magic.length()) {
                return false;
            }
            for (int i = 0; i < magic.length(); i++) {
                if (data[i] != (byte) magic.charAt(i)) {
                    return false;
                }
            }
            return true;
        }

        private static byte[] synthesizedOpusHead() {
            final byte[] head = new byte[19];
            final byte[] magic = {'O', 'p', 'u', 's', 'H', 'e', 'a', 'd'};
            System.arraycopy(magic, 0, head, 0, magic.length);
            head[8] = 1; // version
            head[9] = 1; // channels: mono
            // preskip = 0 (байты 10–11): задержка кодера в пару мс тишины
            // на слух не влияет, а плеер остаётся довольным.
            putIntLE(head, 12, SAMPLE_RATE); // input sample rate
            // output gain = 0, channel mapping family = 0 (байты 16–18)
            return head;
        }

        private void onPacket(byte[] packet, long ptsUs) throws IOException {
            if (!headersWritten) {
                throw new IOException("packet before format");
            }
            if (opus) {
                if (pendingPacket != null) {
                    // Granule positions must be monotonic; OEM encoders may
                    // emit odd timestamps, so never let one go backwards.
                    long granule = ptsUs > 0 ? ptsUs * 48 / 1000 : lastGranule;
                    if (granule < lastGranule) {
                        granule = lastGranule;
                    }
                    lastGranule = granule;
                    writeOggPacket(pendingPacket, granule, 0);
                }
                pendingPacket = packet;
            } else if (muxer != null && trackIndex >= 0) {
                final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                info.set(0, packet.length, ptsUs, 0);
                muxer.writeSampleData(trackIndex, ByteBuffer.wrap(packet), info);
            }
        }

        private void writeOggPacket(byte[] packet, long granulePos, int typeFlags) throws IOException {
            final int segments = packet.length / 255 + 1;
            if (segments > 255) {
                throw new IOException("ogg packet too large");
            }
            final byte[] header = new byte[27 + segments];
            header[0] = 'O';
            header[1] = 'g';
            header[2] = 'g';
            header[3] = 'S';
            header[4] = 0;
            header[5] = (byte) typeFlags;
            putLongLE(header, 6, granulePos);
            putIntLE(header, 14, OGG_SERIAL);
            putIntLE(header, 18, (int) oggSeq++);
            header[26] = (byte) segments;
            int off = 27;
            int remaining = packet.length;
            while (remaining >= 255) {
                header[off++] = (byte) 255;
                remaining -= 255;
            }
            header[off] = (byte) remaining;
            int crc = updateOggCrc(0, header, 0, header.length);
            crc = updateOggCrc(crc, packet, 0, packet.length);
            header[22] = (byte) crc;
            header[23] = (byte) (crc >> 8);
            header[24] = (byte) (crc >> 16);
            header[25] = (byte) (crc >> 24);
            oggOut.write(header);
            oggOut.write(packet);
        }

        private static int[] buildOggCrcTable() {
            final int[] table = new int[256];
            for (int i = 0; i < 256; i++) {
                int crc = i << 24;
                for (int bit = 0; bit < 8; bit++) {
                    crc = (crc & 0x80000000) != 0 ? (crc << 1) ^ 0x04c11db7 : crc << 1;
                }
                table[i] = crc;
            }
            return table;
        }

        private static int updateOggCrc(int crc, byte[] data, int offset, int length) {
            for (int i = offset; i < offset + length; i++) {
                crc = (crc << 8) ^ OGG_CRC_TABLE[((crc >>> 24) ^ data[i]) & 0xFF];
            }
            return crc;
        }

        @Override
        public void close() throws IOException {
            if (finished) {
                return;
            }
            finished = true;
            IOException failure = null;
            try {
                final int index = codec.dequeueInputBuffer(10000);
                if (index >= 0) {
                    codec.queueInputBuffer(index, 0, 0, samplesFed * 1000000L / SAMPLE_RATE,
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                }
                drain(true);
                if (opus && pendingPacket != null) {
                    // Granule position is in 48 kHz samples: 16 kHz samples * 3.
                    writeOggPacket(pendingPacket, Math.max(samplesFed * 3, lastGranule), 0x04);
                    pendingPacket = null;
                }
            } catch (IOException e) {
                failure = e;
            }
            try {
                codec.stop();
            } catch (Exception ignore) {
            }
            try {
                codec.release();
            } catch (Exception ignore) {
            }
            if (muxer != null) {
                try {
                    muxer.stop();
                } catch (Exception ignore) {
                }
                try {
                    muxer.release();
                } catch (Exception ignore) {
                }
            }
            if (oggOut != null) {
                try {
                    oggOut.flush();
                    oggOut.close();
                } catch (IOException e) {
                    if (failure == null) {
                        failure = e;
                    }
                }
            }
            if (failure != null) {
                throw failure;
            }
        }
    }

    /** Renders the common mix in the configured format and saves it to Downloads/PengramCallRecordings. */
    public static String exportMix(Context context, SessionInfo session) throws IOException {
        if (context == null || session == null) {
            throw new IOException("bad args");
        }
        final File tmp = renderSendFile(context, session, null, null);
        if (tmp == null) {
            throw new IOException("render failed");
        }
        final String filename = "call_" + session.id + "_mix." + extensionOf(tmp.getName());
        final boolean ok = saveFileToDownloads(context, tmp, filename, exportMimeForExtension(extensionOf(tmp.getName())));
        try {
            tmp.delete();
        } catch (Exception ignore) {
        }
        if (!ok) {
            throw new IOException("save failed");
        }
        return filename;
    }

    private static boolean saveFileToDownloads(Context context, File source, String filename, String mime) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                final Uri uriToInsert = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                final ContentValues cv = new ContentValues();
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, filename);
                cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS + File.separator + "PengramCallRecordings" + File.separator);
                cv.put(MediaStore.MediaColumns.IS_PENDING, 1);
                final Uri uri = context.getContentResolver().insert(uriToInsert, cv);
                if (uri == null) {
                    return false;
                }
                boolean ok = false;
                try (InputStream in = new FileInputStream(source);
                     OutputStream out = context.getContentResolver().openOutputStream(uri)) {
                    if (out != null) {
                        final byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                        }
                        out.flush();
                        ok = true;
                    }
                }
                if (!ok) {
                    try {
                        context.getContentResolver().delete(uri, null, null);
                    } catch (Exception ignore) {
                    }
                    return false;
                }
                final ContentValues done = new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                context.getContentResolver().update(uri, done, null, null);
                return true;
            }
            final File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "PengramCallRecordings");
            if (!dir.exists()) {
                dir.mkdirs();
            }
            final File dest = new File(dir, filename);
            try (InputStream in = new FileInputStream(source);
                 OutputStream out = new FileOutputStream(dest)) {
                final byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
                out.flush();
            }
            return dest.isFile() && dest.length() > 44;
        } catch (Exception e) {
            FileLog.e("PengramCallRecorder export mix", e);
            return false;
        }
    }

    // --------------------------------------------------------------- formats

    private static void putLongLE(byte[] b, int offset, long v) {
        putIntLE(b, offset, (int) v);
        putIntLE(b, offset + 4, (int) (v >> 32));
    }

    private static void putIntLE(byte[] b, int offset, int v) {
        b[offset] = (byte) v;
        b[offset + 1] = (byte) (v >> 8);
        b[offset + 2] = (byte) (v >> 16);
        b[offset + 3] = (byte) (v >> 24);
    }

    private static int getIntLE(byte[] b, int offset) {
        return (b[offset] & 0xFF) | ((b[offset + 1] & 0xFF) << 8) | ((b[offset + 2] & 0xFF) << 16) | (b[offset + 3] << 24);
    }

    private static void putShortLE(byte[] b, int offset, short v) {
        b[offset] = (byte) v;
        b[offset + 1] = (byte) (v >> 8);
    }

    private static int getSampleLE(byte[] b, int offset) {
        return (short) ((b[offset] & 0xFF) | (b[offset + 1] << 8));
    }

    private static final class TrackReader implements Closeable {
        private final DataInputStream in;
        private final long baseMs;
        boolean eof = true;
        long nextOffsetMs;
        byte[] nextPcm;

        TrackReader(File file) throws IOException {
            this(file, 0);
        }

        TrackReader(File file, long baseOffsetMs) throws IOException {
            baseMs = baseOffsetMs;
            in = new DataInputStream(new BufferedInputStream(new FileInputStream(file)));
            final byte[] magic = new byte[MAGIC.length];
            in.readFully(magic);
            for (int i = 0; i < MAGIC.length; i++) {
                if (magic[i] != MAGIC[i]) {
                    in.close();
                    throw new IOException("bad track magic");
                }
            }
            advance();
        }

        void advance() throws IOException {
            final int first = in.read();
            if (first < 0) {
                eof = true;
                nextPcm = null;
                return;
            }
            final byte[] head = new byte[8];
            head[0] = (byte) first;
            final int length;
            final byte[] pcm;
            try {
                in.readFully(head, 1, 7);
                length = getIntLE(head, 4);
                if (length < 0 || length > MAX_RECORD_BYTES) {
                    eof = true;
                    nextPcm = null;
                    return;
                }
                pcm = new byte[length];
                in.readFully(pcm);
            } catch (EOFException e) {
                // Truncated tail (recording killed mid-write): stop here.
                eof = true;
                nextPcm = null;
                return;
            }
            final int offsetMs = getIntLE(head, 0);
            nextOffsetMs = baseMs + offsetMs;
            nextPcm = pcm;
            eof = false;
        }

        @Override
        public void close() throws IOException {
            in.close();
        }
    }

    private static final class WavWriter implements Closeable, PcmSink {
        private final File file;
        private final FileOutputStream out;
        private long pcmBytes;
        private boolean finished;

        WavWriter(File file) throws IOException {
            this.file = file;
            out = new FileOutputStream(file);
            out.write(headerBytes(0));
        }

        @Override
        public void write(byte[] b, int offset, int length) throws IOException {
            out.write(b, offset, length);
            pcmBytes += length;
        }

        void writeSilence(long samples) throws IOException {
            final byte[] zeros = new byte[3200];
            while (samples > 0) {
                final int bytes = (int) Math.min(samples * 2, zeros.length);
                out.write(zeros, 0, bytes);
                pcmBytes += bytes;
                samples -= bytes / 2;
            }
        }

        void finish() throws IOException {
            out.flush();
            try (RandomAccessFile raf = new RandomAccessFile(file, "rw")) {
                raf.seek(0);
                raf.write(headerBytes(pcmBytes));
            }
            out.close();
            finished = true;
        }

        void closeQuietly() {
            if (!finished) {
                try {
                    out.close();
                } catch (IOException ignore) {
                }
                finished = true;
            }
        }

        @Override
        public void close() throws IOException {
            closeQuietly();
        }

        private static byte[] headerBytes(long pcmBytes) {
            // Canonical 44-byte PCM WAV header (16 kHz mono 16-bit).
            final byte[] h = new byte[44];
            h[0] = 'R'; h[1] = 'I'; h[2] = 'F'; h[3] = 'F';
            putIntLE(h, 4, (int) (36 + pcmBytes));
            h[8] = 'W'; h[9] = 'A'; h[10] = 'V'; h[11] = 'E';
            h[12] = 'f'; h[13] = 'm'; h[14] = 't'; h[15] = ' ';
            putIntLE(h, 16, 16);                    // fmt subchunk size
            putShortLE(h, 20, (short) 1);           // PCM
            putShortLE(h, 22, (short) 1);           // mono
            putIntLE(h, 24, SAMPLE_RATE);
            putIntLE(h, 28, SAMPLE_RATE * 2);       // byte rate
            putShortLE(h, 32, (short) 2);           // block align
            putShortLE(h, 34, (short) 16);          // bits per sample
            h[36] = 'd'; h[37] = 'a'; h[38] = 't'; h[39] = 'a';
            putIntLE(h, 40, (int) pcmBytes);
            return h;
        }
    }
}
