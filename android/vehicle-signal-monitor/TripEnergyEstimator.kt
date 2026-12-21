package com.togg.trux.vehicle

object TripEnergyEstimator {
    data class Arrival(val batteryPercent: Float, val chargingRequired: Boolean)

    fun powerAtSpeed(
        speedKmh: Float,
        referenceConsumption: Float = 20f,
        auxiliaryPowerKw: Float = 0.8f,
    ): Float? {
        if (!speedKmh.isFinite() || speedKmh !in 0f..300f) return null
        if (!referenceConsumption.isFinite() || referenceConsumption !in 1f..100f) return null
        if (!auxiliaryPowerKw.isFinite() || auxiliaryPowerKw !in 0f..20f) return null
        val relativeSpeed = speedKmh / 90f
        val drivingConsumption = referenceConsumption * (0.4f + 0.6f * relativeSpeed * relativeSpeed)
        return auxiliaryPowerKw + drivingConsumption * speedKmh / 100f
    }

    class TripAccumulator {
        var energyKWh = 0.0
            private set
        var distanceKm = 0.0
            private set
        var elapsedSeconds = 0.0
            private set
        private var previousSpeed: Float? = null
        private var previousPower: Float? = null

        fun sample(speedKmh: Float, powerKw: Float, seconds: Float) {
            if (!listOf(speedKmh, powerKw, seconds).all { it.isFinite() }) return
            if (speedKmh < 0 || seconds < 0) return
            val initialSpeed = previousSpeed ?: speedKmh
            val initialPower = previousPower ?: powerKw
            distanceKm += (initialSpeed + speedKmh) / 2.0 * seconds / 3600.0
            energyKWh += (initialPower + powerKw) / 2.0 * seconds / 3600.0
            elapsedSeconds += seconds
            previousSpeed = speedKmh
            previousPower = powerKw
        }

        val averageConsumption: Float?
            get() = if (distanceKm >= 0.1) (energyKWh / distanceKm * 100).toFloat() else null

        fun reset() {
            energyKWh = 0.0
            distanceKm = 0.0
            elapsedSeconds = 0.0
            previousSpeed = null
            previousPower = null
        }
    }

    fun estimate(
        batteryPercent: Float,
        capacityKWh: Float,
        remainingDistanceKm: Float,
        averagePowerKw: Float,
        averageSpeedKmh: Float,
    ): Arrival? {
        if (!listOf(batteryPercent, capacityKWh, remainingDistanceKm, averagePowerKw, averageSpeedKmh).all { it.isFinite() }) return null
        if (batteryPercent !in 0f..100f || capacityKWh <= 0f || remainingDistanceKm < 0f || averagePowerKw < 0f) return null
        if (remainingDistanceKm == 0f) return Arrival(batteryPercent, false)
        if (averageSpeedKmh <= 0f) return null
        val requiredEnergyKWh = averagePowerKw * (remainingDistanceKm / averageSpeedKmh)
        val availableEnergyKWh = capacityKWh * batteryPercent / 100f
        if (!requiredEnergyKWh.isFinite()) return null
        return Arrival(
            ((availableEnergyKWh - requiredEnergyKWh) / capacityKWh * 100f).coerceIn(0f, 100f),
            requiredEnergyKWh > availableEnergyKWh,
        )
    }
}