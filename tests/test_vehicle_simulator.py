import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "platform"))

from vhal.vehicle_simulator import VEHICLE_SPEED_PROPERTY, VehicleSimulator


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
