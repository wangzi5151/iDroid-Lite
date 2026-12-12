// SPDX-License-Identifier: GPL-3.0-or-later

package main

import (
	"os"
	"path/filepath"
	"testing"
)

func TestDiscardImage(t *testing.T) {
	dir := t.TempDir()
	for _, name := range []string{"system.dmg.aea", "system.dmg.aea.key", "cryptex.dmg.aea"} {
		if err := os.WriteFile(filepath.Join(dir, name), []byte("x"), 0o644); err != nil {
			t.Fatal(err)
		}
	}

	discardImage(dir, "system.dmg.aea")
	for _, name := range []string{"system.dmg.aea", "system.dmg.aea.key"} {
		if _, err := os.Stat(filepath.Join(dir, name)); !os.IsNotExist(err) {
			t.Errorf("%s still there after discardImage", name)
		}
	}
	if _, err := os.Stat(filepath.Join(dir, "cryptex.dmg.aea")); err != nil {
		t.Errorf("the other image was touched: %v", err)
	}

	// Discarding what is already gone, and the empty name of a firmware with no
	// cryptex, are both no-ops rather than failures.
	discardImage(dir, "system.dmg.aea")
	discardImage(dir, "")
}
