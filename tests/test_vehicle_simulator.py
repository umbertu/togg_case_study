import sys
import subprocess
from dataclasses import replace
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "platform"))

from vhal.vehicle_simulator import (
    EVSimulator,
    VEHICLE_SPEED_PROPERTY,
    VehicleSimulator,
    automatic_speed_at,
    cruise_power_kw,
)
from vhal.adb_simulator import AdbVehiclePublisher


@pytest.mark.unit
def test_initial_snapshot():
    simulator = VehicleSimulator()
    snapshot = simulator.snapshot()

    assert snapshot.property_id == VEHICLE_SPEED_PROPERTY
    assert snapshot.value == 0.0
    assert snapshot.status == "available"


@pytest.mark.unit
def test_set_speed_notifies_subscribers_once_per_change():
    simulator = VehicleSimulator()
    updates = []
    unsubscribe = simulator.subscribe(updates.append)

    result = simulator.set_speed(42.5)

    assert result.value == 42.5
    assert updates == [result]
    unsubscribe()
    simulator.set_speed(50.0)
    assert len(updates) == 1


@pytest.mark.parametrize("speed", [-1.0, 301.0, float("inf"), float("nan")])
@pytest.mark.unit
def test_invalid_speed_is_rejected(speed):
    simulator = VehicleSimulator(42.0)
    notifications = []
    simulator.subscribe(notifications.append)

    with pytest.raises(ValueError):
        simulator.set_speed(speed)
    assert simulator.snapshot().value == 42.0
    assert notifications == []


@pytest.mark.parametrize("speed", [-1.0, 301.0, float("inf"), float("nan")])
@pytest.mark.unit
def test_invalid_initial_speed_is_rejected(speed):
    with pytest.raises(ValueError):
        VehicleSimulator(speed)


@pytest.mark.unit
def test_stop_sets_speed_to_zero():
    simulator = VehicleSimulator(88.0)

    assert simulator.stop().value == 0.0


@pytest.mark.unit
def test_ev_charge_and_range_share_the_same_remaining_energy():
    state = EVSimulator(battery_percent=80).snapshot()

    assert state.energy_kwh == pytest.approx(70.8)
    assert state.battery_percent == pytest.approx(80)
    assert state.range_km == pytest.approx(70.8 / (20 + 0.8 / 90 * 100) * 100)
    assert state.gear == "P"


@pytest.mark.unit
def test_ev_drive_integrates_distance_and_consumed_energy():
    simulator = EVSimulator(idle_power_kw=0)
    simulator.set_speed(60)
    state = simulator.advance(3600)

    assert state.distance_km == pytest.approx(60)
    assert state.energy_kwh == pytest.approx(80.5)
    assert state.range_km == pytest.approx(603.75)
    assert state.gear == "D"
    assert simulator.set_speed(20).speed_kmh == 20
    assert simulator.set_speed(0).gear == "P"


@pytest.mark.unit
def test_ev_idle_consumes_energy_without_adding_distance():
    state = EVSimulator(idle_power_kw=0.8).advance(3600)

    assert state.distance_km == 0
    assert state.energy_kwh == pytest.approx(87.7)


@pytest.mark.unit
def test_ev_empty_battery_stops_and_does_not_add_unpowered_distance():
    simulator = EVSimulator(capacity_kwh=1, idle_power_kw=0)
    simulator.set_speed(100)
    state = simulator.advance(3600)

    assert state.energy_kwh == 0
    assert state.range_km == 0
    assert state.distance_km == pytest.approx(100 / cruise_power_kw(100, 20, 0))
    assert state.speed_kmh == 0
    assert state.gear == "P"
    with pytest.raises(ValueError, match="empty battery"):
        simulator.set_speed(10)


@pytest.mark.parametrize("arguments", [
    {"capacity_kwh": 0},
    {"battery_percent": 101},
    {"consumption_kwh_per_100km": 0},
    {"idle_power_kw": -1},
    {"battery_percent": float("nan")},
    {"capacity_kwh": float("inf")},
])
@pytest.mark.unit
def test_ev_rejects_invalid_configuration(arguments):
    with pytest.raises(ValueError):
        EVSimulator(**arguments)


@pytest.mark.parametrize("seconds", [-1, float("nan"), float("inf"), 86401])
@pytest.mark.unit
def test_ev_rejects_invalid_time_steps(seconds):
    with pytest.raises(ValueError):
        EVSimulator().advance(seconds)


