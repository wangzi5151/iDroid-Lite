// SPDX-License-Identifier: GPL-3.0-or-later

package main

import (
	"os"
	"path/filepath"
	"testing"
)

func TestLiteSkipPath(t *testing.T) {
	for _, rel := range []string{
		"System/Library/NanoTimeKit",
		"System/Library/NanoTimeKit/Faces/a.bundle",
		"System/Library/Carrier Bundles/ATT.bundle",
	} {
		if !liteSkipPath(rel) {
			t.Errorf("%s should be pruned", rel)
		}
	}
	for _, rel := range []string{
		"System/Library/NanoTimeKitExtras", // a sibling whose name merely starts alike
		"System/Library/Fonts",
		"Applications/Music.app",
		"sbin/launchd",
		".file",
	} {
		if liteSkipPath(rel) {
			t.Errorf("%s should be kept", rel)
		}
	}
}

func TestPruneLite(t *testing.T) {
	root := t.TempDir()
	write := func(rel string, size int) {
		path := filepath.Join(root, rel)
		if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
			t.Fatal(err)
		}
		if err := os.WriteFile(path, make([]byte, size), 0o644); err != nil {
			t.Fatal(err)
		}
	}
	write("sbin/launchd", 10)
	write("System/Library/NanoTimeKit/Faces/a", 1000)
	write("System/Library/Carrier Bundles/data", 2000)
	write("System/Library/Fonts/keep.ttf", 500)

	freed, err := pruneLite(root)
	if err != nil {
		t.Fatal(err)
	}
	if freed != 3000 {
		t.Errorf("freed %d, want 3000", freed)
	}
	for _, rel := range []string{"System/Library/NanoTimeKit", "System/Library/Carrier Bundles"} {
		if _, err := os.Stat(filepath.Join(root, rel)); !os.IsNotExist(err) {
			t.Errorf("%s still there after prune", rel)
		}
	}
	if _, err := os.Stat(filepath.Join(root, "System/Library/Fonts/keep.ttf")); err != nil {
		t.Errorf("kept file was touched: %v", err)
	}

	// Again: the stamp makes it a no-op.
	freed, err = pruneLite(root)
	if err != nil || freed != 0 {
		t.Errorf("second prune freed %d, err %v; want 0, nil", freed, err)
	}

	// A directory that comes back (a reinstall over the root) is pruned again
	// despite the stamp.
	write("System/Library/Carrier Bundles/data", 700)
	freed, err = pruneLite(root)
	if err != nil || freed != 700 {
		t.Errorf("re-prune freed %d, err %v; want 700, nil", freed, err)
	}
}

func TestPruneLiteRefusesNonRoot(t *testing.T) {
	if _, err := pruneLite(t.TempDir()); err == nil {
		t.Error("pruneLite accepted a directory that is not an installed root")
	}
}
