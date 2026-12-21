# TruX AAOS Platform Case Study

A source-built **Android Automotive 16** product with a replacement launcher,
native SystemUI seat controls, a boot-time system app and a C++ VHAL provider
consumed by a Kotlin dashboard. An external Python control window supplies
repeatable vehicle signals through the real emulator VHAL.

[UI gallery](docs/UI_GALLERY.md) | [Acceptance evidence](docs/AAOS_ACCEPTANCE.md) |
[Source build](docs/AAOS_SOURCE_BUILD.md) | [Tests](docs/TESTING.md) |
[VHAL simulator](docs/VHAL_SIMULATOR.md)

![TruX AAOS dashboard receiving live vehicle signals, with native system bars and seat controls](docs/screenshots/dashboard-live.png)

*The Android dashboard in LIVE VHAL mode. Camera/map imagery is illustrative;
vehicle readings come through CarService. The energy and arrival figures are
model-based estimates, not calibrated production-vehicle measurements.*

## Run the Prebuilt Emulator Image

Download the [Android 16 Automotive emulator image (941 MB)](https://github.com/umbertu/togg_case_study/releases/download/aaos-main-fa2bf71/trux-aaos-main-fa2bf71-system-images.zip).
Its SHA-256 is `77da3b8ac6d108df4e5745cbd73f1738e2cef04adfc94b72969fa4b26267c990`.
Follow the [Windows setup and run steps](docs/AAOS_SOURCE_BUILD.md#prebuilt-emulator-image).
This is an emulator image, not firmware for a physical vehicle.

## Requirement Coverage

| Requirement | What we implemented and verified | Visual or functional evidence |
| --- | --- | --- |
| **Launcher** | TruX HOME replaces CarLauncher. HOME selection survives a real reboot; Vehicle Monitor and the native application chooser open. | <img src="docs/evidence/aaos/home.png" alt="TruX HOME screenshot" width="220"> [reboot result](docs/evidence/aaos/reboot-acceptance.json), [source](android/custom-launcher) |
| **SystemUI** | Native AOSP CarSystemUI is extended with front/rear seat controls. These remain outside the monitor activity and preserve the existing dock and system bars. | <img src="docs/evidence/aaos/live-main-seat-controls.png" alt="Main-branch dashboard with native front and rear seat controls" width="360"> [four-area VHAL readback](docs/evidence/aaos/seat-taps.txt), [native integration](android/custom-systemui) |
| **Boot-time system app** | Platform-signed BootAgent is included in `/system/priv-app`, starts on locked boot, runs foreground with a notification, and starts again after reboot. | [Boot acceptance](docs/AAOS_ACCEPTANCE.md), [recorded foreground/reboot result](docs/evidence/aaos/reboot-acceptance.json), [source](android/boot-system-app) |
| **VHAL integration** | The project C++ provider is bound into the existing AIDL emulator backend. Valid speed updates work; invalid speed is rejected without replacing the last valid value. | [Invalid-speed result](docs/evidence/aaos/invalid-speed.txt), [signal readback](docs/evidence/aaos/speed-readback.txt), [provider source](platform/vhal) |
| **Android VHAL consumer** | The Kotlin app receives signals through VHAL, CarService and CarPropertyManager. Real app accessibility-state assertions and screenshots demonstrate updates, including after reboot. | <img src="docs/evidence/energy-forecast/speed-60.png" alt="Live dashboard at 60 km/h" width="180"> <img src="docs/evidence/energy-forecast/speed-160.png" alt="Live dashboard at 160 km/h" width="180"> [runtime assertions](docs/AAOS_ACCEPTANCE.md#runtime-evidence), [speed-sensitive checks](docs/VHAL_SIMULATOR.md#speed-dependent-energy-model), [source](android/vehicle-signal-monitor) |
| **Integration documentation** | Property IDs/units, module placement, patches, controller wiring, permissions, build targets and run/test commands are recorded. | [Integration guide](docs/AOSP_INTEGRATION.md), [pinned source workflow](docs/AAOS_SOURCE_BUILD.md), [987-project manifest](docs/aosp16-pinned-manifest.xml) |
| **Unit tests and classification** | Behavioral Python, JVM and compiled C++ units are separated from component integration, source contracts and manual emulator acceptance. | [Test matrix and commands](docs/TESTING.md), [actual result summary](docs/evidence/testing/classification-results.json) |
| **Repository and handoff** | Source, README, screenshots, reproducible instructions and curated runtime evidence are versioned here. | [Current acceptance record](docs/AAOS_ACCEPTANCE.md), [historical gap analysis](ASSIGNMENT_GAP_ANALYSIS.md) |

**Assessment:** the five technical deliverables are demonstrated for the emulator
target. The submission email has not been sent. A completely fresh source-tree
rebuild has not been independently repeated; the documented builds passed on
the integrated checkout. Production hardware validation and public binary
distribution are separate from this case-study acceptance.

## How the System Works

```mermaid
flowchart LR
    Controls[External EV simulator] -->|ADB test writes| VHAL[AIDL emulator VHAL]
    Provider[Project C++ speed provider] --- VHAL
    VHAL --> CarService[Android CarService]
    CarService --> CPM[CarPropertyManager]
    CPM --> Dashboard[Kotlin live dashboard]
    CPM --> HVAC[Native SystemUI HVAC controller]
    HVAC -->|Seat commands| CarService
    Boot[Locked boot broadcast] --> Agent[System foreground BootAgent]
    Launcher[TruX HOME] --> Dashboard
```

The host simulator is not the app-only **DEMO** animation. In **LIVE VHAL**, the
app reads the emulator service. The simulator preserves static pack capacity,
publishes speed, gear, remaining energy, range and battery power, and records
actual VHAL readback. The app's current consumption and arrival forecast use
that power signal; trip average is integrated energy divided by distance.

### External Controls

<img src="docs/screenshots/vhal-simulator.png" alt="TruX VHAL Simulator with speed slider, automatic profile and coupled EV state" width="560">

Manual speed changes, an automatic profile, charge/road-load parameters and a
virtual clock make the demonstration repeatable. This supplied screenshot uses
the explicitly labelled synthetic-P inspection option. Normal Drive/motion
still activates AAOS driving restrictions for this non-driving-optimized app.
No global UX restriction or SELinux policy was disabled.

### Interface Gallery

| Camera views | Driving-mode selection |
| --- | --- |
| ![Front camera reference view](docs/screenshots/camera-front.png) | ![ECO mode selected on the live dashboard](docs/screenshots/mode-eco.png) |
| [360, front, right, rear and left](docs/UI_GALLERY.md#camera-views) | [ECO, NORMAL and SPORT](docs/UI_GALLERY.md#driving-mode-selection) |

| Native seat heating on | Native seat heating off |
| --- | --- |
| ![Native SystemUI seat-heating indicators enabled](docs/screenshots/seat-heating-on.png) | ![Native SystemUI seat-heating indicators disabled](docs/screenshots/seat-heating-off.png) |

The native buttons were verified by actual taps followed by
`HVAC_SEAT_TEMPERATURE` readback for areas **1, 16, 4 and 64**. These control
emulated vehicle properties, not physical heating elements. See the
[complete screenshot gallery and proof boundaries](docs/UI_GALLERY.md).

## Build, Run and Test

### Local Python Setup

```powershell
python -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install -r requirements.txt
python demo_vhal.py --speed 42.5
python -m pytest -q
```

`demo_vhal.py` is a local property-model example. To publish coupled signals
to the configured AAOS test emulator instead:

```powershell
.\.venv\Scripts\python.exe simulate_vhal.py --serial emulator-5580 --root
```

Keep the Android app in **LIVE VHAL**. Use an explicit emulator serial; a physical
Android device may also be connected. The publisher refuses non-emulator targets.
The synthetic-P checkbox is for isolated screen inspection, not realistic
driving or safety certification. Details: [simulator guide](docs/VHAL_SIMULATOR.md).

### Android App

```powershell
$env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\android\vehicle-signal-monitor\gradlew.bat -p android\vehicle-signal-monitor assembleDebug testDebugUnitTest
```

The Gradle APK is a standalone debug build. Updating the platform-signed app
inside the custom image requires a matching platform-signed AOSP build, not
blindly replacing it with a differently signed debug APK. See
[the Android module guide](android/vehicle-signal-monitor/README.md).

### Full AAOS Product

The tested Linux source target is:

```bash
source build/envsetup.sh
lunch sdk_car_x86_64-aosp_current-userdebug
m -j8
m emu_img_zip -j8
```

Before those commands, import the modules and patches using the
[concrete source integration recipe](docs/AAOS_SOURCE_BUILD.md). The repo is not
a multi-gigabyte AOSP checkout; it contains the owned components, integration
patches and pinned upstream manifest.

The base acceptance archive is `sdk_image/trux-aaos-complete-system-images.zip`,
SHA-256 `c83a1e33a94099e2aab812026dc50d9bdddae57d0aefbacf9501aa030e4bee52`.
Large archives are not in Git. Subsequent UI/energy changes were built and tested
as a signed app update; this archive has **not** been regenerated for them.
The test fingerprint is recorded in [AAOS_ACCEPTANCE.md](docs/AAOS_ACCEPTANCE.md).

### Test Categories

| Suite | Passing cases | What it proves |
| --- | ---: | --- |
| Python behavioral units | 46 | Model outputs, state/observer safety and isolated mocked-ADB behavior |
| Kotlin/JVM units | 12 | Compiled energy, arrival and trip-statistics calculations |
| C++ host units | 6 | Compiled actual provider/adapter boundaries, callbacks and concurrency |
| Python integrations | 15 | CLI/report pipeline, XML generation and category enforcement |
| Python contracts | 44 | Source, configuration and saved-artifact assertions; not new runtime execution |
| Automated device e2e | 0 | Not implemented; manual emulator acceptance is documented separately |

```powershell
.\.venv\Scripts\python.exe -m pytest -q -m unit
.\.venv\Scripts\python.exe -m pytest -q -m integration
.\.venv\Scripts\python.exe -m pytest -q -m contract
```

All 105 Python cases have exactly one enforced primary category. On Linux, run
the native units with `AOSP_ROOT="$HOME/aosp16" CXX=g++ bash scripts/test_native_vhal.sh`.
See [TESTING.md](docs/TESTING.md) for precise coverage, commands and remaining
gaps. This is meaningful deterministic-logic coverage, not a coverage-percentage
claim or a guarantee of evaluator scoring.

## Scope and Limitations

- The VHAL backend is an Android emulator integration, not a physical CAN/ECU driver.
- Camera views use supplied reference imagery; no live camera or EVS pipeline is claimed.
- The map is a supplied static image, not live navigation. Route/energy/arrival values are estimates.
- Mode buttons select app presentation/demo state; screenshots do not prove physical ECU drive-mode control.
- The Conscrypt `opensourcerequest` license-reference workaround is documented in the build guide. Review it before publicly distributing binaries; do not disable license collection.
- Older presentation/handoff notes describe earlier milestones. The acceptance report, simulator guide and testing matrix state their revision/evidence limits explicitly.

## Source Map

```text
android/custom-launcher/        Replacement HOME and app chooser
android/custom-systemui/        Native seat controller and trusted overlays
android/boot-system-app/        Locked-boot receiver and foreground service
android/vehicle-signal-monitor/ Kotlin VHAL reader and dashboard
platform/vhal/                 C++ provider, host units and Python EV model
simulate_vhal.py               External live-VHAL control window
tests/                        Classified Python suites
docs/                         Build guides, screenshots and acceptance evidence
```

Additional material: [architecture PDF](docs/presentation/TruX_Architecture.pdf),
[slides](docs/presentation/TruX_Architecture.pptx) and
[presenter notes](docs/presentation/Presenter_Notes.md). The restricted assignment
PDF, signing secrets, local SDK images and raw host logs are not published.
