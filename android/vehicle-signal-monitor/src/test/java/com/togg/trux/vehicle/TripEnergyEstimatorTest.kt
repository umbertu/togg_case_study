package com.togg.trux.vehicle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripEnergyEstimatorTest {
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
}