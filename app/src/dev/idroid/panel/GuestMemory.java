// SPDX-License-Identifier: GPL-3.0-or-later

package dev.idroid.panel;

import android.system.ErrnoException;
import android.system.Os;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * What iOS's processes really cost in memory. Inside the guest, RSS is fiction
 * (ikernel reports a constant), but every guest process is a host process of this
 * app's uid, named for its guest program (kernel/proc.cpp sets the thread name), so
 * the app can read each one's PSS from /proc. That ranking is the evidence a daemon
 * diet has to be based on: measure first, cut one at a time.
 */
final class GuestMemory {
    private GuestMemory() { }

    static final class Entry {
        final String name;
        final long pssKb;

        Entry(String name, long pssKb) {
            this.name = name;
            this.pssKb = pssKb;
        }
    }

    /** The Pss line of /proc/PID/smaps_rollup, in kB; -1 where there is none. */
    static long parsePssKb(String smapsRollup) {
        for (String line : smapsRollup.split("\n")) {
            if (!line.startsWith("Pss:")) continue;
            String[] parts = line.trim().split("\\s+");
            if (parts.length < 2) return -1;
            try {
                return Long.parseLong(parts[1]);
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        return -1;
    }

    /** Guest processes by PSS, largest first; empty where iOS is not running. */
    static List<Entry> snapshot() {
        List<Entry> out = new ArrayList<>();
        File[] entries = new File("/proc").listFiles();
        if (entries == null) return out;
        int uid = Os.getuid(), self = Os.getpid();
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
            } catch (ErrnoException x) {
                continue;  // not ours, or gone
            }
            long pss = parsePssKb(read("/proc/" + pid + "/smaps_rollup"));
            if (pss < 0) continue;
            String name = read("/proc/" + pid + "/comm").trim();
            out.add(new Entry(name.isEmpty() ? "pid " + pid : name, pss));
        }
        Collections.sort(out, (a, b) -> Long.compare(b.pssKb, a.pssKb));
        return out;
    }

    /** The ranking as diagnostics words: total, count, and the largest few. */
    static String describe(List<Entry> entries, int top) {
        if (entries.isEmpty()) return "";
        long totalKb = 0;
        for (Entry e : entries) totalKb += e.pssKb;
        StringBuilder s = new StringBuilder(String.format(Locale.ROOT,
                "%d processes, %.0f MB in all", entries.size(), totalKb / 1024.0));
        for (int i = 0; i < Math.min(top, entries.size()); i++) {
            Entry e = entries.get(i);
            s.append(String.format(Locale.ROOT, "\n%s  %.0f MB", e.name, e.pssKb / 1024.0));
        }
        return s.toString();
    }

    private static String read(String path) {
        StringBuilder s = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new FileReader(path))) {
            for (String line; (line = r.readLine()) != null; ) s.append(line).append('\n');
        } catch (IOException e) {
            return "";
        }
        return s.toString();
    }
}
