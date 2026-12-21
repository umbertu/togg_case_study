# Source-Built AAOS Completion Workflow

This workflow is required to complete assignment Tasks 1-3. Installing APKs on a stock SDK image is not sufficient evidence of a source-built platform change.

Current verified results are in [AAOS_ACCEPTANCE.md](AAOS_ACCEPTANCE.md). The
concrete Android 16 integration is below; subsequent sections are the generic
porting checklist for other targets.

## Prebuilt Emulator Image

For a quick run without a full AOSP rebuild, download the
[Android 16 Automotive emulator image](https://github.com/umbertu/togg_case_study/releases/download/aaos-main-fa2bf71/trux-aaos-main-fa2bf71-system-images.zip)
and verify SHA-256:

```text
77da3b8ac6d108df4e5745cbd73f1738e2cef04adfc94b72969fa4b26267c990
```

The ZIP is an emulator SDK image, not a physical-device flash package. On
Windows, install Android Emulator, platform-tools, and the Android 16
Automotive system-image package through Android Studio SDK Manager. Then, from
the repository root in PowerShell:

```powershell
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$archive = Join-Path $env:TEMP 'trux-aaos-main-fa2bf71-system-images.zip'
$expectedHash = '77da3b8ac6d108df4e5745cbd73f1738e2cef04adfc94b72969fa4b26267c990'
$actualHash = (Get-FileHash $archive -Algorithm SHA256).Hash.ToLowerInvariant()
if ($actualHash -ne $expectedHash) { throw "Image SHA-256 mismatch: $actualHash" }
$imageRoot = Join-Path (Get-Location) 'sdk_image\trux-main-fa2bf71'
Expand-Archive -LiteralPath $archive -DestinationPath $imageRoot
$sysdir = (Resolve-Path (Join-Path $imageRoot 'x86_64')).Path
$avdmanager = Join-Path $env:ANDROID_HOME 'cmdline-tools\latest\bin\avdmanager.bat'
& $avdmanager create avd --name TruXAAOS_Main --package 'system-images;android-36;android-automotive;x86_64' --device automotive_1080p_landscape
$emulator = Join-Path $env:ANDROID_HOME 'emulator\emulator.exe'
& $emulator -avd TruXAAOS_Main -sysdir $sysdir -no-snapshot
```

In a second terminal, use the serial printed by `adb devices`:

```powershell
$serial = 'emulator-5554'
adb -s $serial shell am start --user 10 -n com.togg.trux.vehicle/.MainActivity
.\.venv\Scripts\python.exe simulate_vhal.py --serial $serial --root
```

The first command launches the dashboard; the simulator window initializes the
VHAL fixture and publishes live signals. `sdk_image/` is local build/download
storage and is intentionally not tracked by Git. For a reproducible source
build rather than the prebuilt image, continue with the integration workflow
below.

## Verified Android 16 Integration

The tested source root is `~/aosp16`; the project clone is `~/trux_case_study`.
Upstream revisions are recorded in [aosp16-pinned-manifest.xml](aosp16-pinned-manifest.xml).
To select those revisions rather than a moving release branch:

```bash
TRUX_REPO="$HOME/trux_case_study"
repo init -u https://android.googlesource.com/platform/manifest -b android16-release
cp "$TRUX_REPO/docs/aosp16-pinned-manifest.xml" .repo/manifests/trux-pinned.xml
repo init -m trux-pinned.xml
repo sync -j8
```

Set `TRUX_REPO` to an absolute project-clone path before running these commands.
The tested checkout also had the user's existing Conscrypt metadata correction:
the undefined `opensourcerequest` license reference was removed from
`external/conscrypt/apex/Android.bp`, retaining `external_conscrypt_license`
and its LICENSE/NOTICE metadata. Review that prerequisite on a fresh checkout;
do not disable license collection or treat this as distribution approval.

From a fresh pinned AOSP root, import the modules and apply these patches once.
If the tree is already integrated, compare its diff instead of replaying them.
The initial product patch already contains the narrow artifact allowlist; do
not also apply the standalone allowlist follow-up to that same tree.

```bash
set -e
TRUX_REPO="$HOME/trux_case_study"
FAKE=hardware/interfaces/automotive/vehicle/aidl/impl/current/fake_impl/hardware
SYSTEMUI=packages/apps/Car/SystemUI
test ! -e packages/apps/TruXLauncher
test ! -e packages/apps/TruXBootAgent
test ! -e packages/apps/TruXVehicleMonitor
cp -r "$TRUX_REPO/android/custom-launcher" packages/apps/TruXLauncher
cp -r "$TRUX_REPO/android/boot-system-app" packages/apps/TruXBootAgent
cp -r "$TRUX_REPO/android/vehicle-signal-monitor" packages/apps/TruXVehicleMonitor
cp "$TRUX_REPO/platform/vhal/VehiclePropertyProvider.h" "$TRUX_REPO/platform/vhal/VehiclePropertyMap.h" "$FAKE/include/"
cp "$TRUX_REPO/platform/vhal/VehiclePropertyProvider.cpp" "$FAKE/src/"
git apply --unidiff-zero --ignore-whitespace "$TRUX_REPO/docs/aosp16-sdk-car-trux.patch"
git apply --ignore-whitespace "$TRUX_REPO/docs/aosp16-systemui-source-overlay.patch"
git apply --ignore-whitespace "$TRUX_REPO/docs/aosp16-vhal-adb-speed.patch"
cp "$TRUX_REPO/android/custom-systemui/TruXSeatControlsView.java" "$TRUX_REPO/android/custom-systemui/TruXSeatControlsController.java" "$SYSTEMUI/src/com/android/systemui/car/hvac/"
git apply --ignore-whitespace "$TRUX_REPO/docs/aosp16-systemui-seat-controller.patch"
mkdir -p device/generic/car/trux/overlay
cp -r "$TRUX_REPO/android/custom-systemui/overlay/." device/generic/car/trux/overlay/
python3 "$TRUX_REPO/android/custom-systemui/integrate_seat_controls.py" --source "$SYSTEMUI/res/layout/car_bottom_system_bar.xml" --output device/generic/car/trux/overlay/packages/apps/Car/SystemUI/res/layout/car_bottom_system_bar.xml
source build/envsetup.sh
lunch sdk_car_x86_64-aosp_current-userdebug
m TruXLauncher TruXBootAgent TruXVehicleMonitor CarSystemUI CarServiceUpdatableNonModule -j8
m -j8
m emu_img_zip -j8
```

Run each patch with `--check` before its application when adapting another tree.
Whitespace-tolerant context matching is required for the recorded patch files;
the added Java/C++ logic is still verified by the target compilation.
The fake hardware module already globs `src/*.cpp`; this integration reuses its
existing AIDL service, VINTF entry, transport and SELinux domain. Speed is the
standard property, not a second vendor-property registration.

Output: `out/target/product/emulator_car64_x86_64/sdk-repo-linux-system-images.zip`.
For source-output emulator boots, select `ramdisk-qemu.img`, not raw
`ramdisk.img`; the SDK ZIP already contains the merged ramdisk named
`ramdisk.img`. Keep isolated AVD userdata and never overwrite an older image
while its emulator is running. Local launch and signal test commands are in
[AAOS_ACCEPTANCE.md](AAOS_ACCEPTANCE.md).

## Required inputs

Collect these before starting:

- AOSP or AAOS source checkout and exact manifest revision.
- The target device lunch choice and supported build host.
- Target Android/API/AAOS version and source location of `frameworks/base/packages/SystemUI`.
- Vehicle service transport (AIDL or HIDL), VINTF configuration and target property map.
- OEM signing keys or a documented platform build signing policy.
- Boot, SELinux and product Makefile/Soong integration ownership.
- Target launchable emulator or hardware image with a reproducible boot procedure.

## 1. Prepare the source checkout

```bash
repo init -u <manifest-url> -b <branch> -m <manifest.xml>
repo sync -j<jobs>
source build/envsetup.sh
lunch <target>-<build-variant>
```

Do not use a prebuilt SDK image ZIP as the source checkout.

## 2. Import modules

Copy or symlink repository modules into the source tree:

```text
packages/apps/TruXLauncher
packages/apps/TruXBootAgent
packages/apps/TruXVehicleMonitor
vendor/<oem>/<target>/trux/vehicle
```

Add the module names to the target product makefile:

```make
PRODUCT_PACKAGES += \
    TruXLauncher \
    TruXBootAgent \
    TruXVehicleMonitor
```

Configure the custom launcher as HOME and DEFAULT according to the target's existing launcher policy. Preserve fallback launcher behavior for recovery.

## 3. Complete the native VHAL provider

The repository reference files are:

- `platform/vhal/VehiclePropertyProvider.h`
- `platform/vhal/VehiclePropertyProvider.cpp`
- `platform/vhal/VehiclePropertyMap.h`
- `platform/vhal/VehicleHalAdapter.h`
- `platform/vhal/VehicleHalAdapter.cpp`

Required target changes:

1. Select AIDL or HIDL and bind to the target Vehicle service implementation.
2. Register property `0x11600207` as the target accepts it or define the approved vendor property range.
3. Publish values in m/s at the VHAL boundary.
4. Map real CAN, SOME/IP or emulator vehicle sources to the property.
5. Add target Soong/Make registration.
6. Add VINTF declarations and SELinux policy.
7. Implement available, unavailable, error, unsubscribe and reconnect paths.

No stock emulator property is evidence that this provider is registered.

## 4. Integrate the boot agent

1. Use the target platform certificate.
2. Place the module in the system/privileged app set required by the target.
3. Verify the special-use foreground-service declaration and policy in the source-built image.
4. Verify locked boot, user unlock, reboot, service notification and restart behavior.
5. Capture `dumpsys activity services` and `logcat` output.

## 5. Integrate native CarSystemUI

Start with:

```powershell
python android\custom-systemui\integrate_seat_controls.py --source <source-layout.xml> --output <overlay-layout.xml>
```

Then place the generated resource overlay in the target's native `CarSystemUI` layout/resource structure. Do not replace `CarSystemUI` with a standalone application.

Verify:

- Native dock remains visible.
- Notifications, assistant, keyguard and dialogs remain usable.
- Seat controls remain visible after leaving the monitor.
- Area IDs and HVAC property IDs match the actual target vehicle model.
- Loading, touch and service reconnect behavior are correct.

## 6. Build and boot

```bash
m -j$(nproc) TruXLauncher TruXBootAgent TruXVehicleMonitor CarSystemUI
m -j$(nproc)
```

Boot the emulator or flash the hardware target using the target-approved procedure. Preserve the image fingerprint and build output.

## 7. Required evidence

Do not mark Tasks 1-3 complete without the following:

- Clean image build command and successful build log.
- Exact source manifest revision and image fingerprint.
- HOME/DEFAULT package resolution for the custom launcher.
- Reboot result showing the custom launcher and boot agent return after restart.
- Boot-agent foreground service and notification evidence.
- Native CarSystemUI dock/seat-control screenshot and runtime test.
- VHAL property configuration and custom-property read/write/error callback evidence.
- Monitor screenshot with speed from the custom provider, not stock VHAL injection.
- SELinux denials audit and permission result.

The repository smoke script can collect basic package and runtime evidence:

```powershell
.\scripts\verify_aaos_target.ps1
```

## Completion definition

Task 1 is complete only after source integration, custom image boot, persistent launcher/HOME behavior and native SystemUI verification.

Task 2 is complete only after platform signing, privileged/system placement and verified boot lifecycle in the source-built image.

Task 3 is complete only after the custom native provider is registered with the target Vehicle service and validated through CarService and a consumer app.
