# AAOS Handoff and Remaining Work

See [ASSIGNMENT_GAP_ANALYSIS.md](../ASSIGNMENT_GAP_ANALYSIS.md) for the PDF requirement matrix and complete open-point checklist.

See [AAOS_SOURCE_BUILD.md](AAOS_SOURCE_BUILD.md) for the source-checkout, image-build and evidence workflow. Run `scripts/verify_aaos_target.ps1` against a booted source-built target to collect runtime evidence.

This is the persistent resume point for integrating the project into the user's
AAOS source tree. The user reports that a stock Android 16 `sdk_car_x86_64`
image was built on a Google Cloud VM and the generated image package was booted
locally. TruX modules were tested through a writable emulator overlay only; a
reproducible TruX product image has not been built. Do not mark Tasks 1-3
complete from these runtime overlay checks.

## What to Provide

- Source checkout path or exact `repo` manifest, branch and revision.
- Product/lunch target and Linux/WSL build host details.
- Image files and a boot/run procedure; identify emulator versus device target.
- Platform signing/privileged-permission policy. Do not put signing secrets in chat.
- Vehicle service version (AIDL/HIDL), VINTF configuration and VHAL property configs.
- Actual CarSystemUI source/overlay paths and existing OEM customizations.

The user reports the source checkout is `~/aosp16` on a Google Cloud VM, using
the `android16-release` manifest and
`sdk_car_x86_64-aosp_current-userdebug`. The exact pinned repo manifest and
target product source tree are not available in this local workspace; the
Google Cloud checkout must be made accessible before source-level integration.

Built images alone support runtime inspection but do not allow a reproducible
source-level Launcher/SystemUI/VHAL change. Confirm source access first.

## Delivered SDK Image Evidence

The supplied `sdk-repo-linux-system-images.zip` is a prebuilt Android 16 / API 36 automotive emulator package, not an AOSP source checkout.
Its delivered build
fingerprint is `sdk_car_x86_64/Android/emulator_car64_x86_64:16/BP2A.250605.031.A2/eng.umutbe:userdebug/test-keys`.

Verified on `emulator-5554`:

- Deliverable packages `com.togg.trux.launcher`, `com.togg.trux.boot`, and `com.togg.trux.vehicle` install successfully.
- TruX is set as runtime HOME and resolved as that activity.
- Native Celsius unit is set to 48 (`CELSIUS`).
- Speed is 0.0 m/s, battery is 150,000 Wh / 150 kWh, range is 50,000 m, and gear is Park.
- The monitor was launched with injected 13.8889 m/s (50 km/h) and is the stock-VHAL consumer path.
- Reboot restored FallbackHome and did not start TruXBootAgent.
- `FOREGROUND_SERVICE_SPECIAL_USE` is not runtime-grantable and image partition remount is blocked, so true privileged boot placement requires source/image build.

## User-Built Android 16 Image Evidence

The user later built `sdk_car_x86_64` on the Cloud VM and generated
`out/target/product/emulator_car64_x86_64/sdk-repo-linux-system-images.zip`.
The same archive is present at `sdk_image/sdk-repo-linux-system-images.zip`
and was launched locally with the build fingerprint
`Android/sdk_car_x86_64/emulator_car64_x86_64:16/BP2A.250605.031.A2/eng.umutbe:userdebug/test-keys`.

Verified on the isolated `TruXAAOS_GCPBuild` AVD:

- The monitor APK installs and launches. Its displayed readings were in Auto Drive simulation; this is not evidence of the project VHAL provider.
- TruXLauncher and TruXBootAgent were placed in a writable emulator `/system/priv-app` overlay. HOME resolves to TruX at runtime but returns to FallbackHome after reboot, so product default-HOME configuration is still missing.
- After a real reboot, PackageManager loaded BootAgent from `/system/priv-app`; `LOCKED_BOOT_COMPLETED` started its foreground service for users 0 and 10. This validates the receiver/service runtime path on the overlay, not inclusion in a clean source-built image.
- Native CarSystemUI was not modified; no seat-control overlay was installed.

The build log reports that Soong was unblocked by deleting the `opensourcerequest`
license dependency from `external/conscrypt/apex/Android.bp`. Investigate and
restore/correct the license metadata before distributing or certifying the image.

## Why These Platform Tasks Remain Unfinished

- **Boot-time system app:** the receiver, policy, foreground service and Android manifest source exist. They are not complete because the package is not platform-signed, not in the target product image, and not granted as a privileged/special-use service in a source-built System partition.
- **Own VHAL provider:** the C++ provider and property validator are reference code. They are not complete because there is no target AIDL/HIDL Vehicle service adapter, Soong/Make registration, VINTF declaration or SELinux policy. Stock emulator VHAL therefore remains the only runtime data source.
- **Monitor app and native SystemUI adaptation:** the monitor app is a standalone deployed implementation and the native SystemUI overlay generator exists. It remains unfinished as a platform task because the supplied archive is a prebuilt image, not a source checkout with `frameworks/base/packages/SystemUI`, product makefiles and target resources.

