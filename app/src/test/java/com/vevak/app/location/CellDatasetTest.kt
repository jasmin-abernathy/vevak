package com.vevak.app.location

import com.vevak.app.location.cell.CellDataset
import org.junit.Assert.*
import org.junit.Test

class CellDatasetTest {
    @Test fun parsesExactIdentityIncludingLongNrIdAndLongitudeFirst() {
        val row = CellDataset.parse("NR,208,1,123,60000000000,0,4.0,49.0,250,5,1,1700000000,1700000100,0")!!
        assertEquals(60_000_000_000L, row.key.cid)
        assertEquals(49.0, row.latitude, 0.0)
        assertEquals(4.0, row.longitude, 0.0)
        assertEquals(500f, row.approximateRadius, 0f)
        assertTrue(row.usable(1700000101))
        assertFalse(row.usable(1800000101))
    }

    @Test fun rejectsUnknownAndInvalidIdentities() {
        assertNull(CellDataset.parse("radio,mcc,net,area,cell,unit,lon,lat,range,samples,changeable,created,updated,averageSignal"))
        assertNull(CellDataset.parse("LTE,208,1,2147483647,12,0,4,49,1000,3,1,0,1700000000,0"))
        assertNull(CellDataset.parse("LTE,208,1,10,12,0,4,99,1000,3,1,0,1700000000,0"))
        assertFalse(CellDataset.parse("LTE,208,1,10,12,0,4,49,1000,1,1,0,1700000000,0")!!.usable(1700000000))
    }
}
