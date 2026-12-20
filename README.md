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

The presentation distinguishes verified local behavior from platform work that
must resume when the AAOS source/build arrives. It explains the architecture,
data flow, boot/SystemUI ownership, estimation assumptions and acceptance gates.

## Assignment Status

| Requirement | Available Now | Still Required |
| --- | --- | --- |
| 1. Custom AAOS, Launcher and SystemUI | Delivered SDK 36 image booted; Launcher installed and runtime HOME set; SystemUI overlay generator | AAOS source/checkouts, persistent source-built launcher replacement, trusted native SystemUI integration and full image build |
| 2. Boot-time system app | Receiver/service source, special-use permission and contract tests; reboot ran | Image inclusion/signing, privileged UID, foreground-service policy and persistent boot lifecycle verification |
| 3. Own VHAL integration | C++ provider/validation and Python simulator | Bind provider to the target AIDL/HIDL Vehicle service, register/build it, VINTF and SELinux integration, test events/errors across native service and CarService |
| 4. VHAL-consuming app | APK reads stock emulator VHAL live: 0 m/s, 150 kWh, 50 km range, Park | Prove reads from our own Task 3 provider, not only stock emulator VHAL; verify disconnect/error recovery |
| 5. Repository documentation | Local build/run/tests and platform integration guidance | Reproducible custom-image commands and evidence, publish repository and send its link |

The map background is a rotated user-supplied Google Maps photograph, not live
map data. Camera scenes are cropped photographic simulations with a schematic
surround vehicle, not physical camera feeds. AVG/EST power and arrival battery are estimates,
not measured traction power. Arrival estimates use the simulated 88.5 kWh pack.

## Source Layout

```text
android/
  vehicle-signal-monitor/  # VHAL-consuming application
  boot-system-app/         # Boot-time system app
  custom-launcher/         # HOME launcher replacement
  custom-systemui/         # SystemUI integration placeholders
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