@pytest.mark.unit
def test_automatic_profile_accelerates_and_decelerates_repeatedly():
    assert automatic_speed_at(0) == 0
    assert automatic_speed_at(10) == 30
    assert automatic_speed_at(25) == 70
    assert automatic_speed_at(40) == 45
    assert automatic_speed_at(55) == 0
    assert automatic_speed_at(70) == 30


@pytest.fixture
def fake_adb(monkeypatch):
    calls = []

    def run(arguments, **options):
        calls.append(arguments)
        if "getprop" in arguments:
            output = "1"
        elif "service" in arguments:
            output = f"Service {arguments[-1]}: found"
        elif arguments[-2:] == ["id", "-u"]:
            output = "0"
        elif "--getWithArg" in arguments:
            output = "VehiclePropValue{floatValues: [88500.000000]}"
        elif arguments[-1].count("--set"):
            output = "Set property: accepted\n" * arguments[-1].count("--set")
        else:
            output = ""
        return subprocess.CompletedProcess(arguments, 0, output, "")

    monkeypatch.setattr("vhal.adb_simulator.subprocess.run", run)
    return calls


@pytest.mark.unit
def test_adb_publisher_converts_units_and_preserves_static_capacity(fake_adb):
    publisher = AdbVehiclePublisher("emulator-5580")
    publisher.connect(root=True)
    simulator = EVSimulator(battery_percent=80)
    state = simulator.set_speed(36)
    publisher.initialize(state)

    writes = [arguments[-1] for arguments in fake_adb if "--set" in arguments[-1]]
    assert len(writes) == 1
    assert publisher.capacity_kwh == 88.5
    assert "0x11600106" not in writes[0]
    assert "--set 0x11600309 -a 0 -f 70800" in writes[0]
    assert f"--set 0x11600308 -a 0 -f {state.range_km * 1000:.9g}" in writes[0]
    assert "--set 0x1160030c -a 0 -f -4371200" in writes[0]
    assert "--set 0x11600207 -a 0 -f 10" in writes[0]
    assert "--set 0x11400400 -a 0 -i 8" in writes[0]
    assert any("force-stop" in arguments for arguments in fake_adb)


@pytest.mark.unit
def test_adb_updates_keep_capacity_static_and_inspection_is_explicit(fake_adb):
    publisher = AdbVehiclePublisher("emulator-5580")
    publisher.connect()
    publisher.publish(EVSimulator().set_speed(50), display_inspection=True)

    command = fake_adb[-1][-1]
    assert command.count("--set") == 5
    assert "0x11600106" not in command
    assert "--set 0x11400400 -a 0 -i 4" in command


@pytest.mark.unit
def test_adb_publisher_refuses_physical_serial_before_any_adb_call(fake_adb):
    with pytest.raises(ValueError, match="physical devices"):
        AdbVehiclePublisher("physical-device")
    assert fake_adb == []


@pytest.mark.unit
def test_faster_cruise_raises_power_consumption_and_reduces_range():
    simulator = EVSimulator(battery_percent=80)
    low = simulator.set_speed(60)
    high = simulator.set_speed(160)

    assert low.power_kw == pytest.approx(8.8)
    assert low.current_consumption == pytest.approx(14.6666667)
    assert high.power_kw == pytest.approx(74.2814815)
    assert high.current_consumption == pytest.approx(46.4259259)
    assert high.range_km < low.range_km
    assert simulator.set_speed(0).current_consumption is None


@pytest.mark.unit
def test_adb_publisher_checks_target_identity_before_root(monkeypatch):
    calls = []

    def run(arguments, **options):
        calls.append(arguments)
        return subprocess.CompletedProcess(arguments, 0, "0", "")

    monkeypatch.setattr("vhal.adb_simulator.subprocess.run", run)
    with pytest.raises(RuntimeError, match="not an Android emulator"):
        AdbVehiclePublisher("emulator-5580").connect(root=True)
    assert not any("root" in arguments for arguments in calls)


@pytest.mark.unit
def test_adb_publisher_rejects_text_errors_even_with_zero_exit(fake_adb, monkeypatch):
    publisher = AdbVehiclePublisher("emulator-5580")
    publisher.connect()
    monkeypatch.setattr(
        "vhal.adb_simulator.subprocess.run",
        lambda arguments, **options: subprocess.CompletedProcess(
            arguments, 0, "failed to set property: INVALID_ARG", ""
        ),
    )
    with pytest.raises(RuntimeError, match="VHAL rejected"):
        publisher.publish(EVSimulator().snapshot())


