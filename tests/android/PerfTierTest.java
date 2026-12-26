// SPDX-License-Identifier: GPL-3.0-or-later

package dev.idroid.panel;

public class PerfTierTest {
    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    public static void main(String[] args) {
        long gb = 1L << 30;
        check(PerfTier.initial(6 * gb, false) == 3, "6 GB starts at the lightest tier");
        check(PerfTier.initial(8 * gb, false) == 2, "8 GB");
        check(PerfTier.initial(12 * gb, true) == 2, "MediaTek/Mali at 12 GB");
        check(PerfTier.initial(12 * gb, false) == 1, "12 GB other SoC");
        check(PerfTier.width(2) == 360 && PerfTier.scale(2) == 2 && PerfTier.hz(2) == 30, "tier 2 shape");
        check(PerfTier.reduceTransparency(2) && !PerfTier.reduceTransparency(1), "transparency from tier 2");
        // A tier the phone cannot hold drops; static boots never judge.
        check(PerfTier.verdict(2, 60, 18, 0) == 1, "18 fps at a 30 Hz tier drops");
        check(PerfTier.verdict(2, 10, 5, 0) == 0, "too few flowing samples");
        check(PerfTier.verdict(3, 60, 10, 0) == 0, "already lightest");
        // Headroom raises only after repeated good boots: goodBoots counts the
        // good boots before this record, so two before make this the third.
        check(PerfTier.verdict(2, 60, 30, 1) == 0, "two good boots are not enough");
        check(PerfTier.verdict(2, 60, 30, 2) == -1, "the third good boot raises");
        check(PerfTier.verdict(2, 60, 28, 2) == 0, "a boot under the bar never raises");
        check(PerfTier.verdict(0, 60, 60, 5) == 0, "already full quality");
        System.out.println("PerfTier OK");
    }
}
