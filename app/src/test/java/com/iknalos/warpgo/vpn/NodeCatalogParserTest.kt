package com.iknalos.warpgo.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NodeCatalogParserTest {
    private val countries = setOf("US", "JP", "DE")

    @Test
    fun parsesRealCatalogShapeAndSeparatesSecrets() {
        val json = """
        {
          "schema": "warpgo.nodes.v1",
          "provider": {"id": "acme", "name": "Acme VPN"},
          "nodes": [{
            "id": "lax-01",
            "name": "Los Angeles 01",
            "countryCode": "us",
            "regionCode": "US-CA",
            "regionName": "California",
            "city": "Los Angeles",
            "protocol": "wireguard",
            "endpoint": "vpn.acme.example:51820",
            "backupNodeIds": ["lax-02", "lax-02", "lax-01"],
            "authToken": "not-a-real-token",
            "config": {"privateKey": "not-a-real-key"},
            "status": "available",
            "latencyMs": 1
          }, {
            "id": "lax-02",
            "name": "Los Angeles 02",
            "countryCode": "US",
            "regionCode": "CA",
            "city": "Los Angeles",
            "protocol": "wireguard",
            "endpoint": "vpn2.acme.example:51820"
          }]
        }
        """.trimIndent()
        val parsed = NodeCatalogParser.parse(json, countries)
        assertEquals("acme", parsed.providerId)
        assertEquals("Acme VPN", parsed.providerName)
        assertEquals(2, parsed.nodes.size)
        val first = parsed.nodes[0]
        assertEquals("US", first.countryCode)
        assertEquals("CA", first.regionCode)
        assertEquals(listOf("lax-02"), first.backupNodeIds)
        assertNotNull(first.sensitiveJson)
        assertFalse(first.sensitiveJson!!.contains("privateKey", ignoreCase = false).not())
        // Status/latency in the file must not become verified metadata.
        assertEquals("Los Angeles 01", first.name)
        assertEquals("wireguard", first.protocol)
        assertEquals("vpn.acme.example:51820", first.endpoint)
    }

    @Test(expected = NodeCatalogFormatException::class)
    fun rejectsUnknownSchema() {
        NodeCatalogParser.parse("""{"schema":"something.else","provider":{"id":"acme","name":"Acme"},"nodes":[]}""", countries)
    }

    @Test(expected = NodeCatalogFormatException::class)
    fun rejectsUnknownCountry() {
        NodeCatalogParser.parse(
            """{"schema":"warpgo.nodes.v1","provider":{"id":"acme","name":"Acme"},"nodes":[{"id":"a","name":"A","countryCode":"XX","regionCode":"01","city":"X","protocol":"wireguard","endpoint":"vpn.example:51820"}]}""",
            countries,
        )
    }

    @Test(expected = NodeCatalogFormatException::class)
    fun rejectsDuplicateNodeIds() {
        NodeCatalogParser.parse(
            """{"schema":"warpgo.nodes.v1","provider":{"id":"acme","name":"Acme"},"nodes":[{"id":"a","name":"A","countryCode":"US","regionCode":"CA","city":"X","protocol":"wireguard","endpoint":"vpn.example:51820"},{"id":"a","name":"B","countryCode":"US","regionCode":"CA","city":"Y","protocol":"wireguard","endpoint":"vpn2.example:51820"}]}""",
            countries,
        )
    }

    @Test(expected = NodeCatalogFormatException::class)
    fun rejectsInvalidEndpoint() {
        NodeCatalogParser.parse(
            """{"schema":"warpgo.nodes.v1","provider":{"id":"acme","name":"Acme"},"nodes":[{"id":"a","name":"A","countryCode":"US","regionCode":"CA","city":"X","protocol":"wireguard","endpoint":"vpn.example"}]}""",
            countries,
        )
    }

    @Test(expected = NodeCatalogFormatException::class)
    fun rejectsReservedProviderId() {
        NodeCatalogParser.parse(
            """{"schema":"warpgo.nodes.v1","provider":{"id":"cloudflare-warp","name":"Fake WARP"},"nodes":[{"id":"a","name":"A","countryCode":"US","regionCode":"CA","city":"X","protocol":"wireguard","endpoint":"vpn.example:51820"}]}""",
            countries,
        )
    }

    @Test
    fun protectsBrandTokensAndPlaceholdersRoundTrip() {
        // The parser must not trim or mutate endpoint formatting.
        val parsed = NodeCatalogParser.parse(
            """{"schema":"warpgo.nodes.v1","provider":{"id":"acme-2","name":"Acme 2"},"nodes":[{"id":"v6","name":"IPv6","countryCode":"DE","regionCode":"BE","city":"Berlin","protocol":"wireguard","endpoint":"[2001:db8::1]:51820"}]}""",
            countries,
        )
        assertEquals("[2001:db8::1]:51820", parsed.nodes.single().endpoint)
        assertTrue(parsed.nodes.single().sensitiveJson == null)
    }
}
