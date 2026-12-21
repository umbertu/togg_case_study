from pathlib import Path

import pytest

pytestmark = pytest.mark.contract


ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / "android" / "vehicle-signal-monitor"


def test_manifest_requests_car_speed_permission():
    manifest = (APP / "AndroidManifest.xml").read_text()

    assert 'android.car.permission.CAR_SPEED' in manifest
    assert 'android.car.permission.CAR_ENERGY' in manifest
    assert 'android.car.permission.CAR_INFO' in manifest
    assert 'android.car.permission.CAR_POWERTRAIN' in manifest
    assert 'android.permission.ACCESS_COARSE_LOCATION' in manifest
    assert 'android.permission.ACCESS_FINE_LOCATION' in manifest
    assert '<uses-library' not in manifest
    assert 'com.togg.trux.vehicle.MainActivity' not in manifest
    assert 'android:name=".MainActivity"' in manifest


def test_repository_subscribes_to_vehicle_speed_property():
    repository = (APP / "VehicleSignalRepository.kt").read_text()

    assert "0x11600207" in repository
    assert "registerCallback" in repository
    assert "unregisterCallback" in repository
    assert "onErrorEvent" in repository
    assert "GEAR_SELECTION_PROPERTY" in repository
    assert "currentGear" in repository
    assert "EV_BATTERY_LEVEL_PROPERTY" in repository
    assert "INFO_EV_BATTERY_CAPACITY_PROPERTY" in repository
    assert "RANGE_REMAINING_PROPERTY" in repository
    assert "current / it * 100f" in repository
    assert "div(1000f)" in repository


def test_repository_rejects_invalid_speed_values():
    repository = (APP / "VehicleSignalRepository.kt").read_text()

    assert "it.isFinite()" in repository
    assert "it >= 0f" in repository
    assert "it <= 83.333333f" in repository
    assert "times(3.6f)" in repository


def test_activity_waits_for_car_and_cleans_up():
    activity = (APP / "MainActivity.kt").read_text()

    assert "repository?.stop()" in activity
    assert "VehicleSignalRepository(this)" in activity
    assert "it.start()" in activity
    assert "requestPermissions(missingPermissions.toTypedArray()" in activity
    assert "dashboard.startAutomaticDrive()" not in activity
    assert "requestCurrentLocation" in activity
    assert "requestLocationUpdates(provider, 10_000L" in activity
    assert "Geocoder.GeocodeListener" in activity


def test_repository_loads_aaos_car_api_at_runtime():
    repository = (APP / "VehicleSignalRepository.kt").read_text()

    assert 'private const val CAR_CLASS = "android.car.Car"' in repository
    assert "connectToVehicleService" in repository


def test_ivi_dashboard_shows_live_signal_state_and_navigation():
    dashboard = (APP / "IviDashboardView.kt").read_text()

    assert "drawLandscapeOverview" in dashboard
    assert "drawEnergyCard" in dashboard
    assert "drawPowerMetrics" in dashboard
    assert "drawBottomControls" in dashboard
    assert "drawTurnSignalButton" in dashboard
    assert "drawRoadMapBackground" in dashboard
    assert "drawTripBanner" in dashboard
    assert "drawDriveModeSelector" in dashboard
    assert "drawIviReferenceScreen" in dashboard
    assert "SimpleDateFormat" in dashboard
    assert "speedState.speedKmh" in dashboard
    assert "drawLiveStatus" in dashboard
    assert "drawGearSelector" in dashboard
    assert '"EST. POWER"' in dashboard
    assert "beginSimulation" in dashboard
    assert "drawSpeedAdjustControls" not in dashboard
    assert "selectGear" in dashboard
    assert "drawModeControl" not in dashboard
    assert "drawAnimatedVehicle" not in dashboard
    assert "drawCarGlyph" not in dashboard
    assert "drawNavigation" not in dashboard
    assert '"DEMO"' in dashboard
    assert '"LIVE VHAL"' in dashboard
    assert '"SIGNALS"' not in dashboard
    assert '"AUTO DRIVE"' in dashboard
    assert 'MODE_SPORT -> Color.rgb(255, 48, 48)' in dashboard
    assert 'MODE_ECO -> Color.rgb(96, 255, 72)' in dashboard
    assert '"\\u00C7ankaya, Ankara"' in dashboard
    assert '"Kad\\u0131k\\u00F6y, \\u0130stanbul"' in dashboard


