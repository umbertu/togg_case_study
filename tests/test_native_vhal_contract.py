from pathlib import Path

import pytest

pytestmark = pytest.mark.contract


ROOT = Path(__file__).resolve().parents[1]
VHAL = ROOT / "platform" / "vhal"


def test_native_provider_has_target_adapter_and_soong_library():
    adapter = (VHAL / "VehicleHalAdapter.h").read_text()
    implementation = (VHAL / "VehicleHalAdapter.cpp").read_text()
    android_bp = (VHAL / "Android.bp").read_text()

    assert "enum class VehicleHalStatus" in adapter
    assert "readVehicleSpeed" in adapter
    assert "publishTo" in adapter
    assert "VehicleHalStatus::Unavailable" in implementation
    assert 'name: "libTruXVehiclePropertyProvider"' in android_bp
    assert '"VehiclePropertyProvider.cpp"' in android_bp


def test_native_provider_declares_vehicle_speed_property():
    provider = (VHAL / "VehiclePropertyProvider.h").read_text()

    assert '"VehiclePropertyMap.h"' in provider
    assert "setVehicleSpeed" in provider
    assert "subscribe" in provider


def test_native_provider_validates_and_notifies():
    source = (VHAL / "VehiclePropertyProvider.cpp").read_text()

    assert "isValidVehicleSpeed(speedMps)" in source
    assert "speedMps_ = speedMps" in source
    assert "listener(snapshot)" in source
    assert "std::lock_guard<std::mutex> lock(mutex_)" in source


def test_native_property_unit_is_meters_per_second():
    header = (VHAL / "VehiclePropertyMap.h").read_text()

    assert "kMaximumSpeedMps" in header
    assert "83.333333f" in header
    assert "vehicleSpeedToKmh" in header
    assert "std::isfinite(speedMps)" in header
