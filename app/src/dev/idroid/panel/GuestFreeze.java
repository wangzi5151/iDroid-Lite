// SPDX-License-Identifier: GPL-3.0-or-later

package dev.idroid.panel;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.util.Log;

import java.io.File;

/**
 * Lite's background freeze: iOS left running in the background keeps its
 * daemons waking, syncing and drawing for nobody, which on a low-end phone
 * is battery and heat spent against the app in front. Sixty seconds after
 * the panel leaves the screen, every guest process is stopped (SIGSTOP);
 * coming back thaws them (SIGCONT) and iOS continues where it was, clock
 * and all — the same thing iOS itself does to suspended apps, one level up.
 * Only a boot that reached the Home Screen freezes; a booting or recovering
 * system is never touched.
 */
final class GuestFreeze {
    private static final String TAG = "iDroid";
    private static final long DELAY_MS = 60_000;
    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static volatile boolean frozen;
    private static Runnable pending;

    private GuestFreeze() { }

    static boolean frozen() {
        return frozen;
    }

    /** The panel left the screen: freeze in a minute unless it comes back. */
    static synchronized void backgrounded(Context c) {
        if (Device.current(c) != Device.PHONE || BootGuard.shouldRecover(c)) return;
        cancelPending();
        pending = () -> signalAll(OsConstants.SIGSTOP, true);
        HANDLER.postDelayed(pending, DELAY_MS);
    }

    /** The panel is back: cancel a pending freeze and thaw a frozen guest. */
    static synchronized void foregrounded() {
        cancelPending();
        if (frozen) signalAll(OsConstants.SIGCONT, false);
    }

    private static void cancelPending() {
        if (pending != null) {
            HANDLER.removeCallbacks(pending);
            pending = null;
        }
    }

    private static void signalAll(int signal, boolean freeze) {
        File[] entries = new File("/proc").listFiles();
        if (entries == null) return;
        int self = android.os.Process.myPid();
        int uid = android.os.Process.myUid();
        int signalled = 0;
        for (File e : entries) {
            int pid;
            try {
                pid = Integer.parseInt(e.getName());
            } catch (NumberFormatException x) {
                continue;
            }
            if (pid == self) continue;
            try {
                if (Os.stat(e.getPath()).st_uid != uid) continue;
                String exe = Os.readlink("/proc/" + pid + "/exe");
                if (!exe.endsWith("/libikernel.so")) continue;
                Os.kill(pid, signal);
                signalled++;
            } catch (ErrnoException x) {
                // not ours, or gone
            }
        }
        frozen = freeze && signalled > 0;
        Log.i(TAG, (freeze ? "froze " : "thawed ") + signalled + " guest processes");
    }
}
