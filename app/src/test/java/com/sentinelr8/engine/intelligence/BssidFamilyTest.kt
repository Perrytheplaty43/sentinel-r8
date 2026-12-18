package com.sentinelr8.engine.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BssidFamilyTest {
    @Test
    fun radiosOfOneUnitShareAFamily() {
        assertTrue(BssidFamily.sameDevice("00:30:44:00:A1:34", "00:30:44:00:a1:35"))
        assertTrue(BssidFamily.sameDevice("10:56:CA:00:00:65", "10:56:CA:00:00:69"))
        assertFalse(BssidFamily.sameDevice("00:30:44:00:A1:34", "00:30:44:00:A1:F4"))
        assertFalse(BssidFamily.sameDevice("00:30:44:00:A1:34", "00:30:44:00:A2:34"))
    }

    @Test
    fun malformedAddressesHaveNoFamily() {
        assertNull(BssidFamily.familyKey("not-a-mac"))
        assertNull(BssidFamily.familyKey("00:30:44"))
        assertEquals("00304400A13", BssidFamily.familyKey("00-30-44-00-a1-34"))
        assertEquals("003044000A1", BssidFamily.familyKey("00:30:44:00:0A:14"))
    }
}
