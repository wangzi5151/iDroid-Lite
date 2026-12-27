// SPDX-License-Identifier: GPL-3.0-or-later

package dev.idroid.panel;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Boot recovery, automatic where upstream's safe mode is manual: a phone boot that
 * never reached the Home Screen makes the next boot a safe one (CPU drawing, no
 * tweaks, no camera, no ikernel.args, no Lite pruning) without the user having to
 * find safe mode while iOS is stuck on its boot screen. Safe boots repeat until one
 * reaches the Home Screen; after that, normal boots resume.
 *
 * Two pending flags in preferences, written when a boot begins and cleared when the
 * Home Screen is reached (PanelView.onReady). A boot the user simply closed early
 * also counts as not reaching it: the next boot is safe, which costs one slower
 * boot and nothing else.
 */
final class BootGuard {
    private static final String PREFS = "boot-guard";
    private static final String PENDING = "pending";
    private static final String PENDING_SAFE = "pendingSafe";
    private static final String RECOVERED = "recovered";

    private static volatile boolean safeActive;
    private static volatile boolean recoveredThisBoot;

    private BootGuard() { }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Whether the last phone boot never reached the Home Screen. */
    static boolean shouldRecover(Context c) {
        SharedPreferences p = prefs(c);
        return p.getBoolean(PENDING, false) || p.getBoolean(PENDING_SAFE, false);
    }

    /** A phone boot is beginning, safe or not. commit(), not apply(): the
     *  flag exists for the boot that gets killed, and an async write can die
     *  with the process before it reaches disk. */
    static void begin(Context c, boolean safe) {
        prefs(c).edit()
                .putBoolean(PENDING, !safe)
                .putBoolean(PENDING_SAFE, safe)
                .commit();
        safeActive = safe;
        recoveredThisBoot = false;
    }

    /** The Home Screen is up: this boot made it, whichever way it drew. */
    static void homeReached(Context c) {
        SharedPreferences p = prefs(c);
        if (!p.getBoolean(PENDING, false) && !p.getBoolean(PENDING_SAFE, false)) return;
        recoveredThisBoot = safeActive;
        p.edit()
                .putBoolean(PENDING, false)
                .putBoolean(PENDING_SAFE, false)
                .putBoolean(RECOVERED, safeActive)
                .commit();  // synchronous, like begin(): a kill must not resurrect the flag
        safeActive = false;
    }

    /** Whether the boot now running is a safe one (Lite pruning held back). */
    static boolean safeActive() {
        return safeActive;
    }

    /** Diagnostics' words for where boot recovery stands. */
    static int statusString(Context c) {
        SharedPreferences p = prefs(c);
        if (safeActive || p.getBoolean(PENDING_SAFE, false)) return R.string.lite_boot_safe;
        if (recoveredThisBoot || p.getBoolean(RECOVERED, false)) return R.string.lite_boot_recovered;
        return R.string.lite_boot_ok;
    }
}
