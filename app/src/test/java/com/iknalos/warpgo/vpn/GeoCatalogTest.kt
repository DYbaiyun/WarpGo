package com.iknalos.warpgo.vpn

import org.junit.Assert.assertEquals
import org.junit.Test

class GeoCatalogTest {
    @Test
    fun parsesAdministrativeTreeAndRejectsAccentNoise() {
        val catalog = GeoCatalog.parse(
            """{"version":1,"countries":[{"code":"US","name":"United States","regions":[{"code":"CA","name":"California","cities":[{"id":1,"name":"Los Ángeles","pop":100}]}]}]}"""
        )
        assertEquals(1, catalog.countries.size)
        assertEquals("California", catalog.region("us", "ca")?.name)
        assertEquals("los angeles", GeoCatalog.normalize("Los Ángeles"))
    }
}
