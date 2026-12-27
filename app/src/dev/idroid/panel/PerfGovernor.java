// SPDX-License-Identifier: GPL-3.0-or-later

package dev.idroid.panel;

import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

/**
 * Lite's performance governor: the speed work upstream does not do. Upstream
 * ships the knobs (rendering quality, interface width, refresh limit) and
 * leaves them at full quality for every phone; Lite picks a tier for the
 * phone it is on, then learns from the frame rate it actually gets and
 * moves a tier for the next boot. Scale and guest refresh are fixed at
 * boot, so learning is across boots by construction.
 *
 * Tiers, by pixels drawn per frame against upstream's 390pt at 3x:
 *   0: 390pt 3x, refresh auto     (100%)
 *   1: 390pt 2x, 60 Hz            ( 44%)
 *   2: 360pt 2x, 30 Hz, Reduce Transparency on   (38%, half the frames)
 *   3: 320pt 2x, 30 Hz, Reduce Transparency on   (30%, half the frames)
 *
 * A tier the phone cannot hold (flowing frames averaging under 75% of the
 * tier's rate over a boot) drops one tier for the next boot; three boots
 * averaging over 95% raise one. Static content legitimately draws nothing,
 * so only samples with frames flowing count. If the user changes quality,
 * width or refresh in Settings, the governor sees values it did not write
 * and stops managing them for good.
 */
final class PerfGovernor {
    private static final String PREFS = "perf-governor";

    private static int samples;
    private static long fpsSum;
    private static boolean judged;
    // Learning runs only for the boot apply() governed (a phone's normal boot).
    // A safe boot draws on the CPU and a watch or Mac boot is another guest;
    // their frame samples must not move the phone's tier.
    private static boolean armed;

    private PerfGovernor() { }


    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static boolean mediatekOrMali() {
        // SOC_MODEL is Android 12 and later (SettingsActivity reads it behind the
        // same guard); HARDWARE covers the older phones that still name the SoC.
        String soc = Build.VERSION.SDK_INT >= 31 && Build.SOC_MODEL != null
                ? Build.SOC_MODEL.toLowerCase() : "";
        String hardware = Build.HARDWARE == null ? "" : Build.HARDWARE.toLowerCase();
        return soc.startsWith("mt") || hardware.startsWith("mt")
                || soc.contains("dimensity") || hardware.contains("mali");
    }

    static int tier(Context c) {
        SharedPreferences p = prefs(c);
        if (!p.contains("tier")) {
            ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
            c.getSystemService(ActivityManager.class).getMemoryInfo(m);
            p.edit().putInt("tier", PerfTier.initial(m.totalMem, mediatekOrMali())).apply();
        }
        return p.getInt("tier", 2);
    }

    static boolean manual(Context c) {
        return prefs(c).getBoolean("manual", false);
    }

    /**
     * Writes the tier into the display and refresh preferences the boot is
     * about to read, unless the user has taken them over. Returns the tier.
     * Synchronized like observe(): the boot thread writes what the panel
     * thread counts against.
     */
    static synchronized int apply(Context c) {
        SharedPreferences p = prefs(c);
        int tier = tier(c);
        SharedPreferences display = c.getSharedPreferences(PhoneDisplay.PREFS, Context.MODE_PRIVATE);
        SharedPreferences panel = c.getSharedPreferences("panel", Context.MODE_PRIVATE);
        String refresh = PerfTier.hz(tier) == 30 ? "HZ30" : PerfTier.hz(tier) == 60 ? "HZ60" : "AUTO";
        if (p.contains("wroteWidth")) {
            boolean untouched = display.getInt(PhoneDisplay.WIDTH, 390) == p.getInt("wroteWidth", -1)
                    && display.getInt(PhoneDisplay.SCALE, 3) == p.getInt("wroteScale", -1)
                    && panel.getString("refresh_mode", "AUTO").equals(p.getString("wroteRefresh", ""));
            if (!untouched && !manual(c)) p.edit().putBoolean("manual", true).apply();
        } else if (!manual(c)
                && (display.contains(PhoneDisplay.WIDTH)
                        && display.getInt(PhoneDisplay.WIDTH, 390) != PerfTier.width(tier)
                    || display.contains(PhoneDisplay.SCALE)
                        && display.getInt(PhoneDisplay.SCALE, 3) != PerfTier.scale(tier)
                    || panel.contains("refresh_mode")
                        && !refresh.equals(panel.getString("refresh_mode", "AUTO")))) {
            // First run, but the user already chose in Settings before the
            // governor ever wrote: that choice is the takeover, not ours to
            // overwrite. (Only Settings and this class write these keys.)
            p.edit().putBoolean("manual", true).apply();
        }
        armed = !manual(c);
        if (manual(c)) return tier;
        display.edit().putInt(PhoneDisplay.WIDTH, PerfTier.width(tier))
                .putInt(PhoneDisplay.SCALE, PerfTier.scale(tier)).apply();
        panel.edit().putString("refresh_mode", refresh).apply();
        p.edit().putInt("wroteWidth", PerfTier.width(tier)).putInt("wroteScale", PerfTier.scale(tier))
                .putString("wroteRefresh", refresh).apply();
        samples = 0;
        fpsSum = 0;
        judged = false;
        return tier;
    }

    /**
     * One frame-rate sample from the panel; only flowing frames count.
     * Returns true when this boot just judged the tier too heavy, so the
     * panel can cap its own rate now instead of waiting for the next boot.
     */
    /** A boot the governor does not govern (safe, watch, Mac): stop learning
     *  until the next governed boot, and drop any partial count. */
    static synchronized void disarm() {
        armed = false;
        samples = 0;
        fpsSum = 0;
        judged = false;
    }

    static synchronized boolean observe(Context c, long fps) {
        if (!armed || judged || manual(c) || fps < 5) return false;
        samples++;
        fpsSum += fps;
        if (samples < 60) return false;
        judged = true;
        SharedPreferences p = prefs(c);
        int tier = tier(c);
        double avg = (double) fpsSum / samples;
        int target = PerfTier.hz(tier) > 0 ? PerfTier.hz(tier) : 60;
        // goodBoots counts the good boots before this one: two in the store make
        // this third good boot the raising one (PerfTier.verdict). The store counts
        // this boot too, the verdict does not — the third boot raises, as documented.
        boolean goodBoot = avg > target * 0.95;
        int good = p.getInt("goodBoots", 0);
        int move = PerfTier.verdict(tier, samples, avg, goodBoot ? good : 0);
        p.edit().putInt("goodBoots", move < 0 || !goodBoot ? 0 : good + 1)
                .putInt("tier", tier + move)
                .putInt("lastAvgFps", (int) Math.round(avg))
                .apply();
        return move > 0;
    }

    /** Diagnostics' line: tier, what it draws, and the last measured rate. */
    static String describe(Context c) {
        SharedPreferences p = prefs(c);
        int tier = tier(c);
        String base = "tier " + tier + " · " + PerfTier.width(tier) + "pt " + PerfTier.scale(tier) + "× · "
                + (PerfTier.hz(tier) > 0 ? PerfTier.hz(tier) + " Hz" : "auto Hz");
        if (manual(c)) return base + " · manual (Settings)";
        int last = p.getInt("lastAvgFps", 0);
        return last > 0 ? base + " · last boot " + last + " fps flowing" : base;
    }
}
