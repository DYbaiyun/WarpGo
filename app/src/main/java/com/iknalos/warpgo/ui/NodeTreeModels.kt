package com.iknalos.warpgo.ui

import com.iknalos.warpgo.vpn.GeoCountry
import com.iknalos.warpgo.vpn.GeoRegion
import com.iknalos.warpgo.vpn.VpnNode

sealed class NodeRow {
    data class BuiltInWarp(
        val connected: Boolean,
        val connecting: Boolean,
        val modeLabel: String,
    ) : NodeRow()

    data class Country(
        val country: GeoCountry,
        val total: Int,
        val available: Int,
        val favorite: Boolean,
        val expanded: Boolean,
    ) : NodeRow()

    data class Region(
        val country: GeoCountry,
        val region: GeoRegion,
        val total: Int,
        val available: Int,
        val expanded: Boolean,
    ) : NodeRow()

    data class City(
        val country: GeoCountry,
        val regionCode: String,
        val regionName: String,
        val city: String,
        val total: Int,
        val available: Int,
        val expanded: Boolean,
    ) : NodeRow()

    data class Node(val node: VpnNode) : NodeRow()

    data class SearchCountry(
        val country: GeoCountry,
        val total: Int,
        val available: Int,
        val favorite: Boolean,
    ) : NodeRow()

    data class SearchRegion(
        val country: GeoCountry,
        val regionCode: String,
        val regionName: String,
        val total: Int,
        val available: Int,
    ) : NodeRow()

    data class SearchCity(
        val country: GeoCountry,
        val regionCode: String,
        val regionName: String,
        val city: String,
        val total: Int,
        val available: Int,
    ) : NodeRow()
}
