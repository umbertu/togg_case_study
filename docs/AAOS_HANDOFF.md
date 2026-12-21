# AAOS Handoff and Remaining Work

**Current status:** the source-built product, native seat controls, provider-to-app
speed updates, persistent HOME and locked-boot foreground service passed runtime
acceptance on the accelerated local emulator. See
[AAOS_ACCEPTANCE.md](AAOS_ACCEPTANCE.md) for the final image hash, screenshots,
pinned manifest and commands. The dated checkpoints below are historical;
their former transfer/framework blockers have been resolved.

See [ASSIGNMENT_GAP_ANALYSIS.md](../ASSIGNMENT_GAP_ANALYSIS.md) for the PDF requirement matrix and complete open-point checklist.

See [AAOS_SOURCE_BUILD.md](AAOS_SOURCE_BUILD.md) for the source-checkout, image-build and evidence workflow. Run `scripts/verify_aaos_target.ps1` against a booted source-built target to collect runtime evidence.

This is the persistent resume point for integrating the project into the user's
AAOS source tree. The Google Cloud checkout at `~/aosp16` now builds the TruX
product successfully with `sdk_car_x86_64-aosp_current-userdebug`. Launcher,
BootAgent, monitor, native CarSystemUI seat layout and the C++ VHAL provider
are included. The integrated image ZIP was generated, but its clean-image
runtime acceptance checks remain pending. Do not mark Tasks 1-3 complete from
the earlier writable-overlay checks alone.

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
target product source tree are not available in this local workspace. Source
integration and builds were performed through the authorized Cloud SSH session.

Built images alone support runtime inspection but do not allow a reproducible
source-level Launcher/SystemUI/VHAL change; use the Cloud source checkout.

## Integrated Product Build Evidence

The following commands completed with exit code 0 in `~/aosp16`:

```bash
source build/envsetup.sh
lunch sdk_car_x86_64-aosp_current-userdebug
m CarSystemUI -j8
m -j8
m emu_img_zip -j8
```

- Native seat controls are compiled into CarSystemUI. The product excludes only
	`device/generic/car/trux/overlay` from automatic RRO conversion, so the layout
	can resolve the target's existing styles and attributes.
- `TruXLauncher`, `TruXBootAgent` and `TruXVehicleMonitor` are product packages.
	Strict artifact ownership remains enabled with only their output paths allowed.
- The existing AIDL emulator service instantiates `EmulatedVehicleHardware`,
	which inherits `FakeVehicleHardware`. QEMU `VehicleEmulator::doSetProperty`
	calls `mHal->setValue`; the patched base implementation validates speed
	through the project provider and retains the existing property store/events.
- Android 16 places `android.car` on the boot classpath. The monitor keeps its
	compile dependency but does not declare a redundant app `uses-library`.
- The monitor now starts with live readings; Auto Drive is explicitly selected.
	A subsequent full product build also passed with this change.
- The earlier logs under `/tmp` were lost when the VM restarted. Current
	image generation completed successfully again; its durable log is
	`~/trux-evidence/image-zip-build.log`.
- The current ZIP includes live-by-default startup and the ADB provider bridge,
	plus the Launcher override fix, and has SHA-256
	`2061ee486c61d7c81fadb4cc8f9f68f40652b2c394f5abb9947acc9870d40cb8`.
	Its authenticated transfer to Windows has not yet been verified.
- The pinned source manifest is saved at `~/trux-evidence/pinned-manifest.xml`.
	It records upstream revisions, not the uncommitted product/provider changes;
	preserve the integration patches and copied project modules alongside it.
- The speed `dumpsys --set` path originally bypassed the provider. The follow-up
	`aosp16-vhal-adb-speed.patch` now routes only speed writes through `setValue`.
	The focused emulator service, full product and image ZIP builds passed.
	Logs are `~/trux-evidence/vhal-adb-bridge-build.log`,
	`~/trux-evidence/adb-provider-product-build.log` and
	`~/trux-evidence/adb-provider-image-zip.log`.
- The VM lacks `/dev/kvm`. The raw `ramdisk.img` caused a first-stage fstab
	reboot loop; the source-product emulator must use `ramdisk-qemu.img` instead.
	The corrected launch reached ADB, and `adb root` returned UID 0.
	Its log is `~/trux-evidence/qemu-ramdisk-emulator.log`. The SDK ZIP packages
	the merged QEMU ramdisk under the name `ramdisk.img`.
- Browser SSH file transfer failed authentication; normal shell access works.
	GitHub authentication was subsequently completed as `umbertu`; integration
	evidence and the ADB bridge were published in `2c3807f`, and the Launcher
	override fix in `65440f7`. Existing corporate credentials were not removed.
- TruXLauncher now overrides both `Launcher3` and `CarLauncher`. The focused
	Launcher build, full product and image ZIP builds passed. Logs are
	`~/trux-evidence/launcher-replacement-build.log`,
	`~/trux-evidence/launcher-product-build.log` and
	`~/trux-evidence/launcher-image-zip.log`. Persistent HOME still requires a
	clean-image runtime check; the earlier native VHAL tests predate this change.

Follow-up patches must not replay the initial integration:

```bash
tr -d '\015' < ~/trux_case_study/docs/aosp16-systemui-source-overlay.patch | git apply --check
tr -d '\015' < ~/trux_case_study/docs/aosp16-systemui-source-overlay.patch | git apply
```

The patch uses exact context; run its check before applying. Do not reapply it
when the exclusion is already in the product. Exporting the pinned manifest, clean boot,
persistent HOME and live provider-to-app signal evidence are still required.

