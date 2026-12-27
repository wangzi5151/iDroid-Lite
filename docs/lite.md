# iDroid Lite

A fork of [tiann/iDroid](https://github.com/tiann/iDroid), based on upstream
v0.12.0, aimed at lower-end phones. It installs beside upstream iDroid
(`dev.idroid.lite`, "iDroid Lite") with its own data, and is signed with a fixed
key so upgrades install over the old version and keep the installed iOS.

Upstream already does the rendering side of low-end support — 30 Hz limit,
2× Auto quality, 6 GB memory allowance, manual safe mode, diagnostics — so
Lite does not duplicate any of that. What Lite adds:

- **Performance governor.** Upstream ships the speed knobs (rendering
  quality, interface width, refresh limit) and leaves them at full quality
  for every phone. Lite picks a tier for the phone — a 12 GB MediaTek/Mali
  phone starts at 360pt, 2×, 30 Hz with Reduce Transparency and Reduce
  Motion, about 38% of the pixels at half the frame rate — then learns from
  the frame rate it actually gets: a tier the phone cannot hold drops one
  tier next boot, three boots with headroom raise one. A tier judged too
  heavy mid-boot caps compositing at once, and heat past Android's
  "moderate" does the same until the phone cools. Changing quality, width
  or refresh in Settings takes over from the governor for good.
  Diagnostics shows the tier and the last measured rate.
- **Battery saver means saver.** Under Android's battery saver the panel
  caps at 30 Hz, where upstream caps at 60: the user asked for battery
  over smoothness.
- **Boot recovery, automatic.** A phone boot that never reached the Home
  Screen makes the next boot a safe one (CPU drawing, no tweaks, no camera,
  no `ikernel.args`, no pruning) on its own, repeating until one reaches the
  Home Screen. Upstream's safe mode is manual; this is the same mode without
  having to find it while iOS is stuck. Diagnostics (Settings) shows where
  recovery stands.
- **Smaller install.** `fwprep install -lite` deletes each downloaded
  firmware image as soon as it is unpacked, so the install peak is the
  unpacked root rather than the root plus the ~11 GB download, and prunes
  about 0.5 GB of watch/carrier asset directories that have no reader on a
  phone (`tools/fwprep/prune.go`). Free-storage ask: 29 GB instead of
  upstream's 50 GB. Pruning is one-way; reinstalling firmware restores the
  directories. The prune list is deliberately short — five more directories
  were pruned in an earlier round and restored because none could be cleared
  of a first-boot reader after a real-device boot stuck.
- **Process memory ranking.** Diagnostics lists iOS processes by real PSS
  read from `/proc` (guest RSS is fiction), the evidence any future daemon
  diet has to be based on.

Held back for its own device verification: background freeze (SIGSTOP the
guest a minute after the panel leaves, thaw on return). The thaw had no
fallback if the app process died while frozen, and whether iOS resumes
cleanly is unproven on a phone, so it stays out until both are settled.

Deliberately not done: true single-app mode (apps depend on SpringBoard /
backboardd / RunningBoard as core hosts), 1× rendering, batch-disabling
daemons, language-data pruning (touches the Chinese keyboard; unclear, so
untouched), and anything upstream now does natively.

Honest limits: only unencrypted IPA files install (App Store downloads are
encrypted and will not run, same as upstream); CI green is not proof a given
phone boots — that takes the phone.
