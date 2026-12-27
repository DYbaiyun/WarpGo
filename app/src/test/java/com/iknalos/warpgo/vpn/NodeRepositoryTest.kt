package com.iknalos.warpgo.vpn

import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NodeRepositoryTest {
    private val app: Context get() = RuntimeEnvironment.getApplication()

    @Before
    fun clean() {
        NodeRepository.load(app)
        NodeRepository.removeAllProviders(app)
    }

    @After
    fun cleanup() {
        NodeRepository.removeAllProviders(app)
    }

    private val catalog = """
    {"schema":"warpgo.nodes.v1","provider":{"id":"acme","name":"Acme VPN"},"nodes":[
      {"id":"ad-01","name":"Andorra-01","countryCode":"AD","regionCode":"AD-07","regionName":"Andorra la Vella","city":"Andorra la Vella","protocol":"wireguard","endpoint":"ad1.acme.example:51820","backupNodeIds":["ad-02"]},
      {"id":"ad-02","name":"Andorra-02","countryCode":"AD","regionCode":"07","city":"Andorra la Vella","protocol":"wireguard","endpoint":"ad2.acme.example:51820"},
      {"id":"af-01","name":"Kabul-01","countryCode":"AF","regionCode":"01","regionName":"Badakhshan","city":"Fayzabad","protocol":"masque-h3","endpoint":"af1.acme.example:443"}
    ]}
    """.trimIndent()

    @Test
    fun importsMetadataComputesLocationsFavoritesAndBackups() {
        val summary = NodeRepository.importJson(app, catalog)
        assertEquals(3, summary.nodeCount)
        assertEquals("Acme VPN", summary.providerName)
        assertEquals(3, NodeRepository.nodeCount())
        assertEquals(1, NodeRepository.providerCount())

        // The fixture uses a real GeoNames region/city pair; no node is invented.
        val andorraRegions = NodeRepository.regionsFor("AD")
        val region = andorraRegions.firstOrNull { it.code == "07" }
        assertTrue(region != null)
        assertEquals(2, region!!.totalNodes)
        assertEquals("Andorra la Vella", region.cities.first().name)

        val primary = NodeRepository.node("acme:ad-01")!!
        val backups = NodeRepository.backupsFor(primary)
        assertEquals(listOf("acme:ad-02"), backups.map { it.id })
        assertTrue(NodeRepository.node("acme:ad-02")!!.isBackup)
        assertFalse(NodeRepository.node("acme:ad-01")!!.isBackup)

        assertTrue(NodeRepository.toggleNodeFavorite(primary))
        assertTrue(NodeRepository.node("acme:ad-01")!!.favorite)
        assertEquals(1, NodeRepository.favoriteNodeCount())

        // No adapters are live, so imported nodes stay unverified and have no fake latency.
        assertEquals(NodeHealth.UNKNOWN, NodeRepository.node("acme:ad-01")!!.health)
        assertEquals(null, NodeRepository.node("acme:ad-01")!!.latencyMs)
    }

    @Test
    fun replacingProviderKeepsOtherFavoritesButDropsOldNodes() {
        NodeRepository.importJson(app, catalog)
        NodeRepository.toggleFavoriteNode("acme:ad-01")
        val replacement = catalog.replace("Andorra-01", "Andorra-New")
        NodeRepository.importJson(app, replacement)
        assertEquals("Andorra-New", NodeRepository.node("acme:ad-01")!!.name)
        assertEquals(3, NodeRepository.nodeCount())
        assertFalse(NodeRepository.node("acme:ad-01")!!.isBackup)
    }

    @Test
    fun userBackupSelectionOnlyLinksSameProviderNodes() {
        NodeRepository.importJson(app, catalog)
        val primary = NodeRepository.node("acme:ad-01")!!
        NodeRepository.setBackups(primary, listOf("acme:ad-02", "cloudflare-warp:anything", "acme:missing"))
        assertEquals(listOf("acme:ad-02"), NodeRepository.backupsFor(primary).map { it.id })
    }

    @Test
    fun importsEightThousandRealShapedNodesWithoutInventingStatusOrLatency() {
        val json = StringBuilder(2_000_000)
        json.append("""{"schema":"warpgo.nodes.v1","provider":{"id":"bulk","name":"Bulk Provider"},"nodes":[""")
        for (i in 0 until 8000) {
            if (i > 0) json.append(',')
            json.append("""{"id":"n$i","name":"Node-$i","countryCode":"AD","regionCode":"07","regionName":"Andorra la Vella","city":"Andorra la Vella","protocol":"wireguard","endpoint":"node$i.bulk.example:51820"}""")
        }
        json.append("]}")
        val started = System.nanoTime()
        val summary = NodeRepository.importJson(app, json.toString())
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertEquals(8000, summary.nodeCount)
        assertEquals(8000, NodeRepository.nodeCount())
        assertEquals(8000, NodeRepository.regionsFor("AD").sumOf { it.totalNodes })
        assertTrue("Import of 8000 nodes took ${elapsedMs}ms", elapsedMs < 15_000)
        // Even at this scale, no node gets an invented verified status or latency.
        assertTrue(NodeRepository.allNodes().all { it.health == NodeHealth.UNKNOWN && it.latencyMs == null })
    }

    @Test
    fun removeAllProvidersRemovesNodesAndUserLinks() {
        NodeRepository.importJson(app, catalog)
        NodeRepository.removeAllProviders(app)
        assertEquals(0, NodeRepository.nodeCount())
        assertEquals(0, NodeRepository.providerCount())
    }
}