def test_android_bp_links_android_car():
    build = (APP / "Android.bp").read_text()

    assert 'name: "TruXVehicleMonitor"' in build
    assert 'libs: ["android.car"]' in build
    assert 'optional_uses_libs:' not in build


def test_auto_drive_cycles_modes_and_signals_every_ten_seconds():
    dashboard = (APP / "IviDashboardView.kt").read_text()
    tick = dashboard.split("private fun updateAutomaticDrive()", 1)[1].split("private fun updateGearForSpeed()", 1)[0]

    assert "ROUTE_AUTO_SWAP_SECONDS = 10f" in dashboard
    assert "simulationElapsedSeconds >= nextAutomaticRouteSwapSeconds" in tick
    assert "turnSignalSide = if (turnSignalSide == -1) 1 else -1" not in tick
    assert "MODE_NORMAL -> MODE_SPORT" in tick
    assert "MODE_SPORT -> MODE_ECO" in tick
    assert "else -> MODE_NORMAL" in tick
    assert "nextAutomaticRouteSwapSeconds += ROUTE_AUTO_SWAP_SECONDS" in tick
    assert 'TURN_SIGNAL_SWAP_MS = 10_000L' in dashboard
    assert "routeReversed = !routeReversed" not in tick
    assert "simulatedDistanceKm = 0f" not in tick
    assert "Typeface.BOLD" in dashboard
    assert "RadialGradient" not in dashboard


def test_offline_map_is_a_background_and_climate_belongs_to_systemui():
    activity = (APP / "MainActivity.kt").read_text()
    dashboard = (APP / "IviDashboardView.kt").read_text()
    manifest = (APP / "AndroidManifest.xml").read_text()
    build = (APP / "build.gradle.kts").read_text()

    assert "WindowInsets.Type.systemBars()" not in activity
    assert "GoogleMapsBackground" not in activity
    assert "com.google.android.geo.API_KEY" not in manifest
    assert "play-services-maps" not in build
    assert "PathMeasure(route, false)" in dashboard
    assert "MARMARA SEA" in dashboard
    assert "val left = 0f" in dashboard
    assert "val centerX = width / 2f" in dashboard
    assert 'drawReferenceNavigationScene' in dashboard
    assert 'listOf("APPS", "HOME", "NAVIGATION", "MEDIA", "PHONE", "CAMERAS")' not in dashboard
    assert "drawClimateBar" not in dashboard
    assert "handleClimateTouch" not in dashboard
    assert "climatePreferences" not in dashboard
    assert "SeatHeatControl" not in dashboard
    assert 'ROUTE_SWAP_WIDTH = 100f' in dashboard
    assert 'top - 4f, BORDER, 2f' in dashboard
    assert "android.permission.INTERNET" in manifest


