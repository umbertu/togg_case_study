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

1. Define `0x11600207` in the native VHAL provider or a vendor property range accepted by the target.
2. Map ECU/CAN/SOME/IP vehicle speed to the property value.
3. Bind the provider into the target Vehicle service and publish change/error callbacks through its AIDL or HIDL interface.
4. Add or update `VehiclePropertyIds` if the target does not recognize the vendor property.
5. Publish speed in m/s at the VHAL boundary; the app converts it to km/h.
6. Add `android.car.permission.CAR_SPEED` and SELinux allow rules.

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
verified for the local emulator only. A full image build and native widget
registration/runtime verification have not been performed in this workspace.

## 9. Security

- Keep privileged/system certificate signing limited to trusted modules.
- Add narrow SELinux rules for native provider and boot agent domains.
- Do not grant `QUERY_ALL_PACKAGES` or `CAR_SPEED` beyond the app's actual needs.
- Keep vehicle data parsing defensive and validate property status/range.
