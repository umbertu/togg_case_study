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
)
from vhal.adb_simulator import AdbVehiclePublisher


def test_initial_snapshot():
    simulator = VehicleSimulator()
    snapshot = simulator.snapshot()

    assert snapshot.property_id == VEHICLE_SPEED_PROPERTY
    assert snapshot.value == 0.0
    assert snapshot.status == "available"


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
def test_invalid_speed_is_rejected(speed):
    simulator = VehicleSimulator()

    with pytest.raises(ValueError):
        simulator.set_speed(speed)


@pytest.mark.parametrize("speed", [-1.0, 301.0, float("inf"), float("nan")])
def test_invalid_initial_speed_is_rejected(speed):
    with pytest.raises(ValueError):
        VehicleSimulator(speed)


def test_stop_sets_speed_to_zero():
    simulator = VehicleSimulator(88.0)

    assert simulator.stop().value == 0.0


def test_ev_charge_and_range_share_the_same_remaining_energy():
    state = EVSimulator(battery_percent=80).snapshot()

    assert state.energy_kwh == pytest.approx(70.8)
    assert state.battery_percent == pytest.approx(80)
    assert state.range_km == pytest.approx(354)
    assert state.gear == "P"


def test_ev_drive_integrates_distance_and_consumed_energy():
    simulator = EVSimulator(idle_power_kw=0)
    simulator.set_speed(60)
    state = simulator.advance(3600)

    assert state.distance_km == pytest.approx(60)
    assert state.energy_kwh == pytest.approx(76.5)
    assert state.range_km == pytest.approx(382.5)
    assert state.gear == "D"
    assert simulator.set_speed(20).speed_kmh == 20
    assert simulator.set_speed(0).gear == "P"


def test_ev_idle_consumes_energy_without_adding_distance():
    state = EVSimulator(idle_power_kw=0.8).advance(3600)

    assert state.distance_km == 0
    assert state.energy_kwh == pytest.approx(87.7)


def test_ev_empty_battery_stops_and_does_not_add_unpowered_distance():
    simulator = EVSimulator(capacity_kwh=1, idle_power_kw=0)
    simulator.set_speed(100)
    state = simulator.advance(3600)

    assert state.energy_kwh == 0
    assert state.range_km == 0
    assert state.distance_km == pytest.approx(5)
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
def test_ev_rejects_invalid_configuration(arguments):
    with pytest.raises(ValueError):
        EVSimulator(**arguments)


@pytest.mark.parametrize("seconds", [-1, float("nan"), float("inf"), 86401])
def test_ev_rejects_invalid_time_steps(seconds):
    with pytest.raises(ValueError):
        EVSimulator().advance(seconds)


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
    assert "--set 0x11600308 -a 0 -f 354000" in writes[0]
    assert "--set 0x11600207 -a 0 -f 10" in writes[0]
    assert "--set 0x11400400 -a 0 -i 8" in writes[0]
    assert any("force-stop" in arguments for arguments in fake_adb)


def test_adb_updates_keep_capacity_static_and_inspection_is_explicit(fake_adb):
    publisher = AdbVehiclePublisher("emulator-5580")
    publisher.connect()
    publisher.publish(EVSimulator().set_speed(50), display_inspection=True)

    command = fake_adb[-1][-1]
    assert command.count("--set") == 4
    assert "0x11600106" not in command
    assert "--set 0x11400400 -a 0 -i 4" in command


def test_adb_publisher_refuses_physical_serial_before_any_adb_call(fake_adb):
    with pytest.raises(ValueError, match="physical devices"):
        AdbVehiclePublisher("physical-device")
    assert fake_adb == []


def test_adb_publisher_checks_target_identity_before_root(monkeypatch):
    calls = []

    def run(arguments, **options):
        calls.append(arguments)
        return subprocess.CompletedProcess(arguments, 0, "0", "")

    monkeypatch.setattr("vhal.adb_simulator.subprocess.run", run)
    with pytest.raises(RuntimeError, match="not an Android emulator"):
        AdbVehiclePublisher("emulator-5580").connect(root=True)
    assert not any("root" in arguments for arguments in calls)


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


def test_adb_publisher_validates_state_before_any_write(fake_adb):
    publisher = AdbVehiclePublisher("emulator-5580")
    publisher.connect()
    count = len(fake_adb)
    invalid = replace(EVSimulator().snapshot(), energy_kwh=float("nan"))
    with pytest.raises(ValueError, match="Invalid EV state"):
        publisher.publish(invalid)
    assert len(fake_adb) == count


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
def test_headless_simulator_validates_before_connecting(fake_adb, monkeypatch, arguments):
    from simulate_vhal import main

    monkeypatch.setattr(sys, "argv", [
        "simulate_vhal.py", "--serial", "emulator-5580", "--headless", *arguments,
    ])
    with pytest.raises(SystemExit) as result:
        main()
    assert result.value.code == 1
    assert fake_adb == []
