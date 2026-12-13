// SPDX-License-Identifier: GPL-3.0-or-later

package dev.idroid.panel;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * The Lite profile on this device (LiteProfile has the decisions): on by default —
 * this is the Lite edition, its own package beside upstream iDroid's — and switchable
 * in Settings.
 * It applies to the phone only; the other devices keep their standard budgets.
 */
final class Lite {
    private static final String PREFS = "lite", ENABLED = "enabled";

    private Lite() { }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Whether Lite's budgets apply to a phone boot or install on this device. */
    static boolean enabled(Context c) {
        SharedPreferences p = prefs(c);
        return LiteProfile.enabled(p.contains(ENABLED), p.getBoolean(ENABLED, false),
                Setup.totalMemory(c));
    }

    static void setEnabled(Context c, boolean on) {
        prefs(c).edit().putBoolean(ENABLED, on).apply();
    }

    /** The rendering scale a phone boot uses where the user has not chosen one in Settings. */
    static int displayScale(Context c, SharedPreferences displayPrefs) {
        return LiteProfile.displayScale(enabled(c), displayPrefs.contains(PhoneDisplay.SCALE),
                displayPrefs.getInt(PhoneDisplay.SCALE, 3));
    }
}