## Native VHAL Runtime Evidence

Verified on the isolated `emulator-5580`, running the integrated source-product
system/vendor images with `ramdisk-qemu.img` and independent userdata:

- `adb root` succeeded; `id` returned `uid=0(root)`.
- `android.hardware.automotive.vehicle.IVehicle/default` is registered.
- `dumpsys ... --set 0x11600207 -a 0 -f 13.888889` was accepted; readback
	returned AVAILABLE and `floatValues: [13.888889]` (approximately 50 km/h).
- `dumpsys ... --set 0x11400400 -a 0 -i 8` was accepted; readback returned
	AVAILABLE and `int32Values: [8]` (Drive).
- Speed `-1` was rejected with `invalid TruX vehicle speed: INVALID_ARG`.
	Readback retained the prior valid speed and timestamp. This proves that the
	ADB speed test enters our provider, rather than bypassing it via the store.
- Full output is retained at `~/trux-evidence/vhal-speed-gear-runtime.txt`.
- The built CarSystemUI APK's compiled bottom-bar XML contains native
	`SeatTemperatureLevelButton` widgets, including Rear seat heating for area 64.
	PackageManager was observed scanning this APK from `/system_ext/priv-app`.

These are native service and compiled-resource checks. Android framework first
boot, the app's displayed readings, live CarService callbacks, seat taps and HOME
persistence are not established by these checks and remain separate gates.

### Framework Runtime Blocker

The software-emulated Cloud run reached the package service. Package paths
confirmed the monitor at `/system/app/TruXVehicleMonitor/TruXVehicleMonitor.apk`
and native SystemUI at `/system_ext/priv-app/CarSystemUI/CarSystemUI.apk`.
However, `sys.boot_completed` remained unset and launching the monitor with
`am start -W` returned `Can't find service: activity` (exit 20). SystemServer
restarted during first boot; crash logs also contain repeated `evsmanagerd`
failures connecting to hardware service `hw/0`. Those observations do not
establish that EVS is the cause of the framework failure or implicate the seat
layout. SurfaceFlinger was present, but SystemUI was not yet running.

Logs are retained at `~/trux-evidence/framework-crash.log` and
`~/trux-evidence/framework-acceptance-state.txt`. The isolated test emulator
was stopped after collecting evidence; the VM and source checkout were not
stopped. Its host emulator reported a segmentation fault during shutdown.
Runtime acceptance must resume on a fully booted integrated image, preferably
on the local accelerated emulator once authenticated artifact transfer is fixed.
Do not treat the successful native VHAL test as proof that the app UI ran.

### Authenticated Transfer Preparation

Portable Google Cloud CLI 596.0.1 is installed under
`%LOCALAPPDATA%/trux-tools/google-cloud-sdk`, without changing the system PATH.
The CLI runs, but browser authorization must complete before private IAP/SCP
transfer. A working Google Cloud Console browser session does not automatically
authenticate the CLI. Never copy passwords or tokens into chat, weaken SSH
authentication, or publish the image to work around the transfer failure.

After browser authorization, transfer the current image with the portable CLI:

```powershell
$gcloud = Join-Path $env:LOCALAPPDATA 'trux-tools/google-cloud-sdk/bin/gcloud.cmd'
& $gcloud compute scp --project=project-329f3fbe-e002-41e8-92b --zone=us-central1-f --tunnel-through-iap --ssh-key-expire-after=1h 'umutberk_turhan@toggcasestudy01:/home/umutberk_turhan/aosp16/out/target/product/emulator_car64_x86_64/sdk-repo-linux-system-images.zip' './sdk_image/trux-aaos-integrated-system-images.zip'
Get-FileHash ./sdk_image/trux-aaos-integrated-system-images.zip -Algorithm SHA256
```

Verify the hash above before extracting into a new directory and creating a
separate AVD. Do not overwrite the earlier image or existing AVD userdata.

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

## Remaining Platform Acceptance

- **Boot-time system app:** product inclusion and platform signing compile, but
	clean-image locked boot, notification and restart behavior remain unverified.
- **Own VHAL provider:** the provider is built into the existing AIDL emulator
	service, reusing its VINTF and SELinux configuration. Live speed/error events
	through CarService and the monitor still need runtime validation.
- **Launcher and SystemUI:** source builds pass; persistent HOME, seat controls
	outside the monitor and preservation of core SystemUI workflows need a clean boot.

## Pending Acceptance Checklist

- [ ] Task 1: Include TruXLauncher in the product and make HOME resolve to it.
- [x] Task 1: Verify TruXLauncher resolves as HOME at runtime on a writable test overlay.
- [ ] Task 1: Make TruXLauncher the product default HOME and confirm it survives reboot.
- [x] Task 1: Adapt native seat resources to the supplied SystemUI layout and build CarSystemUI.
- [ ] Task 1: Verify HVAC controls are in the platform bar after leaving the monitor.
- [ ] Task 1: Preserve keyguard, notifications, assistant, navigation and system dialogs.
- [ ] Task 1: Build and boot a reproducible custom AAOS image.
- [x] Task 2: Include and platform-sign TruXBootAgent in the product build.
- [ ] Task 2: Verify locked boot, unlock, reboot, service notification and restart behavior.
- [x] Task 2: Confirm BootAgent starts from locked-boot broadcast on the writable emulator overlay.
- [ ] Task 2: Re-run lifecycle verification from a clean product image with target signing/policy.
- [x] Task 3: Add native provider build rules and bind it into the existing Vehicle service.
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