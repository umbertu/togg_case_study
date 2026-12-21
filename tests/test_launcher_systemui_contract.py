from pathlib import Path
import runpy
import xml.etree.ElementTree as ET

import pytest


ROOT = Path(__file__).resolve().parents[1]
ANDROID = ROOT / "android"
LAUNCHER = ANDROID / "custom-launcher"
SYSTEMUI = ANDROID / "custom-systemui"


@pytest.mark.contract
def test_launcher_declares_home_default_and_car_dock():
    manifest = (LAUNCHER / "AndroidManifest.xml").read_text()

    assert 'android.intent.category.HOME' in manifest
    assert 'android.intent.category.DEFAULT' in manifest
    assert 'android.intent.category.CAR_DOCK' in manifest
    assert 'Theme.DeviceDefault.NoActionBar' in manifest


@pytest.mark.contract
def test_launcher_build_replaces_stock_launchers():
    build = (LAUNCHER / "Android.bp").read_text()

    assert 'name: "TruXLauncher"' in build
    assert 'overrides: ["Launcher3", "CarLauncher"]' in build


@pytest.mark.contract
def test_launcher_has_vehicle_monitor_entry():
    activity = (LAUNCHER / "TruXLauncherActivity.kt").read_text()
    policy = (LAUNCHER / "LauncherPolicy.kt").read_text()

    assert 'com.togg.trux.vehicle' in policy
    assert 'LauncherPolicy.VEHICLE_MONITOR_PACKAGE' in activity
    assert 'Vehicle Monitor' in activity
    assert 'fitsSystemWindows = true' in activity
    assert 'showAppChooser()' in activity
    assert 'queryIntentActivities' in activity
    assert 'ACTION_ALL_APPS' not in activity
    assert 'android.intent.category.LAUNCHER' in (LAUNCHER / "AndroidManifest.xml").read_text()


@pytest.mark.contract
def test_systemui_is_an_aosp_module_and_has_source():
    build = (SYSTEMUI / "Android.bp").read_text()
    activity = (SYSTEMUI / "TruXSystemUIActivity.kt").read_text()

    assert 'name: "TruXSystemUI"' in build
    assert 'privileged: true' in build
    assert 'TruX SystemUI' in activity


@pytest.mark.contract
def test_target_overlay_requests_trux_systemui():
    overlay = (SYSTEMUI / "SystemUIOverlay.mk").read_text()

    assert "DEVICE_PACKAGE_OVERLAYS += vendor/trux/overlay" in overlay
    assert "PRODUCT_PACKAGES += TruXSystemUI" not in overlay
    assert "overrides:" not in (SYSTEMUI / "Android.bp").read_text()


@pytest.mark.contract
def test_car_service_overlay_disables_only_sample_user_notice():
    configuration = SYSTEMUI / "overlay/packages/services/Car/service/res/values/config.xml"
    resources = ET.parse(configuration).getroot()
    notice = resources.find("string[@name='config_userNoticeUiService']")

    assert resources.tag == "resources"
    assert len(resources) == 1
    assert notice is not None
    assert notice.text in (None, "")


@pytest.mark.contract
def test_native_seat_group_registers_hvac_on_controller_lifecycle():
    controller = (SYSTEMUI / "TruXSeatControlsController.java").read_text()
    view = (SYSTEMUI / "TruXSeatControlsView.java").read_text()
    binding = (ROOT / "docs/aosp16-systemui-seat-controller.patch").read_text()

    assert "mHvacController.registerHvacViews(mView)" in controller
    assert "mHvacController.unregisterViews(mView)" in controller
    assert "@AssistedFactory" in controller
    assert "implements CarSystemBarElement" in view
    assert "return TruXSeatControlsController.class" in view
    assert "@ClassKey(TruXSeatControlsController.class)" in binding


@pytest.mark.integration
def test_native_seat_overlay_preserves_dock_and_binds_vhal_areas(tmp_path):
    generator = runpy.run_path(str(SYSTEMUI / "integrate_seat_controls.py"))
    android = generator["ANDROID"]
    systemui = generator["SYSTEMUI"]
    source = tmp_path / "source.xml"
    output = tmp_path / "overlay.xml"
    source.write_text('''<com.android.systemui.car.systembar.CarSystemBarView
        xmlns:android="http://schemas.android.com/apk/res/android">
        <LinearLayout android:id="@+id/nav_buttons">
            <com.android.systemui.car.hvac.TemperatureControlView android:id="@+id/driver_hvac" />
            <com.android.car.docklib.view.DockView android:id="@+id/dock" />
            <com.android.systemui.car.hvac.TemperatureControlView android:id="@+id/passenger_hvac" />
        </LinearLayout>
        <LinearLayout android:id="@+id/lock_screen_nav_buttons" />
        <LinearLayout android:id="@+id/occlusion_buttons" />
    </com.android.systemui.car.systembar.CarSystemBarView>''')
    generator["build_overlay"](source, output)
    root = ET.parse(output).getroot()
    identifiers = {element.get(f"{{{android}}}id") for element in root.iter()}
    assert {"@+id/dock", "@+id/driver_hvac", "@+id/passenger_hvac", "@+id/lock_screen_nav_buttons", "@+id/occlusion_buttons"} <= identifiers
    seats = [element for element in root.iter() if element.tag.endswith("SeatTemperatureLevelButton")]
    assert [element.get(f"{{{systemui}}}hvacAreaId") for element in seats] == ["1", "16", "4", "64"]
    assert all(element.get(f"{{{systemui}}}seatTemperatureType") == "heating" for element in seats)
    groups = root.findall(".//com.android.systemui.car.hvac.TruXSeatControlsView")
    assert len(groups) == 2
    assert root.get(f"{{{android}}}background") == "#171C1F"
    assert "SeatTemperatureLevelButton" not in source.read_text()


@pytest.mark.integration
def test_native_seat_overlay_rejects_unknown_layout(tmp_path):
    generator = runpy.run_path(str(SYSTEMUI / "integrate_seat_controls.py"))
    source = tmp_path / "source.xml"
    source.write_text("<FrameLayout />")
    output = tmp_path / "overlay.xml"
    with pytest.raises(ValueError, match="CarSystemBarView"):
        generator["build_overlay"](source, output)
    assert not output.exists()
