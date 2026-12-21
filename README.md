# TruX AOSP/AAOS Case Study Reference

A compact implementation reference for the Togg TruX AOSP Android Platform Engineer assignment.

## Implemented

- Custom launcher declaration and minimal Kotlin launcher activity.
- Native CarSystemUI seat-control overlay generator and integration instructions.
- Supplied IVI main-screen reference with live overlays and 360/four-camera views.
- Boot-completed receiver and persistent foreground boot agent.
- `VEHICLE_SPEED` VHAL property contract for `0x11600207`.
- Runnable Python vehicle-speed simulator and unit tests.
- Native C++ property validation header.
- Android Automotive Kotlin application that subscribes to vehicle speed.
- IVI reference main screen with live gauge, range/battery overlays and six-control bottom navigation.
- Supplied 360-degree surround and four-view camera assets with selectable camera directions.
- Repository layout and integration documentation.

## Assignment Coverage

- [Detailed assignment gap analysis](ASSIGNMENT_GAP_ANALYSIS.md)
- [AAOS handoff and pending acceptance checklist](docs/AAOS_HANDOFF.md)
- [AOSP/AAOS integration guide](docs/AOSP_INTEGRATION.md)
- [Source-built AAOS completion workflow](docs/AAOS_SOURCE_BUILD.md)
- [AAOS runtime evidence script](scripts/verify_aaos_target.ps1)

The detailed gap document maps every PDF deliverable to code, tests, runtime evidence and remaining source-built platform gates.

## Presentation and Handoff

- [Architecture PDF](docs/presentation/TruX_Architecture.pdf)
- [Editable PowerPoint](docs/presentation/TruX_Architecture.pptx)
- [Presenter notes](docs/presentation/Presenter_Notes.md)
- [Presentation rebuild instructions](docs/presentation/README.md)
- [AAOS handoff and pending implementation checklist](docs/AAOS_HANDOFF.md)

The presentation explains the architecture and earlier implementation stages.
For current source-build and runtime results, use the
[verified acceptance report](docs/AAOS_ACCEPTANCE.md).

## Assignment Status

| Requirement | Verified on the Android 16 Emulator | Scope |
| --- | --- | --- |
| 1. Custom AAOS, Launcher and SystemUI | Source-built product boots; TruX HOME persists after reboot; native seat taps update four VHAL areas | Existing native SystemUI and safety policies are retained |
| 2. Boot-time system app | System-partition BootAgent starts foreground at locked boot and again after reboot, with a notification | Platform-signed userdebug product |
| 3. Own VHAL integration | Project C++ provider is in the AIDL emulator service; valid speed/gear work and invalid speed is rejected | Emulator source, not a physical CAN driver |
| 4. VHAL-consuming app | Real app accessibility state and screenshot show live provider speed, including after reboot | Auto Drive disabled; driving restrictions preserved |
| 5. Repository documentation | Pinned manifest, build/run/test instructions and curated runtime evidence are published | Submission email remains a separate manual step |

The user reports building `sdk_car_x86_64-aosp_current-userdebug` from the
`android16-release` manifest on a Google Cloud VM. The image reports build ID
`BP2A.250605.031.A2` and fingerprint
`Android/sdk_car_x86_64/emulator_car64_x86_64:16/BP2A.250605.031.A2/eng.umutbe:userdebug/test-keys`.
The final integrated image is `sdk_image/trux-aaos-complete-system-images.zip`,
SHA-256 `c83a1e33a94099e2aab812026dc50d9bdddae57d0aefbacf9501aa030e4bee52`.
The earlier `sdk-repo-linux-system-images.zip` is not that final revision.
See the [acceptance report](docs/AAOS_ACCEPTANCE.md) and
[pinned source manifest](docs/aosp16-pinned-manifest.xml).
For an explicitly synthetic speed-only display test on the configured emulator:

```powershell
.\scripts\set_aaos_signals.ps1 -Serial emulator-5580 -Root -SpeedKmh 50 -Gear P
```

Use the serial shown by `adb devices`. This is an emulator-only test tool, not
an alternative to installing the custom image. See the integration guide for
the required ADB provider bridge patch and invalid-speed acceptance test.
The P/50 pair is an independent emulator signal fixture, not a realistic vehicle
state. D/50 correctly invokes AAOS driving restrictions for this activity.

