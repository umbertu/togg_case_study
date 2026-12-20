package com.togg.trux.vehicle

object TripEnergyEstimator {
    data class Arrival(val batteryPercent: Float, val chargingRequired: Boolean)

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