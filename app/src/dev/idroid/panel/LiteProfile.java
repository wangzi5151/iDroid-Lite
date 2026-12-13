// SPDX-License-Identifier: GPL-3.0-or-later

package dev.idroid.panel;

/**
 * The Lite profile's decisions, kept free of Android so they can be unit-tested on a host
 * (tests/host/LiteProfileTest.java). Lite is this fork's answer to lower-end phones: the
 * same unmodified iOS, but with the budgets a 4–6 GB phone can afford — a lower rendering
 * scale and refresh rate, and an install that frees each firmware image as soon as it has
 * been unpacked instead of holding the download and the unpacked root at once.
 *
 * Nothing here changes what iOS sees beyond the display scale and refresh rate the app
 * already offers as settings; the guest system itself is untouched.
 */
final class LiteProfile {
    /**
     * Less memory than an 8 GB device reports (part of it is the kernel's and the GPU's):
     * some 8 GB phones report ~6.91 GiB usable to Android, while 6 GB phones stay below
     * 6 GiB. Kept for the record of which phones Lite was aimed at; it no longer gates
     * the default (below).
     */
    static final long MEMORY_RECOMMENDED = (6L << 30) + 1;

    /** The guest's display beat in Lite: half the usual 60, a quarter of a 120 Hz panel's. */
    static final int REFRESH_HZ = 30;

    /** The rendering scale Lite defaults to (PhoneDisplay): 780 px wide instead of 1170. */
    static final int DISPLAY_SCALE = 2;

    /**
     * Free storage a Lite phone install needs, against the standard 50 GB. The standard
     * figure holds the ~11 GB download and the ~28 GB unpacked root at the same time;
     * Lite deletes each image right after unpacking it (fwprep install -lite), so the
     * peak is the download plus the System volume being unpacked, then the root plus the
     * smaller cryptex image, and the pruned asset directories (fwprep prune.go, about
     * 1.7 GB) are never written. The unpacked root measures 22 GB before pruning (the
     * guest CI job prints it), so the calculated peak is about 23 GB and 29 GB keeps a
     * margin over it; the peak itself
     * still wants measuring on a real device (docs/lite.md).
     */
    static final long STORAGE_WHOLE = 29_000_000_000L;

    private LiteProfile() { }

    /** Whether this much memory makes Lite the sensible default. */
    static boolean recommended(long totalMemory) {
        return totalMemory > 0 && totalMemory < MEMORY_RECOMMENDED;
    }

    /**
     * The user's explicit choice where they made one; else on. This app is the Lite
     * edition — its own package beside upstream iDroid's — so Lite is its default on
     * every phone, not only below 8 GB: a 12 GB phone that installed it got the
     * standard budgets and the standard install peak, which is upstream's job. The
     * Settings switch turns it off.
     */
    static boolean enabled(boolean chosen, boolean choice, long totalMemory) {
        return chosen ? choice : true;
    }

    /** The refresh rate to ask of the guest: capped in Lite, the panel's own otherwise. */
    static float refreshRate(boolean lite, float allowed) {
        return lite ? Math.min(allowed, REFRESH_HZ) : allowed;
    }

    /** The rendering scale to boot with: the user's saved one, else Lite's, else standard. */
    static int displayScale(boolean lite, boolean chosen, int choice) {
        if (chosen) return choice;
        return lite ? DISPLAY_SCALE : 3;
    }

    /**
     * Free storage an install needs. Only a phone's downloaded install gets cheaper in
     * Lite: a local IPSW is read in place and never copied, so its peak is the unpacked
     * root either way and its figure does not move. Other devices are unchanged.
     */
    static long storageNeeded(boolean lite, boolean phone, boolean local,
                              long standardWhole, long downloadTotal) {
        if (!lite || !phone) return local ? standardWhole - downloadTotal : standardWhole;
        return local ? standardWhole - downloadTotal : Math.min(standardWhole, STORAGE_WHOLE);
    }
}
