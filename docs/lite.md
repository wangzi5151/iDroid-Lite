# iDroid Lite: modern iOS on lower-end Android phones

This fork of [tiann/iDroid](https://github.com/tiann/iDroid) has one goal: run the same
unmodified modern iOS on phones below the upstream floor (8 GB of memory, 50 GB of free
storage), smoothly enough to use. It does not change the guest system, bundle any Apple
software, or make encrypted App Store apps run — those limits are upstream's and stay.

## What Lite mode does today (profile v1)

Lite is on by default where the phone reports less memory than an 8 GB device does
(4 GB and 6 GB phones), and can be switched in Settings. It applies to the phone only.

- **Rendering scale 2× instead of 3×** (780 px wide instead of 1170) unless the user
  chose a quality in Settings: 4/9 of the pixels to composite, on GPU and CPU alike.
- **Guest refresh capped at 30 Hz** instead of the panel's rate (60–120 Hz): half or
  fewer frames for Core Animation, the Metal-to-Vulkan translator and the compositor.
- **Earlier memory shedding** (`ikernel --lite`): upstream already kills restartable
  guest processes under memory pressure (widget/poster extensions below 12% available,
  non-core daemons below 6%). On a 4–6 GB phone that is too late — Android may kill the
  whole app first — so Lite starts at 25% / 15% in larger batches. Core daemons and
  foreground apps are never shed, exactly as upstream.
- **Install storage peak cut**: `fwprep install -lite` deletes each downloaded firmware
  image as soon as it is unpacked, instead of holding the ~11 GB download beside the
  22 GB unpacked root (measured by the guest CI job). The setup guide therefore asks for **32 GB** of free storage
  for a downloaded install instead of 50 GB. The trade-off: an interrupted install
  must download the deleted images again. A local IPSW install is unchanged (the file
  is read in place, so its peak is the root either way).

The 32 GB figure keeps a margin over the calculated peak (about 25 GB: download +
System volume unpacking, then root + cryptex image; the root itself measures 22 GB
in CI). The peak during a phone install still wants measuring on a real device.

## What is deliberately not done yet

Each of these could help and could also break the guest; none ships without a device
measurement showing the win and the boot still reaching the Home Screen:

- **Daemon diet beyond upstream's pruning.** Upstream already removes many daemons
  from the launchd job cache and makes the rest on-demand. Cutting further needs
  per-process resident-memory data from a booted system, then one daemon at a time.
- **Single-app mode** (booting towards one app instead of the full Home Screen):
  the largest possible saving and the largest unknown, since UIKit apps expect
  SpringBoard, backboardd and RunningBoard to exist.
- **Firmware file pruning** (unused system apps, language packs, voices, wallpapers):
  saves storage, not memory, and risks signature and LaunchServices checks.
- **1× rendering scale**: iOS layouts and assets assume @2×/@3×; likely to break
  SpringBoard's assumptions for a blurry screen.
- **Background freeze** of guest processes when the app is backgrounded: Android may
  already reclaim them; freezing the wrong process wedges Mach IPC.

## How progress is judged

A change counts as a Lite improvement only with numbers from a named low-end device:
boot time to Home Screen, resident memory of the guest processes at the Home Screen
and in an app, frame rate while scrolling, and peak storage during install. Until a
device is in hand, changes stay conservative, reversible and behind the Lite switch.