@pytest.mark.unit
def test_adb_publisher_validates_state_before_any_write(fake_adb):
    publisher = AdbVehiclePublisher("emulator-5580")
    publisher.connect()
    count = len(fake_adb)
    invalid = replace(EVSimulator().snapshot(), energy_kwh=float("nan"))
    with pytest.raises(ValueError, match="Invalid EV state"):
        publisher.publish(invalid)
    assert len(fake_adb) == count


@pytest.mark.unit
def test_adb_publisher_refuses_to_change_static_capacity(fake_adb):
    publisher = AdbVehiclePublisher("emulator-5580")
    publisher.connect()
    count = len(fake_adb)
    with pytest.raises(ValueError, match="capacity is static"):
        publisher.initialize(EVSimulator(capacity_kwh=150).snapshot())
    assert len(fake_adb) == count


@pytest.mark.parametrize("arguments", [
    ["--speed", "nan"],
    ["--speed", "-1"],
    ["--advance-seconds", "-1"],
    ["--run-for-seconds", "nan"],
    ["--run-for-seconds", "0"],
])
@pytest.mark.integration
def test_headless_simulator_validates_before_connecting(fake_adb, monkeypatch, arguments):
    from simulate_vhal import main

    monkeypatch.setattr(sys, "argv", [
        "simulate_vhal.py", "--serial", "emulator-5580", "--headless", *arguments,
    ])
    with pytest.raises(SystemExit) as result:
        main()
    assert result.value.code == 1
    assert fake_adb == []


@pytest.mark.unit
def test_observer_changes_apply_to_the_next_notification_snapshot():
    simulator = VehicleSimulator()
    events = []

    def first(value):
        assert simulator.snapshot() == value
        events.append(("first", value.value))
        unsubscribe_first()
        simulator.subscribe(lambda update: events.append(("new", update.value)))

    unsubscribe_first = simulator.subscribe(first)
    simulator.subscribe(lambda value: events.append(("second", value.value)))
    simulator.set_speed(30)
    simulator.set_speed(40)

    assert events == [("first", 30), ("second", 30), ("second", 40), ("new", 40)]


@pytest.mark.unit
def test_zero_duration_does_not_consume_energy_or_add_distance():
    simulator = EVSimulator(battery_percent=60)
    simulator.set_speed(90)
    before = simulator.snapshot()

    assert simulator.advance(0) == before


@pytest.mark.unit
def test_automatic_profile_rejects_nonfinite_and_negative_time():
    for seconds in (-1, float("nan"), float("inf")):
        with pytest.raises(ValueError):
            automatic_speed_at(seconds)


@pytest.mark.unit
def test_adb_publisher_stops_before_property_access_when_root_is_denied(monkeypatch):
    calls = []

    def run(arguments, **options):
        calls.append(arguments)
        output = "2000" if arguments[-2:] == ["id", "-u"] else "1"
        return subprocess.CompletedProcess(arguments, 0, output, "")

    monkeypatch.setattr("vhal.adb_simulator.subprocess.run", run)
    publisher = AdbVehiclePublisher("emulator-5580")
    with pytest.raises(RuntimeError, match="ADB root requires"):
        publisher.connect(root=True)
    assert publisher.connected is False
    assert not any("dumpsys" in arguments for arguments in calls)


@pytest.mark.unit
def test_adb_publisher_refuses_missing_vehicle_service(monkeypatch):
    calls = []

    def run(arguments, **options):
        calls.append(arguments)
        output = "1" if "getprop" in arguments else "Service vehicle: not found"
        return subprocess.CompletedProcess(arguments, 0, output, "")

    monkeypatch.setattr("vhal.adb_simulator.subprocess.run", run)
    publisher = AdbVehiclePublisher("emulator-5580")
    with pytest.raises(RuntimeError, match="Vehicle service is not available"):
        publisher.connect()
    assert publisher.connected is False
    assert not any("--getWithArg" in arguments for arguments in calls)


