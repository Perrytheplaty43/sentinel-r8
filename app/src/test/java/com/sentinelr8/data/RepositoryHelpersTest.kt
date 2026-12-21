package com.sentinelr8.data

import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.domain.signatures.DefaultSignatureCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RepositoryHelpersTest {

    @Test
    fun csvCellsNeutralizeSpreadsheetFormulas() {
        assertEquals("'=HYPERLINK(\"x\")".let { "\"" + it.replace("\"", "\"\"") + "\"" }, SentinelRepository.csvCell("=HYPERLINK(\"x\")"))
        assertEquals("'+cmd", SentinelRepository.csvCell("+cmd"))
        assertEquals("'@SUM(A1)", SentinelRepository.csvCell("@SUM(A1)"))
        assertEquals("\"a,b\"", SentinelRepository.csvCell("a,b"))
        assertEquals("Axon-Body-4", SentinelRepository.csvCell("Axon-Body-4"))
    }

    @Test
    fun csvIncludesEvidenceColumns() {
        val csv = SentinelRepository.buildCsv(
            listOf(
                SightingRecord(
                    id = 7, macOrId = "AA", label = "L", vendor = "V", category = ThreatCategory.FIXED_ALPR,
                    confidence = ConfidenceLevel.LOW, source = SignalSource.WIFI, peakRssi = -70,
                    latitude = null, longitude = null, speedMph = 0f, timestampMs = 1,
                    observedName = "=evil", ruleId = "flock_safety_alpr", matchEvidence = "OUI B4:1E:52"
                )
            )
        )
        val lines = csv.trim().lines()
        assertTrue(lines[0].endsWith("observedName,ruleId,matchEvidence,directionClass,passed"))
        assertTrue(lines[1], lines[1].endsWith("'=evil,flock_safety_alpr,OUI B4:1E:52,,"))
        assertEquals(lines[0].split(',').size, lines[1].split(',').size)
    }

    @Test
    fun csvExportsDirectionAndPass() {
        val row = SentinelRepository.csvRow(
            SightingRecord(
                id = 1, macOrId = "AA", label = "L", vendor = "V", category = ThreatCategory.MOBILE_PATROL_ROUTER,
                confidence = ConfidenceLevel.MEDIUM, source = SignalSource.WIFI, peakRssi = -60,
                latitude = 37.0, longitude = -122.0, speedMph = 40f, timestampMs = 1,
                directionClass = "AHEAD", passed = true
            )
        )
        assertTrue(row, row.endsWith(",AHEAD,true\n"))
        assertEquals(SentinelRepository.CSV_HEADER.split(',').size, row.trimEnd('\n').split(',').size)
    }

    @Test
    fun csvCellsGuardEveryTriggerAndQuoteSeparators() {
        assertEquals("'-2+3", SentinelRepository.csvCell("-2+3"))
        assertEquals("'\tx", SentinelRepository.csvCell("\tx"))
        assertEquals("\"'\rx\"", SentinelRepository.csvCell("\rx"))
        assertEquals("\"say \"\"hi\"\"\"", SentinelRepository.csvCell("say \"hi\""))
        assertEquals("\"a\nb\"", SentinelRepository.csvCell("a\nb"))
        assertEquals("", SentinelRepository.csvCell(""))
    }

    @Test
    fun builtInRulesAlwaysComeFromTheCatalogWithOnlyEnabledOverridden() {
        val builtIns = DefaultSignatureCatalog.defaultRules
        val target = builtIns.first()
        val custom = SignatureRule("custom-1", "Mine", "Me", ThreatCategory.CUSTOM, ConfidenceLevel.MEDIUM, isCustom = true)
        val merged = SentinelRepository.mergeRules(builtIns, mapOf(target.id to false), listOf(custom))
        assertEquals(builtIns.size + 1, merged.size)
        assertFalse(merged.first { it.id == target.id }.enabled)
        assertEquals(target.copy(enabled = false), merged.first { it.id == target.id })
        assertTrue(merged.last().isCustom)
    }

    @Test
    fun manufacturerIdsParseDecimalAndHex() {
        assertEquals(0x034D, SentinelRepository.parseIntFlexible("0x034D"))
        assertEquals(845, SentinelRepository.parseIntFlexible("845"))
        assertNull(SentinelRepository.parseIntFlexible("TASER"))
        assertEquals(0x1355, SentinelRepository.parseIntFlexible("1355h"))
        assertNull(SentinelRepository.parseIntFlexible("h"))
    }
}
