// SPDX-License-Identifier: GPL-3.0-or-later

package main

import (
	"flag"
	"fmt"
	"io/fs"
	"os"
	"path/filepath"
	"strings"
)

// Lite storage pruning: asset directories of the phone's firmware whose feature is
// already off in iDroid (its daemon disabled in launchd.go, or the hardware absent),
// measured by the guest CI job's root inventory. Nothing here is an executable, a
// framework, or a launchd job's program: these are data the disabled feature would
// have read. Deleting them is one-way — turning Lite off does not bring them back;
// reinstalling the firmware does. Sizes are the inventory's, 2026-12-12.
var litePruneDirs = []string{
	// Apple Watch faces and watch Settings panes: the companion daemons are disabled,
	// and a phone root is not a watch. 420 MB + 54 MB.
	"System/Library/NanoTimeKit",
	"System/Library/NanoPreferenceBundles",
	// Siri's assets: the Siri daemons are disabled (assistantd itself stays, so the
	// Spotlight app does not spin asking after dictation; its assets can go). 378 MB.
	"System/Library/Assistant",
	// Health's assets: healthd is disabled. 367 MB.
	"System/Library/Health",
	// Setup Assistant's onboarding bundles: setup is already finished in the Data
	// volume fwprep makes. 226 MB.
	"System/Library/OnBoardingBundles",
	// Placeholder apps for software that is not installed. 120 MB.
	"System/Library/AppPlaceholders",
	// Imaging ML networks: mediaanalysisd is disabled. 64 MB.
	"System/Library/ImagingNetworks",
	// Carrier bundles: there is no cellular radio and CommCenter is disabled. 43 MB.
	"System/Library/Carrier Bundles",
}

// Bump when litePruneDirs changes so an existing root prunes the new entries at its
// next boot (the app runs `fwprep prune-lite` before booting a Lite phone).
const litePruneVersion = "lite-prune-v1\n"

func litePruneStamp(root string) string {
	return filepath.Join(root, "System/Library/Caches/idroid/.lite-pruned")
}

// liteSkipPath says whether a path in the System volume (relative to its root, as
// extract's skip sees it) is inside a pruned directory.
func liteSkipPath(rel string) bool {
	for _, dir := range litePruneDirs {
		if rel == dir || strings.HasPrefix(rel, dir+"/") {
			return true
		}
	}
	return false
}

// pruneLite removes the pruned directories from an installed root and reports about
// how many bytes that freed (hard links counted per name, so it is an estimate).
// A root already pruned at this version, with the directories gone, is a fast no-op:
// the app runs this before every Lite boot.
func pruneLite(root string) (int64, error) {
	if _, err := os.Stat(filepath.Join(root, "sbin/launchd")); err != nil {
		return 0, fmt.Errorf("%s is not an installed root: %w", root, err)
	}
	stamp := litePruneStamp(root)
	if b, err := os.ReadFile(stamp); err == nil && string(b) == litePruneVersion {
		gone := true
		for _, dir := range litePruneDirs {
			if _, err := os.Lstat(filepath.Join(root, dir)); err == nil {
				gone = false
				break
			}
		}
		if gone {
			return 0, nil
		}
	}
	var freed int64
	for _, dir := range litePruneDirs {
		path := filepath.Join(root, dir)
		size, err := treeSize(path)
		if err != nil {
			return freed, err
		}
		if size == 0 {
			continue
		}
		if err := os.RemoveAll(path); err != nil {
			return freed, fmt.Errorf("remove %s: %w", dir, err)
		}
		freed += size
		fmt.Fprintf(os.Stderr, "fwprep: lite prune: removed %s (~%d MB)\n", dir, size>>20)
	}
	if err := os.MkdirAll(filepath.Dir(stamp), 0o755); err != nil {
		return freed, err
	}
	if err := writeFileAtomic(stamp, []byte(litePruneVersion)); err != nil {
		return freed, err
	}
	return freed, nil
}

// treeSize is the total size of the regular files under path, 0 where it is absent.
// Symlinks are not followed: their targets are counted at their own paths, if at all.
func treeSize(path string) (int64, error) {
	var total int64
	err := filepath.WalkDir(path, func(_ string, d fs.DirEntry, err error) error {
		if err != nil {
			if os.IsNotExist(err) {
				return nil
			}
			return err
		}
		if d.Type().IsRegular() {
			if info, err := d.Info(); err == nil {
				total += info.Size()
			}
		}
		return nil
	})
	if os.IsNotExist(err) {
		return 0, nil
	}
	return total, err
}

func pruneLiteCmd(args []string) error {
	fl := flag.NewFlagSet("prune-lite", flag.ExitOnError)
	root := fl.String("root", "", "the installed root to prune")
	fl.Parse(args)
	if *root == "" {
		usage()
	}
	freed, err := pruneLite(*root)
	if err != nil {
		return err
	}
	fmt.Printf("pruned %d\n", freed)
	return nil
}
