# Assignment Gap Analysis

This document evaluates [20240801_Togg_TruX_Technical_TestAssignment_AOSP_Android_Platform_Engineer_v1.0 2.pdf](20240801_Togg_TruX_Technical_TestAssignment_AOSP_Android_Platform_Engineer_v1.0%202.pdf) against the repository.

## Deliverable status

| PDF requirement | Repository evidence | Status | Remaining acceptance gate |
| --- | --- | --- | --- |
| 1. Customized AOSP/AAOS with launcher and SystemUI | Launcher module, manifest, activity, SystemUI overlay generator; GCP-built Android 16 image boots locally; Launcher HOME works until reboot in a writable overlay | Partial | Add Launcher to the product/default HOME configuration; persist and verify after reboot; integrate native CarSystemUI resources; build a reproducible TruX image |
| 2. System app active at boot | Boot receiver/service APK staged in a writable system overlay; reboot logs and `dumpsys` confirm foreground start from `LOCKED_BOOT_COMPLETED` for users 0 and 10 | Partial | Integrate the app into the product with the target signing/privilege policy and verify boot behavior in a clean source-built image |
| 3. VHAL integration | Property map, C++ provider/adapter, Python simulator; CarService is present in the Android 16 image | Partial | Bind/register the project provider with the target AIDL Vehicle service, add build/VINTF/SELinux configuration, and test actual provider callbacks |
| 4. Android app consuming VHAL | Monitor APK installs and runs on the GCP-built image; Auto Drive simulation was active during visual validation | Partial | Demonstrate live reads from the Task 3 provider and test unavailable/error/disconnect/reconnect behavior |
| 5. Repository documentation | README, integration guide, handoff, presentation and tests are published; user confirmed visual asset redistribution rights | Implemented locally | Record exact pinned manifest/build evidence and email the repository link and submission summary |

The user reports the GCP checkout at `~/aosp16`, initialized from
`android16-release`, with lunch target `sdk_car_x86_64-aosp_current-userdebug`.
The generated SDK image ZIP is present locally and boots with fingerprint
`Android/sdk_car_x86_64/emulator_car64_x86_64:16/BP2A.250605.031.A2/eng.umutbe:userdebug/test-keys`.
This is a stock target image with runtime overlay tests; the repository modules
have not been integrated into the product build. The pinned `repo manifest -r`
output is still missing.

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

- [ ] Obtain or provide the target AOSP/AAOS source checkout and lunch target.
- [ ] Add launcher and boot modules to the product package list.
- [ ] Platform-sign and place the launcher/boot app according to target policy.
- [ ] Integrate native CarSystemUI overlays in `frameworks/base/packages/SystemUI`, preserving keyguard, notifications, assistant, navigation and dock behavior.
- [ ] Build and boot a reproducible custom image.
- [ ] Verify launch, reboot, day-one recovery and fallback behavior.
- [x] Boot the user-provided `sdk_car_x86_64` image locally and confirm its build fingerprint.
- [x] Verify TruXLauncher can resolve as HOME at runtime on a writable test overlay.
- [ ] Configure TruXLauncher as product default HOME; runtime selection reverted to FallbackHome after reboot.
- [ ] Integrate and verify the native CarSystemUI overlay; it is not included in the test overlay.

### Boot agent

- [ ] Verify locked boot and direct boot behavior.
- [ ] Confirm the foreground service notification and special-use permissions in a source-built image.
- [ ] Verify restart after reboot and service exception recovery.
- [x] On the writable test overlay, observe BootAgent start from `LOCKED_BOOT_COMPLETED` and run foreground for users 0 and 10.
- [ ] Repeat boot/notification/restart validation with BootAgent included in the actual product image.

### VHAL

- [ ] Choose the target Vehicle service transport: AIDL or HIDL.
- [ ] Register the property in the target property map and Vehicle service.
- [ ] Add vendor transport, VINTF, Soong/Make and SELinux declarations.
- [ ] Map a real or emulator vehicle source to property `0x11600207` in m/s.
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
