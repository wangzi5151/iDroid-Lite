// SPDX-License-Identifier: GPL-3.0-or-later
package dev.idroid.panel;

public final class LiteProfileTest {
    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    public static void main(String[] args) {
        long gib = 1L << 30;
        // Memory: 4 GB and 6 GB phones get Lite by default, 8 GB phones do not, and an
        // unknown reading never turns it on by itself.
        check(LiteProfile.recommended(3 * gib), "4 GB phone");
        check(LiteProfile.recommended(5 * gib + gib / 2), "6 GB phone");
        check(!LiteProfile.recommended(6 * gib + gib / 2), "8 GB phone reporting ~6.5 GiB");
        check(!LiteProfile.recommended(0), "unknown memory");

        // An explicit choice always wins; unchosen, Lite is on at any memory size
        // (this app is the Lite edition, beside upstream iDroid's package).
        check(LiteProfile.enabled(true, true, 12 * gib), "chosen on, much memory");
        check(!LiteProfile.enabled(true, false, 3 * gib), "chosen off, little memory");
        check(LiteProfile.enabled(false, false, 3 * gib), "unchosen, little memory");
        check(LiteProfile.enabled(false, false, 12 * gib), "unchosen, much memory");

        // Refresh: capped at 30 in Lite, untouched otherwise, never raised.
        check(LiteProfile.refreshRate(true, 120f) == 30f, "120 Hz capped");
        check(LiteProfile.refreshRate(true, 60f) == 30f, "60 Hz capped");
        check(LiteProfile.refreshRate(true, 24f) == 24f, "below the cap stays");
        check(LiteProfile.refreshRate(false, 120f) == 120f, "standard untouched");

        // Display scale: the user's saved choice, else Lite's 2x, else the standard 3x.
        check(LiteProfile.displayScale(true, true, 3) == 3, "saved 3x in Lite");
        check(LiteProfile.displayScale(true, false, 3) == 2, "Lite default");
        check(LiteProfile.displayScale(false, false, 2) == 3, "standard default");

        // Storage: only a phone's downloaded install gets cheaper in Lite.
        long whole = 50_000_000_000L, download = 10_800_000_000L;
        check(LiteProfile.storageNeeded(true, true, false, whole, download)
                == LiteProfile.STORAGE_WHOLE, "Lite phone download");
        check(LiteProfile.storageNeeded(true, true, true, whole, download)
                == whole - download, "Lite phone local IPSW unchanged");
        check(LiteProfile.storageNeeded(false, true, false, whole, download) == whole,
                "standard phone download");
        check(LiteProfile.storageNeeded(true, false, false, whole, download) == whole,
                "Lite does not touch other devices");
        check(LiteProfile.STORAGE_WHOLE < whole, "Lite is actually cheaper");

        System.out.println("LiteProfileTest: ok");
    }
}
