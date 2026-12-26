// SPDX-License-Identifier: GPL-3.0-or-later

package dev.idroid.panel;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class GuestMemoryTest {
    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    public static void main(String[] args) {
        String rollup = "55a00000-55b00000 ---p 00000000 00:00 0 [anon]\n"
                + "Rss:            4096 kB\n"
                + "Pss:            1234 kB\n"
                + "Pss_Anon:       1000 kB\n";
        check(GuestMemory.parsePssKb(rollup) == 1234, "the Pss line's number");
        check(GuestMemory.parsePssKb("Rss: 4 kB\n") == -1, "no Pss line");
        check(GuestMemory.parsePssKb("") == -1, "nothing at all");
        check(GuestMemory.parsePssKb("Pss:\n") == -1, "a Pss line with no number");
        check(GuestMemory.parsePssKb("Pss: not-a-number kB\n") == -1, "a Pss line with no number");
        check(GuestMemory.parsePssKb("Pss_Dirty: 99 kB\nPss: 7 kB\n") == 7, "Pss_Dirty is not Pss");
        check(GuestMemory.parsePssKb("Pss: 5 kB\nPss: 6 kB\n") == 5, "the first Pss line");

        List<GuestMemory.Entry> entries = Arrays.asList(
                new GuestMemory.Entry("SpringBoard", 204800),
                new GuestMemory.Entry("pid 42", 1024));
        String all = GuestMemory.describe(entries, 8);
        check(all.contains("2 processes, 201 MB in all"), "the total: " + all);
        check(all.contains("SpringBoard  200 MB"), "the largest: " + all);
        check(all.contains("pid 42  1 MB"), "the least: " + all);
        String top = GuestMemory.describe(entries, 1);
        check(top.contains("SpringBoard") && !top.contains("pid 42"), "only the top few: " + top);
        check(GuestMemory.describe(Collections.<GuestMemory.Entry>emptyList(), 8).isEmpty(),
                "no guest, no words");
        System.out.println("GuestMemory OK");
    }
}
