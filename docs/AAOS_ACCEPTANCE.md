# Android 16 AAOS Acceptance

Verified on Windows with WHPX acceleration, Android Emulator 37.3.10 and the
source-built `sdk_car_x86_64-aosp_current-userdebug` product. This is the current
acceptance record; older handoff notes describe intermediate, superseded states.

## Published UI and Simulator Follow-Up

The subsequent app update raises/enlarges the gauge, exposes the Cameras and
drive-mode controls, and adds explicit LIVE/DEMO selection. The new external
simulator publishes coupled EV signals through real VHAL, rather than animating
the app internally. See [VHAL_SIMULATOR.md](VHAL_SIMULATOR.md) for verified slider,
automatic profile, discharge and Android display evidence. This follow-up was
tested as a platform-signed app update; the full-system image hash below still
refers to the earlier base acceptance image, not the newer installed app.

The latest source also includes the speed-dependent live-power/arrival model,
formal test classification and the author's [complete UI gallery](UI_GALLERY.md).
The [energy guide](VHAL_SIMULATOR.md#speed-dependent-energy-model) records matched
60/160 km/h VHAL and actual app checks. Test results are classified in
[TESTING.md](TESTING.md); saved screenshots are not counted as unit tests.

## Assignment Results

| Task | Verified result |
| --- | --- |
| 1. Custom AAOS, Launcher, SystemUI | Full product builds and boots. TruX replaces CarLauncher as HOME for user 10, including after a real reboot. Native CarSystemUI seat buttons change VHAL areas 1, 16, 4 and 64 from 0 to 1. The launcher app menu opens. |
| 2. Boot-time system app | Platform-signed BootAgent loads from `/system/priv-app`, starts through locked-boot broadcasts and runs foreground with notification 1001. It starts again after reboot. |
| 3. VHAL integration | The existing AIDL emulator service includes the project C++ provider. Speed and gear writes/readbacks work. Negative speed returns the project-specific `INVALID_ARG` error and leaves the last accepted speed unchanged. |
| 4. Android consumer | The monitor shows 50 km/h from the provider through CarService, verified by its actual accessibility state and screenshot. The app reconnects after reboot. Auto Drive was not enabled. |
| 5. Documentation | Build/run/test instructions, integration patches, a pinned 987-project manifest and curated runtime evidence are in the repository. Submission email is a separate manual handoff and has not been sent. |

## Product Identity

- Image SHA-256: `c83a1e33a94099e2aab812026dc50d9bdddae57d0aefbacf9501aa030e4bee52`.
- Local archive: `sdk_image/trux-aaos-complete-system-images.zip` (not committed).
- Extracted image: `sdk_image/integrated-c83a1e33/x86_64`.
- Test AVD: `TruXAAOS_Delivery`, serial `emulator-5580`.
- Fingerprint: `Android/sdk_car_x86_64/emulator_car64_x86_64:16/BP2A.250605.031.A2/eng.umutbe:userdebug/test-keys`.
- SELinux remained Enforcing; no remount, global UX restriction disable or replacement SystemUI APK installation was used.
- The final revision was cold-booted with isolated userdata previously initialized by the preceding integrated revision, then tested through an actual Android reboot. Fresh-user boot and absence of the sample notice were also verified on that preceding native-seat revision.

The upstream revisions are in [aosp16-pinned-manifest.xml](aosp16-pinned-manifest.xml).
They must be combined with the project module copies and integration patches;
the manifest alone does not include local AOSP edits.

## Fresh Main-branch Image Build

- The AOSP target `sdk_car_x86_64-aosp_current-userdebug` completed `m -j8`
  and `m emu_img_zip -j8` successfully. The AOSP integration used project
  source at `fada709`; the later `9bad526` commit changes README evidence only.
- Image archive SHA-256:
  `77da3b8ac6d108df4e5745cbd73f1738e2cef04adfc94b72969fa4b26267c990`.
- The 941 MB archive is published as the
  [aaos-main-fa2bf71 GitHub Release asset](https://github.com/umbertu/togg_case_study/releases/download/aaos-main-fa2bf71/trux-aaos-main-fa2bf71-system-images.zip).
  It is not stored in Git history. Its extracted image directory is
  `sdk_image/integrated-main-9bad526/x86_64`.
- The image cold-booted on the `TruXAAOS_Delivery` Automotive profile using
  that directory as the emulator `-sysdir`. Existing AVD userdata was retained.
  The runtime fingerprint is
  `Android/sdk_car_x86_64/emulator_car64_x86_64:16/BP2A.250605.031.A2/eng.umutbe:userdebug/test-keys`.
- The monitor launched for Driver user 10, and the native front/rear seat
  controls were visible outside the app. The VHAL simulator was run from the
  main checkout against the same emulator. This is a fresh-image UI smoke
  check; the full reboot and boot-agent acceptance above remains the separately
  recorded acceptance run.
- [Fresh main-image dashboard and native seat controls](evidence/aaos/live-main-seat-controls.png)

## Runtime Evidence

- [Launcher and native seat controls](evidence/aaos/home.png)
- [Live 50 km/h monitor and native bars](evidence/aaos/live-50.png)
- [Real reboot, persistent HOME and foreground BootAgent](evidence/aaos/reboot-acceptance.json)
- [Seat taps and VHAL area readback](evidence/aaos/seat-taps.txt)
- [Speed readback](evidence/aaos/speed-readback.txt)
- [Invalid-speed rejection](evidence/aaos/invalid-speed.txt)
- [Fingerprint and enforcing-mode diagnostics](evidence/aaos/diagnostics.txt)

The speed-only display test deliberately uses synthetic `50 km/h + P` inputs
on the emulator so the non-driving-optimized monitor can remain visible. This
is not a realistic vehicle state or a driving-safety certification. With D and
50 km/h, AAOS correctly displays its driving restriction screen; Neutral also
restricts this activity on the tested target. Those protections were preserved.
The dashboard map/camera imagery is illustrative; energy/arrival figures are
estimates, not production navigation, physical cameras or traction-power data.

## Run and Test

The local delivery AVD is already configured. On this workstation:

```powershell
$env:PATH = "$env:LOCALAPPDATA\Android\Sdk\platform-tools;$env:PATH"
& "$env:LOCALAPPDATA\Android\Sdk\emulator\emulator.exe" -avd TruXAAOS_Delivery -port 5580 -accel on -gpu swiftshader_indirect -no-snapshot -no-boot-anim -no-metrics
```

In a second terminal, with the emulator booted:

```powershell
adb -s emulator-5580 shell pm grant --user 10 com.togg.trux.vehicle android.car.permission.CAR_SPEED
adb -s emulator-5580 shell pm grant --user 10 com.togg.trux.vehicle android.car.permission.CAR_ENERGY
adb -s emulator-5580 shell am start --user 10 -n com.togg.trux.vehicle/.MainActivity
.\scripts\set_aaos_signals.ps1 -Serial emulator-5580 -Root -SpeedKmh 50 -Gear P
.\scripts\set_aaos_signals.ps1 -Serial emulator-5580 -SpeedKmh 0 -Gear P
```

Use the actual serial and foreground user reported by `adb devices` and
`adb -s <serial> shell am get-current-user`; do not send these commands to a
physical device. The signal tool itself refuses non-emulator targets.

Verified local checks:

```powershell
.\.venv\Scripts\python.exe -m pytest -q
.\android\vehicle-signal-monitor\gradlew.bat -p android\vehicle-signal-monitor assembleDebug testDebugUnitTest
```

At this base-image acceptance checkpoint, 53 Python tests passed; the monitor
APK build and JVM tests passed. For the later expanded suites and explicit
unit/integration/contract classification, use [TESTING.md](TESTING.md).
For source rebuilds, see [AAOS_SOURCE_BUILD.md](AAOS_SOURCE_BUILD.md). Build logs
remain under `~/trux-evidence` on the authorized Cloud VM. Large images and raw
logs are deliberately excluded from Git. Reconcile the documented upstream
Conscrypt license-reference workaround before publicly distributing binaries.