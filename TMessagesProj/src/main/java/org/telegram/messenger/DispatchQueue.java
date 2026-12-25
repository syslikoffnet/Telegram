/*
 * This is the source code of Telegram for Android v. 7.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2020.
 */

package org.telegram.messenger;

import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.Process;
import android.os.SystemClock;

import java.util.concurrent.CountDownLatch;

public class DispatchQueue extends Thread {

    // Pengram: щит от смерти потока. Android Looper не ловит исключения из
    // posted Runnable: одна необработанная ошибка (в т.ч. из кода форка на
    // storage/global/stage очередях) раньше убивала поток навсегда — после
    // этого очередь ничего не выполняла до перезапуска процесса. Теперь
    // каждый Runnable обёрнут в try/catch с записью в лог: поток живёт,
    // отмена по исходной ссылке работает как раньше (unwrap в cancel*).
    private final java.util.Map<Runnable, Runnable> wrappedRunnables =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private Runnable guardRunnable(final Runnable runnable) {
        if (runnable == null) {
            return null;
        }
        Runnable wrapped = wrappedRunnables.get(runnable);
        if (wrapped == null) {
            final Runnable original = runnable;
            wrapped = () -> {
                wrappedRunnables.remove(original);
                try {
                    original.run();
                } catch (Throwable e) {
                    FileLog.e("DispatchQueue " + getName() + " runnable failed", e);
                }
            };
            wrappedRunnables.put(runnable, wrapped);
        }
        return wrapped;
    }

    private Runnable unwrapRunnable(Runnable runnable) {
        final Runnable wrapped = runnable != null ? wrappedRunnables.get(runnable) : null;
        return wrapped != null ? wrapped : runnable;
    }

    private static final int THREAD_PRIORITY_DEFAULT = -1000;

    private volatile Handler handler = null;
    private CountDownLatch syncLatch = new CountDownLatch(1);
    private long lastTaskTime;
    private static int indexPointer = 0;
    public final int index = indexPointer++;
    private int threadPriority = THREAD_PRIORITY_DEFAULT;

    public DispatchQueue(final String threadName) {
        this(threadName, true);
    }

    public DispatchQueue(final String threadName, boolean start) {
        setName(threadName);
        if (start) {
            start();
        }
    }

    public DispatchQueue(final String threadName, boolean start, int priority) {
        this.threadPriority = priority;
        setName(threadName);
        if (start) {
            start();
        }
    }

    public void sendMessage(Message msg, int delay) {
        try {
            syncLatch.await();
            if (delay <= 0) {
                handler.sendMessage(msg);
            } else {
                handler.sendMessageDelayed(msg, delay);
            }
        } catch (Exception ignore) {

        }
    }

    public void cancelRunnable(Runnable runnable) {
        try {
            syncLatch.await();
            handler.removeCallbacks(unwrapRunnable(runnable));
        } catch (Exception e) {
            FileLog.e(e, false);
        }
    }

    public void cancelRunnables(Runnable[] runnables) {
        try {
            syncLatch.await();
            for (int i = 0; i < runnables.length; i++) {
                handler.removeCallbacks(unwrapRunnable(runnables[i]));
            }
        } catch (Exception e) {
            FileLog.e(e, false);
        }
    }

    public boolean postRunnable(Runnable runnable) {
        lastTaskTime = SystemClock.elapsedRealtime();
        return postRunnable(runnable, 0);
    }

    public boolean postToFrontRunnable(Runnable runnable) {
        try {
            syncLatch.await();
        } catch (Exception e) {
            FileLog.e(e, false);
        }
        return handler.postAtFrontOfQueue(guardRunnable(runnable));
    }

    public boolean postRunnable(Runnable runnable, long delay) {
        try {
            syncLatch.await();
        } catch (Exception e) {
            FileLog.e(e, false);
        }
        final Runnable guarded = guardRunnable(runnable);
        if (delay <= 0) {
            return handler.post(guarded);
        } else {
            return handler.postDelayed(guarded, delay);
        }
    }

    public void cleanupQueue() {
        try {
            syncLatch.await();
            handler.removeCallbacksAndMessages(null);
            wrappedRunnables.clear();
        } catch (Exception e) {
            FileLog.e(e, false);
        }
    }

    public void handleMessage(Message inputMessage) {

    }

    public long getLastTaskTime() {
        return lastTaskTime;
    }

    public void recycle() {
        handler.getLooper().quit();
    }

    @Override
    public void run() {
        Looper.prepare();
        handler = new Handler(Looper.myLooper(), msg -> {
            try {
                DispatchQueue.this.handleMessage(msg);
            } catch (Throwable e) {
                FileLog.e("DispatchQueue " + getName() + " handleMessage failed", e);
            }
            return true;
        });
        syncLatch.countDown();
        if (threadPriority != THREAD_PRIORITY_DEFAULT) {
            Process.setThreadPriority(threadPriority);
        }
        Looper.loop();
    }

    public boolean isReady() {
        return syncLatch.getCount() == 0;
    }

    public Handler getHandler() {
        return handler;
    }
}