The reported Soong workaround removed the `opensourcerequest` license
dependency from `external/conscrypt/apex/Android.bp`. Reconcile that license
metadata in the source tree before treating the build as a distributable image.

The map background is a rotated user-supplied Google Maps photograph, not live
map data. Camera scenes are cropped photographic simulations with a schematic
surround vehicle, not physical camera feeds. AVG/EST power and arrival battery are estimates,
not measured traction power. Arrival estimates use the simulated 88.5 kWh pack.

## Coupled Live-VHAL Simulation

The external simulator now provides manual speed controls, an automatic profile,
and coupled charge/range updates through the actual integrated VHAL:

```powershell
.\.venv\Scripts\python.exe simulate_vhal.py --serial emulator-5580 --root
```

Keep the Android app in LIVE VHAL mode. The simulator preserves the target's
static pack capacity and derives charge and range from one energy state.
On the tested target, 80% of 150 kWh gives 120 kWh and 600 km at the configured
20 kWh/100 km. See [the simulator guide and runtime proof](docs/VHAL_SIMULATOR.md)
for safety restrictions, explicit display-inspection mode, assumptions and
repeatable commands. This is a separate host tool, not the app-only DEMO.

The latest UI/app update is published in source and tested as a signed APK update;
the archived system image above remains the earlier base acceptance revision.

## Source Layout

```text
android/
  vehicle-signal-monitor/  # VHAL-consuming application
  boot-system-app/         # Boot-time system app
  custom-launcher/         # HOME launcher replacement
  custom-systemui/         # Native SystemUI seat controller and trusted overlays
platform/vhal/             # Property model and native contract
 tests/                    # Python unit tests
```

## Local prerequisites

- Python 3.11+
- A virtual environment
- For the standalone Android app: Android SDK 36 and a JDK 17+; the local build uses Android Studio's bundled JDK.
- For a custom AAOS image: the target source checkout and a supported Linux build host.

## Build and run locally

```powershell
python -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install -r requirements.txt
python demo_vhal.py --speed 42.5
python -m pytest -q
```

Expected demo output:

```json
{
  "propertyId": "0x11600207",
  "speedKmh": 42.5,
  "status": "available"
}
```

## Android/AOSP build

The vehicle monitor has a standalone Gradle build and runs on the local AAOS
emulator. Its map is an instrument background; climate controls remain in native
SystemUI. Build the app with:

```powershell
$env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\android\vehicle-signal-monitor\gradlew.bat -p android\vehicle-signal-monitor assembleDebug
.\android\vehicle-signal-monitor\gradlew.bat -p android\vehicle-signal-monitor installDebug
```

This workspace does not contain an AOSP checkout or a custom platform image.
The assignment's customized launcher/SystemUI image and boot-time integration
therefore remain unverified platform deliverables, not completed by installing
the monitor APK. The native seat-control generator is tested, but its overlay
still needs to be built into CarSystemUI and verified across apps.
See [native SystemUI integration](android/custom-systemui/README.md).

In a real AAOS checkout:

1. Add the launcher module under `packages/apps/TruXLauncher` and set it with `HOME`/`DEFAULT` through the target product makefile.
2. Add the boot system app under `packages/apps/TruXBootAgent` with `privileged`/`system` placement and a signed platform key.
3. Register `VEHICLE_SPEED` in the target VHAL provider and map it to the vehicle bus source.
4. Add SELinux policy and required VHAL permissions.
5. Add `CarPropertyManager` read permissions to the vehicle monitor app.
6. Build an AAOS target, boot the emulator or hardware, then install/launch the app.

Example source-tree module declaration:

```text
packages/apps/TruXBootAgent/Android.bp
packages/apps/TruXLauncher/Android.bp
packages/apps/TruXVehicleMonitor/Android.bp
vendor/<target>/vehicle/Android.bp
```

## Test

```powershell
python -m pytest -q
```

Tests cover initial speed, subscriber updates, unsubscribe behavior, invalid ranges, and stopping the vehicle.
The Android module also has focused JVM arrival-battery tests:

```powershell
.\android\vehicle-signal-monitor\gradlew.bat -p android\vehicle-signal-monitor testDebugUnitTest
```

## VHAL and AOSP details

- VHAL: [platform/vhal/README.md](platform/vhal/README.md)
- Full integration: [docs/AOSP_INTEGRATION.md](docs/AOSP_INTEGRATION.md)
