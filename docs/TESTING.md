# Test Classification

Tests are classified by what they execute, not by whether their names contain
"unit" or "contract". Every collected Python test has exactly one primary
marker. `pytest.ini` registers the categories and enables strict marker/config
validation; `tests/conftest.py` rejects missing or conflicting categories.

## Verified Matrix

| Category | Cases | What actually runs | Device needed |
| --- | ---: | --- | --- |
| Python `unit` | 46 | Speed/EV model behavior, state preservation, observer notifications, range/energy math, automatic profile and isolated ADB publisher behavior with subprocess mocked | No |
| Kotlin/JVM unit | 12 | Compiled `TripEnergyEstimator` and trip accumulator: cruise power, arrival charge, warm-up, trapezoidal average, reset, invalid data and regenerative power | No |
| C++ host unit | 6 | Compiled real provider/adapter with GoogleTest: boundaries, rejection without mutation/notification, callback re-entry, adapter reads and concurrent writes | Linux C++ compiler and existing AOSP GoogleTest sources; no emulator |
| Python `integration` | 15 | CLI + model + publisher + JSON report with ADB mocked; real XML generation using temporary files; pytest category-policy subprocess checks | No |
| Python `contract` | 44 | Source/configuration declarations, gallery links/images, build metadata, pinned manifest and recorded acceptance artifacts | No |
| Automated `e2e` | 0 | Marker reserved for a future automated device workflow; no Android instrumentation suite is currently provided | Not implemented |
| Runtime acceptance | Separate records | Real integrated AAOS boot/reboot, HOME, foreground BootAgent, native seat taps, VHAL writes/readbacks and app accessibility/screenshots | Explicit integrated emulator target |

Python total: **105 passing cases**, consisting of 46 unit + 15 integration +
44 contract cases. The 12 JVM and 6 C++ cases are separate native-language
runs, not additional pytest items. Parameterized inputs count as test cases;
these numbers are not a line-coverage percentage or a claim that every Android
platform behavior has a unit test.

The host-neutral [results snapshot](evidence/testing/classification-results.json)
was generated from the actual pytest, Gradle and GoogleTest XML reports.
It records zero failures/errors in each suite. This snapshot is evidence of
that run, not a substitute for rerunning the commands below.

## Run by Category

From the project root on Windows:

```powershell
.\.venv\Scripts\python.exe -m pytest -q -m unit
.\.venv\Scripts\python.exe -m pytest -q -m integration
.\.venv\Scripts\python.exe -m pytest -q -m contract
.\.venv\Scripts\python.exe -m pytest -q
```

To inspect membership or produce a CI-friendly report:

```powershell
.\.venv\Scripts\python.exe -m pytest --collect-only -q -m unit
.\.venv\Scripts\python.exe -m pytest -q -m unit --junitxml=evidence/test-classification/python-unit.xml
```

The default Python suite never contacts ADB or an attached physical device.
The CLI integrations mock the process boundary; they do not prove the actual
Android service or screen worked. `-m e2e` currently selects no tests and has
pytest's no-tests exit code 5; do not present it as a passing e2e gate.

### JVM Unit Tests

Use the configured Android SDK and JDK, as described in the README:

```powershell
.\android\vehicle-signal-monitor\gradlew.bat -p android\vehicle-signal-monitor testDebugUnitTest --tests com.togg.trux.vehicle.TripEnergyEstimatorTest
```

Results are under
`android/vehicle-signal-monitor/build/test-results/testDebugUnitTest`.
These are real JVM behavior tests but not instrumentation tests and do not
start CarService, install an APK or exercise the Android UI.

### C++ Provider Unit Tests

On Linux, using the existing AOSP checkout only for its GoogleTest sources:

```bash
AOSP_ROOT="$HOME/aosp16" CXX=g++ bash scripts/test_native_vhal.sh
```

An optional XML report is supported:

```bash
AOSP_ROOT="$HOME/aosp16" CXX=g++ bash scripts/test_native_vhal.sh --gtest_output=xml:/tmp/trux-native-unit-tests.xml
```

The runner compiles the repository's actual provider and adapter with C++17,
uses an isolated temporary build directory and removes it afterward. The
verified Linux run used provider source matching the AOSP-integrated copy.
These tests verify native logic on the host; they do not replace AIDL transport,
SELinux, physical vehicle, race-detector or full Android service testing.

## What Was Strengthened

- Invalid Python speed updates preserve the previous state and emit no callback.
- Observers can read state and change subscriptions during notification.
- Zero-time steps and battery depletion do not add unpowered distance.
- ADB tests cover physical-target refusal, denied root, absent service, unusable
  static capacity, malformed/partial acknowledgements, process failure and timeout.
- CLI tests execute both a successful report-producing pipeline and a failed
  transport path without creating a false success artifact.
- Classification tests launch isolated pytest processes and verify rejection
  of missing, conflicting and misspelled categories, including filtered runs.
- JVM tests cover exact arrival-energy boundaries, invalid inputs, the 100 m
  average warm-up, unchanged history after invalid samples and net regeneration.
- Compiled C++ tests cover actual provider/adapter behavior, not source strings.

## Runtime/E2E Evidence and Limits

Real emulator acceptance is documented separately in
[AAOS_ACCEPTANCE.md](AAOS_ACCEPTANCE.md) and
[VHAL_SIMULATOR.md](VHAL_SIMULATOR.md). Source inspection and loading saved
JSON/PNG evidence are `contract` checks, not new runtime or e2e executions.
The seat controls were also checked by actual taps followed by native VHAL
readback; that is emulator integration evidence, not proof of physical heating.

Remaining coverage gaps are explicit: no automated instrumented Android UI
suite, no fully automated cold-image/reboot pipeline, no coverage-percentage
gate and no real ECU/seat hardware tests. These are not silently counted as
unit tests or invented from screenshots. The assignment's core deterministic
logic has behavioral unit coverage; evaluator scoring cannot be guaranteed.