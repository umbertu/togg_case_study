package com.togg.trux.vehicle

import android.content.Context
import android.graphics.Canvas
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

class IviDashboardView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var speedState = VehicleSignalRepository.SpeedState()
    private var liveState = VehicleSignalRepository.SpeedState()
    private var downY = 0f
    private var simulationMode = false
    private var automaticDrive = false
    private var simulatedSpeedKmh = 0f
    private var simulatedGear = "P"
    private var simulatedBatteryPercent = 100f
    private var referenceBatteryPercent = 100f
    private var referenceRangeKm = 480f
    private var simulatedDistanceKm = 0f
    private var manualSpeedOffsetKmh = 0f
    private var simulationElapsedSeconds = 0f
    private var lastSimulationTick = 0L
    private var lastLivePowerSampleAt = 0L
    private var tripEnergyKWh = 0f
    private var tripDistanceKm = 0f
    private var tripElapsedSeconds = 0f
    private var averagePowerKw: Float? = null
    private var currentEstimatedPowerKw = 0.8f
    private val tripAccumulator = TripEnergyEstimator.TripAccumulator()
    private var turnSignalSide = -1
    private var nextTurnSignalSwapAt = 0L
    private var driveMode = MODE_NORMAL
    private var cameraPage = false
    private var cameraDirection = "FRONT"
    private var surroundView = false
    private var navSelection = "Home"
    private val mapPhoto by lazy {
        loadBitmap("Background_Map_Image.jpeg") ?: loadBitmap("Google_Maps_Photo.png")
    }
    private val iviReference by lazy { loadBitmap("ivi_reference.png") }
    private val cameraSurround by lazy { loadBitmap("camera_360_surround.jpg") }
    private val cameraFourView by lazy { loadBitmap("camera_360_four_view.png") }
    private val carPhoto by lazy {
        loadBitmap("Togg_t10x.png")?.let { source ->
            val bitmap = source.copy(Bitmap.Config.ARGB_8888, true)
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            for (index in pixels.indices) {
                val color = pixels[index]
                if (Color.red(color) > 205 && Color.green(color) > 205 && Color.blue(color) > 205) pixels[index] = Color.TRANSPARENT
            }
            bitmap.setPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            bitmap
        }
    }
    private val cameraReference by lazy { loadBitmap("360_degree_camera_example_pictrue.png") }
    private val sideReference by lazy { loadBitmap("360_degree_camera_example_picture_2.png") }
    private val toggLogo by lazy {
        loadBitmap("Togg_logo.png")?.let { source ->
            val bitmap = source.copy(Bitmap.Config.ARGB_8888, true)
            val background = bitmap.getPixel(0, 0)
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            for (index in pixels.indices) {
                val color = pixels[index]
                if (kotlin.math.abs(Color.red(color) - Color.red(background)) < 35 &&
                    kotlin.math.abs(Color.green(color) - Color.green(background)) < 35 &&
                    kotlin.math.abs(Color.blue(color) - Color.blue(background)) < 35) pixels[index] = Color.TRANSPARENT
            }
            bitmap.setPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            bitmap
        }
    }

    private fun loadBitmap(name: String): Bitmap? = runCatching {
        context.assets.open(name).use { BitmapFactory.decodeStream(it) }
    }.getOrNull()
    private var routeReversed = false
    private var currentLocationLabel: String? = null
    private var currentLocationLatitude: Double? = null
    private var currentLocationLongitude: Double? = null
    private var routeManualOverride = false
    private var onLocationRequested: (() -> Unit)? = null
    private var nextAutomaticRouteSwapSeconds = ROUTE_AUTO_SWAP_SECONDS
    private val simulationHandler = Handler(Looper.getMainLooper())
    private val simulationTick = object : Runnable {
        override fun run() {
            if (!automaticDrive) return
            updateAutomaticDrive()
            simulationHandler.postDelayed(this, SIMULATION_TICK_MS)
        }
    }
    private val uiTick = object : Runnable {
        override fun run() {
            if (!isAttachedToWindow) return
            val now = SystemClock.elapsedRealtime()
            if (nextTurnSignalSwapAt == 0L) {
                nextTurnSignalSwapAt = now + TURN_SIGNAL_SWAP_MS
            } else if (now >= nextTurnSignalSwapAt) {
                turnSignalSide = if (turnSignalSide == -1) 1 else -1
                nextTurnSignalSwapAt = now + TURN_SIGNAL_SWAP_MS
            }
            invalidate()
            simulationHandler.postDelayed(this, UI_REFRESH_MS)
        }
    }

    init {
        isClickable = true
        contentDescription = "TRU-X vehicle signal dashboard"
    }

    fun showState(state: VehicleSignalRepository.SpeedState) {
        liveState = state.copy(simulated = false)
        if (!simulationMode) {
            speedState = liveState
            val now = SystemClock.elapsedRealtime()
            val elapsed = if (lastLivePowerSampleAt == 0L) 0f else
                ((now - lastLivePowerSampleAt) / 1000f).coerceIn(0f, 5f)
            lastLivePowerSampleAt = now
            recordPowerSample(state.speedKmh ?: 0f, elapsed)
        } else if (simulationElapsedSeconds < 2f && state.batteryPercent != null) {
            simulatedBatteryPercent = state.batteryPercent
            referenceBatteryPercent = state.batteryPercent.coerceAtLeast(1f)
            referenceRangeKm = state.rangeKm?.takeIf { it >= 200f } ?: TYPICAL_EV_RANGE_KM
        }
        updateContentDescription()
        postInvalidate()
    }

    fun startAutomaticDrive() {
        if (automaticDrive) return
        if (!simulationMode) beginSimulation()
        automaticDrive = true
        turnSignalSide = -1
        simulationElapsedSeconds = AUTO_START_PHASE_SECONDS
        nextAutomaticRouteSwapSeconds = simulationElapsedSeconds + ROUTE_AUTO_SWAP_SECONDS
        lastSimulationTick = SystemClock.elapsedRealtime()
        simulationHandler.removeCallbacks(simulationTick)
        simulationHandler.post(simulationTick)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        invalidate()
        postInvalidate()
        post { invalidate() }
        simulationHandler.removeCallbacks(uiTick)
        simulationHandler.post(uiTick)
    }

    override fun onDetachedFromWindow() {
        simulationHandler.removeCallbacks(uiTick)
        super.onDetachedFromWindow()
    }

    fun setLocationRequestHandler(handler: () -> Unit) {
        onLocationRequested = handler
    }

    fun closeCameraPage(): Boolean {
        if (!cameraPage) return false
        cameraPage = false
        updateContentDescription()
        invalidate()
        return true
    }

    fun setCurrentLocationLabel(label: String, latitude: Double, longitude: Double) {
        if (routeManualOverride) return
        currentLocationLabel = label
        currentLocationLatitude = latitude
        currentLocationLongitude = longitude
        invalidate()
    }

    fun setLocationUnavailable() {
        currentLocationLabel = null
        currentLocationLatitude = null
        currentLocationLongitude = null
        invalidate()
    }

    private fun setDriveMode(mode: String) {
        driveMode = mode
        currentEstimatedPowerKw = speedState.batteryPowerKw?.takeUnless { simulationMode }
            ?: estimatedPowerAt(speedState.speedKmh ?: 0f)
        if (simulationMode) publishSimulatedState() else invalidate()
    }

    private fun swapRoute() {
        routeReversed = !routeReversed
        routeManualOverride = true
        nextAutomaticRouteSwapSeconds = simulationElapsedSeconds + ROUTE_AUTO_SWAP_SECONDS
        currentLocationLabel = null
        currentLocationLatitude = null
        currentLocationLongitude = null
        simulatedDistanceKm = 0f
        invalidate()
    }

    private fun modeAccent(): Int = when (driveMode) {
        MODE_SPORT -> Color.rgb(255, 48, 48)
        MODE_ECO -> Color.rgb(96, 255, 72)
        else -> Color.rgb(0, 190, 255)
    }

    private fun modeAccentDim(): Int = when (driveMode) {
        MODE_SPORT -> Color.rgb(150, 48, 52)
        MODE_ECO -> Color.rgb(103, 147, 59)
        else -> Color.rgb(45, 105, 164)
    }

    private fun remainingRouteKm(): Float =
        (routeDistanceKm() - if (simulationMode) simulatedDistanceKm else 0f).coerceAtLeast(0f)

    private fun routeDestination(): String = if (routeReversed) "Kad\u0131k\u00F6y, \u0130stanbul" else "\u00C7ankaya, Ankara"

    private fun routeOrigin(): String = if (routeReversed) "\u00C7ankaya, Ankara" else "Kad\u0131k\u00F6y, \u0130stanbul"

    private fun routeDistanceKm(): Float {
        return (distanceBetweenKm(KADIKOY_LATITUDE, KADIKOY_LONGITUDE, CANKAYA_LATITUDE, CANKAYA_LONGITUDE) * ROAD_DISTANCE_FACTOR).toFloat()
    }

    private fun distanceBetweenKm(latitude: Double, longitude: Double, destinationLatitude: Double, destinationLongitude: Double): Double {
        val originLatRadians = Math.toRadians(latitude)
        val destinationLatRadians = Math.toRadians(destinationLatitude)
        val deltaLat = Math.toRadians(destinationLatitude - latitude)
        val deltaLon = Math.toRadians(destinationLongitude - longitude)
        val haversine = kotlin.math.sin(deltaLat / 2).let { it * it } +
            kotlin.math.cos(originLatRadians) * kotlin.math.cos(destinationLatRadians) *
            kotlin.math.sin(deltaLon / 2).let { it * it }
        return 2.0 * EARTH_RADIUS_KM * kotlin.math.asin(kotlin.math.sqrt(haversine))
    }

    private fun forecastCruiseSpeed(): Float {
        val plannedSpeed = when (driveMode) {
            MODE_ECO -> 90f
            MODE_SPORT -> 105f
            else -> 98f
        }
        return speedState.speedKmh?.takeIf { it > 5f } ?: plannedSpeed
    }

    private fun estimatedTripDuration(): String {
        val cruiseSpeed = forecastCruiseSpeed()
        val remainingKm = remainingRouteKm()
        val totalMinutes = (remainingKm / cruiseSpeed * 60f).roundToInt()
        return "${totalMinutes / 60}h ${totalMinutes % 60}m"
    }

    private fun arrivalEstimate(): TripEnergyEstimator.Arrival? {
        val cruiseSpeed = forecastCruiseSpeed()
        val capacity = speedState.batteryCapacityKWh
            ?: if (simulationMode) SIMULATED_BATTERY_CAPACITY_KWH else return null
        val power = if (!simulationMode && (speedState.speedKmh ?: 0f) > 5f) {
            speedState.batteryPowerKw?.takeIf { it > 0f } ?: estimatedPowerAt(cruiseSpeed)
        } else estimatedPowerAt(cruiseSpeed)
        return TripEnergyEstimator.estimate(
            speedState.batteryPercent ?: return null,
            capacity,
            remainingRouteKm(),
            power,
            cruiseSpeed,
        )
    }

    private fun returnToLive() {
        automaticDrive = false
        turnSignalSide = 0
        simulationHandler.removeCallbacks(simulationTick)
        simulationMode = false
        speedState = liveState
        resetTripPowerStats()
        lastLivePowerSampleAt = SystemClock.elapsedRealtime()
        updateContentDescription()
        invalidate()
    }

    private fun beginSimulation() {
        if (simulationMode) return
        simulationMode = true
        simulatedSpeedKmh = liveState.speedKmh ?: 0f
        simulatedGear = liveState.gear ?: "P"
        simulatedBatteryPercent = liveState.batteryPercent ?: 100f
        referenceBatteryPercent = simulatedBatteryPercent.coerceAtLeast(1f)
        referenceRangeKm = liveState.rangeKm?.takeIf { it >= 200f } ?: TYPICAL_EV_RANGE_KM
        simulatedDistanceKm = 0f
        manualSpeedOffsetKmh = 0f
        simulationElapsedSeconds = 0f
        resetTripPowerStats()
        publishSimulatedState()
    }

    private fun selectGear(gear: String) {
        if (!simulationMode) startAutomaticDrive()
        if (simulatedSpeedKmh > 0f && gear in setOf("P", "R", "N")) return
        simulatedGear = gear
        if (gear == "P" || gear == "N") {
            simulatedSpeedKmh = 0f
            manualSpeedOffsetKmh = 0f
        }
        publishSimulatedState()
    }

    private fun updateAutomaticDrive() {
        val now = SystemClock.elapsedRealtime()
        val elapsed = ((now - lastSimulationTick) / 1000f).coerceIn(0f, 2f)
        lastSimulationTick = now
        simulationElapsedSeconds += elapsed
        if (simulationElapsedSeconds >= nextAutomaticRouteSwapSeconds) {
            driveMode = when (driveMode) {
                MODE_NORMAL -> MODE_SPORT
                MODE_SPORT -> MODE_ECO
                else -> MODE_NORMAL
            }
            nextAutomaticRouteSwapSeconds += ROUTE_AUTO_SWAP_SECONDS
        }
        val phase = (simulationElapsedSeconds % AUTO_CYCLE_SECONDS) / AUTO_CYCLE_SECONDS
        val modeMaxSpeed = when (driveMode) {
            MODE_ECO -> ECO_MAX_SPEED_KMH
            MODE_SPORT -> POWER_MAX_SPEED_KMH
            else -> AUTO_MAX_SPEED_KMH
        }
        val baseSpeed = modeMaxSpeed * (0.5f - 0.5f * cos(phase * (2f * Math.PI).toFloat()))
        simulatedSpeedKmh = (baseSpeed + manualSpeedOffsetKmh).coerceIn(0f, 160f)
        recordPowerSample(simulatedSpeedKmh, elapsed)
        simulatedDistanceKm += simulatedSpeedKmh * elapsed / 3600f
        simulatedBatteryPercent = (referenceBatteryPercent - tripEnergyKWh / SIMULATED_BATTERY_CAPACITY_KWH * 100f).coerceAtLeast(0f)
        updateGearForSpeed()
        publishSimulatedState()
    }

    private fun updateGearForSpeed() {
        if (automaticDrive && simulatedSpeedKmh > 2f) simulatedGear = "D"
        if (automaticDrive && simulatedSpeedKmh <= 2f && simulationElapsedSeconds < 2f) simulatedGear = "P"
        if (!automaticDrive && simulatedSpeedKmh > 0f && simulatedGear in setOf("P", "N")) simulatedGear = "D"
    }

    private fun publishSimulatedState() {
        val cruiseSpeed = simulatedSpeedKmh.takeIf { it > 5f } ?: 98f
        val efficiencyKWhPerKm = estimatedPowerAt(cruiseSpeed) / cruiseSpeed
        val remainingEnergyKWh = SIMULATED_BATTERY_CAPACITY_KWH * (simulatedBatteryPercent / 100f)
        val estimatedRangeKm = (remainingEnergyKWh / efficiencyKWhPerKm).coerceAtLeast(0f)
        speedState = VehicleSignalRepository.SpeedState(
            speedKmh = simulatedSpeedKmh,
            gear = simulatedGear,
            batteryPercent = simulatedBatteryPercent,
            rangeKm = estimatedRangeKm,
            simulated = true,
            batteryCapacityKWh = SIMULATED_BATTERY_CAPACITY_KWH,
            batteryPowerKw = currentEstimatedPowerKw,
        )
        updateContentDescription()
        invalidate()
    }

    private fun estimatedPowerAt(speedKmh: Float): Float {
        val modeFactor = when (driveMode) {
            MODE_ECO -> 0.82f
            MODE_SPORT -> 1.32f
            else -> 1f
        }
        return TripEnergyEstimator.powerAtSpeed(
            speedKmh.coerceIn(0f, 300f),
            if (simulationMode) 20f * modeFactor else 20f,
        ) ?: 0f
    }

    private fun recordPowerSample(speedKmh: Float, elapsedSeconds: Float) {
        currentEstimatedPowerKw = speedState.batteryPowerKw?.takeUnless { simulationMode }
            ?: estimatedPowerAt(speedKmh)
        val elapsed = elapsedSeconds.coerceIn(0f, 5f)
        tripAccumulator.sample(speedKmh.coerceAtLeast(0f), currentEstimatedPowerKw, elapsed)
        tripEnergyKWh = tripAccumulator.energyKWh.toFloat()
        tripDistanceKm = tripAccumulator.distanceKm.toFloat()
        tripElapsedSeconds = tripAccumulator.elapsedSeconds.toFloat()
        averagePowerKw = if (tripElapsedSeconds > 0f) tripEnergyKWh / (tripElapsedSeconds / 3600f) else null
    }

    private fun resetTripPowerStats() {
        tripAccumulator.reset()
        tripEnergyKWh = 0f
        tripDistanceKm = 0f
        tripElapsedSeconds = 0f
        averagePowerKw = null
        currentEstimatedPowerKw = estimatedPowerAt(speedState.speedKmh ?: 0f)
    }

    private fun updateContentDescription() {
        if (cameraPage) {
            contentDescription = "Simulated $cameraDirection camera, Back to driving display"
            return
        }
        val vehicleDescription = when {
            speedState.simulated -> "Automatic electric drive, ${speedState.speedKmh?.roundToInt() ?: 0} kilometers per hour, gear ${speedState.gear}, mode $driveMode, turn signal ${if (turnSignalSide == -1) "left" else if (turnSignalSide == 1) "right" else "off"}"
            speedState.unavailable -> "Vehicle speed unavailable"
            speedState.speedKmh == null -> "Waiting for vehicle speed"
            else -> "Vehicle speed ${speedState.speedKmh?.roundToInt() ?: 0} kilometers per hour, gear ${speedState.gear ?: "unknown"}"
        }
        fun energyLabel(value: Float?): String = value?.let {
            ((it * 10f).roundToInt() / 10f).toString()
        } ?: "unavailable"
        val current = speedState.speedKmh?.takeIf { it > 2f }?.let {
            currentEstimatedPowerKw / it * 100f
        }
        contentDescription = "$vehicleDescription, current consumption ${energyLabel(current)} kWh per 100 km, " +
            "average consumption ${energyLabel(tripAccumulator.averageConsumption)} kWh per 100 km, " +
            "arrival battery ${energyLabel(arrivalEstimate()?.batteryPercent)} percent"
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val widthDp = width / density
        val heightDp = height / density
        canvas.save()
        canvas.scale(density, density)
        if (cameraPage) {
            drawCameraPage(canvas, widthDp, heightDp)
            canvas.restore()
            return
        }
        if (widthDp > heightDp) {
            drawIviReferenceScreen(canvas, widthDp, heightDp, mapPhoto)
        } else {
            drawBackground(canvas, widthDp, heightDp)
            if (widthDp > heightDp) drawRoadMapBackground(canvas, widthDp, heightDp)
            drawHeader(canvas, widthDp)
            drawDriveModeSelector(canvas, widthDp)
            drawTripBanner(canvas, widthDp)
            if (widthDp > heightDp) drawLandscapeOverview(canvas, widthDp, heightDp)
            else drawPortraitOverview(canvas, widthDp, heightDp)
            drawBottomControls(canvas, widthDp, heightDp)
        }
        canvas.restore()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val heightDp = height / density
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                downY = event.y / density
                return true
            }
            MotionEvent.ACTION_UP -> {
                val y = event.y / density
                val x = event.x / density
                val widthDp = width / density
                val centerX = widthDp / 2f
                if (cameraPage) {
                    val backTop = cameraControlsTop(widthDp, heightDp)
                    if (y in backTop..(backTop + 48f) && x in 20f..132f) {
                        closeCameraPage()
                    } else if (y in 610f..658f) {
                        val tabWidth = 112f
                        val left = widthDp / 2f - 280f
                        if (x in left..(left + tabWidth * 5f)) {
                            val index = ((x - left) / tabWidth).toInt().coerceIn(0, 4)
                            val tabs = listOf("360", "FRONT", "RIGHT", "REAR", "LEFT")
                            cameraDirection = tabs[index]
                            surroundView = cameraDirection == "360"
                            updateContentDescription()
                            invalidate()
                        }
                    }
                    return true
                }
                val cameraControlTop = if (widthDp > heightDp) REFERENCE_CONTROLS_TOP else MODE_SELECTOR_TOP
                if (widthDp > heightDp && y in cameraControlTop..(cameraControlTop + 42f) &&
                    x in 24f..246f) {
                    if (x < 135f) returnToLive() else startAutomaticDrive()
                    return true
                }
                if (y in cameraControlTop..(cameraControlTop + 42f) && x in (widthDp - 246f)..(widthDp - 24f)) {
                    cameraPage = true
                    updateContentDescription()
                    invalidate()
                    return true
                }
                val modeSelectorTop = if (widthDp > heightDp) REFERENCE_CONTROLS_TOP else MODE_SELECTOR_TOP
                val modeSegmentWidth = if (widthDp > heightDp) 112f else MODE_SEGMENT_WIDTH
                val modeSelectorWidth = if (widthDp > heightDp) 336f else MODE_SELECTOR_WIDTH
                if (y in modeSelectorTop..(modeSelectorTop + MODE_SELECTOR_HEIGHT) &&
                    x in (centerX - modeSelectorWidth / 2f)..(centerX + modeSelectorWidth / 2f)) {
                    val modeLeft = centerX - modeSelectorWidth / 2f
                    val modeIndex = ((x - modeLeft) / modeSegmentWidth).toInt()
                    when (modeIndex) {
                        0 -> setDriveMode(MODE_ECO)
                        1 -> setDriveMode(MODE_NORMAL)
                        2 -> setDriveMode(MODE_SPORT)
                    }
                    if (modeIndex in 0..2) return true
                }

                if (y in ROUTE_BANNER_TOP..(ROUTE_BANNER_TOP + ROUTE_BANNER_HEIGHT)) {
                    if (x in (centerX - ROUTE_SWAP_WIDTH / 2f)..(centerX + ROUTE_SWAP_WIDTH / 2f)) {
                        swapRoute()
                        return true
                    }
                    val locationLeft = widthDp * 0.35f
                    if (x in locationLeft..(locationLeft + LOCATION_BUTTON_WIDTH)) {
                        routeManualOverride = false
                        onLocationRequested?.invoke()
                        return true
                    }
                }

                val signalTop = if (widthDp > heightDp) referenceSignalTop(heightDp) else TOP_SIGNAL_TOP
                val signalHeight = if (widthDp > heightDp) 48f else TOP_SIGNAL_SIZE
                if (y in signalTop..(signalTop + signalHeight)) {
                    val leftSignalLeft = if (widthDp > heightDp) centerX - referenceGaugeRadius(heightDp) - 48f else centerX - MODE_SELECTOR_WIDTH / 2f - 60f
                    val rightSignalLeft = if (widthDp > heightDp) centerX + referenceGaugeRadius(heightDp) else centerX + MODE_SELECTOR_WIDTH / 2f + 12f
                    if (x in leftSignalLeft..(leftSignalLeft + signalHeight)) {
                        turnSignalSide = if (turnSignalSide == -1) 0 else -1
                        invalidate()
                        return true
                    }
                    if (x in rightSignalLeft..(rightSignalLeft + signalHeight)) {
                        turnSignalSide = if (turnSignalSide == 1) 0 else 1
                        invalidate()
                        return true
                    }
                }
                if (y in 17f..53f && x >= widthDp - 180f) {
                    if (simulationMode) returnToLive() else startAutomaticDrive()
                    return true
                }

                val bottomTop = heightDp - NAV_HEIGHT - 48f
                val gearLeft = centerX - 120f
                if (y in bottomTop..(bottomTop + 40f) && x in gearLeft..(gearLeft + 240f)) {
                    val gearIndex = ((x - gearLeft) / 60f).toInt().coerceIn(0, 3)
                    selectGear(listOf("P", "R", "N", "D")[gearIndex])
                    return true
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> return true
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun drawBackground(canvas: Canvas, width: Float, height: Float) {
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = BACKGROUND_TOP
        canvas.drawRect(0f, 0f, width, height, paint)
    }

    private fun drawRoadMapBackground(canvas: Canvas, width: Float, height: Float) {
        val photo = mapPhoto
        if (photo != null) {
            drawPhotoMap(canvas, photo, width, height)
            return
        }
        val left = 0f
        val top = MAP_TOP
        val mapWidth = width - left
        val mapHeight = (height - NAV_HEIGHT - 58f - top).coerceAtLeast(120f)
        canvas.save()
        canvas.clipRect(left, top, width, top + mapHeight)
        canvas.translate(left, top)
        drawRoundRect(canvas, 0f, 0f, mapWidth, mapHeight, 0f, Color.rgb(224, 233, 230))
        val coast = Path().apply {
            moveTo(mapWidth * 0.98f, 0f)
            cubicTo(mapWidth * 0.85f, mapHeight * 0.30f, mapWidth * 0.79f, mapHeight * 0.56f, mapWidth * 0.72f, mapHeight)
            lineTo(mapWidth, mapHeight)
            lineTo(mapWidth, 0f)
            close()
        }
        paint.color = Color.rgb(110, 202, 221)
        canvas.drawPath(coast, paint)
        for (index in 0..5) {
            val parkLeft = 20f + (index % 3) * mapWidth * 0.19f
            val parkTop = 72f + (index / 3) * mapHeight * 0.43f
            drawRoundRect(canvas, parkLeft, parkTop, parkLeft + mapWidth * 0.15f, parkTop + mapHeight * 0.16f, 4f, Color.rgb(168, 215, 173))
        }
        for (index in 0..12) {
            val street = Path().apply {
                moveTo(-20f, index * mapHeight / 10f)
                lineTo(mapWidth * 0.22f, index * mapHeight / 10f - 28f)
                lineTo(mapWidth * 0.45f, index * mapHeight / 10f + 20f)
                lineTo(mapWidth * 0.76f, index * mapHeight / 10f - 38f)
            }
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 7f
            paint.color = Color.rgb(189, 202, 205)
            canvas.drawPath(street, paint)
            paint.strokeWidth = 4f
            paint.color = Color.WHITE
            canvas.drawPath(street, paint)
        }
        for (index in 0..7) {
            val street = Path().apply {
                moveTo(index * mapWidth / 10f, 0f)
                lineTo(index * mapWidth / 10f + 34f, mapHeight * 0.42f)
                lineTo(index * mapWidth / 10f - 20f, mapHeight)
            }
            paint.strokeWidth = 5f
            paint.color = Color.WHITE
            canvas.drawPath(street, paint)
        }
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(110, 202, 221)
        canvas.drawPath(coast, paint)
        val route = Path().apply {
            moveTo(mapWidth * 0.26f, mapHeight * 0.86f)
            lineTo(mapWidth * 0.34f, mapHeight * 0.78f)
            lineTo(mapWidth * 0.32f, mapHeight * 0.68f)
            cubicTo(mapWidth * 0.48f, mapHeight * 0.55f, mapWidth * 0.69f, mapHeight * 0.61f, mapWidth * 0.72f, mapHeight * 0.39f)
            lineTo(mapWidth * 0.80f, mapHeight * 0.28f)
            lineTo(mapWidth * 0.78f, mapHeight * 0.18f)
            lineTo(mapWidth * 0.89f, mapHeight * 0.08f)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 12f
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = Color.rgb(15, 63, 109)
        canvas.drawPath(route, paint)
        paint.strokeWidth = 7f
        paint.color = modeAccent()
        canvas.drawPath(route, paint)
        paint.style = Paint.Style.FILL
        drawRoundRect(canvas, 0f, 0f, mapWidth, mapHeight, 0f, Color.argb(145, 23, 28, 31))
        val mapText = Color.rgb(210, 225, 225)
        drawText(canvas, "GOZTEPE", 24f, mapHeight * 0.72f, 14f, mapText, true)
        drawText(canvas, "MALTEPE", mapWidth * 0.32f, mapHeight * 0.48f, 15f, mapText, true)
        drawText(canvas, "KARTAL", mapWidth * 0.55f, mapHeight * 0.23f, 14f, mapText, true)
        drawText(canvas, "MARMARA SEA", mapWidth * 0.88f, mapHeight * 0.95f, 14f, TEXT_SECONDARY, true, Paint.Align.CENTER)
        drawRoundRect(canvas, mapWidth * 0.17f, mapHeight * 0.38f, mapWidth * 0.17f + 50f, mapHeight * 0.38f + 25f, 2f, Color.rgb(48, 111, 164))
        drawText(canvas, "D100", mapWidth * 0.17f + 25f, mapHeight * 0.38f + 18f, 12f, Color.WHITE, true, Paint.Align.CENTER)
        val measure = PathMeasure(route, false)
        val marker = FloatArray(2)
        val tangent = FloatArray(2)
        val phase = if (simulationMode) (simulatedDistanceKm / routeDistanceKm()).coerceIn(0f, 1f) else 0f
        measure.getPosTan(measure.length * if (routeReversed) 1f - phase else phase, marker, tangent)
        drawCircle(canvas, marker[0], marker[1], 15f, Color.WHITE)
        canvas.save()
        canvas.translate(marker[0], marker[1])
        canvas.rotate(Math.toDegrees(kotlin.math.atan2(tangent[1].toDouble(), tangent[0].toDouble())).toFloat() + 90f + if (routeReversed) 180f else 0f)
        val arrow = Path().apply {
            moveTo(0f, -12f)
            lineTo(9f, 10f)
            lineTo(0f, 5f)
            lineTo(-9f, 10f)
            close()
        }
        paint.color = Color.rgb(0, 105, 220)
        canvas.drawPath(arrow, paint)
        canvas.restore()
        canvas.restore()
    }

    private fun drawPhotoMap(canvas: Canvas, bitmap: Bitmap, width: Float, height: Float) {
        val top = MAP_TOP
        val mapHeight = (height - top - 66f).coerceAtLeast(120f)
        val mapTransform = Matrix()
        mapTransform.setPolyToPoly(
            floatArrayOf(0f, 0f, bitmap.width.toFloat(), 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), 0f, bitmap.height.toFloat()), 0,
            floatArrayOf(width * 0.10f, top, width * 0.90f, top, width, top + mapHeight, 0f, top + mapHeight), 0,
            4,
        )
        canvas.save()
        canvas.clipRect(0f, top, width, top + mapHeight)
        drawRoundRect(canvas, 0f, top, width, top + mapHeight, 0f, Color.rgb(30, 51, 60))
        paint.reset()
        paint.isAntiAlias = true
        paint.isFilterBitmap = true
        canvas.drawBitmap(bitmap, mapTransform, paint)
        canvas.restore()
        drawRoundRect(canvas, 0f, top, width, top + mapHeight, 0f, Color.argb(100, 0, 8, 16))
        val marker = floatArrayOf(bitmap.width * 0.256f, bitmap.height * 0.564f, bitmap.width * 0.286f, bitmap.height * 0.537f)
        mapTransform.mapPoints(marker)
        drawCircle(canvas, marker[0], marker[1], 24f, Color.WHITE)
        drawCircle(canvas, marker[0], marker[1], 19f, Color.rgb(0, 105, 240))
        canvas.save()
        canvas.translate(marker[0], marker[1])
        val heading = Math.toDegrees(kotlin.math.atan2((marker[3] - marker[1]).toDouble(), (marker[2] - marker[0]).toDouble())).toFloat()
        canvas.rotate(heading + 90f + if (routeReversed) 180f else 0f)
        val vehicle = Path().apply {
            moveTo(0f, -13f)
            lineTo(10f, 10f)
            lineTo(0f, 5f)
            lineTo(-10f, 10f)
            close()
        }
        paint.color = Color.WHITE
        canvas.drawPath(vehicle, paint)
        canvas.restore()
        drawRoundRect(canvas, marker[0] - 42f, marker[1] + 30f, marker[0] + 42f, marker[1] + 54f, 0f, PANEL)
        drawText(canvas, "VEHICLE", marker[0], marker[1] + 47f, 11f, TEXT_PRIMARY, true, Paint.Align.CENTER)
        drawText(canvas, "Google Maps / STATIC IMAGE", 22f, top + mapHeight - 12f, 10f, Color.WHITE, true)
    }

    private fun drawBitmapFit(canvas: Canvas, bitmap: Bitmap, bounds: RectF) {
        val scale = min(bounds.width() / bitmap.width, bounds.height() / bitmap.height)
        val halfWidth = bitmap.width * scale / 2f
        val halfHeight = bitmap.height * scale / 2f
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.alpha = 255
        paint.isFilterBitmap = true
        canvas.drawBitmap(bitmap, null, RectF(bounds.centerX() - halfWidth, bounds.centerY() - halfHeight, bounds.centerX() + halfWidth, bounds.centerY() + halfHeight), paint)
    }

    private fun drawPhotoCrop(canvas: Canvas, bitmap: Bitmap, source: RectF, bounds: RectF) {
        val sourceRect = Rect((bitmap.width * source.left).roundToInt(), (bitmap.height * source.top).roundToInt(), (bitmap.width * source.right).roundToInt(), (bitmap.height * source.bottom).roundToInt())
        val scale = maxOf(bounds.width() / sourceRect.width(), bounds.height() / sourceRect.height())
        val halfWidth = sourceRect.width() * scale / 2f
        val halfHeight = sourceRect.height() * scale / 2f
        canvas.save()
        canvas.clipRect(bounds)
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.alpha = 255
        paint.isFilterBitmap = true
        canvas.drawBitmap(bitmap, sourceRect, RectF(bounds.centerX() - halfWidth, bounds.centerY() - halfHeight, bounds.centerX() + halfWidth, bounds.centerY() + halfHeight), paint)
        canvas.restore()
    }

    private fun drawIviReferenceScreen(canvas: Canvas, width: Float, height: Float, reference: Bitmap?) {
        if (reference != null) {
            drawBitmapCover(canvas, reference, RectF(0f, 72f, width, height - 8f))
            drawRoundRect(canvas, 0f, 72f, width, height - 8f, 0f, Color.argb(54, 8, 18, 27))
        } else {
            drawReferenceNavigationScene(canvas, width, height)
        }


        val controlsTop = REFERENCE_CONTROLS_TOP
        drawRoundRect(canvas, 24f, controlsTop, 246f, controlsTop + 42f, 4f, Color.argb(235, 9, 20, 29))
        val sourceSegmentLeft = if (simulationMode) 135f else 24f
        drawRoundRect(canvas, sourceSegmentLeft + 3f, controlsTop + 3f,
            sourceSegmentLeft + 108f, controlsTop + 39f, 2f, modeAccent())
        drawText(canvas, "LIVE VHAL", 79f, controlsTop + 28f, 12f,
            if (simulationMode) TEXT_SECONDARY else BACKGROUND_TOP, true, Paint.Align.CENTER)
        drawText(canvas, "DEMO", 190f, controlsTop + 28f, 12f,
            if (simulationMode) BACKGROUND_TOP else TEXT_SECONDARY, true, Paint.Align.CENTER)
        drawRoundRect(canvas, width / 2f - 170f, controlsTop, width / 2f + 170f, controlsTop + 42f, 8f, Color.argb(235, 9, 20, 29))
        listOf(MODE_ECO, MODE_NORMAL, MODE_SPORT).forEachIndexed { index, mode ->
            val segmentLeft = width / 2f - 168f + index * 112f
            val active = driveMode == mode
            if (active) drawRoundRect(canvas, segmentLeft + 3f, controlsTop + 3f, segmentLeft + 109f, controlsTop + 39f, 0f, modeAccent())
            drawText(canvas, mode, segmentLeft + 56f, controlsTop + 28f, 12f, if (active) BACKGROUND_TOP else TEXT_PRIMARY, true, Paint.Align.CENTER)
        }

        drawRoundRect(canvas, width - 246f, controlsTop, width - 24f, controlsTop + 42f, 0f, Color.argb(235, 9, 20, 29))
        drawText(canvas, "CAMERAS", width - 135f, controlsTop + 28f, 16f, TEXT_PRIMARY, true, Paint.Align.CENTER)

        val routeTop = (height - 170f).coerceAtLeast(520f)
        drawReferenceRouteHeader(canvas, width, routeTop)

        val gaugeCenterX = width / 2f
        val gaugeCenterY = referenceGaugeCenterY(height)
        val radius = referenceGaugeRadius(height)
        drawGauge(canvas, gaugeCenterX, gaugeCenterY, radius)
        val signalTop = referenceSignalTop(height)
        drawTurnSignalButton(canvas, gaugeCenterX - radius - 48f, signalTop, leftSignal = true)
        drawTurnSignalButton(canvas, gaugeCenterX + radius, signalTop, leftSignal = false)

        val cardWidth = min(235f, width * 0.22f)
        val cardTop = 140f
        drawEnergyCard(canvas, 24f, cardTop, cardWidth, 136f, "BATTERY", "${speedState.batteryPercent?.roundToInt() ?: "--"}%", if (simulationMode) "SIMULATED" else "VHAL", speedState.batteryPercent)
        drawEnergyCard(canvas, width - cardWidth - 24f, cardTop, cardWidth, 136f, "RANGE", "${speedState.rangeKm?.roundToInt() ?: "--"} km", "EST. REMAINING", null)

        val directionTop = cardTop + 154f
        drawNextTurnCard(canvas, width - cardWidth - 24f, directionTop)

        drawEnergyConsumptionCard(canvas, 24f, cardTop + 154f, cardWidth, 132f)

        val arrival = arrivalEstimate()
        val arrivalTop = (cardTop + 398f).coerceAtMost(routeTop - 100f)
        drawInfoCard(canvas, width - cardWidth - 24f, arrivalTop, cardWidth, 88f,
            "ARRIVAL BATTERY", arrival?.let { "${it.batteryPercent.roundToInt()}%" } ?: "--%",
            if (arrival?.chargingRequired == true) "CHARGING REQUIRED" else if (arrival == null) "AWAITING VEHICLE DATA" else "CRUISE ESTIMATE")

    }

    private fun referenceGaugeCenterY(height: Float): Float = height * 0.39f

    private fun referenceGaugeRadius(height: Float): Float = min(height * 0.27f, 168f)

    private fun referenceSignalTop(height: Float): Float =
        referenceGaugeCenterY(height) - referenceGaugeRadius(height) * 0.72f - 24f

    private fun cameraControlsTop(width: Float, height: Float): Float =
        if (width > height) REFERENCE_CONTROLS_TOP else 16f

    private fun drawReferenceNavigationScene(canvas: Canvas, width: Float, height: Float) {
        drawRoundRect(canvas, 0f, 0f, width, height, 0f, Color.rgb(155, 202, 221))

        paint.style = Paint.Style.FILL
        val horizon = height * 0.25f
        val land = Path().apply {
            moveTo(0f, horizon)
            lineTo(width, horizon - 18f)
            lineTo(width, height)
            lineTo(0f, height)
            close()
        }
        paint.color = Color.rgb(88, 125, 78)
        canvas.drawPath(land, paint)

        for (row in 0..8) {
            val y = horizon + row * (height - horizon) / 8f
            drawLine(canvas, 0f, y, width, y - 12f + row * 2f, Color.argb(190, 171, 190, 170), 3f)
        }
        for (col in 0..12) {
            val xTop = col * width / 12f
            val xBottom = width * 0.48f + (col - 6f) * width * 0.11f
            drawLine(canvas, xTop, horizon, xBottom, height, Color.argb(155, 171, 190, 170), 3f)
        }

        val road = Path().apply {
            moveTo(width * 0.50f, height)
            cubicTo(width * 0.44f, height * 0.78f, width * 0.58f, height * 0.56f, width * 0.66f, horizon)
            cubicTo(width * 0.70f, horizon * 0.76f, width * 0.78f, horizon * 0.58f, width * 0.84f, 0f)
            lineTo(width * 0.94f, 0f)
            cubicTo(width * 0.84f, horizon * 0.58f, width * 0.76f, horizon * 0.78f, width * 0.70f, horizon)
            cubicTo(width * 0.60f, height * 0.58f, width * 0.47f, height * 0.78f, width * 0.58f, height)
            close()
        }
        paint.color = Color.rgb(57, 68, 76)
        canvas.drawPath(road, paint)

        val route = Path().apply {
            moveTo(width * 0.54f, height)
            cubicTo(width * 0.48f, height * 0.78f, width * 0.58f, height * 0.58f, width * 0.66f, height * 0.34f)
            lineTo(width * 0.78f, height * 0.12f)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 12f
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = Color.rgb(8, 78, 166)
        canvas.drawPath(route, paint)
        paint.strokeWidth = 6f
        paint.color = modeAccent()
        canvas.drawPath(route, paint)

        val carX = width * 0.54f
        val carY = height * 0.76f
        drawRoundRect(canvas, carX - 28f, carY - 18f, carX + 28f, carY + 22f, 5f, Color.rgb(20, 27, 34))
        drawRoundRect(canvas, carX - 20f, carY - 12f, carX + 20f, carY + 12f, 4f, modeAccent())
        drawText(canvas, "TRU-X", carX, carY + 4f, 10f, BACKGROUND_TOP, true, Paint.Align.CENTER)

        drawGeneratedBuildings(canvas, width, height, horizon)
        drawMapLabel(canvas, width * 0.30f, height * 0.54f, "MASLAK", 14f)
        drawMapLabel(canvas, width * 0.55f, height * 0.50f, "ITU AYAZAGA", 15f)
        drawMapLabel(canvas, width * 0.18f, height * 0.50f, "Togg", 15f)

        paint.style = Paint.Style.FILL
        drawRoundRect(canvas, 0f, 0f, width, height, 0f, Color.argb(38, 9, 20, 30))
    }

    private fun drawGeneratedBuildings(canvas: Canvas, width: Float, height: Float, horizon: Float) {
        val buildings = listOf(
            Triple(width * 0.09f, height * 0.43f, 46f),
            Triple(width * 0.20f, height * 0.38f, 62f),
            Triple(width * 0.72f, height * 0.42f, 54f),
            Triple(width * 0.82f, height * 0.36f, 76f),
            Triple(width * 0.92f, height * 0.48f, 42f),
        )
        buildings.forEachIndexed { index, (x, y, buildingHeight) ->
            val buildingWidth = 58f + index * 7f
            drawRoundRect(canvas, x - buildingWidth / 2f, y - buildingHeight, x + buildingWidth / 2f, y, 3f, Color.rgb(190, 202, 188))
            drawLine(canvas, x - buildingWidth / 2f, y - buildingHeight, x - buildingWidth / 2f + 12f, y - buildingHeight - 18f, Color.rgb(150, 172, 163), 3f)
            drawLine(canvas, x + buildingWidth / 2f, y - buildingHeight, x + buildingWidth / 2f - 12f, y - buildingHeight - 18f, Color.rgb(150, 172, 163), 3f)
            for (window in 0..3) {
                val windowX = x - buildingWidth * 0.32f + window * buildingWidth * 0.18f
                drawRoundRect(canvas, windowX, y - buildingHeight + 18f, windowX + 8f, y - buildingHeight + 28f, 1f, Color.rgb(72, 128, 145))
            }
        }
    }

    private fun drawMapLabel(canvas: Canvas, x: Float, y: Float, label: String, size: Float) {
        drawRoundRect(canvas, x - 46f, y - 18f, x + 46f, y + 10f, 0f, Color.argb(210, 238, 246, 245))
        drawText(canvas, label, x, y - 2f, size, Color.rgb(34, 58, 70), true, Paint.Align.CENTER)
    }

    private fun drawReferenceRouteHeader(canvas: Canvas, width: Float, top: Float) {
        val routeWidth = min(760f, width - 44f)
        val left = (width - routeWidth) / 2f
        val right = left + routeWidth
        drawRoundRect(canvas, left, top, right, top + 72f, 6f, Color.argb(225, 9, 18, 26))
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = BORDER
        canvas.drawRect(left, top, right, top + 72f, paint)
        paint.style = Paint.Style.FILL

        val origin = routeOrigin()
        val destination = routeDestination()
        drawText(canvas, "Current: $origin", left + 22f, top + 25f, 14f, TEXT_PRIMARY, true)
        drawText(canvas, "->", (left + right) / 2f, top + 25f, 16f, TEXT_MUTED, true, Paint.Align.CENTER)
        drawText(canvas, "Destination: $destination", right - 22f, top + 25f, 14f, TEXT_PRIMARY, true, Paint.Align.RIGHT)

        drawText(canvas, "Trip: ${tripDistanceKm.roundToInt()} km", left + 22f, top + 63f, 11f, TEXT_MUTED, true)
        drawText(canvas, "${remainingRouteKm().roundToInt()} km remaining", right - 22f, top + 63f, 11f, TEXT_MUTED, true, Paint.Align.RIGHT)
        val barLeft = left + 150f
        val barRight = right - 150f
        val progress = (tripDistanceKm / routeDistanceKm().coerceAtLeast(1f)).coerceIn(0f, 1f)
        drawRoundRect(canvas, barLeft, top + 43f, barRight, top + 47f, 2f, GAUGE_TRACK)
        drawRoundRect(canvas, barLeft, top + 43f, barLeft + (barRight - barLeft) * progress, top + 47f, 2f, modeAccent())
        drawCircle(canvas, barLeft + (barRight - barLeft) * progress, top + 45f, 6f, modeAccent())
    }

    private fun drawEnergyConsumptionCard(canvas: Canvas, left: Float, top: Float, width: Float, height: Float) {
        drawRoundRect(canvas, left, top, left + width, top + height, 12f, PANEL)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = BORDER
        canvas.drawRect(left, top, left + width, top + height, paint)
        paint.style = Paint.Style.FILL

        drawLocationLeaf(canvas, left + 34f, top + 38f)
        drawText(canvas, "Energy Consumption", left + 58f, top + 37f, 16f, TEXT_PRIMARY, true)

        val averageDisplay = tripAccumulator.averageConsumption
        val currentDisplay = speedState.speedKmh?.takeIf { it > 2f }?.let {
            (currentEstimatedPowerKw / it * 100f).coerceAtLeast(0f)
        }

        drawText(canvas, "Average:", left + 24f, top + 76f, 12f, TEXT_MUTED, true)
        drawText(canvas, averageDisplay?.let { "%.1f".format(it) } ?: "--", left + 24f, top + 108f, 28f, TEXT_PRIMARY, true)
        drawText(canvas, "kWh/100km", left + 24f, top + 124f, 11f, TEXT_MUTED)

        val currentLeft = left + width * 0.54f
        drawText(canvas, "Current:", currentLeft, top + 76f, 12f, TEXT_MUTED, true)
        drawText(canvas, currentDisplay?.let { "%.1f".format(it) } ?: "--", currentLeft, top + 108f, 28f, TEXT_PRIMARY, true)
        drawText(canvas, "kWh/100km", currentLeft, top + 124f, 11f, TEXT_MUTED)
    }

    private fun drawLocationLeaf(canvas: Canvas, x: Float, y: Float) {
        val leaf = Path().apply {
            moveTo(x - 10f, y + 11f)
            cubicTo(x - 22f, y - 2f, x - 4f, y - 18f, x + 12f, y - 14f)
            cubicTo(x + 9f, y + 3f, x - 1f, y + 13f, x - 10f, y + 11f)
            close()
        }
        paint.color = Color.rgb(55, 239, 158)
        canvas.drawPath(leaf, paint)
        drawLine(canvas, x - 13f, y + 16f, x + 8f, y - 10f, BACKGROUND_TOP, 2f)
    }

    private fun drawDirectionArrow(canvas: Canvas, centerX: Float, centerY: Float, size: Float) {
        val arrow = Path().apply {
            moveTo(centerX - size * 0.7f, centerY + size * 0.45f)
            lineTo(centerX - size * 0.7f, centerY - size * 0.45f)
            lineTo(centerX - size * 0.18f, centerY - size * 0.45f)
            lineTo(centerX - size * 0.18f, centerY - size * 0.90f)
            lineTo(centerX + size * 0.55f, centerY - size * 0.05f)
            lineTo(centerX - size * 0.18f, centerY + size * 0.80f)
            lineTo(centerX - size * 0.18f, centerY + size * 0.35f)
            lineTo(centerX - size * 0.70f, centerY + size * 0.35f)
            close()
        }
        paint.color = TEXT_PRIMARY
        canvas.drawPath(arrow, paint)
    }

    private fun drawNextTurnCard(canvas: Canvas, left: Float, top: Float) {
        drawRoundRect(canvas, left, top, left + 235f, top + 118f, 0f, Color.argb(235, 9, 20, 29))
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = BORDER
        canvas.drawRect(left, top, left + 235f, top + 118f, paint)
        paint.style = Paint.Style.FILL
        val arrowSize = 28f
        drawDirectionArrow(canvas, left + 38f, top + 49f, 24f)
        drawText(canvas, "1.2 km", left + 76f, top + 42f, 25f, TEXT_PRIMARY, true)
        drawText(canvas, "Ataturk Blvd.", left + 76f, top + 72f, 17f, TEXT_PRIMARY, true)
        drawText(canvas, "12 min  -  8.5 km", left + 76f, top + 98f, 14f, TEXT_SECONDARY, true)
    }

    private fun drawBitmapCover(canvas: Canvas, bitmap: Bitmap, bounds: RectF) {
        val scale = maxOf(bounds.width() / bitmap.width, bounds.height() / bitmap.height)
        val drawWidth = bitmap.width * scale
        val drawHeight = bitmap.height * scale
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.alpha = 255
        paint.isFilterBitmap = true
        canvas.drawBitmap(bitmap, null, RectF(bounds.centerX() - drawWidth / 2f, bounds.centerY() - drawHeight / 2f, bounds.centerX() + drawWidth / 2f, bounds.centerY() + drawHeight / 2f), paint)
    }

    private fun drawPhotoCameras(canvas: Canvas, width: Float, height: Float) {
        drawBackground(canvas, width, height)
        if (cameraSurround != null && cameraFourView != null) {
            drawCameraReferenceGrid(canvas, width, height)
            return
        }
        val controlsTop = cameraControlsTop(width, height)
        drawRoundRect(canvas, 20f, controlsTop, 132f, controlsTop + 48f, 0f, PANEL_ALT)
        drawText(canvas, "< BACK", 76f, controlsTop + 30f, 16f, TEXT_PRIMARY, true, Paint.Align.CENTER)
        drawText(canvas, "CAMERAS / ${if (surroundView) "360\u00B0" else cameraDirection}", width / 2f, controlsTop + 31f, 22f, TEXT_PRIMARY, true, Paint.Align.CENTER)
        toggLogo?.let { drawBitmapFit(canvas, it, RectF(width - 80f, controlsTop - 4f, width - 24f, controlsTop + 48f)) }
        val top = controlsTop + 66f
        val bottom = height - 88f
        val cameraBounds = RectF(width * 0.30f, top, width - 20f, bottom)
        val photo = if (cameraDirection == "REAR") cameraReference!! else sideReference!!
        val crop = if (cameraDirection == "REAR") RectF(0.405f, 0.35f, 0.765f, 0.77f) else RectF(0.14f, 0.15f, 0.575f, 0.77f)
        drawPhotoCrop(canvas, photo, crop, cameraBounds)
        if (cameraDirection == "SIDE") {
            drawPhotoCrop(canvas, sideReference!!, RectF(0.22f, 0.35f, 0.56f, 0.77f), cameraBounds)
        }
        if (cameraDirection == "REAR") {
            for (index in 0..2) {
                val lineY = bottom - 35f - index * 40f
                val halfWidth = cameraBounds.width() * (0.26f - index * 0.035f)
                drawLine(canvas, cameraBounds.centerX() - halfWidth, lineY, cameraBounds.centerX() + halfWidth, lineY, listOf(Color.RED, Color.YELLOW, Color.GREEN)[index], 4f)
            }
        }
        drawRoundRect(canvas, cameraBounds.left + 12f, top + 12f, cameraBounds.left + 212f, top + 42f, 0f, PANEL)
        val inset = RectF(width - 220f, 90f, width - 30f, 230f)
        drawSurroundScene(canvas, inset)
        drawRoundRect(canvas, inset.left, inset.top, inset.left + 66f, inset.top + 28f, 0f, PANEL_ALT)
        drawText(canvas, "360\u00B0", inset.left + 33f, inset.top + 20f, 14f, modeAccent(), true, Paint.Align.CENTER)
        if (surroundView) {
            drawSurroundScene(canvas, cameraBounds)
        }
        val vehicleCenterX = width * 0.15f
        val vehicleCenterY = (top + bottom) / 2f
        val animationPhase = (SystemClock.elapsedRealtime() % 12000L) / 12000f * (2f * Math.PI).toFloat()
        drawText(canvas, "TOGG T10X", vehicleCenterX, top + 32f, 20f, TEXT_PRIMARY, true, Paint.Align.CENTER)
        canvas.save()
        canvas.rotate(sin(animationPhase) * 2f, vehicleCenterX, vehicleCenterY)
        val carBounds = RectF(20f, vehicleCenterY - 120f, width * 0.28f, vehicleCenterY + 120f)
        drawBitmapFit(canvas, carPhoto!!, carBounds)
        canvas.restore()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = modeAccent()
        canvas.drawArc(RectF(36f, vehicleCenterY - 138f, width * 0.28f - 16f, vehicleCenterY + 138f), animationPhase * 180f / Math.PI.toFloat(), 75f, false, paint)
        paint.style = Paint.Style.FILL
        drawText(canvas, "360\u00B0 SURROUND", vehicleCenterX, bottom - 18f, 15f, TEXT_PRIMARY, true, Paint.Align.CENTER)
        listOf("360", "FRONT", "RIGHT", "REAR", "LEFT").forEachIndexed { index, direction ->
            val left = width / 2f - 280f + index * 112f
            val active = if (direction == "360") surroundView else !surroundView && cameraDirection == direction
            drawRoundRect(canvas, left + 3f, 610f, left + 109f, 658f, 0f, if (active) modeAccent() else PANEL)
            drawText(canvas, direction, left + 56f, 639f, 13f, if (active) BACKGROUND_TOP else TEXT_PRIMARY, true, Paint.Align.CENTER)
        }
    }

    private fun drawCameraReferenceGrid(canvas: Canvas, width: Float, height: Float) {
        val controlsTop = cameraControlsTop(width, height)
        val top = controlsTop + 60f
        val bottom = height - 260f
        drawRoundRect(canvas, 20f, controlsTop, 132f, controlsTop + 48f, 0f, PANEL_ALT)
        drawText(canvas, "< BACK", 76f, controlsTop + 30f, 16f, TEXT_PRIMARY, true, Paint.Align.CENTER)
        drawText(canvas, "CAMERAS / $cameraDirection", width / 2f, controlsTop + 30f, 22f, TEXT_PRIMARY, true, Paint.Align.CENTER)
        toggLogo?.let { drawBitmapFit(canvas, it, RectF(width - 80f, controlsTop - 4f, width - 24f, controlsTop + 48f)) }

        if (cameraDirection == "360" || surroundView) {
            drawBitmapCover(canvas, cameraSurround!!, RectF(20f, top, width - 20f, bottom))
        } else {
            val source = when (cameraDirection) {
                "FRONT" -> RectF(0f, 0f, 0.5f, 0.5f)
                "RIGHT" -> RectF(0.5f, 0f, 1f, 0.5f)
                "REAR" -> RectF(0f, 0.5f, 0.5f, 1f)
                else -> RectF(0.5f, 0.5f, 1f, 1f)
            }
            drawPhotoCrop(canvas, cameraFourView!!, source, RectF(20f, top, width - 20f, bottom))
        }

        val tabs = listOf("360", "FRONT", "RIGHT", "REAR", "LEFT")
        tabs.forEachIndexed { index, direction ->
            val tabWidth = 112f
            val left = width / 2f - tabs.size * tabWidth / 2f + index * tabWidth
            val active = if (direction == "360") surroundView else !surroundView && cameraDirection == direction
            drawRoundRect(canvas, left + 3f, 610f, left + tabWidth - 3f, 658f, 0f, if (active) modeAccent() else PANEL)
            drawText(canvas, direction, left + tabWidth / 2f, 639f, 13f, if (active) BACKGROUND_TOP else TEXT_PRIMARY, true, Paint.Align.CENTER)
        }
    }

    private fun drawTopDownVehicle(canvas: Canvas, centerX: Float, centerY: Float, width: Float) {
        drawRoundRect(canvas, centerX - width * 0.5f, centerY - width, centerX + width * 0.5f, centerY + width, 3f, Color.rgb(0, 146, 205))
        drawRoundRect(canvas, centerX - width * 0.37f, centerY - width * 0.5f, centerX + width * 0.37f, centerY + width * 0.45f, 2f, Color.rgb(15, 35, 49))
        drawLine(canvas, centerX - width * 0.45f, centerY - width * 0.85f, centerX + width * 0.45f, centerY - width * 0.85f, Color.WHITE, 3f)
        drawLine(canvas, centerX - width * 0.45f, centerY + width * 0.85f, centerX + width * 0.45f, centerY + width * 0.85f, Color.RED, 3f)
        toggLogo?.let { drawBitmapFit(canvas, it, RectF(centerX - width * 0.28f, centerY - width * 0.28f, centerX + width * 0.28f, centerY + width * 0.28f)) }
    }

    private fun drawSurroundScene(canvas: Canvas, bounds: RectF) {
        drawPhotoCrop(canvas, cameraReference!!, RectF(0.46f, 0.43f, 0.75f, 0.68f), bounds)
        val vehicleWidth = min(bounds.width() * 0.22f, bounds.height() * 0.30f)
        val centerX = bounds.centerX()
        val centerY = bounds.centerY()
        for (side in listOf(-1f, 1f)) {
            val lineX = centerX + side * vehicleWidth
            drawLine(canvas, lineX, centerY - vehicleWidth * 1.3f, lineX, centerY + vehicleWidth * 1.3f, Color.WHITE, 3f)
        }
        drawLine(canvas, centerX - vehicleWidth, centerY + vehicleWidth * 1.3f, centerX + vehicleWidth, centerY + vehicleWidth * 1.3f, Color.RED, 4f)
        drawTopDownVehicle(canvas, centerX, centerY, vehicleWidth)
    }

    private fun drawHeader(canvas: Canvas, width: Float) {
        toggLogo?.let { drawBitmapFit(canvas, it, RectF(20f, 8f, 76f, 64f)) }
        drawText(canvas, "TRU-X", 88f, 37f, 22f, TEXT_PRIMARY, bold = true)
        drawText(canvas, "DIGITAL COCKPIT", 89f, 58f, 11f, TEXT_MUTED, bold = true)
        if (width > 600f) {
            drawTurnSignalButton(canvas, width / 2f - MODE_SELECTOR_WIDTH / 2f - 60f, TOP_SIGNAL_TOP, leftSignal = true)
            drawTurnSignalButton(canvas, width / 2f + MODE_SELECTOR_WIDTH / 2f + 12f, TOP_SIGNAL_TOP, leftSignal = false)
        }
        drawLiveStatus(canvas, width)
        drawLine(canvas, 22f, 72f, width - 22f, 72f, BORDER, 1f)
    }

    private fun drawLiveStatus(canvas: Canvas, width: Float) {
        val label = if (simulationMode) {
            if (automaticDrive) "AUTO DRIVE" else "SIM INPUT"
        } else if (speedState.unavailable) "NO VEHICLE DATA" else "LIVE"
        val chipWidth = when (label) {
            "AUTO DRIVE" -> 142f
            "SIM INPUT" -> 126f
            "NO VEHICLE DATA" -> 158f
            else -> 94f
        }
        val left = width - chipWidth - 22f
        val top = 17f
        drawRoundRect(canvas, left, top, width - 22f, top + 36f, 18f, PANEL)
        drawCircle(canvas, left + 14f, top + 18f, 4f, modeAccent())
        drawText(canvas, label, left + 27f, top + 23f, 11f, TEXT_SECONDARY, bold = true)
    }

    private fun drawDriveModeSelector(canvas: Canvas, width: Float) {
        val left = width / 2f - MODE_SELECTOR_WIDTH / 2f
        val top = MODE_SELECTOR_TOP
        drawRoundRect(canvas, left, top, left + MODE_SELECTOR_WIDTH, top + MODE_SELECTOR_HEIGHT, 12f, PANEL)
        listOf(MODE_ECO, MODE_NORMAL, MODE_SPORT).forEachIndexed { index, mode ->
            val segmentLeft = left + index * MODE_SEGMENT_WIDTH + 3f
            val active = driveMode == mode
            if (active) {
                drawRoundRect(canvas, segmentLeft, top + 3f, segmentLeft + MODE_SEGMENT_WIDTH - 6f, top + MODE_SELECTOR_HEIGHT - 3f, 9f, modeAccent())
            }
            drawText(
                canvas,
                mode,
                segmentLeft + (MODE_SEGMENT_WIDTH - 6f) / 2f,
                top + 23f,
                11f,
                if (active) BACKGROUND_TOP else TEXT_MUTED,
                bold = true,
                align = Paint.Align.CENTER,
            )
        }
    }

    private fun drawTripBanner(canvas: Canvas, width: Float) {
        val top = ROUTE_BANNER_TOP
        drawLine(canvas, 22f, top - 4f, width - 22f, top - 4f, BORDER, 2f)
        val leftName = routeOrigin()
        val rightName = routeDestination()
        drawText(canvas, "FROM", 28f, top + 12f, 12f, TEXT_MUTED, bold = true)
        drawText(canvas, leftName, 28f, top + 34f, 19f, TEXT_PRIMARY, bold = true)
        drawLocationPin(canvas, width * 0.35f + LOCATION_BUTTON_WIDTH / 2f, top + 20f)
        val swapLeft = width / 2f - ROUTE_SWAP_WIDTH / 2f
        drawRoundRect(canvas, swapLeft, top + 4f, swapLeft + ROUTE_SWAP_WIDTH, top + 36f, 0f, TEXT_PRIMARY)
        drawRoundRect(canvas, swapLeft + 3f, top + 7f, swapLeft + ROUTE_SWAP_WIDTH - 3f, top + 33f, 0f, PANEL_ALT)
        drawText(canvas, "SWAP", width / 2f, top + 25f, 9f, TEXT_SECONDARY, bold = true, align = Paint.Align.CENTER)
        drawText(canvas, "TO", width - 28f, top + 12f, 12f, TEXT_MUTED, bold = true, align = Paint.Align.RIGHT)
        drawText(canvas, rightName, width - 28f, top + 34f, 19f, TEXT_PRIMARY, bold = true, align = Paint.Align.RIGHT)
        drawText(canvas, "${remainingRouteKm().roundToInt()} km  |  EST ${estimatedTripDuration()}", width / 2f, top + 59f, 16f, TEXT_PRIMARY, bold = true, align = Paint.Align.CENTER)
        drawLine(canvas, 22f, MAP_TOP - 3f, width - 22f, MAP_TOP - 3f, BORDER, 2f)
    }

    private fun drawLocationPin(canvas: Canvas, x: Float, y: Float) {
        val pin = Path().apply {
            moveTo(x, y + 11f)
            cubicTo(x + 2f, y + 6f, x + 8f, y + 1f, x + 8f, y - 4f)
            arcTo(RectF(x - 8f, y - 12f, x + 8f, y + 4f), 0f, 180f, false)
            cubicTo(x - 8f, y + 1f, x - 2f, y + 6f, x, y + 11f)
            close()
        }
        paint.color = modeAccent()
        canvas.drawPath(pin, paint)
        drawCircle(canvas, x, y - 4f, 2.4f, BACKGROUND_TOP)
    }

    private fun drawGearSelector(canvas: Canvas, centerX: Float, top: Float) {
        val left = centerX - 120f
        drawRoundRect(canvas, left, top, left + 240f, top + 40f, 12f, PANEL)
        val gears = listOf("P", "R", "N", "D")
        val segmentWidth = 56f
        val gap = 4f
        val start = left + 4f
        gears.forEachIndexed { index, gear ->
            val segmentLeft = start + index * (segmentWidth + gap)
            val active = speedState.gear == gear
            if (active) {
                drawRoundRect(canvas, segmentLeft, top + 4f, segmentLeft + segmentWidth, top + 36f, 9f, modeAccent())
            }
            drawText(
                canvas,
                gear,
                segmentLeft + segmentWidth / 2f,
                top + 26f,
                16f,
                if (active) BACKGROUND_TOP else TEXT_SECONDARY,
                bold = true,
                align = Paint.Align.CENTER,
            )
        }
        for (index in 1..3) {
            val separatorX = left + index * 60f
            drawLine(canvas, separatorX, top + 3f, separatorX, top + 37f, BORDER, 2f)
        }
    }

    private fun drawPortraitOverview(canvas: Canvas, width: Float, height: Float) {
        val centerX = width / 2f
        val centerY = 251f
        val radius = min(width * 0.34f, 146f)
        drawGauge(canvas, centerX, centerY, radius)
        drawText(canvas, speedLabel(), centerX, centerY + radius + 26f, 12f, TEXT_SECONDARY, true, Paint.Align.CENTER)

        val cardTop = centerY + radius + 45f
        val cardHeight = min(86f, height - cardTop - NAV_HEIGHT - 26f)
        val gap = 10f
        val cardWidth = (width - 48f - gap) / 2f
        drawInfoCard(canvas, 19f, cardTop, cardWidth, cardHeight, "DATA SOURCE", "AAOS VHAL", "CAR PROPERTY SERVICE")
        drawInfoCard(canvas, 19f + cardWidth + gap, cardTop, cardWidth, cardHeight, "UPDATE MODE", "ON CHANGE", "LIVE SIGNAL SUBSCRIPTION")
    }

    private fun drawLandscapeOverview(canvas: Canvas, width: Float, height: Float) {
        val centerX = width / 2f
        val centerY = gaugeCenterY(height)
        val radius = gaugeRadius(height)
        drawGauge(canvas, centerX, centerY, radius)
        drawPowerMetrics(canvas, centerX, centerY + radius + 78f)
        val cardWidth = min(224f, width * 0.23f)
        val cardTop = centerY - 68f
        drawEnergyCard(canvas, 24f, cardTop, cardWidth, 136f, "BATTERY", "${speedState.batteryPercent?.roundToInt() ?: "--"}%", if (simulationMode) "SIMULATED" else "VHAL", speedState.batteryPercent)
        drawEnergyCard(canvas, width - cardWidth - 24f, cardTop, cardWidth, 136f, "RANGE", "${speedState.rangeKm?.roundToInt() ?: "--"} km", "EST. REMAINING", null)
        val arrival = arrivalEstimate()
        drawInfoCard(canvas, width - cardWidth - 24f, cardTop + 154f, cardWidth, 88f,
            "ARRIVAL BATTERY", arrival?.let { "${it.batteryPercent.roundToInt()}%" } ?: "--%",
            if (arrival?.chargingRequired == true) "CHARGING REQUIRED" else if (arrival == null) "AWAITING VEHICLE DATA" else "CRUISE ESTIMATE")
    }

    private fun gaugeRadius(height: Float): Float = min(136f, (height - NAV_HEIGHT - 370f) / 2f).coerceAtLeast(40f)

    private fun gaugeCenterY(height: Float): Float = MAP_TOP + 8f + gaugeRadius(height)

    private fun drawPowerMetrics(canvas: Canvas, centerX: Float, top: Float) {
        drawRoundRect(canvas, centerX - 180f, top, centerX + 180f, top + 62f, 4f, PANEL)
        val speedKmh = speedState.speedKmh
        val currentPower = speedKmh?.let(::estimatedPowerAt)
        val leftX = centerX - 92f
        val rightX = centerX + 92f
        drawText(canvas, "AVG POWER", leftX, top + 11f, 12f, TEXT_MUTED, bold = true, align = Paint.Align.CENTER)
        drawText(canvas, formatPower(averagePowerKw), leftX, top + 40f, 24f, TEXT_PRIMARY, bold = true, align = Paint.Align.CENTER)
        drawText(canvas, "SINCE START", leftX, top + 56f, 9f, TEXT_SECONDARY, align = Paint.Align.CENTER)
        drawLine(canvas, centerX, top + 2f, centerX, top + 58f, BORDER, 1f)
        drawText(canvas, "EST. POWER", rightX, top + 11f, 12f, TEXT_MUTED, bold = true, align = Paint.Align.CENTER)
        drawText(canvas, formatPower(currentPower), rightX, top + 40f, 24f, TEXT_PRIMARY, bold = true, align = Paint.Align.CENTER)
        drawText(canvas, "CURRENT SPEED", rightX, top + 56f, 9f, TEXT_SECONDARY, align = Paint.Align.CENTER)
    }

    private fun formatPower(powerKw: Float?): String = powerKw?.let {
        "${(it * 10f).roundToInt() / 10f} kW"
    } ?: "-- kW"

    private fun drawBottomControls(canvas: Canvas, width: Float, height: Float) {
        val centerX = width / 2f
        val top = height - NAV_HEIGHT - 48f
        drawGearSelector(canvas, centerX, top)
        drawRoundRect(canvas, 24f, height - 56f, 156f, height - 8f, 4f, PANEL)
        drawText(canvas, "CAMERAS", 90f, height - 25f, 15f, TEXT_PRIMARY, true, Paint.Align.CENTER)
    }

    private fun drawCameraPage(canvas: Canvas, width: Float, height: Float) {
        if (cameraReference != null && sideReference != null && carPhoto != null) {
            drawPhotoCameras(canvas, width, height)
            return
        }
        drawBackground(canvas, width, height)
        val controlsTop = cameraControlsTop(width, height)
        drawRoundRect(canvas, 20f, controlsTop, 132f, controlsTop + 48f, 4f, PANEL_ALT)
        drawText(canvas, "< BACK", 76f, controlsTop + 30f, 16f, TEXT_PRIMARY, true, Paint.Align.CENTER)
        drawText(canvas, "$cameraDirection CAMERA", width / 2f, controlsTop + 31f, 22f, TEXT_PRIMARY, true, Paint.Align.CENTER)
        val top = controlsTop + 66f
        val bottom = height - 88f
        canvas.save()
        canvas.clipRect(20f, top, width - 20f, bottom)
        drawRoundRect(canvas, 20f, top, width - 20f, bottom, 0f, Color.rgb(131, 188, 213))
        val horizon = top + (bottom - top) * 0.38f
        drawRoundRect(canvas, 20f, horizon, width - 20f, bottom, 0f, Color.rgb(66, 92, 64))
        for (index in 0..10) {
            val buildingLeft = 20f + index * width / 10f
            val buildingHeight = 25f + (index % 4) * 22f
            drawRoundRect(canvas, buildingLeft, horizon - buildingHeight, buildingLeft + width / 16f, horizon + 12f, 0f, Color.rgb(109 + index * 4, 118 + index * 3, 125 + index * 2))
        }
        val road = Path().apply {
            moveTo(width * 0.46f, horizon)
            lineTo(width * 0.54f, horizon)
            lineTo(width * 0.90f, bottom)
            lineTo(width * 0.10f, bottom)
            close()
        }
        paint.color = Color.rgb(61, 66, 71)
        canvas.drawPath(road, paint)
        for (index in 1..5) {
            val fraction = index / 6f
            val lineY = horizon + (bottom - horizon) * fraction * fraction
            drawLine(canvas, width / 2f, lineY, width / 2f, lineY + 8f + fraction * 16f, Color.WHITE, 2f + fraction * 5f)
        }
        if (cameraDirection == "REAR") {
            for (index in 0..2) {
                val lineY = bottom - 30f - index * 48f
                val halfWidth = width * (0.24f - index * 0.045f)
                val color = listOf(Color.RED, Color.YELLOW, Color.GREEN)[index]
                drawLine(canvas, width / 2f - halfWidth, lineY, width / 2f + halfWidth, lineY, color, 4f)
            }
        } else if (cameraDirection == "SIDE") {
            drawRoundRect(canvas, 20f, horizon, width * 0.25f, bottom, 0f, Color.rgb(34, 43, 50))
            drawText(canvas, "RIGHT SIDE", width * 0.15f, horizon + 32f, 14f, TEXT_PRIMARY, true, Paint.Align.CENTER)
        }
        canvas.restore()
        listOf("360", "FRONT", "RIGHT", "REAR", "LEFT").forEachIndexed { index, direction ->
            val left = width / 2f - 280f + index * 112f
            val active = if (direction == "360") surroundView else !surroundView && cameraDirection == direction
            drawRoundRect(canvas, left + 3f, 610f, left + 109f, 658f, 0f, if (active) modeAccent() else PANEL)
            drawText(canvas, direction, left + 56f, 639f, 13f, if (active) BACKGROUND_TOP else TEXT_PRIMARY, true, Paint.Align.CENTER)
        }
    }

    private fun drawTurnSignalButton(canvas: Canvas, left: Float, top: Float, leftSignal: Boolean) {
        val selected = turnSignalSide == if (leftSignal) -1 else 1
        val active = selected && (SystemClock.elapsedRealtime() / TURN_SIGNAL_BLINK_MS) % 2L == 0L
        drawRoundRect(canvas, left, top, left + 48f, top + 48f, 12f, if (active) SIGNAL_ACTIVE else PANEL)
        val centerX = left + 24f
        val centerY = top + 24f
        val path = Path().apply {
            if (leftSignal) {
                moveTo(centerX - 14f, centerY)
                lineTo(centerX - 2f, centerY - 11f)
                lineTo(centerX - 2f, centerY - 4f)
                lineTo(centerX + 13f, centerY - 4f)
                lineTo(centerX + 13f, centerY + 4f)
                lineTo(centerX - 2f, centerY + 4f)
                lineTo(centerX - 2f, centerY + 11f)
            } else {
                moveTo(centerX + 14f, centerY)
                lineTo(centerX + 2f, centerY - 11f)
                lineTo(centerX + 2f, centerY - 4f)
                lineTo(centerX - 13f, centerY - 4f)
                lineTo(centerX - 13f, centerY + 4f)
                lineTo(centerX + 2f, centerY + 4f)
                lineTo(centerX + 2f, centerY + 11f)
            }
            close()
        }
        paint.color = if (active) BACKGROUND_TOP else if (selected) SIGNAL_ACTIVE else TEXT_SECONDARY
        canvas.drawPath(path, paint)
    }

    private fun drawEnergyCard(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        title: String,
        value: String,
        detail: String,
        progress: Float?,
    ) {
        drawRoundRect(canvas, left, top, left + width, top + height, 14f, PANEL)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = BORDER
        canvas.drawRect(left, top, left + width, top + height, paint)
        paint.style = Paint.Style.FILL
        drawText(canvas, title, left + 16f, top + 25f, 11f, TEXT_MUTED, bold = true)
        drawText(canvas, value, left + 16f, top + 65f, 27f, TEXT_PRIMARY, bold = true)
        drawText(canvas, detail, left + 16f, top + 88f, 10f, TEXT_SECONDARY)
        if (title == "BATTERY") {
            drawBatterySymbol(canvas, left + width - 76f, top + 40f, progress)
            drawLine(canvas, left + 2f, top + 2f, left + width - 2f, top + 2f, modeAccent(), 4f)
        }
        progress?.let { fraction ->
            drawRoundRect(canvas, left + 16f, top + 105f, left + width - 16f, top + 112f, 4f, GAUGE_TRACK)
            drawRoundRect(
                canvas,
                left + 16f,
                top + 105f,
                left + 16f + (width - 32f) * (fraction / 100f).coerceIn(0f, 1f),
                top + 112f,
                4f,
                modeAccent(),
            )
        }
    }

    private fun drawBatterySymbol(canvas: Canvas, left: Float, top: Float, percent: Float?) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = modeAccent()
        canvas.drawRect(left, top, left + 50f, top + 30f, paint)
        paint.style = Paint.Style.FILL
        canvas.drawRect(left + 50f, top + 9f, left + 55f, top + 21f, paint)
        val fraction = (percent ?: 0f).coerceIn(0f, 100f) / 100f
        canvas.drawRect(left + 4f, top + 4f, left + 4f + 42f * fraction, top + 26f, paint)
        val bolt = Path().apply {
            moveTo(left + 29f, top + 3f)
            lineTo(left + 18f, top + 17f)
            lineTo(left + 25f, top + 17f)
            lineTo(left + 21f, top + 27f)
            lineTo(left + 34f, top + 12f)
            lineTo(left + 27f, top + 12f)
            close()
        }
        paint.color = BACKGROUND_TOP
        canvas.drawPath(bolt, paint)
    }

    private fun drawGauge(canvas: Canvas, centerX: Float, centerY: Float, radius: Float) {
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = PANEL
        canvas.drawCircle(centerX, centerY, radius - 8f, paint)
        val bounds = RectF(centerX - radius, centerY - radius, centerX + radius, centerY + radius)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 7f
        paint.strokeCap = Paint.Cap.BUTT
        paint.color = GAUGE_TRACK
        canvas.drawArc(bounds, 135f, 270f, false, paint)

        val progress = (speedState.speedKmh?.coerceIn(0f, 240f)?.div(240f) ?: 0f) * 270f
        paint.color = if (progress > 0f) modeAccent() else modeAccentDim()
        paint.strokeWidth = if (progress > 0f) 7f else 4f
        canvas.drawArc(bounds, 135f, if (progress > 0f) progress else 14f, false, paint)
        paint.style = Paint.Style.FILL

        for (index in 0..12) {
            val angle = Math.toRadians(135.0 + index * (270.0 / 12.0))
            val innerRadius = radius - if (index % 3 == 0) 17f else 11f
            val outerRadius = radius - 4f
            paint.color = if (index % 3 == 0) TICK_BRIGHT else TICK
            paint.strokeWidth = if (index % 3 == 0) 1.6f else 1f
            canvas.drawLine(
                centerX + cos(angle).toFloat() * innerRadius,
                centerY + sin(angle).toFloat() * innerRadius,
                centerX + cos(angle).toFloat() * outerRadius,
                centerY + sin(angle).toFloat() * outerRadius,
                paint,
            )
        }
        paint.strokeWidth = 1f
        drawText(canvas, speedValue(), centerX - 18f, centerY + 12f, min(82f, radius * 0.52f), TEXT_PRIMARY, true, Paint.Align.CENTER)
        drawText(canvas, "km/h", centerX - 18f, centerY + 42f, 14f, TEXT_MUTED, true, Paint.Align.CENTER)

        val limitCenterX = centerX + radius * 0.52f
        val limitCenterY = centerY
        drawCircle(canvas, limitCenterX, limitCenterY, 19f, TEXT_PRIMARY)
        drawCircle(canvas, limitCenterX, limitCenterY, 15f, Color.rgb(225, 42, 45))
        drawCircle(canvas, limitCenterX, limitCenterY, 12f, TEXT_PRIMARY)
        drawText(canvas, "120", limitCenterX, limitCenterY + 5f, 14f, Color.rgb(25, 25, 25), true, Paint.Align.CENTER)
    }

    private fun drawInfoCard(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        title: String,
        value: String,
        detail: String,
    ) {
        if (height <= 0f) return
        drawRoundRect(canvas, left, top, left + width, top + height, 11f, PANEL)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = BORDER
        canvas.drawRect(left, top, left + width, top + height, paint)
        paint.style = Paint.Style.FILL
        drawText(canvas, title, left + 14f, top + 24f, min(11f, width * 0.06f), TEXT_MUTED, true)
        drawText(canvas, value, left + 14f, top + 49f, min(16f, width * 0.075f), TEXT_PRIMARY, true)
        drawText(canvas, detail, left + 14f, top + height - 14f, min(10f, width * 0.05f), TEXT_MUTED)
    }

    private fun drawRoundRect(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, radius: Float, color: Int) {
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = color
        val cornerRadius = radius.coerceAtLeast(0f)
        canvas.drawRoundRect(RectF(left, top, right, bottom), cornerRadius, cornerRadius, paint)
        if (color == PANEL || color == PANEL_ALT || color == TAB_SELECTED) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.color = BORDER
            canvas.drawRect(left, top, right, bottom, paint)
            paint.style = Paint.Style.FILL
        }
    }

    private fun drawCircle(canvas: Canvas, x: Float, y: Float, radius: Float, color: Int) {
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawCircle(x, y, radius, paint)
    }

    private fun drawLine(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int, strokeWidth: Float) {
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = strokeWidth
        paint.color = color
        canvas.drawLine(x1, y1, x2, y2, paint)
        paint.style = Paint.Style.FILL
    }

    private fun drawText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        size: Float,
        color: Int,
        bold: Boolean = false,
        align: Paint.Align = Paint.Align.LEFT,
    ) {
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = color
        paint.textSize = size
        paint.textAlign = align
        paint.typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        canvas.drawText(text, x, y, paint)
    }

    private fun speedValue(): String = speedState.speedKmh?.roundToInt()?.toString() ?: "--"

    private fun speedLabel(): String = when {
        speedState.unavailable -> "VEHICLE SPEED UNAVAILABLE"
        speedState.speedKmh == null -> "WAITING FOR VEHICLE SPEED"
        else -> "VEHICLE SPEED"
    }

    companion object {
        private const val NAV_HEIGHT = 8f
        private const val SIMULATION_TICK_MS = 1000L
        private const val UI_REFRESH_MS = 500L
        private const val TURN_SIGNAL_BLINK_MS = 500L
        private const val TURN_SIGNAL_SWAP_MS = 10_000L
        private const val AUTO_CYCLE_SECONDS = 48f
        private const val AUTO_START_PHASE_SECONDS = 4f
        private const val ROUTE_AUTO_SWAP_SECONDS = 10f
        private const val AUTO_MAX_SPEED_KMH = 72f
        private const val ECO_MAX_SPEED_KMH = 58f
        private const val POWER_MAX_SPEED_KMH = 105f
        private const val BATTERY_USE_PER_KM = 0.16f
        private const val TYPICAL_EV_RANGE_KM = 480f
        private const val MODE_SELECTOR_TOP = 82f
        private const val MODE_SELECTOR_HEIGHT = 42f
        private const val MODE_SELECTOR_WIDTH = 288f
        private const val MODE_SEGMENT_WIDTH = 96f
        private const val REFERENCE_CONTROLS_TOP = 88f
        private const val ROUTE_BANNER_TOP = 82f
        private const val MAP_TOP = 148f
        private const val ROUTE_BANNER_HEIGHT = 44f
        private const val ROUTE_SWAP_WIDTH = 100f
        private const val LOCATION_BUTTON_WIDTH = 66f
        private const val TOP_SIGNAL_TOP = 12f
        private const val TOP_SIGNAL_SIZE = 48f
        private const val LEFT_SIGNAL_LEFT = 246f
        private const val RIGHT_SIGNAL_LEFT = 302f
        private const val DRIVER_CENTER_FRACTION = 0.52f
        private const val SPEED_BUTTON_OFFSET = 82f
        private const val DEFAULT_ROUTE_DISTANCE_KM = 450f
        private const val EARTH_RADIUS_KM = 6371.0
        private const val ROAD_DISTANCE_FACTOR = 1.28
            private const val KADIKOY_LATITUDE = 40.9927
            private const val KADIKOY_LONGITUDE = 29.0277
            private const val CANKAYA_LATITUDE = 39.9179
            private const val CANKAYA_LONGITUDE = 32.8627
        private const val MODE_SPORT = "SPORT"
        private const val MODE_ECO = "ECO"
        private const val MODE_NORMAL = "NORMAL"
        private const val SIMULATED_BATTERY_CAPACITY_KWH = 88.5f
        private const val RANGE_CALIBRATION_DISTANCE_KM = 2f

        private val BACKGROUND_TOP = Color.rgb(23, 28, 31)
        private val BACKGROUND_BOTTOM = Color.rgb(14, 27, 23)
        private val GLOW_CENTER = Color.argb(44, 79, 148, 80)
        private val GLOW_EDGE = Color.argb(18, 156, 111, 58)
        private val GRID_LINE = Color.argb(20, 147, 202, 128)
        private val PANEL = Color.argb(210, 9, 17, 23)
        private val PANEL_ALT = Color.argb(220, 17, 31, 40)
        private val TAB_SELECTED = Color.argb(220, 17, 31, 40)
        private val BORDER = Color.rgb(100, 120, 138)
        private val GAUGE_TRACK = Color.rgb(70, 85, 100)
        private val TICK = Color.rgb(135, 155, 175)
        private val TICK_BRIGHT = Color.rgb(220, 235, 245)
        private val GEAR_ACTIVE = Color.rgb(255, 164, 91)
        private val SIGNAL_ACTIVE = Color.rgb(255, 196, 0)
        private val WARNING = Color.rgb(248, 177, 91)
        private val TEXT_PRIMARY = Color.WHITE
        private val TEXT_SECONDARY = Color.rgb(220, 231, 240)
        private val TEXT_MUTED = Color.rgb(185, 205, 220)
    }
}