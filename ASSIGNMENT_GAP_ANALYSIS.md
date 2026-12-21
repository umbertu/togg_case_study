# Assignment Gap Analysis

This document evaluates [20240801_Togg_TruX_Technical_TestAssignment_AOSP_Android_Platform_Engineer_v1.0 2.pdf](20240801_Togg_TruX_Technical_TestAssignment_AOSP_Android_Platform_Engineer_v1.0%202.pdf) against the repository.

## Deliverable status

| PDF requirement | Repository evidence | Status | Remaining acceptance gate |
| --- | --- | --- | --- |
| 1. Customized AOSP/AAOS with launcher and SystemUI | TruXLauncher and native CarSystemUI seat layout included in a successful Cloud product/image build | Source implemented; runtime pending | Boot integrated image, verify persistent HOME, native seat controls and core SystemUI workflows |
| 2. System app active at boot | Platform-signed BootAgent included in product; earlier writable-overlay locked-boot foreground test passed | Source implemented; runtime pending | Verify locked boot, notification and restart in a clean source-built image |
| 3. VHAL integration | Provider compiled into AIDL emulator service; live ADB speed and gear accepted; negative speed rejected with project-specific error and previous value retained | Native runtime verified; app callbacks pending | Confirm speed reaches CarService/app and subscriptions behave correctly |
| 4. Android app consuming VHAL | Monitor builds against Android 16 boot-classpath API and defaults to live data; explicit-serial ADB speed/gear tool added | Source implemented; runtime pending | Demonstrate live provider reads and test unavailable/error/disconnect/reconnect behavior |
| 5. Repository documentation | README, integration guide, handoff, presentation and tests are published; user confirmed visual asset redistribution rights | Implemented locally | Record exact pinned manifest/build evidence and email the repository link and submission summary |

The user reports the GCP checkout at `~/aosp16`, initialized from
`android16-release`, with lunch target `sdk_car_x86_64-aosp_current-userdebug`.
The generated SDK image ZIP is present locally and boots with fingerprint
`Android/sdk_car_x86_64/emulator_car64_x86_64:16/BP2A.250605.031.A2/eng.umutbe:userdebug/test-keys`.
The earlier locally booted archive is a stock target image with runtime overlay
tests. The Cloud source tree now builds an integrated TruX product, native
CarSystemUI and the AIDL VHAL provider successfully, and generated an integrated
ZIP. Clean-image runtime validation and the pinned `repo manifest -r` output are
still pending; see `docs/AAOS_HANDOFF.md` for build logs and acceptance boundaries.

The reported build workaround removed the `opensourcerequest` entry from
`external/conscrypt/apex/Android.bp`. Resolve the missing license module or
restore the correct license metadata before distributing the image.

## General guidance

- Keep it simple: implemented with standalone modules and explicit source boundaries.
- Framework usage: Android, Kotlin, C++, Python, Gradle, Soong/Make guidance, and Android Car APIs are used.
- Code quality: modules are separated and contracts are documented.
- Unit tests: Python and Android test suites are present.
- Build/run/test documentation: README and integration guides provide commands.
- Rebuildability: standalone app and Python/VHAL contract are locally rebuildable.

## Explicit open platform points

### Custom AAOS image and UI

- [x] Obtain or provide the target AOSP/AAOS source checkout and lunch target.
- [x] Add launcher and boot modules to the product package list.
- [x] Platform-sign and place the launcher/boot app in the product build.
- [x] Compile native CarSystemUI seat resources into the target; runtime preservation checks remain below.
- [ ] Build and boot a reproducible custom image.
- [ ] Verify launch, reboot, day-one recovery and fallback behavior.
- [x] Boot the user-provided `sdk_car_x86_64` image locally and confirm its build fingerprint.
- [x] Verify TruXLauncher can resolve as HOME at runtime on a writable test overlay.
- [ ] Configure TruXLauncher as product default HOME; runtime selection reverted to FallbackHome after reboot.
- [ ] Verify native CarSystemUI controls and core workflows in the clean integrated image.

### Boot agent

- [ ] Verify locked boot and direct boot behavior.
- [ ] Confirm the foreground service notification and special-use permissions in a source-built image.
- [ ] Verify restart after reboot and service exception recovery.
- [x] On the writable test overlay, observe BootAgent start from `LOCKED_BOOT_COMPLETED` and run foreground for users 0 and 10.
- [ ] Repeat boot/notification/restart validation with BootAgent included in the actual product image.

### VHAL

- [x] Choose the target Vehicle service transport: AIDL.
- [x] Reuse standard speed property registration in the target Vehicle service.
- [x] Compile into the existing emulator service, reusing its transport, VINTF and SELinux declarations.
- [x] Route QEMU and ADB test speed writes to the project provider in m/s.
- [ ] Exercise available, unavailable, error, disconnect and reconnect callbacks.
- [ ] Prove the monitor reads the custom provider rather than stock emulator VHAL.

### Vehicle monitor

- [x] Implement the speed gauge and ECO/NORMAL/SPORT mode controls.
- [x] Add alternating left/right turn indicators with a 5-second side change.
- [x] Remove the +/- speed controls from the dashboard surface.
- [x] Place battery/range/direction/arrival/energy components in separate screen bands.
- [x] Place the route origin/destination/progress strip at the bottom of the map area.
- [ ] Run live VHAL property validation on a custom image.
- [ ] Replace or label the displayed map, route, battery and camera scenes as simulations until backed by production services.
- [ ] Confirm live distance, battery and range semantics against actual vehicle properties.
- [ ] Verify permission denial and CarPropertyManager error recovery.

### Visual and documentation boundaries

- [ ] Replace low-resolution or supplied reference camera crops with approved production assets.
- [ ] Replace the static map photo with a licensed/live navigation source if live navigation is required.
- [ ] Confirm the Togg logo and map/vehicle photography redistribution rights.
- [ ] Mark simulation/illustration values clearly in any public or production build.
- [ ] Define battery, range, arrival, distance and energy units with real-vehicle calibration values.
- [ ] Document target-specific UI viewport and system-bar safe-area behavior.

### Repository publication

- [x] Publish the repository on GitHub.
- [x] Confirm redistributable rights for map, vehicle, camera and Togg assets with the user.
- [ ] Attach exact source revision, build logs, image fingerprints and screenshots.
- [ ] Send the repository link and submission summary.

## Verification commands

```powershell
.\.venv\Scripts\python.exe -m pytest -q
.\android\vehicle-signal-monitor\gradlew.bat -p .\android\vehicle-signal-monitor assembleDebug
.\android\vehicle-signal-monitor\gradlew.bat -p .\android\vehicle-signal-monitor testDebugUnitTest
.\android\vehicle-signal-monitor\gradlew.bat -p .\android\vehicle-signal-monitor installDebug
adb shell am start -n com.togg.trux.vehicle/.MainActivity
```

Platform evidence must include clean build logs, image fingerprint, package resolution, boot-agent dumpsys, VHAL property reads and screenshots for launcher/SystemUI/boot/app workflows.
