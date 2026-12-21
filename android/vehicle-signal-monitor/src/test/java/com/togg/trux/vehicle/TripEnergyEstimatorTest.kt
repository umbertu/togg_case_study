package com.togg.trux.vehicle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripEnergyEstimatorTest {
    @Test fun cruiseConsumptionRisesWithSpeed() {
        val low = TripEnergyEstimator.powerAtSpeed(60f)!! / 60f * 100f
        val high = TripEnergyEstimator.powerAtSpeed(160f)!! / 160f * 100f
        assertEquals(14.666667f, low, 0.001f)
        assertEquals(46.425926f, high, 0.001f)
        assertTrue(high > low)
        assertEquals(0.8f, TripEnergyEstimator.powerAtSpeed(0f)!!, 0.001f)
        assertNull(TripEnergyEstimator.powerAtSpeed(Float.NaN))
        assertNull(TripEnergyEstimator.powerAtSpeed(-1f))
    }

    @Test fun fasterCruiseReducesPredictedArrivalCharge() {
        val low = TripEnergyEstimator.estimate(80f, 150f, 443f,
            TripEnergyEstimator.powerAtSpeed(60f)!!, 60f)!!
        val high = TripEnergyEstimator.estimate(80f, 150f, 443f,
            TripEnergyEstimator.powerAtSpeed(160f)!!, 160f)!!
        assertTrue(high.batteryPercent < low.batteryPercent)
        assertTrue(high.chargingRequired)
    }

    @Test fun averageUsesIntegratedEnergyAndDistance() {
        val trip = TripEnergyEstimator.TripAccumulator()
        trip.sample(60f, 12f, 600f)
        assertEquals(10.0, trip.distanceKm, 0.0001)
        assertEquals(2.0, trip.energyKWh, 0.0001)
        assertEquals(20f, trip.averageConsumption!!, 0.001f)
        trip.sample(120f, 36f, 600f)
        assertEquals(25.0, trip.distanceKm, 0.0001)
        assertEquals(6.0, trip.energyKWh, 0.0001)
        assertEquals(24f, trip.averageConsumption!!, 0.001f)
        trip.reset()
        assertNull(trip.averageConsumption)
    }

    @Test fun estimatesArrivalFromAveragePowerAndAverageSpeed() {
        val arrival = TripEnergyEstimator.estimate(80f, 100f, 200f, 10f, 50f)!!
        assertEquals(40f, arrival.batteryPercent, 0.001f)
        assertFalse(arrival.chargingRequired)
    }

    @Test fun flagsInsufficientEnergyWithoutShowingNegativeBattery() {
        val arrival = TripEnergyEstimator.estimate(80f, 100f, 500f, 10f, 50f)!!
        assertEquals(0f, arrival.batteryPercent, 0.001f)
        assertTrue(arrival.chargingRequired)
    }

    @Test fun requiresUsableSamplesAndCapacity() {
        assertNull(TripEnergyEstimator.estimate(80f, 100f, 200f, 10f, 0f))
        assertNull(TripEnergyEstimator.estimate(80f, 0f, 200f, 10f, 50f))
        assertNull(TripEnergyEstimator.estimate(80f, 100f, 200f, Float.NaN, 50f))
    }

    @Test fun preservesBatteryAtDestination() {
        val arrival = TripEnergyEstimator.estimate(43f, 88.5f, 0f, 10f, 0f)!!
        assertEquals(43f, arrival.batteryPercent, 0.001f)
        assertFalse(arrival.chargingRequired)
    }

    @Test fun exactEnergyBoundaryDoesNotRequireCharging() {
        val arrival = TripEnergyEstimator.estimate(80f, 100f, 400f, 10f, 50f)!!
        assertEquals(0f, arrival.batteryPercent, 0.001f)
        assertFalse(arrival.chargingRequired)
    }

    @Test fun rejectsInvalidForecastAndRoadLoadParameters() {
        assertNull(TripEnergyEstimator.estimate(-1f, 100f, 100f, 10f, 50f))
        assertNull(TripEnergyEstimator.estimate(101f, 100f, 100f, 10f, 50f))
        assertNull(TripEnergyEstimator.estimate(80f, 100f, -1f, 10f, 50f))
        assertNull(TripEnergyEstimator.estimate(80f, 100f, 100f, -1f, 50f))
        assertNull(TripEnergyEstimator.estimate(80f, Float.POSITIVE_INFINITY, 100f, 10f, 50f))
        assertNull(TripEnergyEstimator.powerAtSpeed(301f))
        assertNull(TripEnergyEstimator.powerAtSpeed(60f, 0f))
        assertNull(TripEnergyEstimator.powerAtSpeed(60f, 20f, -1f))
        assertNull(TripEnergyEstimator.powerAtSpeed(60f, 20f, Float.NaN))
    }

    @Test fun averageWaitsForOneHundredMeters() {
        val trip = TripEnergyEstimator.TripAccumulator()
        trip.sample(36f, 3.6f, 9f)
        assertNull(trip.averageConsumption)
        trip.sample(36f, 3.6f, 2f)
        assertEquals(10f, trip.averageConsumption!!, 0.001f)
    }

    @Test fun invalidSamplesDoNotCorruptTripHistory() {
        val trip = TripEnergyEstimator.TripAccumulator()
        trip.sample(60f, 12f, 0f)
        assertEquals(0.0, trip.energyKWh, 0.0)
        assertEquals(0.0, trip.distanceKm, 0.0)
        trip.sample(60f, 12f, 60f)
        trip.sample(Float.NaN, 12f, 60f)
        trip.sample(60f, Float.POSITIVE_INFINITY, 60f)
        trip.sample(-1f, 12f, 60f)
        trip.sample(60f, 12f, -1f)
        assertEquals(1.0, trip.distanceKm, 0.0001)
        assertEquals(0.2, trip.energyKWh, 0.0001)
        assertEquals(60.0, trip.elapsedSeconds, 0.0001)
        assertEquals(20f, trip.averageConsumption!!, 0.001f)
    }

    @Test fun regenerativePowerReducesNetTripEnergy() {
        val trip = TripEnergyEstimator.TripAccumulator()
        trip.sample(60f, 12f, 600f)
        trip.sample(60f, -4f, 600f)
        trip.sample(60f, -4f, 600f)
        assertEquals(30.0, trip.distanceKm, 0.0001)
        assertEquals(2.0, trip.energyKWh, 0.0001)
        assertEquals(6.666667f, trip.averageConsumption!!, 0.001f)
    }
}