## Why These Platform Tasks Remain Unfinished

- **Boot-time system app:** the receiver, policy, foreground service and manifest source exist, but the package is not platform-signed or placed in a source-built System partition.
- **Own VHAL provider:** C++ provider, finite-range validation, subscriber callbacks and a target-neutral adapter now exist. It is not bound to a target AIDL/HIDL Vehicle service, and it lacks the target-specific Soong/Make registration, VINTF declaration and SELinux registration. The stock emulator remains the runtime VHAL source.
- **Monitor app and native SystemUI adaptation:** the monitor UI is deployed and stock VHAL is consumed, but native CarSystemUI and the target image require a source checkout and trusted platform integration.

## Pending Acceptance Checklist

- [ ] Task 1: Include TruXLauncher in the product and make HOME resolve to it.
- [x] Task 1: Verify TruXLauncher resolves as HOME at runtime on a writable test overlay.
- [ ] Task 1: Make TruXLauncher the product default HOME and confirm it survives reboot.
- [ ] Task 1: Adapt native seat resources to the supplied SystemUI layout.
- [ ] Task 1: Verify HVAC controls are in the platform bar after leaving the monitor.
- [ ] Task 1: Preserve keyguard, notifications, assistant, navigation and system dialogs.
- [ ] Task 1: Build and boot a reproducible custom AAOS image.
- [ ] Task 2: Include and platform-sign TruXBootAgent with the target's required grants.
- [ ] Task 2: Verify locked boot, unlock, reboot, service notification and restart behavior.
- [x] Task 2: Confirm BootAgent starts from locked-boot broadcast on the writable emulator overlay.
- [ ] Task 2: Re-run lifecycle verification from a clean product image with target signing/policy.
- [ ] Task 3: Add native provider build rules and bind it into the existing Vehicle service.
- [ ] Task 3: Add target VINTF registration, vendor transport and SELinux policy as needed.
- [ ] Task 3: Test speed change/error callbacks through our backend and CarService.
- [ ] Task 4: Prove the monitor reads our Task 3 backend, not only the stock emulator backend.
- [ ] Task 4: Validate missing/denied properties, unavailable status, disconnect and reconnect.
- [ ] Task 5: Record exact clean-build/run/test commands, logs and screenshots.
- [x] Task 5: Publish repository and confirm supplied visual asset redistribution rights with the user.
- [ ] Task 5: Record pinned manifest revision, clean build/runtime evidence and send submission email.

## Files to Resume

| Surface | Files | Next Change |
| --- | --- | --- |
| Product integration | `docs/AOSP_INTEGRATION.md`, target product makefile | Replace placeholders with actual target and package paths |
| Launcher | `android/custom-launcher/Android.bp`, `AndroidManifest.xml`, `TruXLauncherActivity.kt` | HOME replacement, signing and launch verification |
| Native SystemUI | `android/custom-systemui/integrate_seat_controls.py`, `SystemUIOverlay.mk` | Adapt layout and trusted overlay deployment |
| Boot app | `android/boot-system-app/AndroidManifest.xml`, `BootCompletedReceiver.kt`, `BootAgentService.kt` | Permission/signing policy and actual boot lifecycle |
| VHAL provider | `platform/vhal/VehiclePropertyProvider.h`, `.cpp`, `VehiclePropertyMap.h` | Soong rules and AIDL/HIDL service adapter |
| App repository | `android/vehicle-signal-monitor/VehicleSignalRepository.kt` | Target API compatibility and error/reconnect validation |
| Presentation | `docs/build_presentation.py`, `docs/presentation/` | Replace pending statements with verified target evidence |

The special-use foreground-service permission is now declared in the boot
manifest and checked by its tests. This is a preparation fix, not proof of boot.
The current SystemUI generator supports a linear Android 16 bottom bar only;
an older/different AAOS target must be adapted explicitly.

## Separate Visual Backlog

- [ ] Replace low-resolution Front/Rear/Side camera reference crops.
- [ ] Connect physical camera/EVS only if it becomes an explicit requirement.
- [ ] Upgrade the static map to a live map only if requested and credentials exist.

High-quality camera generation is blocked: no image-generation service is
exposed in the current session, and no local Blender renderer was found.
Do not call the existing cropped images newly generated or photorealistic assets.

## Verification Gates

Local checks, available now:

```powershell
.\.venv\Scripts\python.exe -m pytest -q
.\android\vehicle-signal-monitor\gradlew.bat -p android\vehicle-signal-monitor assembleDebug testDebugUnitTest
```

Platform checks, after source integration:

```text
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
adb shell dumpsys activity services com.togg.trux.boot/.BootAgentService
adb shell cmd car_service get-carpropertyconfig HVAC_SEAT_TEMPERATURE
adb shell cmd car_service get-property-value HVAC_SEAT_TEMPERATURE 1
adb shell cmd car_service get-property-value HVAC_SEAT_TEMPERATURE 16
adb logcat -d -s TruXBootAgent AndroidRuntime
```

Use the target Vehicle service's actual test interface for speed events. Do not
assume a stock emulator injection proves that our native provider is integrated.