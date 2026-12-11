package com.yemg.ubikstock

import org.junit.Assert.*
import org.junit.Test
import java.util.GregorianCalendar

class UtilTest {
    @Test fun importes() { assertEquals(1050L, cents("10,5")); assertNull(cents("-1")); assertNull(cents("1.005")) }
    @Test fun quincena() = assertEquals(GregorianCalendar(2026, 11, 16).timeInMillis,
        periodStart(15, GregorianCalendar(2026, 11, 20, 13, 0)))
}
