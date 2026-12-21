package com.sentinelr8.engine.auto

import com.sentinelr8.domain.model.SentinelSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoScanTest {

    private val car = "AA:BB:CC:11:22:33"

    @Test
    fun onlyThePickedCarWithAnAutomationOnCounts() {
        val off = SentinelSettings(carDeviceAddress = car)
        assertFalse("Everything off by default", CarBluetoothRules.isCarEvent(SentinelSettings(), car))
        assertFalse("A car picked but no automation on", CarBluetoothRules.isCarEvent(off, car))
        val on = off.copy(autoStartOnCarConnect = true)
        assertTrue(CarBluetoothRules.isCarEvent(on, car.lowercase()))
        assertTrue(CarBluetoothRules.isCarEvent(off.copy(autoStopOnCarDisconnect = true), car))
        assertFalse("Another device", CarBluetoothRules.isCarEvent(on, "AA:BB:CC:11:22:34"))
        assertFalse(CarBluetoothRules.isCarEvent(on, null))
        assertFalse("No car picked", CarBluetoothRules.isCarEvent(SentinelSettings(autoStartOnCarConnect = true), car))
    }

    @Test
    fun stopsAfterTheChosenMinutesParked() {
        val t = ParkedTimer()
        for (s in 0..599) assertFalse(t.onTick(0f, gpsFresh = true, carConnected = false, minutes = 10, nowMs = s * 1_000L))
        assertTrue(t.onTick(0f, gpsFresh = true, carConnected = false, minutes = 10, nowMs = 600_000L))
    }

    @Test
    fun offNeverStops() {
        val t = ParkedTimer()
        for (s in 0..7_200) assertFalse(t.onTick(0f, true, false, minutes = 0, nowMs = s * 1_000L))
    }

    @Test
    fun drivingAwayRestartsTheClockButSpeedJitterDoesNot() {
        val t = ParkedTimer()
        t.onTick(0f, true, false, 10, 0L)
        // GPS jitter between 3 and 5 mph keeps the parked clock running.
        t.onTick(4f, true, false, 10, 300_000L)
        assertTrue(t.onTick(1f, true, false, 10, 600_000L))
        val u = ParkedTimer()
        u.onTick(0f, true, false, 10, 0L)
        u.onTick(12f, true, false, 10, 300_000L)
        assertFalse(u.onTick(0f, true, false, 10, 600_000L))
        assertFalse(u.onTick(0f, true, false, 10, 900_000L))
        assertTrue("Ten minutes after it stopped again", u.onTick(0f, true, false, 10, 1_200_000L))
    }

    @Test
    fun aCarBluetoothConnectionMeansTheEngineIsOnSoNeverParked() {
        val t = ParkedTimer()
        for (s in 0..3_600) assertFalse(t.onTick(0f, true, carConnected = true, minutes = 10, nowMs = s * 1_000L))
    }

    @Test
    fun aTunnelNeverStartsTheClockButAGarageAfterParkingKeepsIt() {
        val tunnel = ParkedTimer()
        tunnel.onTick(45f, true, false, 10, 0L)
        for (s in 1..1_200) assertFalse(tunnel.onTick(0f, gpsFresh = false, carConnected = false, minutes = 10, nowMs = s * 1_000L))
        val garage = ParkedTimer()
        garage.onTick(0f, true, false, 10, 0L)
        assertTrue(garage.onTick(0f, gpsFresh = false, carConnected = false, minutes = 10, nowMs = 600_000L))
    }
}
