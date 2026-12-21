package com.sentinelr8.ui.logs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EncounterReviewTextTest {
    @Test
    fun labelsOnlyWhenParked() {
        assertTrue(EncounterReviewText.canLabel(isScanning = false, speedMph = 60f))
        assertTrue(EncounterReviewText.canLabel(isScanning = true, speedMph = 0f))
        assertFalse(EncounterReviewText.canLabel(isScanning = true, speedMph = 25f))
    }

    @Test
    fun stats() {
        assertNull(EncounterReviewText.labelStats(emptyMap()))
        assertEquals("2 police, 1 not police", EncounterReviewText.labelStats(mapOf("POLICE" to 2, "NOT_POLICE" to 1)))
    }
}
