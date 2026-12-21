package com.togg.trux.vehicle

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import java.util.concurrent.Executor

class VehicleSignalRepository(
    context: Context,
    private val listener: StateListener,
) {

    data class SpeedState(
        val speedKmh: Float? = null,
        val unavailable: Boolean = false,
        val gear: String? = null,
        val batteryPercent: Float? = null,
        val rangeKm: Float? = null,
        val simulated: Boolean = false,
        val batteryCapacityKWh: Float? = null,
        val batteryPowerKw: Float? = null,
    )

    fun interface StateListener {
        fun onStateChanged(state: SpeedState)
    }

    private val appContext = context.applicationContext ?: context
    private var car: Any? = null
    private var propertyManager: Any? = null
    private var lifecycleCallback: Any? = null
    private var propertyCallback: Any? = null
    private var started = false
    private var latestSpeedKmh: Float? = null
    private var speedUnavailable = false
    private var currentGear: String? = null
    private var currentBatteryWh: Float? = null
    private var fullBatteryWh: Float? = null
    private var remainingRangeKm: Float? = null
    private var batteryPowerKw: Float? = null

    fun start() {
        if (started) return
        started = true

        try {
            val carClass = Class.forName(CAR_CLASS)
            val lifecycleType = Class.forName(CAR_LIFECYCLE_LISTENER_CLASS)
            val mainHandler = Handler(Looper.getMainLooper())
            val callback = createProxy(lifecycleType) { method, arguments ->
                if (method.name == "onLifecycleChanged") {
                    val carInstance = arguments?.getOrNull(0)
                    val ready = arguments?.getOrNull(1) as? Boolean ?: false
                    if (ready && carInstance != null) {
                        connectToVehicleService(carInstance)
                    } else {
                        listener.onStateChanged(SpeedState())
                    }
                }
                null
            }
            lifecycleCallback = callback

            val createCar = carClass.methods.firstOrNull { method ->
                val parameters = method.parameterTypes
                Modifier.isStatic(method.modifiers) &&
                    method.name == "createCar" &&
                    parameters.size == 4 &&
                    parameters[0].isAssignableFrom(appContext.javaClass) &&
                    parameters[1] == Handler::class.java &&
                    parameters[2] == java.lang.Long.TYPE &&
                    parameters[3] == lifecycleType
            } ?: throw NoSuchMethodException("AAOS Car.createCar API not found")
            createCar.invoke(null, appContext, mainHandler, 5000L, callback)
        } catch (error: Exception) {
            Log.e(LOG_TAG, "Unable to connect to the AAOS car service", error)
            started = false
            listener.onStateChanged(SpeedState(unavailable = true))
        }
    }

    private fun connectToVehicleService(carInstance: Any) {
        if (!started) return

        try {
            car = carInstance
            val manager = carInstance.javaClass
                .getMethod("getCarManager", String::class.java)
                .invoke(carInstance, PROPERTY_SERVICE) ?: throw IllegalStateException()
            val callbackType = Class.forName(CAR_PROPERTY_CALLBACK_CLASS)
            val callback = createProxy(callbackType) { method, arguments ->
                when (method.name) {
                    "onChangeEvent" -> handlePropertyChange(arguments?.getOrNull(0))
                    "onErrorEvent" -> {
                        if (arguments?.getOrNull(0) == VEHICLE_SPEED_PROPERTY) {
                            listener.onStateChanged(SpeedState(unavailable = true))
                        }
                    }
                }
                null
            }
            val managerClass = Class.forName(CAR_PROPERTY_MANAGER_CLASS)
            val sampleRate = managerClass.getField("SENSOR_RATE_ONCHANGE").get(null) as Float
            val registerCallback = manager.javaClass.methods.firstOrNull { method ->
                method.name == "registerCallback" && method.parameterTypes.size == 3
            } ?: throw NoSuchMethodException("CarPropertyManager.registerCallback API not found")

            propertyManager = manager
            propertyCallback = callback
            if (appContext.checkSelfPermission(CAR_ENERGY_PERMISSION) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                fullBatteryWh = runCatching {
                    val getFloatProperty = manager.javaClass.getMethod(
                        "getFloatProperty",
                        Integer.TYPE,
                        Integer.TYPE,
                    )
                    (getFloatProperty.invoke(manager, INFO_EV_BATTERY_CAPACITY_PROPERTY, GLOBAL_AREA) as? Number)
                        ?.toFloat()
                        ?.takeIf { it.isFinite() && it > 0f }
                }.onFailure { Log.e(LOG_TAG, "Unable to read maximum battery capacity", it) }.getOrNull()
            }

            val propertyIds = buildList {
                add(VEHICLE_SPEED_PROPERTY)
                add(GEAR_SELECTION_PROPERTY)
                if (appContext.checkSelfPermission(CAR_ENERGY_PERMISSION) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    add(EV_BATTERY_LEVEL_PROPERTY)
                    add(RANGE_REMAINING_PROPERTY)
                    add(EV_BATTERY_CHARGE_RATE_PROPERTY)
                }
            }
            for (propertyId in propertyIds) {
                try {
                    val updateRate = if (propertyId in CONTINUOUS_PROPERTIES) CONTINUOUS_SAMPLE_RATE_HZ else sampleRate
                    registerCallback.invoke(manager, callback, propertyId, updateRate)
                } catch (error: Exception) {
                    Log.e(LOG_TAG, "Unable to subscribe to vehicle property 0x${propertyId.toString(16)}", error)
                    if (propertyId == VEHICLE_SPEED_PROPERTY) speedUnavailable = true
                }
            }
            publishState()
        } catch (error: Exception) {
            Log.e(LOG_TAG, "Unable to subscribe to vehicle speed", error)
            listener.onStateChanged(SpeedState(unavailable = true))
        }
    }

    fun stop() {
        if (!started) return

        val manager = propertyManager
        val callback = propertyCallback
        if (manager != null && callback != null) {
            val unregisterCallback = manager.javaClass.methods.firstOrNull { method ->
                method.name == "unregisterCallback" &&
                    method.parameterTypes.size == 1 &&
                    method.parameterTypes[0].isInstance(callback)
            }
            runCatching { unregisterCallback?.invoke(manager, callback) }
        }
        car?.let { carInstance ->
            runCatching { carInstance.javaClass.getMethod("disconnect").invoke(carInstance) }
        }

        started = false
        propertyManager = null
        propertyCallback = null
        lifecycleCallback = null
        car = null
    }

    private fun handlePropertyChange(value: Any?) {
        if (value == null) return

        runCatching {
            val valueClass = value.javaClass
            val propertyId = valueClass.getMethod("getPropertyId").invoke(value) as? Int
            val rawSpeed = runCatching { valueClass.getMethod("getValue").invoke(value) }.getOrNull()
            when (propertyId) {
                VEHICLE_SPEED_PROPERTY -> {
                    val speedMps = (rawSpeed as? Number)?.toFloat()?.takeIf {
                        it.isFinite() && it >= 0f && it <= 83.333333f
                    }
                    latestSpeedKmh = speedMps?.times(3.6f)
                    speedUnavailable = speedMps == null
                }
                GEAR_SELECTION_PROPERTY -> {
                    currentGear = gearLabel((rawSpeed as? Number)?.toInt())
                }
                EV_BATTERY_LEVEL_PROPERTY -> {
                    currentBatteryWh = (rawSpeed as? Number)?.toFloat()?.takeIf { it.isFinite() && it >= 0f }
                }
                RANGE_REMAINING_PROPERTY -> {
                    remainingRangeKm = (rawSpeed as? Number)?.toFloat()?.takeIf { it.isFinite() && it >= 0f }?.div(1000f)
                }
                EV_BATTERY_CHARGE_RATE_PROPERTY -> {
                    batteryPowerKw = (rawSpeed as? Number)?.toFloat()
                        ?.takeIf { it.isFinite() }?.let { -it / 1_000_000f }
                }
                else -> return
            }
            publishState()
        }.onFailure {
            Log.e(LOG_TAG, "Unable to read vehicle speed event", it)
            speedUnavailable = true
            publishState()
        }
    }

    private fun publishState() {
        listener.onStateChanged(
            SpeedState(
                speedKmh = latestSpeedKmh,
                unavailable = speedUnavailable,
                gear = currentGear,
                batteryPercent = currentBatteryWh?.let { current ->
                    fullBatteryWh?.takeIf { it > 0f }?.let { (current / it * 100f).coerceIn(0f, 100f) }
                },
                rangeKm = remainingRangeKm,
                batteryCapacityKWh = fullBatteryWh?.div(1000f),
                batteryPowerKw = batteryPowerKw,
            ),
        )
    }

    private fun gearLabel(gear: Int?): String? = when {
        gear == null -> null
        gear and GEAR_PARK != 0 -> "P"
        gear and GEAR_REVERSE != 0 -> "R"
        gear and GEAR_NEUTRAL != 0 -> "N"
        gear and GEAR_DRIVE != 0 -> "D"
        else -> null
    }

    private fun createProxy(
        interfaceType: Class<*>,
        callback: (Method, Array<out Any?>?) -> Any?,
    ): Any {
        return Proxy.newProxyInstance(
            interfaceType.classLoader,
            arrayOf(interfaceType),
            InvocationHandler { proxy, method, arguments ->
                when (method.declaringClass) {
                    Any::class.java -> when (method.name) {
                        "equals" -> proxy === arguments?.firstOrNull()
                        "hashCode" -> System.identityHashCode(proxy)
                        "toString" -> interfaceType.simpleName
                        else -> null
                    }
                    else -> callback(method, arguments)
                }
            },
        )
    }

    companion object {
        private const val LOG_TAG = "VehicleSignalRepo"
        private const val CAR_CLASS = "android.car.Car"
        private const val CAR_LIFECYCLE_LISTENER_CLASS = "android.car.Car\$CarServiceLifecycleListener"
        private const val CAR_PROPERTY_CALLBACK_CLASS =
            "android.car.hardware.property.CarPropertyManager\$CarPropertyEventCallback"
        private const val CAR_PROPERTY_MANAGER_CLASS = "android.car.hardware.property.CarPropertyManager"
        private const val PROPERTY_SERVICE = "property"
        private const val VEHICLE_SPEED_PROPERTY = 0x11600207
        private const val GEAR_SELECTION_PROPERTY = 0x11400400
        private const val GEAR_NEUTRAL = 0x1
        private const val GEAR_REVERSE = 0x2
        private const val GEAR_PARK = 0x4
        private const val GEAR_DRIVE = 0x8
        private const val INFO_EV_BATTERY_CAPACITY_PROPERTY = 0x11600106
        private const val EV_BATTERY_LEVEL_PROPERTY = 0x11600309
        private const val RANGE_REMAINING_PROPERTY = 0x11600308
        private const val EV_BATTERY_CHARGE_RATE_PROPERTY = 0x1160030C
        private const val GLOBAL_AREA = 0
        private const val CONTINUOUS_SAMPLE_RATE_HZ = 1f
        private val CONTINUOUS_PROPERTIES = setOf(
            VEHICLE_SPEED_PROPERTY,
            EV_BATTERY_LEVEL_PROPERTY,
            RANGE_REMAINING_PROPERTY,
            EV_BATTERY_CHARGE_RATE_PROPERTY,
        )
        private const val CAR_ENERGY_PERMISSION = "android.car.permission.CAR_ENERGY"
    }
}