def test_arrival_battery_and_camera_page_contract():
    dashboard = (APP / "IviDashboardView.kt").read_text()
    activity = (APP / "MainActivity.kt").read_text()
    landscape = dashboard.split("private fun drawIviReferenceScreen", 1)[1].split("private fun drawReferenceNavigationScene", 1)[0]
    route_panel = dashboard.split("private fun drawReferenceRouteHeader", 1)[1].split("private fun drawEnergyConsumptionCard", 1)[0]

    assert "TripEnergyEstimator.estimate(" in dashboard
    assert '"ARRIVAL BATTERY"' in dashboard
    assert landscape.count("drawReferenceRouteHeader(canvas, width, routeTop)") == 1
    assert "drawMapLocationDirection" not in dashboard
    assert "coerceAtMost(routeTop - 100f)" in landscape
    assert "val routeWidth = min(760f, width - 44f)" in route_panel
    assert "val gaugeCenterY = referenceGaugeCenterY(height)" in landscape
    assert "val radius = referenceGaugeRadius(height)" in landscape
    assert "val signalTop = referenceSignalTop(height)" in landscape
    assert "referenceGaugeCenterY(height: Float): Float = height * 0.39f" in dashboard
    assert "referenceGaugeRadius(height: Float): Float = min(height * 0.27f, 168f)" in dashboard
    assert "gaugeCenterX - radius - 48f, signalTop, leftSignal = true" in landscape
    assert "gaugeCenterX + radius, signalTop, leftSignal = false" in landscape
    assert "private const val REFERENCE_CONTROLS_TOP = 88f" in dashboard
    assert 'drawText(canvas, "LIVE VHAL"' in landscape
    assert 'drawText(canvas, "DEMO"' in landscape
    assert "if (x < 135f) returnToLive() else startAutomaticDrive()" in dashboard
    assert "val backTop = cameraControlsTop(widthDp, heightDp)" in dashboard
    assert "y in backTop..(backTop + 48f)" in dashboard
    assert "val top = controlsTop + 60f" in dashboard
    assert "if (widthDp > heightDp) 112f else MODE_SEGMENT_WIDTH" in dashboard
    assert '"CHARGING REQUIRED"' in dashboard
    assert '"CAMERAS"' in dashboard
    assert 'listOf("360", "FRONT", "RIGHT", "REAR", "LEFT")' in dashboard
    assert '"PHOTO SIMULATION"' not in dashboard
    assert "drawCameraPage" in dashboard
    assert "dashboard.closeCameraPage()" in activity
    assert "simulatedDistanceKm / routeDistanceKm()" in dashboard
    assert "drawSpeedAdjustControls" not in dashboard
    assert "Color.argb(210, 9, 17, 23)" in dashboard


def test_supplied_visual_assets_and_photo_camera_views():
    dashboard = (APP / "IviDashboardView.kt").read_text()
    assets = APP / "src" / "main" / "assets"
    for name in ("Google_Maps_Photo.png", "Togg_t10x.png", "Togg_logo.png", "360_degree_camera_example_pictrue.png", "360_degree_camera_example_picture_2.png"):
        assert (assets / name).stat().st_size > 0
        assert name in dashboard
    assert "mapTransform.setPolyToPoly" in dashboard
    assert "mapTransform.mapPoints(marker)" in dashboard
    assert '"VEHICLE"' in dashboard
    assert "drawPhotoMap" in dashboard
    assert "drawPhotoCameras" in dashboard
    assert "surroundView = cameraDirection == \"360\"" in dashboard
    assert "drawTopDownVehicle" in dashboard
    assert "sin(animationPhase) * 2f" in dashboard
    assert '"PHOTO SIMULATION"' not in dashboard


def test_supplied_reference_assets_are_bundled():
    dashboard = (APP / "IviDashboardView.kt").read_text()
    assets = APP / "src" / "main" / "assets"
    for name in ("ivi_reference.png", "camera_360_surround.jpg", "camera_360_four_view.png"):
        assert (assets / name).stat().st_size > 0
        assert name in dashboard or name.replace("_", "_") in dashboard
    assert 'loadBitmap("ivi_reference.png")' in dashboard
    assert 'loadBitmap("camera_360_surround.jpg")' in dashboard
    assert 'loadBitmap("camera_360_four_view.png")' in dashboard
    assert "drawIviReferenceScreen" in dashboard
    assert "drawCameraReferenceGrid" in dashboard
    assert 'listOf("APPS", "HOME", "NAVIGATION", "MEDIA", "PHONE", "CAMERAS")' not in dashboard
    assert 'drawText(canvas, "CAMERAS", width - 135f' in dashboard


