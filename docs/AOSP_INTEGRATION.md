# AOSP/AAOS Integration Guide

## Target layout

```text
packages/apps/TruXLauncher
packages/apps/TruXBootAgent
packages/apps/TruXVehicleMonitor
packages/apps/TruXSystemUI
vendor/<oem>/<target>/vehicle/
device/<oem>/<target>/sepolicy/
```

## 1. Add modules

Add each module name to the target product makefile:

```text
PRODUCT_PACKAGES += \
    TruXLauncher \
    TruXBootAgent \
    TruXVehicleMonitor
```

Override the default launcher only after confirming package and UID compatibility.
Do not replace native CarSystemUI with the TruXSystemUI scaffold activity.
Include `android/custom-systemui/SystemUIOverlay.mk` and generate its native
seat-control resource overlay using the target's linear bottom-bar layout;
see `android/custom-systemui/README.md` for the exact source/output commands.

## 2. Integrate VHAL

1. Reuse standard `PERF_VEHICLE_SPEED` (`0x11600207`); it is already registered in this Android 16 target. Do not register a duplicate vendor property.
2. Map ECU/CAN/SOME/IP vehicle speed to the property value.
3. Bind the provider into the target Vehicle service and publish change/error callbacks through its AIDL or HIDL interface.
4. Preserve the existing AIDL service, VINTF registration and SELinux domain when extending its hardware backend.
5. Publish speed in m/s at the VHAL boundary; the app converts it to km/h.
6. Request `android.car.permission.CAR_SPEED` in the consuming app; add SELinux rules only if a new transport actually requires them.

## 3. Build

```bash
source build/envsetup.sh
lunch <aaos-target>-<build-variant>
m -j$(nproc) TruXLauncher TruXBootAgent TruXVehicleMonitor CarSystemUI
```

For a full target image:

```bash
m -j$(nproc)
```

## 4. Flash or run

Use an AAOS emulator or hardware target that has VHAL support:

```bash
adb devices
adb reboot
adb wait-for-device
adb root
adb remount
adb install -r TruXVehicleMonitor.apk
```

## 5. Validate boot agent

```bash
adb logcat -d -s TruXBootAgent
adb shell dumpsys activity services com.togg.trux.boot/.BootAgentService
adb reboot
adb logcat -d -s TruXBootAgent
```

## 6. Validate launcher

```bash
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
adb shell am start com.togg.trux.launcher/.TruXLauncherActivity
```

## 7. Validate VHAL and app

```bash
adb shell cmd car_service get-property 11600207
adb shell am start -n com.togg.trux.vehicle/.MainActivity
adb logcat -d -s CarPropertyManager:* AndroidRuntime:E
```

Property writes must be performed using the target's supported VHAL test tools or emulator controls. Do not assume `cmd car_service` supports vendor properties on every build.

### Android 16 TruX ADB signal injection

The Cloud target is `sdk_car_x86_64-aosp_current-userdebug`. Its emulator service
uses `EmulatedVehicleHardware`, derived from the patched `FakeVehicleHardware`.
Apply the initial integration and the standalone
`docs/aosp16-vhal-adb-speed.patch` once, checking each patch before application.
The follow-up routes only dump-command speed writes through `setValue` and the
TruX provider; other properties keep their existing AOSP behavior. Without that
follow-up, AOSP's `--set` writes directly to the store and bypasses the provider.

On Windows, with the integrated image booted and `adb` on PATH:

```powershell
.\scripts\set_aaos_signals.ps1 -Serial emulator-5554 -Root -SpeedKmh 50 -Gear D
.\scripts\set_aaos_signals.ps1 -Serial emulator-5554 -SpeedKmh 0 -Gear P
```

Replace the serial with the one from `adb devices`. The tool refuses
non-emulator targets, verifies root when requested, checks VHAL's textual error
responses, and reads back both properties. `adb root` is supported only by
userdebug/eng images; it does not install or activate our backend in a stock image.

Equivalent target-specific commands for an already booted test emulator:

```bash
adb -s emulator-5554 root
adb -s emulator-5554 wait-for-device
adb -s emulator-5554 shell dumpsys android.hardware.automotive.vehicle.IVehicle/default --set 0x11600207 -a 0 -f 13.888889
adb -s emulator-5554 shell dumpsys android.hardware.automotive.vehicle.IVehicle/default --set 0x11400400 -a 0 -i 8
adb -s emulator-5554 shell dumpsys android.hardware.automotive.vehicle.IVehicle/default --get 0x11600207 0x11400400
adb -s emulator-5554 shell am start -n com.togg.trux.vehicle/.MainActivity
```

Speed is in m/s: 13.888889 m/s is approximately 50 km/h. Gear values are N=1,
R=2, P=4, D=8. Grant the monitor's requested car permissions when prompted.
The monitor defaults to live readings; do not enable Auto Drive during this test.

Negative provider test (emulator only):

```bash
adb -s emulator-5554 shell dumpsys android.hardware.automotive.vehicle.IVehicle/default --set 0x11600207 -a 0 -f -1
adb -s emulator-5554 shell dumpsys android.hardware.automotive.vehicle.IVehicle/default --get 0x11600207
```

Expected: `invalid TruX vehicle speed` and the last accepted speed remains
unchanged. A successful dump exit code alone is not acceptance; inspect its text.
Confirm the live app shows speed and gear changes as well. This negative test
distinguishes our validated speed path from a raw property-store injection.

## 8. Validate SystemUI

```bash
adb shell dumpsys activity activities | grep -i systemui
adb logcat -d -b system -s SystemUI:* AndroidRuntime:E
```

The seat controls belong to native CarSystemUI, with VHAL callbacks and setters
provided by its existing HVAC controller. The generator adds native front/rear
seat widgets and preserves the target dock and keyguard containers. Verify the
widgets remain visible after leaving the monitor, then confirm each seat tap
changes `HVAC_SEAT_TEMPERATURE` on areas 1, 16, 4 and 64. Those area IDs are
verified for the local emulator only. Native CarSystemUI and the full TruX
product build passed on the Cloud checkout. Clean-image widget behavior and
provider-to-app runtime checks remain acceptance gates, not established results.

## 9. Security

- Keep privileged/system certificate signing limited to trusted modules.
- Add narrow SELinux rules for native provider and boot agent domains.
- Do not grant `QUERY_ALL_PACKAGES` or `CAR_SPEED` beyond the app's actual needs.
- Keep vehicle data parsing defensive and validate property status/range.