@pytest.mark.unit
@pytest.mark.parametrize("capacity", ["floatValues: []", "floatValues: [nan]", "floatValues: [0]"])
def test_adb_publisher_refuses_unusable_target_capacity(monkeypatch, capacity):
    calls = []

    def run(arguments, **options):
        calls.append(arguments)
        if "getprop" in arguments:
            output = "1"
        elif "service" in arguments:
            output = f"Service {arguments[-1]}: found"
        else:
            output = capacity
        return subprocess.CompletedProcess(arguments, 0, output, "")

    monkeypatch.setattr("vhal.adb_simulator.subprocess.run", run)
    publisher = AdbVehiclePublisher("emulator-5580")
    with pytest.raises(RuntimeError, match="capacity"):
        publisher.connect()
    assert publisher.connected is False
    assert not any("--set" in arguments[-1] for arguments in calls)


@pytest.mark.unit
def test_adb_publisher_rejects_partial_batch_acknowledgement(fake_adb, monkeypatch):
    publisher = AdbVehiclePublisher("emulator-5580")
    publisher.connect()
    monkeypatch.setattr(
        "vhal.adb_simulator.subprocess.run",
        lambda arguments, **options: subprocess.CompletedProcess(
            arguments, 0, "Set property: accepted\n" * 4, ""
        ),
    )
    with pytest.raises(RuntimeError, match="VHAL rejected"):
        publisher.publish(EVSimulator().snapshot())


@pytest.mark.unit
def test_adb_subprocess_failure_is_not_treated_as_success(fake_adb, monkeypatch):
    publisher = AdbVehiclePublisher("emulator-5580")
    publisher.connect()
    monkeypatch.setattr(
        "vhal.adb_simulator.subprocess.run",
        lambda arguments, **options: subprocess.CompletedProcess(arguments, 1, "", "device offline"),
    )
    with pytest.raises(RuntimeError, match="device offline"):
        publisher.publish(EVSimulator().snapshot())


@pytest.mark.unit
def test_adb_timeout_propagates_as_a_failed_publication(fake_adb, monkeypatch):
    publisher = AdbVehiclePublisher("emulator-5580")
    publisher.connect()

    def timed_out(arguments, **options):
        raise subprocess.TimeoutExpired(arguments, options["timeout"])

    monkeypatch.setattr("vhal.adb_simulator.subprocess.run", timed_out)
    with pytest.raises(subprocess.TimeoutExpired):
        publisher.publish(EVSimulator().snapshot())


@pytest.mark.unit
def test_disconnected_publisher_never_writes_or_reads_a_device(fake_adb):
    publisher = AdbVehiclePublisher("emulator-5580")
    with pytest.raises(RuntimeError, match="Connect"):
        publisher.publish(EVSimulator().snapshot())
    with pytest.raises(RuntimeError, match="Connect"):
        publisher.readback()
    assert fake_adb == []


@pytest.mark.integration
def test_headless_command_runs_model_publisher_and_report_together(fake_adb, monkeypatch, tmp_path):
    import json
    from simulate_vhal import main

    output = tmp_path / "run.json"
    monkeypatch.setattr(sys, "argv", [
        "simulate_vhal.py", "--serial", "emulator-5580", "--headless",
        "--speed", "60", "--advance-seconds", "3600", "--display-inspection",
        "--report", str(output),
    ])
    main()
    report = json.loads(output.read_text(encoding="utf-8"))

    assert report["serial"] == "emulator-5580"
    assert report["displayInspection"] is True
    assert report["model"]["capacity_kwh"] == 88.5
    assert report["model"]["energy_kwh"] == pytest.approx(62.0)
    assert report["model"]["distance_km"] == pytest.approx(60)
    assert report["model"]["power_kw"] == pytest.approx(8.8)
    writes = [arguments[-1] for arguments in fake_adb if "--set" in arguments[-1]]
    assert len(writes) == 2
    assert "--set 0x1160030c -a 0 -f -8800000" in writes[-1]


@pytest.mark.integration
def test_headless_transport_failure_does_not_create_success_report(monkeypatch, tmp_path, capsys):
    from simulate_vhal import main

    output = tmp_path / "run.json"
    monkeypatch.setattr(sys, "argv", [
        "simulate_vhal.py", "--serial", "emulator-5580", "--headless", "--report", str(output),
    ])
    monkeypatch.setattr(
        "vhal.adb_simulator.subprocess.run",
        lambda arguments, **options: subprocess.CompletedProcess(arguments, 1, "", "device offline"),
    )
    with pytest.raises(SystemExit) as result:
        main()
    assert result.value.code == 1
    assert "device offline" in capsys.readouterr().err
    assert not output.exists()