def test_supplied_ivi_and_camera_reference_assets_are_bundled():
    dashboard = (APP / "IviDashboardView.kt").read_text()
    assets = APP / "src" / "main" / "assets"

    for name in ("ivi_reference.png", "camera_360_surround.jpg", "camera_360_four_view.png"):
        assert (assets / name).stat().st_size > 0
    assert 'loadBitmap("ivi_reference.png")' in dashboard
    assert 'loadBitmap("camera_360_surround.jpg")' in dashboard
    assert 'loadBitmap("camera_360_four_view.png")' in dashboard
    assert "drawIviReferenceScreen" in dashboard
    assert "drawCameraReferenceGrid" in dashboard
    assert 'listOf("360", "FRONT", "RIGHT", "REAR", "LEFT")' in dashboard
    assert 'listOf("APPS", "HOME", "NAVIGATION", "MEDIA", "PHONE", "CAMERAS")' not in dashboard
    assert 'drawText(canvas, "CAMERAS", width - 135f' in dashboard


def test_supplied_asset_roles_are_correct():
    dashboard = (APP / "IviDashboardView.kt").read_text()

    assert 'cameraSurround by lazy { loadBitmap("camera_360_surround.jpg") }' in dashboard
    assert 'cameraFourView by lazy { loadBitmap("camera_360_four_view.png") }' in dashboard
    assert 'RectF(0f, 0f, 0.5f, 0.5f)' in dashboard
    assert 'RectF(0.5f, 0f, 1f, 0.5f)' in dashboard
    assert 'RectF(0f, 0.5f, 0.5f, 1f)' in dashboard
    assert 'RectF(0.5f, 0.5f, 1f, 1f)' in dashboard


def test_control_layout_keeps_mode_signals_and_gear_separate():
    dashboard = (APP / "IviDashboardView.kt").read_text()

    assert "MODE_SELECTOR_TOP = 82f" in dashboard
    assert "gaugeCenterX - radius - 48f" in dashboard
    assert "gaugeCenterX + radius, signalTop" in dashboard
    assert "drawSpeedAdjustControls" not in dashboard
    assert "TURN_SIGNAL_SWAP_MS = 10_000L" in dashboard
    assert "SIGNAL_ACTIVE = Color.rgb(255, 196, 0)" in dashboard
    assert "referenceSignalTop(heightDp)" in dashboard
    assert "centerX - referenceGaugeRadius(heightDp) - 48f" in dashboard
    assert "centerX + referenceGaugeRadius(heightDp)" in dashboard
    assert "for (index in 1..3)" in dashboard
    assert "separatorX, top + 3f, separatorX, top + 37f" in dashboard


def test_stationary_consumption_is_not_divided_by_an_artificial_speed():
    dashboard = (APP / "IviDashboardView.kt").read_text()
    card = dashboard.split("private fun drawEnergyConsumptionCard", 1)[1].split(
        "private fun drawLocationLeaf", 1
    )[0]

    assert "takeIf { it > 2f }" in card
    assert "coerceAtLeast(1f)" not in card
    assert 'currentDisplay?.let { "%.1f".format(it) } ?: "--"' in card


def test_map_marker_uses_projected_road_heading_and_battery_icon():
    dashboard = (APP / "IviDashboardView.kt").read_text()

    assert "bitmap.width * 0.256f" in dashboard
    assert "bitmap.width * 0.286f" in dashboard
    assert "marker[3] - marker[1]" in dashboard
    assert "marker[2] - marker[0]" in dashboard
    assert "canvas.rotate(heading + 90f" in dashboard
    assert "drawBatterySymbol" in dashboard
    assert 'if (title == "BATTERY")' in dashboard


def test_cruise_eta_is_not_based_on_low_speed_simulation_average():
    dashboard = (APP / "IviDashboardView.kt").read_text()
    eta = dashboard.split("private fun estimatedTripDuration()", 1)[1].split("private fun arrivalEstimate()", 1)[0]
    forecast = dashboard.split("private fun forecastCruiseSpeed()", 1)[1].split("private fun estimatedTripDuration()", 1)[0]

    assert "MODE_ECO -> 90f" in forecast
    assert "MODE_SPORT -> 105f" in forecast
    assert "else -> 98f" in forecast
    assert "forecastCruiseSpeed()" in eta
    assert "remainingKm / cruiseSpeed" in eta
    assert "observedSpeed" not in eta
    assert "top + 59f, 16f" in dashboard
