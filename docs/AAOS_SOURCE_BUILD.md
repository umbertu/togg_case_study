# Source-Built AAOS Completion Workflow

This workflow is required to complete assignment Tasks 1-3. Installing APKs on a stock SDK image is not sufficient evidence of a source-built platform change.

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
