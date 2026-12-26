// SPDX-License-Identifier: GPL-3.0-or-later

package dev.idroid.panel;

/** PerfGovernor's pure tier decisions, host-tested without Android. */
final class PerfTier {
    static final int MAX = 3;

    private PerfTier() { }

    static int initial(long totalMemBytes, boolean mediatekOrMali) {
        long gb = totalMemBytes >> 30;
        if (gb <= 6) return 3;
        if (gb <= 8 || mediatekOrMali) return 2;
        return 1;
    }

    static int width(int tier) { return tier >= 3 ? 320 : tier == 2 ? 360 : 390; }
    static int scale(int tier) { return tier == 0 ? 3 : 2; }
    /** Refresh limit in Hz; 0 is auto. */
    static int hz(int tier) { return tier >= 2 ? 30 : tier == 1 ? 60 : 0; }
    /** The tier's look: Reduce Transparency and Reduce Motion both come from this. */
    static boolean reducesEffects(int tier) { return tier >= 2; }

    /**
     * -1, 0 or +1: where the tier moves after a boot with this record.
     * goodBoots counts the good boots before this one — the record is this boot's,
     * so two before it make it the third, the one that raises.
     */
    static int verdict(int tier, int flowingSamples, double avgFps, int goodBoots) {
        if (flowingSamples < 20) return 0;
        int target = hz(tier) > 0 ? hz(tier) : 60;
        if (avgFps < target * 0.75 && tier < MAX) return 1;
        if (avgFps > target * 0.95 && goodBoots >= 2 && tier > 0) return -1;
        return 0;
    }
}
